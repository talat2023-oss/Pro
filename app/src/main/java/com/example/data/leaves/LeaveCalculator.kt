package com.example.data.leaves

import com.example.data.cloud.CloudAuthCrypto
import com.example.data.cloud.CloudLeaveRequest
import com.example.data.model.AttendanceRecord
import com.example.data.model.AttendanceSymbolItem
import com.example.data.model.Employee
import com.example.data.model.EmployeeLeaveReportRow
import com.example.data.model.EmployeeYearLeaveBalance
import com.example.data.model.Holiday
import com.example.data.model.LeaveAdjustmentEntity
import com.example.data.model.LeaveBalanceEntity
import com.example.data.model.LeaveBalanceTableRow
import com.example.data.model.LeaveDayBreakdown
import com.example.data.model.LeaveReportSummary
import com.example.data.model.LeaveTypeBalanceCardData
import com.example.data.model.LeaveValidationResult
import com.example.data.model.LocalLeaveRecordEntity
import com.example.data.model.SalaryProfile
import com.example.data.repository.AttendanceRepository
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max

/**
 * Pure deterministic engine for Leave Management calculations:
 * - Date expansion & inclusive day counting
 * - SHINSHIN Working-Day Rules:
 *   - Weekly rest days (Fri/Sat) and Confirmed Official Holidays are INCLUDED in total duration,
 *     and EXCLUDED from annual/casual balance deduction & sick leave salary deduction.
 * - Per-employee multi-year leave balance & adjustments (21 Annual, 7 Casual, Factory deducts Annual, Sick no quota)
 * - Overlap detection across PENDING / APPROVED leaves (preventing double registration)
 * - Insufficient balance guard with optional Admin exceptional override
 * - Configurable sick leave deduction rate (default 75% of daily basic salary) on billable working days
 * - Monthly & Annual Leave Reports across all or selected employees
 */
object LeaveCalculator {
    const val DEFAULT_ANNUAL_QUOTA = 21.0
    const val DEFAULT_CASUAL_QUOTA = 7.0
    const val SICK_SALARY_DEDUCTION_RATE = 0.75

    val DEFAULT_WEEKLY_REST_DAYS: Set<Int> = setOf(Calendar.FRIDAY, Calendar.SATURDAY)

    const val TYPE_UNASSIGNED = "UNASSIGNED"
    const val TYPE_ANNUAL = "V"
    const val TYPE_CASUAL = "C"
    const val TYPE_SICK = "S"
    const val TYPE_FACTORY = "FH"
    const val TYPE_OTHER = "OTHER"

    const val STATUS_PENDING = "PENDING"
    const val STATUS_APPROVED = "APPROVED"
    const val STATUS_REJECTED = "REJECTED"
    const val STATUS_CANCELLED = "CANCELLED"

    private val DATE_REGEX = Regex("^[0-9]{4}-[0-9]{2}-[0-9]{2}$")

    fun normalizeAsciiDigits(raw: String): String {
        if (raw.isEmpty()) return raw
        val sb = StringBuilder(raw.length)
        for (ch in raw) {
            when (ch) {
                in '٠'..'٩' -> sb.append(('0'.code + (ch.code - '٠'.code)).toChar())
                in '۰'..'۹' -> sb.append(('0'.code + (ch.code - '۰'.code)).toChar())
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    fun normalizeCode(code: String): String =
        CloudAuthCrypto.normalizeEmployeeCode(normalizeAsciiDigits(code))

    fun isValidDate(dateStr: String): Boolean {
        if (!DATE_REGEX.matches(dateStr)) return false
        return try {
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }
            sdf.parse(dateStr) != null
        } catch (_: Exception) {
            false
        }
    }

    fun expandDateRange(startDate: String, endDate: String): List<String> {
        if (!isValidDate(startDate) || !isValidDate(endDate) || endDate < startDate) {
            return emptyList()
        }
        return try {
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }
            val start = sdf.parse(startDate) ?: return emptyList()
            val end = sdf.parse(endDate) ?: return emptyList()
            val cal = Calendar.getInstance(Locale.US).apply { time = start }
            val result = mutableListOf<String>()
            var guard = 0
            while (!cal.time.after(end) && guard < 366) {
                result.add(sdf.format(cal.time))
                cal.add(Calendar.DAY_OF_MONTH, 1)
                guard++
            }
            result
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun groupConsecutiveDates(dates: Collection<String>): List<Pair<String, String>> {
        val validSorted = dates.filter { isValidDate(it) }.distinct().sorted()
        if (validSorted.isEmpty()) return emptyList()
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }
        val result = mutableListOf<Pair<String, String>>()
        var rangeStart = validSorted.first()
        var prevDate = validSorted.first()
        for (i in 1 until validSorted.size) {
            val cur = validSorted[i]
            val isNextDay = try {
                val pTime = sdf.parse(prevDate)
                if (pTime != null) {
                    val cal = Calendar.getInstance(Locale.US).apply {
                        time = pTime
                        add(Calendar.DAY_OF_MONTH, 1)
                    }
                    sdf.format(cal.time) == cur
                } else false
            } catch (_: Exception) {
                false
            }
            if (isNextDay) {
                prevDate = cur
            } else {
                result.add(rangeStart to prevDate)
                rangeStart = cur
                prevDate = cur
            }
        }
        result.add(rangeStart to prevDate)
        return result
    }

    fun countDaysInclusive(startDate: String, endDate: String): Int =
        expandDateRange(startDate, endDate).size

    fun resolveYearFromDate(dateStr: String, fallbackYear: Int = 2026): Int {
        return dateStr.take(4).toIntOrNull()?.takeIf { it in 2020..2100 } ?: fallbackYear
    }

    fun isWeeklyRestDate(
        dateStr: String,
        weeklyRestDays: Set<Int> = DEFAULT_WEEKLY_REST_DAYS
    ): Boolean {
        val dow = AttendanceRepository.getDayOfWeek(dateStr) ?: return false
        return weeklyRestDays.contains(dow)
    }

    fun isConfirmedOfficialHolidayDate(
        dateStr: String,
        holidays: List<Holiday>
    ): Boolean {
        return holidays.any { it.isConfirmed() && it.coversDate(dateStr) }
    }

    /**
     * Exact SHINSHIN working-day breakdown for any date range:
     * - Weekly rest days (Fri/Sat) are excluded from working deduction even if a confirmed holiday also falls on them.
     * - Confirmed official holidays falling on normal workdays (Sun..Thu) are excluded as officialHolidayDays.
     * - Unconfirmed EXPECTED holidays are NOT excluded until confirmed by Cabinet or Admin.
     */
    fun computeLeaveDayBreakdown(
        startDate: String,
        endDate: String,
        weeklyRestDays: Set<Int> = DEFAULT_WEEKLY_REST_DAYS,
        holidays: List<Holiday> = emptyList()
    ): LeaveDayBreakdown {
        val allDates = expandDateRange(startDate, endDate)
        if (allDates.isEmpty()) return LeaveDayBreakdown(startDate = startDate, endDate = endDate)

        var weekendCount = 0
        var holidayCount = 0
        var workingCount = 0
        val workingDates = mutableListOf<String>()
        val weekendDates = mutableListOf<String>()
        val officialHolidayDates = mutableListOf<String>()

        for (day in allDates) {
            val isRest = isWeeklyRestDate(day, weeklyRestDays)
            val isHol = !isRest && isConfirmedOfficialHolidayDate(day, holidays)
            when {
                isRest -> {
                    weekendCount++
                    weekendDates.add(day)
                }
                isHol -> {
                    holidayCount++
                    officialHolidayDates.add(day)
                }
                else -> {
                    workingCount++
                    workingDates.add(day)
                }
            }
        }

        return LeaveDayBreakdown(
            startDate = startDate,
            endDate = endDate,
            totalDays = allDates.size,
            workingDeductibleDays = workingCount,
            weekendDays = weekendCount,
            officialHolidayDays = holidayCount,
            workingDates = workingDates,
            weekendDates = weekendDates,
            officialHolidayDates = officialHolidayDates
        )
    }

    fun isDeductibleWorkDate(
        dateStr: String,
        weeklyRestDays: Set<Int> = DEFAULT_WEEKLY_REST_DAYS,
        holidays: List<Holiday> = emptyList()
    ): Boolean {
        return !isWeeklyRestDate(dateStr, weeklyRestDays) &&
            !isConfirmedOfficialHolidayDate(dateStr, holidays)
    }

    val LEAVE_CATEGORIES = setOf(
        AttendanceSymbolItem.CAT_LEAVE_ANNUAL,
        AttendanceSymbolItem.CAT_LEAVE_CASUAL,
        AttendanceSymbolItem.CAT_LEAVE_SICK,
        AttendanceSymbolItem.CAT_LEAVE_FACTORY
    )

    fun targetCategoryForLeaveType(leaveType: String): String? = when (leaveType.trim().uppercase(Locale.US)) {
        TYPE_ANNUAL -> AttendanceSymbolItem.CAT_LEAVE_ANNUAL
        TYPE_CASUAL -> AttendanceSymbolItem.CAT_LEAVE_CASUAL
        TYPE_SICK -> AttendanceSymbolItem.CAT_LEAVE_SICK
        TYPE_FACTORY -> AttendanceSymbolItem.CAT_LEAVE_FACTORY
        else -> null
    }

    fun resolveLeaveCategory(
        leaveType: String,
        symbols: List<AttendanceSymbolItem> = AttendanceSymbolItem.DEFAULT_SYMBOLS
    ): String? {
        val clean = leaveType.trim()
        if (clean.isBlank() ||
            clean.equals(TYPE_UNASSIGNED, ignoreCase = true) ||
            clean.equals(TYPE_OTHER, ignoreCase = true)
        ) {
            return null
        }
        val matched = symbols.firstOrNull { it.code.equals(clean, ignoreCase = true) }
        if (matched != null) {
            val cat = matched.resolveCategory()
            return if (cat in LEAVE_CATEGORIES) cat else null
        }
        return targetCategoryForLeaveType(clean)
    }

    fun resolveCanonicalLeaveBucket(
        leaveType: String,
        symbols: List<AttendanceSymbolItem> = AttendanceSymbolItem.DEFAULT_SYMBOLS
    ): String? {
        val clean = leaveType.trim()
        if (clean.equals(TYPE_OTHER, ignoreCase = true)) return TYPE_OTHER
        return when (resolveLeaveCategory(clean, symbols)) {
            AttendanceSymbolItem.CAT_LEAVE_ANNUAL -> TYPE_ANNUAL
            AttendanceSymbolItem.CAT_LEAVE_CASUAL -> TYPE_CASUAL
            AttendanceSymbolItem.CAT_LEAVE_SICK -> TYPE_SICK
            AttendanceSymbolItem.CAT_LEAVE_FACTORY -> TYPE_FACTORY
            else -> null
        }
    }

    fun resolveDefaultLeaveTypeCode(
        symbols: List<AttendanceSymbolItem> = AttendanceSymbolItem.DEFAULT_SYMBOLS
    ): String {
        val leaveSymbols = symbols
            .filter { it.resolveCategory() in LEAVE_CATEGORIES && it.code.isNotBlank() }
            .sortedWith(compareBy<AttendanceSymbolItem> { it.sortOrder }.thenBy { it.code })
        return leaveSymbols.firstOrNull { it.resolveCategory() == AttendanceSymbolItem.CAT_LEAVE_ANNUAL }?.code
            ?: leaveSymbols.firstOrNull()?.code
            ?: TYPE_OTHER
    }

    /**
     * Resolves the exact attendance symbol code configured by Admin in App Settings
     * for a leave type (either a direct symbol code or canonical V/C/S/FH), returning null for OTHER / UNASSIGNED.
     */
    fun resolveAttendanceStatusForLeaveType(
        leaveType: String,
        symbols: List<AttendanceSymbolItem> = AttendanceSymbolItem.DEFAULT_SYMBOLS
    ): String? {
        val clean = leaveType.trim()
        val normalized = clean.uppercase(Locale.US)
        if (normalized == TYPE_OTHER || normalized == TYPE_UNASSIGNED || normalized.isBlank()) {
            return null
        }
        val exactMatch = symbols.firstOrNull {
            it.code.equals(clean, ignoreCase = true) && it.resolveCategory() in LEAVE_CATEGORIES
        }
        if (exactMatch != null && !exactMatch.isSystem) return exactMatch.code

        val targetCategory = resolveLeaveCategory(clean, symbols) ?: return null
        val categoryMatches = symbols
            .filter { it.resolveCategory() == targetCategory && it.code.isNotBlank() }
            .sortedBy { it.sortOrder }
        val customInCategory = categoryMatches.firstOrNull { !it.isSystem }
        if (customInCategory != null) {
            return customInCategory.code
        }
        if (exactMatch != null) return exactMatch.code
        if (categoryMatches.isNotEmpty()) {
            return categoryMatches.first().code
        }
        return when (normalized) {
            TYPE_ANNUAL, TYPE_CASUAL, TYPE_SICK, TYPE_FACTORY -> normalized
            else -> clean
        }
    }

    fun resolveAttendanceLeaveType(
        status: String,
        symbols: List<AttendanceSymbolItem> = AttendanceSymbolItem.DEFAULT_SYMBOLS
    ): String? {
        val clean = status.trim()
        if (clean.equals(TYPE_OTHER, ignoreCase = true)) return TYPE_OTHER
        val exactMatch = symbols.firstOrNull { it.code.equals(clean, ignoreCase = true) }
        val cat = exactMatch?.resolveCategory()
            ?: targetCategoryForLeaveType(clean)
            ?: AttendanceSymbolItem.defaultCategoryForCode(clean)
        return when (cat) {
            AttendanceSymbolItem.CAT_LEAVE_ANNUAL -> TYPE_ANNUAL
            AttendanceSymbolItem.CAT_LEAVE_CASUAL -> TYPE_CASUAL
            AttendanceSymbolItem.CAT_LEAVE_SICK -> TYPE_SICK
            AttendanceSymbolItem.CAT_LEAVE_FACTORY -> TYPE_FACTORY
            else -> null
        }
    }

    fun formatDaysText(value: Double): String {
        val rounded = kotlin.math.round(value * 100.0) / 100.0
        return if (abs(rounded - rounded.toInt()) < 0.001) {
            rounded.toInt().toString()
        } else {
            String.format(Locale.US, "%.1f", rounded)
        }
    }

    fun calculateSickLeaveDeduction(
        sickBillableDays: Int,
        basicSalary: Double,
        deductionRate: Double = SICK_SALARY_DEDUCTION_RATE
    ): Double {
        if (sickBillableDays <= 0 || basicSalary <= 0.0) return 0.0
        val safeRate = deductionRate.coerceIn(0.0, 1.0)
        val dailyBaseRate = basicSalary / 30.0
        return sickBillableDays * dailyBaseRate * safeRate
    }

    fun CloudLeaveRequest.toLocalLeaveRecord(
        weeklyRestDays: Set<Int> = DEFAULT_WEEKLY_REST_DAYS,
        holidays: List<Holiday> = emptyList()
    ): LocalLeaveRecordEntity {
        val breakdown = computeLeaveDayBreakdown(startDate, endDate.ifBlank { startDate }, weeklyRestDays, holidays)
        val total = if (daysCount > 0) daysCount else breakdown.totalDays.coerceAtLeast(1)
        val effDeducted = if (deductedDays > 0 || breakdown.totalDays > 0) {
            if (holidays.isEmpty() && deductedDays > 0) deductedDays else breakdown.workingDeductibleDays
        } else total
        return LocalLeaveRecordEntity(
            id = id,
            employeeCode = normalizeCode(employeeCode),
            employeeName = employeeName,
            employeeUid = employeeUid,
            leaveType = leaveType.ifBlank { TYPE_UNASSIGNED },
            startDate = startDate,
            endDate = endDate,
            daysCount = total,
            deductedDays = effDeducted,
            weekendDaysCount = if (holidays.isEmpty() && weekendDaysCount > 0) weekendDaysCount else breakdown.weekendDays,
            officialHolidayDaysCount = if (holidays.isEmpty() && officialHolidayDaysCount > 0) officialHolidayDaysCount else breakdown.officialHolidayDays,
            reason = reason,
            attachmentImageBase64 = attachmentImageBase64,
            status = status.ifBlank { STATUS_PENDING },
            adminReply = adminReply,
            reviewedByUid = reviewedByUid,
            reviewedByName = reviewedByName,
            reviewedAtMs = reviewedAtMs,
            exceptionOverride = exceptionOverride,
            lastEditedByName = lastEditedByName,
            lastEditedAtMs = lastEditedAtMs,
            editHistory = editHistory,
            createdByRole = createdByRole.ifBlank { "EMPLOYEE" },
            replacingEmployeeName = replacingEmployeeName,
            directManagerName = directManagerName,
            directSupervisorName = directSupervisorName,
            returnToWorkDate = returnToWorkDate,
            createdAtMs = createdAt?.toDate()?.time ?: 0L,
            updatedAtMs = updatedAt?.toDate()?.time ?: 0L
        )
    }

    /**
     * Merges LeaveRequests (APPROVED) and AttendanceRecords into a strict unique-by-date map
     * for an employee within a given prefix ("YYYY" or "YYYY-MM"), ensuring an approved leave
     * synced to attendance is NEVER double-counted.
     */
    fun collectUniqueLeaveDaysMapForPeriod(
        employeeCode: String,
        periodPrefix: String,
        approvedLeaves: List<LocalLeaveRecordEntity>,
        attendanceRecords: List<AttendanceRecord>,
        symbols: List<AttendanceSymbolItem> = AttendanceSymbolItem.DEFAULT_SYMBOLS,
        excludeRequestId: String? = null
    ): Map<String, String> {
        val code = normalizeCode(employeeCode)
        val dateToType = linkedMapOf<String, String>()

        // 1. Standalone attendance leave records first
        attendanceRecords.forEach { rec ->
            if (rec.date.startsWith("$periodPrefix-")) {
                val mappedType = resolveAttendanceLeaveType(rec.status, symbols)
                if (mappedType != null) {
                    dateToType[rec.date] = mappedType
                }
            }
        }

        // 2. Approved leave requests take authoritative precedence per date
        approvedLeaves
            .filter {
                it.status == STATUS_APPROVED &&
                    normalizeCode(it.employeeCode) == code &&
                    it.id != excludeRequestId
            }
            .forEach { req ->
                val resolvedType = resolveCanonicalLeaveBucket(req.leaveType, symbols)
                if (resolvedType != null) {
                    expandDateRange(req.startDate, req.endDate).forEach { day ->
                        if (day.startsWith("$periodPrefix-")) {
                            dateToType[day] = resolvedType
                        }
                    }
                }
            }

        return dateToType
    }

    fun calculateEmployeeYearBalance(
        employeeCode: String,
        employeeName: String,
        year: Int,
        balances: List<LeaveBalanceEntity>,
        adjustments: List<LeaveAdjustmentEntity>,
        leaves: List<LocalLeaveRecordEntity>,
        attendanceRecords: List<AttendanceRecord> = emptyList(),
        symbols: List<AttendanceSymbolItem> = AttendanceSymbolItem.DEFAULT_SYMBOLS,
        excludeRequestId: String? = null,
        weeklyRestDays: Set<Int> = DEFAULT_WEEKLY_REST_DAYS,
        holidays: List<Holiday> = emptyList()
    ): EmployeeYearLeaveBalance {
        val code = normalizeCode(employeeCode)
        val balEntity = balances.find { normalizeCode(it.employeeCode) == code && it.year == year }
        val annualQuota = balEntity?.annualQuota ?: DEFAULT_ANNUAL_QUOTA
        val casualQuota = balEntity?.casualQuota ?: DEFAULT_CASUAL_QUOTA

        val empAdjustments = adjustments
            .filter { normalizeCode(it.employeeCode) == code && it.year == year }
            .sortedByDescending { it.adjustmentDate }

        val annualAdj = empAdjustments.filter {
            resolveCanonicalLeaveBucket(it.leaveType, symbols) == TYPE_ANNUAL
        }.sumOf { it.deltaDays }
        val casualAdj = empAdjustments.filter {
            resolveCanonicalLeaveBucket(it.leaveType, symbols) == TYPE_CASUAL
        }.sumOf { it.deltaDays }

        val annualEffectiveQuota = max(0.0, annualQuota + annualAdj)
        val casualEffectiveQuota = max(0.0, casualQuota + casualAdj)

        val dateMap = collectUniqueLeaveDaysMapForPeriod(
            employeeCode = code,
            periodPrefix = year.toString(),
            approvedLeaves = leaves,
            attendanceRecords = attendanceRecords,
            symbols = symbols,
            excludeRequestId = excludeRequestId
        )

        var annualCalendar = 0
        var casualCalendar = 0
        var sickCalendar = 0
        var factoryCalendar = 0

        var annualUsed = 0
        var casualUsed = 0
        var sickBillableUsed = 0
        var factoryUsed = 0
        var excludedWeekendTotal = 0
        var excludedHolidayTotal = 0

        dateMap.forEach { (dayStr, type) ->
            when (type) {
                TYPE_ANNUAL -> annualCalendar++
                TYPE_CASUAL -> casualCalendar++
                TYPE_SICK -> sickCalendar++
                TYPE_FACTORY -> factoryCalendar++
            }
            val isRest = isWeeklyRestDate(dayStr, weeklyRestDays)
            val isHol = !isRest && isConfirmedOfficialHolidayDate(dayStr, holidays)
            when {
                isRest -> excludedWeekendTotal++
                isHol -> excludedHolidayTotal++
                else -> {
                    when (type) {
                        TYPE_ANNUAL -> annualUsed++
                        TYPE_CASUAL -> casualUsed++
                        TYPE_SICK -> sickBillableUsed++
                        TYPE_FACTORY -> factoryUsed++
                    }
                }
            }
        }

        val annualTotalDeducted = annualUsed + factoryUsed
        val annualRemaining = annualEffectiveQuota - annualTotalDeducted
        val casualRemaining = casualEffectiveQuota - casualUsed

        val configuredLeaveSymbols = symbols
            .filter { it.resolveCategory() in LEAVE_CATEGORIES && it.code.isNotBlank() }
            .sortedWith(compareBy<AttendanceSymbolItem> { it.sortOrder }.thenBy { it.code })
        val annualSym = configuredLeaveSymbols.firstOrNull { it.resolveCategory() == AttendanceSymbolItem.CAT_LEAVE_ANNUAL }
        val casualSym = configuredLeaveSymbols.firstOrNull { it.resolveCategory() == AttendanceSymbolItem.CAT_LEAVE_CASUAL }
        val sickSym = configuredLeaveSymbols.firstOrNull { it.resolveCategory() == AttendanceSymbolItem.CAT_LEAVE_SICK }
        val factorySym = configuredLeaveSymbols.firstOrNull { it.resolveCategory() == AttendanceSymbolItem.CAT_LEAVE_FACTORY }

        val annualOriginalText = formatDaysText(annualEffectiveQuota)
        val casualOriginalText = formatDaysText(casualEffectiveQuota)
        val factoryLabelAr = factorySym?.titleAr?.ifBlank { "مصنع" } ?: "مصنع"
        val annualLabelArShort = annualSym?.titleAr?.ifBlank { "سنوية" } ?: "سنوية"
        val annualUsedText = if (factoryUsed > 0) {
            "$annualTotalDeducted ($annualUsed $annualLabelArShort + $factoryUsed $factoryLabelAr)"
        } else if (annualCalendar > annualUsed) {
            "$annualUsed (مدة $annualCalendar)"
        } else {
            annualUsed.toString()
        }

        val tableRows = buildList {
            if (annualSym != null || annualUsed > 0 || annualCalendar > 0 || annualAdj != 0.0 || factoryUsed > 0) {
                val adjNoteAr = if (annualAdj != 0.0) "تشمل تسوية ${if (annualAdj > 0) "+" else ""}${formatDaysText(annualAdj)}" else ""
                val exclCount = (annualCalendar - annualUsed) + (factoryCalendar - factoryUsed)
                val exclNoteAr = if (exclCount > 0) "استبعاد $exclCount يوم راحة/رسمية" else ""
                val noteAr = listOf(adjNoteAr, exclNoteAr).filter { it.isNotBlank() }.joinToString(" • ")
                val adjNoteEn = if (annualAdj != 0.0) "Includes adj ${if (annualAdj > 0) "+" else ""}${formatDaysText(annualAdj)}" else ""
                val exclNoteEn = if (exclCount > 0) "$exclCount weekend/holiday days excluded" else ""
                val noteEn = listOf(adjNoteEn, exclNoteEn).filter { it.isNotBlank() }.joinToString(" • ")

                add(
                    LeaveBalanceTableRow(
                        typeCode = annualSym?.code ?: TYPE_ANNUAL,
                        labelAr = annualSym?.titleAr?.ifBlank { "سنوية" } ?: "سنوية",
                        labelEn = annualSym?.titleEn?.ifBlank { "Annual" } ?: "Annual",
                        originalQuotaText = annualOriginalText,
                        usedText = annualUsedText,
                        remainingText = formatDaysText(annualRemaining),
                        noteAr = noteAr,
                        noteEn = noteEn
                    )
                )
            }
            if (casualSym != null || casualUsed > 0 || casualCalendar > 0 || casualAdj != 0.0) {
                val exclCount = casualCalendar - casualUsed
                val usedLabel = if (exclCount > 0) "$casualUsed (مدة $casualCalendar)" else casualUsed.toString()
                add(
                    LeaveBalanceTableRow(
                        typeCode = casualSym?.code ?: TYPE_CASUAL,
                        labelAr = casualSym?.titleAr?.ifBlank { "عارضة" } ?: "عارضة",
                        labelEn = casualSym?.titleEn?.ifBlank { "Casual" } ?: "Casual",
                        originalQuotaText = casualOriginalText,
                        usedText = usedLabel,
                        remainingText = formatDaysText(casualRemaining),
                        noteAr = listOfNotNull(
                            if (annualAdj != 0.0 && casualAdj != 0.0) "تشمل تسوية ${if (casualAdj > 0) "+" else ""}${formatDaysText(casualAdj)}"
                            else if (casualAdj != 0.0) "تشمل تسوية ${if (casualAdj > 0) "+" else ""}${formatDaysText(casualAdj)}" else null,
                            if (exclCount > 0) "استبعاد $exclCount يوم راحة/رسمية" else null
                        ).joinToString(" • "),
                        noteEn = listOfNotNull(
                            if (casualAdj != 0.0) "Includes adj ${if (casualAdj > 0) "+" else ""}${formatDaysText(casualAdj)}" else null,
                            if (exclCount > 0) "$exclCount weekend/holiday excluded" else null
                        ).joinToString(" • ")
                    )
                )
            }
            if (sickSym != null || sickCalendar > 0) {
                val sickExcl = sickCalendar - sickBillableUsed
                add(
                    LeaveBalanceTableRow(
                        typeCode = sickSym?.code ?: TYPE_SICK,
                        labelAr = sickSym?.titleAr?.ifBlank { "مرضية" } ?: "مرضية",
                        labelEn = sickSym?.titleEn?.ifBlank { "Sick" } ?: "Sick",
                        originalQuotaText = "بدون رصيد",
                        usedText = if (sickExcl > 0) "$sickBillableUsed مخصوم / $sickCalendar" else sickBillableUsed.toString(),
                        remainingText = "لا ينطبق",
                        noteAr = if (sickExcl > 0) "أيام عمل فقط (مستبعد $sickExcl راحة/رسمي)" else "تخصم على أيام العمل الفعلية فقط",
                        noteEn = if (sickExcl > 0) "Working days only ($sickExcl rest/holiday excluded)" else "Deducted on working days only"
                    )
                )
            }
            if (factorySym != null || factoryUsed > 0 || factoryCalendar > 0) {
                add(
                    LeaveBalanceTableRow(
                        typeCode = factorySym?.code ?: TYPE_FACTORY,
                        labelAr = factorySym?.titleAr?.ifBlank { "مصنع" } ?: "مصنع",
                        labelEn = factorySym?.titleEn?.ifBlank { "Factory" } ?: "Factory",
                        originalQuotaText = "بدون رصيد مستقل",
                        usedText = if (factoryCalendar > factoryUsed) "$factoryUsed (مدة $factoryCalendar)" else factoryUsed.toString(),
                        remainingText = "تخصم من السنوي",
                        noteAr = "مخصومة من السنوي ($factoryUsed يوم عمل)",
                        noteEn = "Deducted from Annual ($factoryUsed work d)"
                    )
                )
            }
        }

        return EmployeeYearLeaveBalance(
            employeeCode = code,
            employeeName = employeeName,
            year = year,
            annualQuota = annualQuota,
            annualAdjustments = annualAdj,
            annualEffectiveQuota = annualEffectiveQuota,
            casualQuota = casualQuota,
            casualAdjustments = casualAdj,
            casualEffectiveQuota = casualEffectiveQuota,
            annualUsedDays = annualUsed,
            factoryUsedDays = factoryUsed,
            casualUsedDays = casualUsed,
            sickUsedDays = sickCalendar,
            annualCalendarDays = annualCalendar,
            factoryCalendarDays = factoryCalendar,
            casualCalendarDays = casualCalendar,
            sickBillableDays = sickBillableUsed,
            excludedWeekendDays = excludedWeekendTotal,
            excludedOfficialHolidayDays = excludedHolidayTotal,
            annualTotalDeducted = annualTotalDeducted,
            annualRemaining = annualRemaining,
            casualRemaining = casualRemaining,
            totalLeaveDays = annualCalendar + casualCalendar + sickCalendar + factoryCalendar,
            totalDeductedDays = annualTotalDeducted + casualUsed,
            tableRows = tableRows,
            adjustments = empAdjustments
        )
    }

    /**
     * Builds an independent breakdown card strictly per configured leave symbol in App Settings (allSymbols),
     * respecting each category's working-day deduction rules and counting only APPROVED leave requests and unique synced leave days.
     */
    fun buildLeaveTypeBalanceCards(
        employeeCode: String,
        year: Int,
        balance: EmployeeYearLeaveBalance,
        leaves: List<LocalLeaveRecordEntity>,
        attendanceRecords: List<AttendanceRecord> = emptyList(),
        symbols: List<AttendanceSymbolItem> = AttendanceSymbolItem.DEFAULT_SYMBOLS,
        weeklyRestDays: Set<Int> = DEFAULT_WEEKLY_REST_DAYS,
        holidays: List<Holiday> = emptyList()
    ): List<LeaveTypeBalanceCardData> {
        val code = normalizeCode(employeeCode)
        val yearPrefix = "$year-"

        val orderedSymbols = symbols
            .filter { it.resolveCategory() in LEAVE_CATEGORIES && it.code.isNotBlank() }
            .distinctBy { it.code.uppercase(Locale.US) }
            .sortedWith(compareBy<AttendanceSymbolItem> { it.sortOrder }.thenBy { it.code })

        val categoryCounts = orderedSymbols.groupingBy { it.resolveCategory() }.eachCount()

        val approvedForEmpYear = leaves.filter { req ->
            normalizeCode(req.employeeCode) == code &&
                req.status == STATUS_APPROVED &&
                expandDateRange(req.startDate, req.endDate).any { it.startsWith(yearPrefix) }
        }

        return orderedSymbols.map { sym ->
            val cat = sym.resolveCategory()
            val sameCatCount = categoryCounts[cat] ?: 1
            val canonicalBucket = when (cat) {
                AttendanceSymbolItem.CAT_LEAVE_ANNUAL -> TYPE_ANNUAL
                AttendanceSymbolItem.CAT_LEAVE_CASUAL -> TYPE_CASUAL
                AttendanceSymbolItem.CAT_LEAVE_SICK -> TYPE_SICK
                AttendanceSymbolItem.CAT_LEAVE_FACTORY -> TYPE_FACTORY
                else -> TYPE_OTHER
            }
            val approvedCount = approvedForEmpYear.count { req ->
                req.leaveType.equals(sym.code, ignoreCase = true) ||
                    (sameCatCount == 1 && resolveCanonicalLeaveBucket(req.leaveType, symbols) == canonicalBucket)
            }

            val uniqueDatesForSymbol = mutableSetOf<String>()
            attendanceRecords
                .filter { it.date.startsWith(yearPrefix) && it.status.equals(sym.code, ignoreCase = true) }
                .forEach { uniqueDatesForSymbol.add(it.date) }
            approvedForEmpYear
                .filter { it.leaveType.equals(sym.code, ignoreCase = true) }
                .forEach { req ->
                    expandDateRange(req.startDate, req.endDate)
                        .filter { it.startsWith(yearPrefix) }
                        .forEach { uniqueDatesForSymbol.add(it) }
                }

            val symCalendarDays = uniqueDatesForSymbol.size
            val symWorkingDays = uniqueDatesForSymbol.count { isDeductibleWorkDate(it, weeklyRestDays, holidays) }

            when (cat) {
                AttendanceSymbolItem.CAT_LEAVE_ANNUAL -> {
                    val adjPart = if (balance.annualAdjustments != 0.0) {
                        val sign = if (balance.annualAdjustments > 0) "+" else ""
                        "تسوية $sign${formatDaysText(balance.annualAdjustments)}"
                    } else ""
                    val facPart = if (balance.factoryUsedDays > 0) {
                        "يُخصم أيضاً ${balance.factoryUsedDays} يوم عمل مصنع"
                    } else ""
                    val usedWork = if (sameCatCount == 1) balance.annualUsedDays else symWorkingDays
                    val usedCal = if (sameCatCount == 1) balance.annualCalendarDays else symCalendarDays
                    val excl = max(0, usedCal - usedWork)
                    val exclPart = if (excl > 0) "مستبعد $excl يوم راحة/عطلة رسمية" else ""
                    val noteAr = listOf(adjPart, facPart, exclPart).filter { it.isNotBlank() }.joinToString(" • ")
                        .ifBlank { "يُخصم أيام العمل الفعلية فقط من الرصيد السنوي" }
                    val noteEn = buildString {
                        if (balance.annualAdjustments != 0.0) {
                            val sign = if (balance.annualAdjustments > 0) "+" else ""
                            append("Adj $sign${formatDaysText(balance.annualAdjustments)}")
                        }
                        if (balance.factoryUsedDays > 0) {
                            if (isNotEmpty()) append(" • ")
                            append("Includes ${balance.factoryUsedDays}d Factory")
                        }
                        if (excl > 0) {
                            if (isNotEmpty()) append(" • ")
                            append("$excl rest/holiday d excluded")
                        }
                        if (isEmpty()) append("Deducts actual working days only")
                    }
                    LeaveTypeBalanceCardData(
                        typeCode = sym.code,
                        titleAr = sym.titleAr.ifBlank { "إجازة سنوية" },
                        titleEn = sym.titleEn.ifBlank { sym.titleAr.ifBlank { "Annual Leave" } },
                        colorHex = sym.colorHex,
                        entitledTextAr = "${formatDaysText(balance.annualEffectiveQuota)} يوم",
                        entitledTextEn = "${formatDaysText(balance.annualEffectiveQuota)} days",
                        usedDays = usedWork,
                        totalCalendarDays = usedCal,
                        excludedDays = excl,
                        remainingTextAr = "${formatDaysText(balance.annualRemaining)} يوم",
                        remainingTextEn = "${formatDaysText(balance.annualRemaining)} days",
                        isNegativeRemaining = balance.annualRemaining < 0.0,
                        approvedRequestsCount = approvedCount,
                        ruleNoteAr = noteAr,
                        ruleNoteEn = noteEn
                    )
                }
                AttendanceSymbolItem.CAT_LEAVE_CASUAL -> {
                    val usedWork = if (sameCatCount == 1) balance.casualUsedDays else symWorkingDays
                    val usedCal = if (sameCatCount == 1) balance.casualCalendarDays else symCalendarDays
                    val excl = max(0, usedCal - usedWork)
                    val adjPart = if (balance.casualAdjustments != 0.0) {
                        val sign = if (balance.casualAdjustments > 0) "+" else ""
                        "يشمل تسوية يدوية ($sign${formatDaysText(balance.casualAdjustments)})"
                    } else ""
                    val exclPart = if (excl > 0) "مستبعد $excl يوم راحة/عطلة رسمية" else ""
                    val noteAr = listOf(adjPart, exclPart).filter { it.isNotBlank() }.joinToString(" • ")
                        .ifBlank { "يُخصم أيام العمل الفعلية فقط من العارضة" }
                    val noteEn = listOfNotNull(
                        if (balance.casualAdjustments != 0.0) {
                            val sign = if (balance.casualAdjustments > 0) "+" else ""
                            "Manual adj ($sign${formatDaysText(balance.casualAdjustments)})"
                        } else null,
                        if (excl > 0) "$excl rest/holiday d excluded" else null
                    ).joinToString(" • ").ifBlank { "Deducts working days only from Casual quota" }
                    LeaveTypeBalanceCardData(
                        typeCode = sym.code,
                        titleAr = sym.titleAr.ifBlank { "إجازة عارضة" },
                        titleEn = sym.titleEn.ifBlank { sym.titleAr.ifBlank { "Casual Leave" } },
                        colorHex = sym.colorHex,
                        entitledTextAr = "${formatDaysText(balance.casualEffectiveQuota)} يوم",
                        entitledTextEn = "${formatDaysText(balance.casualEffectiveQuota)} days",
                        usedDays = usedWork,
                        totalCalendarDays = usedCal,
                        excludedDays = excl,
                        remainingTextAr = "${formatDaysText(balance.casualRemaining)} يوم",
                        remainingTextEn = "${formatDaysText(balance.casualRemaining)} days",
                        isNegativeRemaining = balance.casualRemaining < 0.0,
                        approvedRequestsCount = approvedCount,
                        ruleNoteAr = noteAr,
                        ruleNoteEn = noteEn
                    )
                }
                AttendanceSymbolItem.CAT_LEAVE_SICK -> {
                    val usedBillable = if (sameCatCount == 1) balance.sickBillableDays else symWorkingDays
                    val usedCal = if (sameCatCount == 1) balance.sickUsedDays else symCalendarDays
                    val excl = max(0, usedCal - usedBillable)
                    LeaveTypeBalanceCardData(
                        typeCode = sym.code,
                        titleAr = sym.titleAr.ifBlank { "إجازة مرضية" },
                        titleEn = sym.titleEn.ifBlank { sym.titleAr.ifBlank { "Sick Leave" } },
                        colorHex = sym.colorHex,
                        entitledTextAr = "بدون رصيد سنوي",
                        entitledTextEn = "No annual quota",
                        usedDays = usedBillable,
                        totalCalendarDays = usedCal,
                        excludedDays = excl,
                        remainingTextAr = "لا يُخصم رصيد",
                        remainingTextEn = "No quota deduction",
                        isNegativeRemaining = false,
                        approvedRequestsCount = approvedCount,
                        ruleNoteAr = if (excl > 0) {
                            "يُخصم على $usedBillable يوم عمل فقط (مستبعد $excl راحة/عطلة رسمية)"
                        } else {
                            "خصم مالي من اليوم الأساسي على أيام العمل الفعلية فقط بدون خصم رصيد"
                        },
                        ruleNoteEn = if (excl > 0) {
                            "Salary deduction on $usedBillable work days ($excl rest/holiday excluded)"
                        } else {
                            "Salary deduction on working days only, no quota deducted"
                        }
                    )
                }
                else -> {
                    val usedWork = if (sameCatCount == 1) balance.factoryUsedDays else symWorkingDays
                    val usedCal = if (sameCatCount == 1) balance.factoryCalendarDays else symCalendarDays
                    val excl = max(0, usedCal - usedWork)
                    LeaveTypeBalanceCardData(
                        typeCode = sym.code,
                        titleAr = sym.titleAr.ifBlank { "إجازة مصنع" },
                        titleEn = sym.titleEn.ifBlank { sym.titleAr.ifBlank { "Factory Leave" } },
                        colorHex = sym.colorHex,
                        entitledTextAr = "مشترك مع السنوي (${formatDaysText(balance.annualEffectiveQuota)} ي)",
                        entitledTextEn = "Shared Annual (${formatDaysText(balance.annualEffectiveQuota)}d)",
                        usedDays = usedWork,
                        totalCalendarDays = usedCal,
                        excludedDays = excl,
                        remainingTextAr = "${formatDaysText(balance.annualRemaining)} يوم سنوي متبقٍ",
                        remainingTextEn = "${formatDaysText(balance.annualRemaining)}d Annual left",
                        isNegativeRemaining = balance.annualRemaining < 0.0,
                        approvedRequestsCount = approvedCount,
                        ruleNoteAr = sym.descriptionAr.ifBlank { "تُخصم أيام العمل فقط من الرصيد السنوي وتظهر مستقلة" },
                        ruleNoteEn = "Deducts working days from Annual quota & tracked separately"
                    )
                }
            }
        }
    }

    /**
     * Validates date range, overlaps with existing PENDING/APPROVED leaves, and (when assigning
     * a balance-consuming leave type V/C/FH) checks negative balance using WORKING DAYS ONLY
     * (excluding Friday/Saturday rest days & Confirmed Official Holidays) unless allowExceptionOverride is true.
     */
    fun validateLeaveAction(
        employeeCode: String,
        employeeName: String,
        startDate: String,
        endDate: String,
        assignedLeaveType: String?, // null or UNASSIGNED for employee submission; V/C/S/FH for admin approval/direct/edit
        existingLeaves: List<LocalLeaveRecordEntity>,
        balances: List<LeaveBalanceEntity>,
        adjustments: List<LeaveAdjustmentEntity>,
        attendanceRecords: List<AttendanceRecord> = emptyList(),
        symbols: List<AttendanceSymbolItem> = AttendanceSymbolItem.DEFAULT_SYMBOLS,
        excludeRequestId: String? = null,
        allowExceptionOverride: Boolean = false,
        weeklyRestDays: Set<Int> = DEFAULT_WEEKLY_REST_DAYS,
        holidays: List<Holiday> = emptyList()
    ): LeaveValidationResult {
        if (!isValidDate(startDate) || !isValidDate(endDate)) {
            return LeaveValidationResult(
                valid = false,
                errorMessageAr = "يرجى إدخال تاريخ بداية ونهاية صحيحين (YYYY-MM-DD)",
                errorMessageEn = "Please enter valid start and end dates (YYYY-MM-DD)"
            )
        }
        if (endDate < startDate) {
            return LeaveValidationResult(
                valid = false,
                errorMessageAr = "تاريخ النهاية يجب أن يكون نفس تاريخ البداية أو بعده",
                errorMessageEn = "End date must be on or after start date"
            )
        }

        val targetDays = expandDateRange(startDate, endDate)
        if (targetDays.isEmpty()) {
            return LeaveValidationResult(
                valid = false,
                errorMessageAr = "فترة الإجازة غير صالحة أو تتجاوز الحد الأقصى",
                errorMessageEn = "Invalid leave date range"
            )
        }

        val breakdown = computeLeaveDayBreakdown(startDate, endDate, weeklyRestDays, holidays)
        val code = normalizeCode(employeeCode)
        val targetSet = targetDays.toSet()

        // 1. Prevent overlapping dates against any other PENDING or APPROVED leave for the same employee
        val occupiedByRequests = mutableSetOf<String>()
        existingLeaves
            .filter {
                normalizeCode(it.employeeCode) == code &&
                    it.id != excludeRequestId &&
                    (it.status == STATUS_PENDING || it.status == STATUS_APPROVED)
            }
            .forEach { other ->
                expandDateRange(other.startDate, other.endDate).forEach { d ->
                    if (d in targetSet) occupiedByRequests.add(d)
                }
            }

        if (occupiedByRequests.isNotEmpty()) {
            val sortedConflicts = occupiedByRequests.sorted()
            val preview = sortedConflicts.take(3).joinToString("، ")
            val suffix = if (sortedConflicts.size > 3) " (+${sortedConflicts.size - 3})" else ""
            return LeaveValidationResult(
                valid = false,
                daysCount = breakdown.totalDays,
                deductibleDaysCount = breakdown.workingDeductibleDays,
                weekendDaysCount = breakdown.weekendDays,
                officialHolidayDaysCount = breakdown.officialHolidayDays,
                overlappingDates = sortedConflicts,
                errorMessageAr = "يوجد تداخل مع إجازة مسجلة أو قيد المراجعة في التواريخ: $preview$suffix",
                errorMessageEn = "Overlaps with existing pending or approved leave on: $preview$suffix"
            )
        }

        // 2. Balance check when Admin assigns a balance-consuming leave type (Annual, Casual, Factory)
        val resolvedBucket = assignedLeaveType?.let { resolveCanonicalLeaveBucket(it, symbols) }
        if (resolvedBucket in setOf(TYPE_ANNUAL, TYPE_CASUAL, TYPE_FACTORY)) {
            val workingDaysByYear = breakdown.workingDates.groupBy { resolveYearFromDate(it) }
            var maxShortAnnual = 0.0
            var maxShortCasual = 0.0

            workingDaysByYear.forEach { (year, yearWorkingDays) ->
                val yearBal = calculateEmployeeYearBalance(
                    employeeCode = code,
                    employeeName = employeeName,
                    year = year,
                    balances = balances,
                    adjustments = adjustments,
                    leaves = existingLeaves,
                    attendanceRecords = attendanceRecords,
                    symbols = symbols,
                    excludeRequestId = excludeRequestId,
                    weeklyRestDays = weeklyRestDays,
                    holidays = holidays
                )
                val needed = yearWorkingDays.size.toDouble()
                when (resolvedBucket) {
                    TYPE_ANNUAL, TYPE_FACTORY -> {
                        val after = yearBal.annualRemaining - needed
                        if (after < -0.001) {
                            maxShortAnnual = maxOf(maxShortAnnual, -after)
                        }
                    }
                    TYPE_CASUAL -> {
                        val after = yearBal.casualRemaining - needed
                        if (after < -0.001) {
                            maxShortCasual = maxOf(maxShortCasual, -after)
                        }
                    }
                }
            }

            if ((maxShortAnnual > 0.0 || maxShortCasual > 0.0) && !allowExceptionOverride) {
                val msgAr = if (maxShortAnnual > 0.0) {
                    "الرصيد السنوي غير كافٍ بمقدار ${formatDaysText(maxShortAnnual)} يوم عمل. فعّل الموافقة الاستثنائية إذا أردت الاعتماد برصيد سالب."
                } else {
                    "الرصيد العارض غير كافٍ بمقدار ${formatDaysText(maxShortCasual)} يوم عمل. فعّل الموافقة الاستثنائية إذا أردت الاعتماد برصيد سالب."
                }
                val msgEn = if (maxShortAnnual > 0.0) {
                    "Insufficient annual balance by ${formatDaysText(maxShortAnnual)} working days. Enable exceptional override to allow negative balance."
                } else {
                    "Insufficient casual balance by ${formatDaysText(maxShortCasual)} working days. Enable exceptional override to allow negative balance."
                }
                return LeaveValidationResult(
                    valid = false,
                    daysCount = breakdown.totalDays,
                    deductibleDaysCount = breakdown.workingDeductibleDays,
                    weekendDaysCount = breakdown.weekendDays,
                    officialHolidayDaysCount = breakdown.officialHolidayDays,
                    insufficientAnnualBy = maxShortAnnual,
                    insufficientCasualBy = maxShortCasual,
                    requiresExceptionOverride = true,
                    errorMessageAr = msgAr,
                    errorMessageEn = msgEn
                )
            }
        }

        return LeaveValidationResult(
            valid = true,
            daysCount = breakdown.totalDays,
            deductibleDaysCount = breakdown.workingDeductibleDays,
            weekendDaysCount = breakdown.weekendDays,
            officialHolidayDaysCount = breakdown.officialHolidayDays
        )
    }

    fun buildLeaveReport(
        periodLabel: String, // "YYYY-MM" for monthly or "YYYY" for annual
        employees: List<Employee>,
        leaves: List<LocalLeaveRecordEntity>,
        attendanceRecords: List<AttendanceRecord>,
        balances: List<LeaveBalanceEntity>,
        adjustments: List<LeaveAdjustmentEntity>,
        salaryProfiles: List<SalaryProfile>,
        symbols: List<AttendanceSymbolItem> = AttendanceSymbolItem.DEFAULT_SYMBOLS,
        employeeCodeFilter: String? = null,
        weeklyRestDays: Set<Int> = DEFAULT_WEEKLY_REST_DAYS,
        holidays: List<Holiday> = emptyList()
    ): LeaveReportSummary {
        val isAnnualMode = periodLabel.length == 4
        val year = periodLabel.take(4).toIntOrNull() ?: 2026
        val empByIdRecords = attendanceRecords.groupBy { it.employeeId }
        val filterCode = employeeCodeFilter?.takeIf { it.isNotBlank() }?.let(::normalizeCode)

        val targetEmployees = employees
            .filter { filterCode == null || normalizeCode(it.code) == filterCode }
            .sortedBy { it.code }

        val rows = targetEmployees.map { emp ->
            val empCode = normalizeCode(emp.code)
            val empRecords = empByIdRecords[emp.id].orEmpty()
            val periodDaysMap = collectUniqueLeaveDaysMapForPeriod(
                employeeCode = empCode,
                periodPrefix = periodLabel,
                approvedLeaves = leaves,
                attendanceRecords = empRecords,
                symbols = symbols
            )
            val annualCalendar = periodDaysMap.values.count { it == TYPE_ANNUAL }
            val casualCalendar = periodDaysMap.values.count { it == TYPE_CASUAL }
            val sickCalendar = periodDaysMap.values.count { it == TYPE_SICK }
            val factoryCalendar = periodDaysMap.values.count { it == TYPE_FACTORY }

            var annualDeducted = 0
            var casualDeducted = 0
            var sickBillable = 0
            var factoryDeducted = 0
            var excludedWeekend = 0
            var excludedHoliday = 0

            periodDaysMap.forEach { (dayStr, type) ->
                val isRest = isWeeklyRestDate(dayStr, weeklyRestDays)
                val isHol = !isRest && isConfirmedOfficialHolidayDate(dayStr, holidays)
                when {
                    isRest -> excludedWeekend++
                    isHol -> excludedHoliday++
                    else -> when (type) {
                        TYPE_ANNUAL -> annualDeducted++
                        TYPE_CASUAL -> casualDeducted++
                        TYPE_SICK -> sickBillable++
                        TYPE_FACTORY -> factoryDeducted++
                    }
                }
            }
            val totalLeaveDays = annualCalendar + casualCalendar + sickCalendar + factoryCalendar
            val totalDeductedDays = annualDeducted + casualDeducted + factoryDeducted

            val yearBalance = calculateEmployeeYearBalance(
                employeeCode = empCode,
                employeeName = emp.name,
                year = year,
                balances = balances,
                adjustments = adjustments,
                leaves = leaves,
                attendanceRecords = empRecords,
                symbols = symbols,
                weeklyRestDays = weeklyRestDays,
                holidays = holidays
            )

            val template = salaryProfiles.find { it.employeeId == 0L }
            val specific = salaryProfiles.find { it.employeeId == emp.id }
            val basicSalary = when {
                specific != null && specific.basicSalary > 0.0 -> specific.basicSalary
                emp.baseSalary > 0.0 -> emp.baseSalary
                template != null -> template.basicSalary
                else -> 0.0
            }
            val effectiveSickRate = specific?.sickLeaveDeductionRate
                ?: template?.sickLeaveDeductionRate
                ?: SICK_SALARY_DEDUCTION_RATE
            val dailyBaseRate = if (basicSalary > 0.0) basicSalary / 30.0 else 0.0
            val sickDeduction = calculateSickLeaveDeduction(sickBillable, basicSalary, effectiveSickRate)

            EmployeeLeaveReportRow(
                employeeCode = empCode,
                employeeName = emp.name,
                department = emp.department,
                periodLabel = periodLabel,
                yearForBalance = year,
                annualDays = annualCalendar,
                casualDays = casualCalendar,
                sickDays = sickCalendar,
                factoryDays = factoryCalendar,
                annualDeductedDays = annualDeducted,
                casualDeductedDays = casualDeducted,
                sickBillableDays = sickBillable,
                factoryDeductedDays = factoryDeducted,
                excludedWeekendDays = excludedWeekend,
                excludedOfficialHolidayDays = excludedHoliday,
                totalLeaveDays = totalLeaveDays,
                totalDeductedDays = totalDeductedDays,
                annualRemaining = yearBalance.annualRemaining,
                casualRemaining = yearBalance.casualRemaining,
                dailyBasicRate = dailyBaseRate,
                sickSalaryDeduction = sickDeduction
            )
        }

        return LeaveReportSummary(
            periodLabel = periodLabel,
            isAnnualMode = isAnnualMode,
            year = year,
            rows = rows,
            totalAnnualDays = rows.sumOf { it.annualDays },
            totalCasualDays = rows.sumOf { it.casualDays },
            totalSickDays = rows.sumOf { it.sickDays },
            totalFactoryDays = rows.sumOf { it.factoryDays },
            totalAnnualDeductedDays = rows.sumOf { it.annualDeductedDays },
            totalCasualDeductedDays = rows.sumOf { it.casualDeductedDays },
            totalSickBillableDays = rows.sumOf { it.sickBillableDays },
            totalFactoryDeductedDays = rows.sumOf { it.factoryDeductedDays },
            totalExcludedWeekendDays = rows.sumOf { it.excludedWeekendDays },
            totalExcludedOfficialHolidayDays = rows.sumOf { it.excludedOfficialHolidayDays },
            totalAllLeaveDays = rows.sumOf { it.totalLeaveDays },
            totalAllDeductedDays = rows.sumOf { it.totalDeductedDays },
            totalAnnualRemaining = rows.sumOf { it.annualRemaining },
            totalCasualRemaining = rows.sumOf { it.casualRemaining },
            totalSickSalaryDeduction = rows.sumOf { it.sickSalaryDeduction }
        )
    }
}
