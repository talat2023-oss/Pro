package com.example.data.leaves

import com.example.data.cloud.CloudLeaveRequest
import com.example.data.model.AttendanceRecord
import com.example.data.model.AttendanceSymbolItem
import com.example.data.model.Employee
import com.example.data.model.Holiday
import com.example.data.model.LeaveAdjustmentEntity
import com.example.data.model.LeaveBalanceEntity
import com.example.data.model.LocalLeaveRecordEntity
import com.example.data.model.ShinshinFormSnapshot
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/**
 * Pure helper functions for SHINSHIN official vacation request form calculations:
 * - End date <-> duration sync
 * - Return-to-work date calculation (endDate + 1 day)
 * - Snapshot assembly with LeaveCalculator pre/post balance values
 * - Sample data factory for Admin coordinate calibration
 */
object ShinshinFormHelper {

    fun calculateEndDateFromDuration(startDate: String, daysCount: Int): String {
        if (!LeaveCalculator.isValidDate(startDate)) return startDate
        val safeDays = daysCount.coerceIn(1, 365)
        return try {
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }
            val start = sdf.parse(startDate) ?: return startDate
            val cal = Calendar.getInstance(Locale.US).apply {
                time = start
                add(Calendar.DAY_OF_MONTH, safeDays - 1)
            }
            sdf.format(cal.time)
        } catch (_: Exception) {
            startDate
        }
    }

    fun calculateReturnToWorkDate(startDate: String, daysCount: Int): String {
        if (!LeaveCalculator.isValidDate(startDate)) return ""
        val safeDays = daysCount.coerceIn(1, 365)
        return try {
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }
            val start = sdf.parse(startDate) ?: return ""
            val cal = Calendar.getInstance(Locale.US).apply {
                time = start
                add(Calendar.DAY_OF_MONTH, safeDays)
            }
            sdf.format(cal.time)
        } catch (_: Exception) {
            ""
        }
    }

    fun calculateReturnToWorkFromEndDate(endDate: String): String {
        if (!LeaveCalculator.isValidDate(endDate)) return ""
        return try {
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }
            val end = sdf.parse(endDate) ?: return ""
            val cal = Calendar.getInstance(Locale.US).apply {
                time = end
                add(Calendar.DAY_OF_MONTH, 1)
            }
            sdf.format(cal.time)
        } catch (_: Exception) {
            ""
        }
    }

    /**
     * Splits "YYYY-MM-DD" into (DD, MM, YYYY) for the form's slash-separated Arabic date fields.
     */
    fun splitYmdParts(dateStr: String): Triple<String, String, String> {
        if (!LeaveCalculator.isValidDate(dateStr)) return Triple("", "", "")
        val parts = dateStr.split("-")
        if (parts.size != 3) return Triple("", "", "")
        return Triple(parts[2], parts[1], parts[0])
    }

    fun formatDmySlash(dateStr: String): String {
        val (d, m, y) = splitYmdParts(dateStr)
        return if (d.isBlank()) dateStr else "$d/$m/$y"
    }

    fun formatDurationArabic(days: Int): String {
        val safe = days.coerceAtLeast(1)
        return when {
            safe == 1 -> "يوم واحد"
            safe == 2 -> "يومان"
            safe in 3..10 -> "$safe أيام"
            else -> "$safe يوماً"
        }
    }

    /**
     * Builds an immutable [ShinshinFormSnapshot] from Employee + Leave parameters and computes
     * exact Normal/Sudden Before & After balances using [LeaveCalculator].
     */
    fun buildSnapshot(
        employee: Employee?,
        employeeCodeFallback: String,
        employeeNameFallback: String,
        leaveType: String,
        startDate: String,
        endDate: String,
        requestDate: String,
        replacingEmployeeName: String = "",
        directManagerName: String = "",
        directSupervisorName: String = "",
        returnToWorkDateOverride: String = "",
        existingRequestId: String? = null,
        isExistingApprovedRequest: Boolean = false,
        allLeaves: List<LocalLeaveRecordEntity>,
        balances: List<LeaveBalanceEntity>,
        adjustments: List<LeaveAdjustmentEntity>,
        attendanceRecords: List<AttendanceRecord>,
        symbols: List<AttendanceSymbolItem>,
        createdByAdminName: String = "",
        weeklyRestDays: Set<Int> = LeaveCalculator.DEFAULT_WEEKLY_REST_DAYS,
        holidays: List<Holiday> = emptyList()
    ): ShinshinFormSnapshot {
        val code = LeaveCalculator.normalizeCode(employee?.code ?: employeeCodeFallback)
        val empName = employee?.name?.takeIf { it.isNotBlank() } ?: employeeNameFallback.ifBlank { code }
        val safeEnd = endDate.ifBlank { startDate }
        val breakdown = LeaveCalculator.computeLeaveDayBreakdown(startDate, safeEnd, weeklyRestDays, holidays)
        val daysCount = breakdown.totalDays.coerceAtLeast(1)
        val deductibleDays = breakdown.workingDeductibleDays
        val resolvedReturnDate = returnToWorkDateOverride.takeIf { LeaveCalculator.isValidDate(it) }
            ?: calculateReturnToWorkFromEndDate(safeEnd)
        val safeRequestDate = requestDate.takeIf { LeaveCalculator.isValidDate(it) } ?: startDate
        val year = LeaveCalculator.resolveYearFromDate(startDate)

        val empAttendance = if (employee != null) {
            attendanceRecords.filter { it.employeeId == employee.id }
        } else {
            emptyList()
        }

        val resolvedType = leaveType.ifBlank { LeaveCalculator.resolveDefaultLeaveTypeCode(symbols) }

        val (annualBefore, annualAfter, casualBefore, casualAfter) = if (isExistingApprovedRequest && !existingRequestId.isNullOrBlank()) {
            val balBefore = LeaveCalculator.calculateEmployeeYearBalance(
                employeeCode = code,
                employeeName = empName,
                year = year,
                balances = balances,
                adjustments = adjustments,
                leaves = allLeaves,
                attendanceRecords = empAttendance,
                symbols = symbols,
                excludeRequestId = existingRequestId,
                weeklyRestDays = weeklyRestDays,
                holidays = holidays
            )
            val balAfter = LeaveCalculator.calculateEmployeeYearBalance(
                employeeCode = code,
                employeeName = empName,
                year = year,
                balances = balances,
                adjustments = adjustments,
                leaves = allLeaves,
                attendanceRecords = empAttendance,
                symbols = symbols,
                excludeRequestId = null,
                weeklyRestDays = weeklyRestDays,
                holidays = holidays
            )
            listOf(
                balBefore.annualRemaining,
                balAfter.annualRemaining,
                balBefore.casualRemaining,
                balAfter.casualRemaining
            )
        } else {
            val balBefore = LeaveCalculator.calculateEmployeeYearBalance(
                employeeCode = code,
                employeeName = empName,
                year = year,
                balances = balances,
                adjustments = adjustments,
                leaves = allLeaves,
                attendanceRecords = empAttendance,
                symbols = symbols,
                excludeRequestId = existingRequestId,
                weeklyRestDays = weeklyRestDays,
                holidays = holidays
            )
            val annB = balBefore.annualRemaining
            val casB = balBefore.casualRemaining
            val canonicalBucket = LeaveCalculator.resolveCanonicalLeaveBucket(resolvedType, symbols)
            val annA = when (canonicalBucket) {
                LeaveCalculator.TYPE_ANNUAL, LeaveCalculator.TYPE_FACTORY -> annB - deductibleDays
                else -> annB
            }
            val casA = when (canonicalBucket) {
                LeaveCalculator.TYPE_CASUAL -> casB - deductibleDays
                else -> casB
            }
            listOf(annB, annA, casB, casA)
        }

        return ShinshinFormSnapshot(
            requestId = existingRequestId.orEmpty(),
            requestDate = safeRequestDate,
            leaveType = resolvedType,
            employeeCode = code,
            employeeName = empName,
            jobTitle = employee?.jobTitle.orEmpty(),
            department = employee?.department.orEmpty(),
            section = employee?.section.orEmpty(),
            startDate = startDate,
            endDate = safeEnd,
            daysCount = daysCount,
            returnToWorkDate = resolvedReturnDate,
            replacingEmployeeName = replacingEmployeeName.trim(),
            directManagerName = directManagerName.trim(),
            directSupervisorName = directSupervisorName.trim(),
            annualBeforeText = LeaveCalculator.formatDaysText(annualBefore),
            annualAfterText = LeaveCalculator.formatDaysText(annualAfter),
            casualBeforeText = LeaveCalculator.formatDaysText(casualBefore),
            casualAfterText = LeaveCalculator.formatDaysText(casualAfter),
            createdByAdminName = createdByAdminName,
            archivedAtMs = System.currentTimeMillis()
        )
    }

    fun buildSnapshotFromRequest(
        request: CloudLeaveRequest,
        employee: Employee?,
        overrideLeaveType: String? = null,
        overrideStartDate: String? = null,
        overrideEndDate: String? = null,
        overrideReplacingName: String? = null,
        overrideDirectManagerName: String? = null,
        overrideDirectSupervisorName: String? = null,
        overrideReturnDate: String? = null,
        fallbackTodayDate: String,
        allLeaves: List<LocalLeaveRecordEntity>,
        balances: List<LeaveBalanceEntity>,
        adjustments: List<LeaveAdjustmentEntity>,
        attendanceRecords: List<AttendanceRecord>,
        symbols: List<AttendanceSymbolItem>,
        createdByAdminName: String = "",
        weeklyRestDays: Set<Int> = LeaveCalculator.DEFAULT_WEEKLY_REST_DAYS,
        holidays: List<Holiday> = emptyList()
    ): ShinshinFormSnapshot {
        val reqCreatedMs = request.createdAt?.toDate()?.time ?: request.reviewedAtMs
        val reqDate = if (reqCreatedMs > 0L) {
            SimpleDateFormat("yyyy-MM-dd", Locale.US).format(java.util.Date(reqCreatedMs))
        } else {
            fallbackTodayDate
        }
        val effectiveType = overrideLeaveType?.takeIf { it.isNotBlank() }
            ?: request.leaveType.takeIf { it.isNotBlank() && it != LeaveCalculator.TYPE_UNASSIGNED }
            ?: LeaveCalculator.resolveDefaultLeaveTypeCode(symbols)
        val effectiveStart = overrideStartDate?.takeIf { LeaveCalculator.isValidDate(it) } ?: request.startDate
        val effectiveEnd = overrideEndDate?.takeIf { LeaveCalculator.isValidDate(it) } ?: request.endDate.ifBlank { effectiveStart }

        val isSameApproved = request.status == LeaveCalculator.STATUS_APPROVED &&
            overrideLeaveType == null &&
            overrideStartDate == null &&
            overrideEndDate == null

        return buildSnapshot(
            employee = employee,
            employeeCodeFallback = request.employeeCode,
            employeeNameFallback = request.employeeName,
            leaveType = effectiveType,
            startDate = effectiveStart,
            endDate = effectiveEnd,
            requestDate = reqDate,
            replacingEmployeeName = overrideReplacingName ?: request.replacingEmployeeName,
            directManagerName = overrideDirectManagerName ?: request.directManagerName,
            directSupervisorName = overrideDirectSupervisorName ?: request.directSupervisorName,
            returnToWorkDateOverride = overrideReturnDate ?: request.returnToWorkDate,
            existingRequestId = request.id,
            isExistingApprovedRequest = isSameApproved,
            allLeaves = allLeaves,
            balances = balances,
            adjustments = adjustments,
            attendanceRecords = attendanceRecords,
            symbols = symbols,
            createdByAdminName = createdByAdminName.ifBlank { request.reviewedByName },
            weeklyRestDays = weeklyRestDays,
            holidays = holidays
        )
    }

    /**
     * Sample snapshot matching employee أحمد محمد علي (1045) for calibration and verification.
     */
    fun sampleSnapshot(): ShinshinFormSnapshot = ShinshinFormSnapshot(
        requestId = "sample_1045",
        requestDate = "2026-11-26",
        leaveType = LeaveCalculator.TYPE_ANNUAL,
        employeeCode = "1045",
        employeeName = "أحمد محمد علي",
        jobTitle = "فني تشغيل",
        department = "الإنتاج",
        section = "الوردية أ",
        startDate = "2026-12-01",
        endDate = "2026-12-05",
        daysCount = 5,
        returnToWorkDate = "2026-12-06",
        replacingEmployeeName = "محمد حسن",
        directManagerName = "",
        directSupervisorName = "",
        annualBeforeText = "21",
        annualAfterText = "16",
        casualBeforeText = "7",
        casualAfterText = "7",
        createdByAdminName = "المسؤول"
    )
}
