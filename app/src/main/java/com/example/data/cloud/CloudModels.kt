package com.example.data.cloud

import androidx.annotation.Keep
import com.example.data.model.AttendanceRecord
import com.example.data.model.AttendanceSymbolItem
import com.example.data.model.Holiday
import com.example.data.model.HolidayAuditLogEntity
import com.example.data.model.LeaveAdjustmentEntity
import com.example.data.model.LeaveBalanceEntity
import com.example.data.model.MonthlySalarySnapshot
import com.example.data.model.SalaryItemEntity
import com.example.data.model.SalaryProfile
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.security.MessageDigest
import java.util.Locale

object CloudAuthCrypto {
    const val ADMIN_CODE = "1001"
    const val ADMIN_PASSWORD_SHA256 = "fcd346a681bb89ff18b9d4bea4570ae2812a0483c4e2e3c4daaeabf0e1f8c15a"
    const val ALL_SCOPE_CODE = "ALL"
    const val BOOTSTRAPPED_ADMIN_EMAIL = "talat2023@gmail.com"
    const val ROLE_ADMIN = "ADMIN"
    const val ROLE_EMPLOYEE = "EMPLOYEE"

    fun salaryScopeCodeForEmployee(employeeCode: String?): String {
        val clean = employeeCode?.trim().orEmpty()
        return if (clean.isEmpty() || clean == ADMIN_CODE) {
            ADMIN_CODE
        } else {
            normalizeEmployeeCode(clean)
        }
    }

    fun normalizeEmployeeCode(rawCode: String): String {
        return rawCode.trim().uppercase(Locale.US)
    }

    fun isValidEmployeeCodeFormat(rawCode: String): Boolean {
        val normalized = normalizeEmployeeCode(rawCode)
        return normalized.isNotEmpty() &&
            normalized.length <= 32 &&
            normalized != ADMIN_CODE &&
            normalized.matches(Regex("^[a-zA-Z0-9_\\-]+$"))
    }

    fun isValidAdminPassword(password: String): Boolean {
        return sha256Password(ADMIN_CODE, password) == ADMIN_PASSWORD_SHA256
    }

    fun sha256Password(employeeCode: String, password: String): String {
        val normalizedCode = normalizeEmployeeCode(employeeCode)
        val input = "$normalizedCode:$password"
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}

@Keep
@IgnoreExtraProperties
data class CloudAdminUser(
    val email: String = "",
    val adminCode: String = CloudAuthCrypto.ADMIN_CODE,
    val displayName: String = "",
    val passwordHash: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CloudEmployeeAccount(
    val employeeCode: String = "",
    val localEmployeeId: Long = 0L,
    val employeeName: String = "",
    val department: String = "",
    val jobTitle: String = "",
    val active: Boolean = true,
    val claimedUid: String = "",
    val passwordHash: String = "",
    val resetVersion: Long = 0L,
    val canEditSalary: Boolean = false,
    val photoBase64: String = "",
    val section: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CloudUserLink(
    val userId: String = "",
    val role: String = "",
    val employeeCode: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CloudDayRecord(
    val date: String = "",
    val status: String = "1",
    val checkInTime: String = "",
    val checkOutTime: String = "",
    val holidayDay: Boolean = false,
    val hasOvertime: Boolean = false,
    val overtimeHours: Double = 0.0,
    val overtimeDaysCount: Int = 0,
    val hasNightShift: Boolean = false,
    val nightShiftHours: Double = 0.0,
    val nightShiftDaysCount: Int = 0,
    val overnightWork: Boolean = false,
    val saturdayWork: Boolean = false,
    val fridayWork: Boolean = false,
    val officialHolidayWork: Boolean = false,
    val delayMinutes: Int = 0,
    val note: String = "",
    val updatedAt: Long = 0L
) {
    fun toAttendanceRecord(employeeId: Long): AttendanceRecord = AttendanceRecord(
        id = 0L,
        employeeId = employeeId,
        date = date,
        status = status,
        checkInTime = checkInTime,
        checkOutTime = checkOutTime,
        isHoliday = holidayDay,
        hasOvertime = hasOvertime,
        overtimeHours = overtimeHours,
        overtimeDaysCount = overtimeDaysCount,
        hasNightShift = hasNightShift,
        nightShiftHours = nightShiftHours,
        nightShiftDaysCount = nightShiftDaysCount,
        isOvernightWork = overnightWork,
        isSaturdayWork = saturdayWork,
        isFridayWork = fridayWork,
        isOfficialHolidayWork = officialHolidayWork,
        delayMinutes = delayMinutes,
        note = note,
        updatedAt = updatedAt
    )

    fun toMap(): Map<String, Any> = mapOf(
        "date" to date,
        "status" to status,
        "checkInTime" to checkInTime,
        "checkOutTime" to checkOutTime,
        "holidayDay" to holidayDay,
        "hasOvertime" to hasOvertime,
        "overtimeHours" to overtimeHours,
        "overtimeDaysCount" to overtimeDaysCount,
        "hasNightShift" to hasNightShift,
        "nightShiftHours" to nightShiftHours,
        "nightShiftDaysCount" to nightShiftDaysCount,
        "overnightWork" to overnightWork,
        "saturdayWork" to saturdayWork,
        "fridayWork" to fridayWork,
        "officialHolidayWork" to officialHolidayWork,
        "delayMinutes" to delayMinutes,
        "note" to note,
        "updatedAt" to updatedAt
    )

    companion object {
        fun fromAttendanceRecord(record: AttendanceRecord): CloudDayRecord = CloudDayRecord(
            date = record.date,
            status = record.status,
            checkInTime = record.checkInTime,
            checkOutTime = record.checkOutTime,
            holidayDay = record.isHoliday,
            hasOvertime = record.hasOvertime,
            overtimeHours = record.overtimeHours,
            overtimeDaysCount = record.overtimeDaysCount,
            hasNightShift = record.hasNightShift,
            nightShiftHours = record.nightShiftHours,
            nightShiftDaysCount = record.nightShiftDaysCount,
            overnightWork = record.isOvernightWork,
            saturdayWork = record.isSaturdayWork,
            fridayWork = record.isFridayWork,
            officialHolidayWork = record.isOfficialHolidayWork,
            delayMinutes = record.delayMinutes,
            note = record.note,
            updatedAt = record.updatedAt
        )
    }
}

@Keep
@IgnoreExtraProperties
data class CloudEmployeeMonth(
    val employeeCode: String = "",
    val employeeName: String = "",
    val month: String = "",
    val records: List<CloudDayRecord> = emptyList(),
    val updatedByAdminUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CloudDayComment(
    @DocumentId val id: String = "",
    val employeeCode: String = "",
    val employeeName: String = "",
    val employeeUid: String = "",
    val date: String = "",
    val month: String = "",
    val commentText: String = "",
    val adminReply: String = "",
    val status: String = "PENDING",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CloudLeaveRequest(
    @DocumentId val id: String = "",
    val employeeCode: String = "",
    val employeeName: String = "",
    val employeeUid: String = "",
    val leaveType: String = "UNASSIGNED",
    val startDate: String = "",
    val endDate: String = "",
    val daysCount: Int = 0,
    val deductedDays: Int = 0,
    val weekendDaysCount: Int = 0,
    val officialHolidayDaysCount: Int = 0,
    val reason: String = "",
    val attachmentImageBase64: String = "",
    val status: String = "PENDING",
    val adminReply: String = "",
    val reviewedByUid: String = "",
    val reviewedByName: String = "",
    val reviewedAtMs: Long = 0L,
    val exceptionOverride: Boolean = false,
    val lastEditedByName: String = "",
    val lastEditedAtMs: Long = 0L,
    val editHistory: String = "",
    val createdByRole: String = "EMPLOYEE",
    val replacingEmployeeName: String = "",
    val directManagerName: String = "",
    val directSupervisorName: String = "",
    val returnToWorkDate: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CloudLeaveBalance(
    @DocumentId val id: String = "",
    val employeeCode: String = "",
    val year: Int = 2026,
    val annualQuota: Double = 21.0,
    val casualQuota: Double = 7.0,
    val updatedByAdminUid: String = "",
    val updatedByAdminName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toEntity(): LeaveBalanceEntity {
        val code = CloudAuthCrypto.normalizeEmployeeCode(employeeCode)
        return LeaveBalanceEntity(
            balanceKey = LeaveBalanceEntity.keyFor(code, year),
            employeeCode = code,
            year = year,
            annualQuota = annualQuota,
            casualQuota = casualQuota,
            updatedByName = updatedByAdminName,
            updatedAt = updatedAt?.toDate()?.time ?: 0L
        )
    }
}

@Keep
@IgnoreExtraProperties
data class CloudLeaveAdjustment(
    @DocumentId val id: String = "",
    val employeeCode: String = "",
    val year: Int = 2026,
    val leaveType: String = "V",
    val deltaDays: Double = 0.0,
    val reason: String = "",
    val adjustmentDate: String = "",
    val adminUid: String = "",
    val adminName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toEntity(): LeaveAdjustmentEntity = LeaveAdjustmentEntity(
        id = id,
        employeeCode = CloudAuthCrypto.normalizeEmployeeCode(employeeCode),
        year = year,
        leaveType = leaveType,
        deltaDays = deltaDays,
        reason = reason,
        adjustmentDate = adjustmentDate,
        adminName = adminName,
        createdAt = createdAt?.toDate()?.time ?: 0L
    )
}

@Keep
@IgnoreExtraProperties
data class CloudHolidayItem(
    val date: String = "",
    val name: String = "",
    val endDate: String = "",
    val nameEn: String = "",
    val holidayType: String = Holiday.TYPE_NATIONAL,
    val status: String = Holiday.STATUS_CONFIRMED,
    val sourceName: String = "",
    val sourceUrl: String = "",
    val originalDate: String = "",
    val uidKey: String = "",
    val companyException: Boolean = false,
    val manuallyModified: Boolean = false,
    val confirmedByAdminName: String = "",
    val lastUpdatedAt: Long = 0L,
    val notes: String = ""
) {
    fun toHoliday(): Holiday = Holiday(
        id = 0L,
        date = date,
        name = name,
        endDate = endDate,
        nameEn = nameEn,
        holidayType = holidayType.ifBlank { Holiday.TYPE_NATIONAL },
        status = status.ifBlank { Holiday.STATUS_CONFIRMED },
        sourceName = sourceName,
        sourceUrl = sourceUrl,
        originalDate = originalDate,
        uidKey = uidKey.ifBlank { Holiday.computeUidKey(date, name, companyException) },
        isCompanyException = companyException,
        isManuallyModified = manuallyModified,
        confirmedByAdminName = confirmedByAdminName,
        lastUpdatedAt = lastUpdatedAt,
        notes = notes
    )

    fun toMap(): Map<String, Any> = mapOf(
        "date" to date,
        "name" to name,
        "endDate" to endDate,
        "nameEn" to nameEn,
        "holidayType" to holidayType,
        "status" to status,
        "sourceName" to sourceName,
        "sourceUrl" to sourceUrl,
        "originalDate" to originalDate,
        "uidKey" to uidKey,
        "companyException" to companyException,
        "manuallyModified" to manuallyModified,
        "confirmedByAdminName" to confirmedByAdminName,
        "lastUpdatedAt" to lastUpdatedAt,
        "notes" to notes
    )

    companion object {
        fun fromHoliday(holiday: Holiday): CloudHolidayItem = CloudHolidayItem(
            date = holiday.date,
            name = holiday.name,
            endDate = holiday.endDate,
            nameEn = holiday.nameEn,
            holidayType = holiday.holidayType,
            status = holiday.status,
            sourceName = holiday.sourceName,
            sourceUrl = holiday.sourceUrl,
            originalDate = holiday.originalDate,
            uidKey = holiday.normalizedUidKey(),
            companyException = holiday.isCompanyException,
            manuallyModified = holiday.isManuallyModified,
            confirmedByAdminName = holiday.confirmedByAdminName,
            lastUpdatedAt = holiday.lastUpdatedAt,
            notes = holiday.notes
        )
    }
}

@Keep
@IgnoreExtraProperties
data class CloudHolidayAuditLog(
    @DocumentId val id: String = "",
    val holidayUidKey: String = "",
    val holidayName: String = "",
    val holidayDate: String = "",
    val action: String = "",
    val adminName: String = "",
    val details: String = "",
    val previousValue: String = "",
    val newValue: String = "",
    val timestamp: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toEntity(): HolidayAuditLogEntity = HolidayAuditLogEntity(
        id = id,
        holidayUidKey = holidayUidKey,
        holidayName = holidayName,
        holidayDate = holidayDate,
        action = action,
        adminName = adminName,
        details = details,
        previousValue = previousValue,
        newValue = newValue,
        timestamp = if (timestamp > 0L) timestamp else (createdAt?.toDate()?.time ?: System.currentTimeMillis())
    )
}

@Keep
@IgnoreExtraProperties
data class CloudSymbolItem(
    val code: String = "",
    val titleAr: String = "",
    val titleEn: String = "",
    val description: String = "",
    val colorHex: String = "#10B981",
    val systemDefault: Boolean = true,
    val sortOrder: Int = 0,
    val category: String = ""
) {
    fun toSymbolItem(): AttendanceSymbolItem = AttendanceSymbolItem(
        code = code,
        titleAr = titleAr,
        titleEn = titleEn,
        descriptionAr = description,
        colorHex = colorHex,
        isSystem = systemDefault,
        sortOrder = sortOrder,
        category = category
    )

    fun toMap(): Map<String, Any> = mapOf(
        "code" to code,
        "titleAr" to titleAr,
        "titleEn" to titleEn,
        "description" to description,
        "colorHex" to colorHex,
        "systemDefault" to systemDefault,
        "sortOrder" to sortOrder,
        "category" to category
    )
}

@Keep
@IgnoreExtraProperties
data class CloudCompanyPolicy(
    val companyName: String = "",
    val standardCheckInTime: String = "08:00",
    val standardCheckOutTime: String = "17:00",
    val weeklyRestDays: List<Int> = listOf(6, 7),
    val holidays: List<CloudHolidayItem> = emptyList(),
    val symbols: List<CloudSymbolItem> = emptyList(),
    val adminAnnouncement: String = "",
    val dismissedHolidayKeys: List<String> = emptyList(),
    val lastHolidaySyncMs: Long = 0L,
    val updatedByAdminUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CloudSalaryProfile(
    val employeeCode: String = CloudAuthCrypto.ADMIN_CODE,
    val basicSalary: Double = 0.0,
    val socialInsurance: Double = 0.0,
    val fixedAllowances: Double = 0.0,
    val workAllowance: Double = 0.0,
    val mealAllowance: Double = 0.0,
    val specialAllowance: Double = 0.0,
    val attendanceBonus: Double = 0.0,
    val otherFixedEarnings: Double = 0.0,
    val otherDeductions: Double = 0.0,
    val monthlyWorkingHours: Double = 240.0,
    val nightShiftHours: Int = 3,
    val nightShiftMultipliers: String = "1.70,1.35,1.35",
    val overtimeMealAmount: Double = 85.0,
    val saturdayHours: Double = 16.0,
    val saturdayNightHours: Double = 22.0,
    val overnightHours: Double = 25.5,
    val fridayCalcMode: String = "HOURS_MULTIPLIER",
    val fridayHours: Double = 0.0,
    val fridayMultiplier: Double = 0.0,
    val fridayIncludeMeal: Boolean = false,
    val officialHolidayCalcMode: String = "HOURS_MULTIPLIER",
    val officialHolidayHours: Double = 0.0,
    val officialHolidayMultiplier: Double = 0.0,
    val officialHolidayIncludeMeal: Boolean = false,
    val taxYear: Int = 2025,
    val personalExemptionAnnual: Double = 20000.0,
    val customTaxBracketsJson: String = "",
    val mealAllowanceTaxExempt: Boolean = false,
    val specialAllowanceTaxExempt: Boolean = false,
    val sickLeaveDeductionRate: Double = 0.75,
    val settingsLocked: Boolean = false,
    val clientUpdatedAt: Long = 0L,
    val updatedByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toSalaryProfile(localEmployeeId: Long): SalaryProfile = SalaryProfile(
        employeeId = localEmployeeId,
        basicSalary = basicSalary,
        socialInsurance = socialInsurance,
        fixedAllowances = fixedAllowances,
        workAllowance = workAllowance,
        mealAllowance = mealAllowance,
        specialAllowance = specialAllowance,
        attendanceBonus = attendanceBonus,
        otherFixedEarnings = otherFixedEarnings,
        otherDeductions = otherDeductions,
        monthlyWorkingHours = if (monthlyWorkingHours > 0.0) monthlyWorkingHours else 240.0,
        nightShiftHours = if (nightShiftHours > 0) nightShiftHours else 3,
        nightShiftMultipliers = nightShiftMultipliers.ifBlank { "1.70,1.35,1.35" },
        overtimeMealAmount = overtimeMealAmount,
        saturdayHours = saturdayHours,
        saturdayNightHours = saturdayNightHours,
        overnightHours = overnightHours,
        fridayCalcMode = fridayCalcMode.ifBlank { "HOURS_MULTIPLIER" },
        fridayHours = fridayHours,
        fridayMultiplier = fridayMultiplier,
        fridayIncludeMeal = fridayIncludeMeal,
        officialHolidayCalcMode = officialHolidayCalcMode.ifBlank { "HOURS_MULTIPLIER" },
        officialHolidayHours = officialHolidayHours,
        officialHolidayMultiplier = officialHolidayMultiplier,
        officialHolidayIncludeMeal = officialHolidayIncludeMeal,
        taxYear = taxYear,
        personalExemptionAnnual = personalExemptionAnnual,
        customTaxBracketsJson = customTaxBracketsJson,
        isMealAllowanceTaxExempt = mealAllowanceTaxExempt,
        isSpecialAllowanceTaxExempt = specialAllowanceTaxExempt,
        sickLeaveDeductionRate = sickLeaveDeductionRate.coerceIn(0.0, 1.0),
        settingsLocked = settingsLocked,
        updatedAt = clientUpdatedAt
    )

    companion object {
        fun fromSalaryProfile(
            employeeCode: String,
            profile: SalaryProfile,
            updatedByUid: String
        ): Map<String, Any> = mapOf(
            "employeeCode" to employeeCode,
            "basicSalary" to profile.basicSalary.coerceAtLeast(0.0),
            "socialInsurance" to profile.socialInsurance.coerceAtLeast(0.0),
            "fixedAllowances" to profile.fixedAllowances,
            "workAllowance" to profile.workAllowance,
            "mealAllowance" to profile.mealAllowance,
            "specialAllowance" to profile.specialAllowance,
            "attendanceBonus" to profile.attendanceBonus,
            "otherFixedEarnings" to profile.otherFixedEarnings,
            "otherDeductions" to profile.otherDeductions,
            "monthlyWorkingHours" to (if (profile.monthlyWorkingHours > 0.0) profile.monthlyWorkingHours else 240.0),
            "nightShiftHours" to profile.nightShiftHours,
            "nightShiftMultipliers" to profile.nightShiftMultipliers,
            "overtimeMealAmount" to profile.overtimeMealAmount,
            "saturdayHours" to profile.saturdayHours,
            "saturdayNightHours" to profile.saturdayNightHours,
            "overnightHours" to profile.overnightHours,
            "fridayCalcMode" to profile.fridayCalcMode,
            "fridayHours" to profile.fridayHours,
            "fridayMultiplier" to profile.fridayMultiplier,
            "fridayIncludeMeal" to profile.fridayIncludeMeal,
            "officialHolidayCalcMode" to profile.officialHolidayCalcMode,
            "officialHolidayHours" to profile.officialHolidayHours,
            "officialHolidayMultiplier" to profile.officialHolidayMultiplier,
            "officialHolidayIncludeMeal" to profile.officialHolidayIncludeMeal,
            "taxYear" to profile.taxYear,
            "personalExemptionAnnual" to profile.personalExemptionAnnual,
            "customTaxBracketsJson" to profile.customTaxBracketsJson,
            "mealAllowanceTaxExempt" to profile.isMealAllowanceTaxExempt,
            "specialAllowanceTaxExempt" to profile.isSpecialAllowanceTaxExempt,
            "sickLeaveDeductionRate" to profile.sickLeaveDeductionRate.coerceIn(0.0, 1.0),
            "settingsLocked" to profile.settingsLocked,
            "clientUpdatedAt" to profile.updatedAt.coerceAtLeast(0L),
            "updatedByUid" to updatedByUid
        )
    }
}

@Keep
@IgnoreExtraProperties
data class CloudSalaryItem(
    @DocumentId val id: String = "",
    val employeeCode: String = CloudAuthCrypto.ALL_SCOPE_CODE,
    val name: String = "",
    val amount: Double = 0.0,
    val fixedItem: Boolean = true,
    val taxable: Boolean = true,
    val insurable: Boolean = false,
    val deduction: Boolean = false,
    val category: String = "EARNING",
    val calculationMethod: String = "FIXED_AMOUNT",
    val monthScope: String = "",
    val enabled: Boolean = true,
    val clientCreatedAt: Long = 0L,
    val clientUpdatedAt: Long = 0L,
    val updatedByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toSalaryItemEntity(localId: Long, localEmployeeId: Long): SalaryItemEntity {
        val safeCat = if (category in setOf("EARNING", "BONUS", "PRIOR_DUES", "DEDUCTION")) category else "EARNING"
        val safeMethod = if (calculationMethod in setOf("FIXED_AMOUNT", "PERCENT_OF_BASIC", "PER_ATTENDED_DAY", "PER_HOUR")) calculationMethod else "FIXED_AMOUNT"
        return SalaryItemEntity(
            id = localId,
            employeeId = localEmployeeId,
            name = name,
            amount = amount,
            isFixed = fixedItem,
            isTaxable = taxable,
            isInsurable = insurable,
            isDeduction = deduction,
            category = safeCat,
            calculationMethod = safeMethod,
            monthScope = monthScope,
            isEnabled = enabled,
            createdAt = if (clientCreatedAt > 0L) clientCreatedAt else System.currentTimeMillis(),
            cloudId = id
        )
    }

    companion object {
        fun fromSalaryItem(
            scopeCode: String,
            item: SalaryItemEntity,
            updatedByUid: String
        ): Map<String, Any> {
            val safeCat = if (item.category in setOf("EARNING", "BONUS", "PRIOR_DUES", "DEDUCTION")) item.category else "EARNING"
            val safeMethod = if (item.calculationMethod in setOf("FIXED_AMOUNT", "PERCENT_OF_BASIC", "PER_ATTENDED_DAY", "PER_HOUR")) item.calculationMethod else "FIXED_AMOUNT"
            return mapOf(
                "employeeCode" to scopeCode,
                "name" to item.name.trim().ifBlank { "بند مرتب" }.take(120),
                "amount" to item.amount.coerceAtLeast(0.0),
                "fixedItem" to item.isFixed,
                "taxable" to item.isTaxable,
                "insurable" to item.isInsurable,
                "deduction" to item.isDeduction,
                "category" to safeCat,
                "calculationMethod" to safeMethod,
                "monthScope" to item.monthScope.trim().take(10),
                "enabled" to item.isEnabled,
                "clientCreatedAt" to item.createdAt.coerceAtLeast(0L),
                "clientUpdatedAt" to System.currentTimeMillis(),
                "updatedByUid" to updatedByUid
            )
        }
    }
}

@Keep
@IgnoreExtraProperties
data class CloudSalarySnapshot(
    val employeeCode: String = CloudAuthCrypto.ADMIN_CODE,
    val month: String = "",
    val basicSalary: Double = 0.0,
    val socialInsurance: Double = 0.0,
    val fixedAllowances: Double = 0.0,
    val workAllowance: Double = 0.0,
    val mealAllowance: Double = 0.0,
    val specialAllowance: Double = 0.0,
    val attendanceBonus: Double = 0.0,
    val otherFixedEarnings: Double = 0.0,
    val otherDeductions: Double = 0.0,
    val monthlyWorkingHours: Double = 240.0,
    val nightShiftHours: Int = 3,
    val nightShiftMultipliers: String = "1.70,1.35,1.35",
    val overtimeMealAmount: Double = 85.0,
    val saturdayHours: Double = 16.0,
    val saturdayNightHours: Double = 22.0,
    val overnightHours: Double = 25.5,
    val fridayCalcMode: String = "HOURS_MULTIPLIER",
    val fridayHours: Double = 0.0,
    val fridayMultiplier: Double = 0.0,
    val fridayIncludeMeal: Boolean = false,
    val officialHolidayCalcMode: String = "HOURS_MULTIPLIER",
    val officialHolidayHours: Double = 0.0,
    val officialHolidayMultiplier: Double = 0.0,
    val officialHolidayIncludeMeal: Boolean = false,
    val taxYear: Int = 2025,
    val personalExemptionAnnual: Double = 20000.0,
    val customTaxBracketsJson: String = "",
    val mealAllowanceTaxExempt: Boolean = false,
    val specialAllowanceTaxExempt: Boolean = false,
    val finalized: Boolean = false,
    val sickLeaveDeductionRate: Double = 0.75,
    val actualGrossSalary: Double? = null,
    val actualSocialInsurance: Double? = null,
    val actualTax: Double? = null,
    val actualNetSalary: Double? = null,
    val actualNote: String = "",
    val clientUpdatedAt: Long = 0L,
    val updatedByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toMonthlySalarySnapshot(localEmployeeId: Long): MonthlySalarySnapshot = MonthlySalarySnapshot(
        snapshotKey = MonthlySalarySnapshot.keyFor(localEmployeeId, month),
        employeeId = localEmployeeId,
        month = month,
        basicSalary = basicSalary,
        socialInsurance = socialInsurance,
        fixedAllowances = fixedAllowances,
        workAllowance = workAllowance,
        mealAllowance = mealAllowance,
        specialAllowance = specialAllowance,
        attendanceBonus = attendanceBonus,
        otherFixedEarnings = otherFixedEarnings,
        otherDeductions = otherDeductions,
        monthlyWorkingHours = if (monthlyWorkingHours > 0.0) monthlyWorkingHours else 240.0,
        nightShiftHours = if (nightShiftHours > 0) nightShiftHours else 3,
        nightShiftMultipliers = nightShiftMultipliers.ifBlank { "1.70,1.35,1.35" },
        overtimeMealAmount = overtimeMealAmount,
        saturdayHours = saturdayHours,
        saturdayNightHours = saturdayNightHours,
        overnightHours = overnightHours,
        fridayCalcMode = fridayCalcMode.ifBlank { "HOURS_MULTIPLIER" },
        fridayHours = fridayHours,
        fridayMultiplier = fridayMultiplier,
        fridayIncludeMeal = fridayIncludeMeal,
        officialHolidayCalcMode = officialHolidayCalcMode.ifBlank { "HOURS_MULTIPLIER" },
        officialHolidayHours = officialHolidayHours,
        officialHolidayMultiplier = officialHolidayMultiplier,
        officialHolidayIncludeMeal = officialHolidayIncludeMeal,
        taxYear = taxYear,
        personalExemptionAnnual = personalExemptionAnnual,
        customTaxBracketsJson = customTaxBracketsJson,
        isMealAllowanceTaxExempt = mealAllowanceTaxExempt,
        isSpecialAllowanceTaxExempt = specialAllowanceTaxExempt,
        isFinalized = finalized,
        sickLeaveDeductionRate = sickLeaveDeductionRate.coerceIn(0.0, 1.0),
        actualGrossSalary = actualGrossSalary,
        actualSocialInsurance = actualSocialInsurance,
        actualTax = actualTax,
        actualNetSalary = actualNetSalary,
        actualNote = actualNote,
        updatedAt = clientUpdatedAt
    )

    companion object {
        fun fromMonthlySnapshot(
            employeeCode: String,
            snapshot: MonthlySalarySnapshot,
            updatedByUid: String
        ): Map<String, Any> {
            val map = mutableMapOf<String, Any>(
                "employeeCode" to employeeCode,
                "month" to snapshot.month,
                "basicSalary" to snapshot.basicSalary.coerceAtLeast(0.0),
                "socialInsurance" to snapshot.socialInsurance.coerceAtLeast(0.0),
                "fixedAllowances" to snapshot.fixedAllowances,
                "workAllowance" to snapshot.workAllowance,
                "mealAllowance" to snapshot.mealAllowance,
                "specialAllowance" to snapshot.specialAllowance,
                "attendanceBonus" to snapshot.attendanceBonus,
                "otherFixedEarnings" to snapshot.otherFixedEarnings,
                "otherDeductions" to snapshot.otherDeductions,
                "monthlyWorkingHours" to (if (snapshot.monthlyWorkingHours > 0.0) snapshot.monthlyWorkingHours else 240.0),
                "nightShiftHours" to snapshot.nightShiftHours,
                "nightShiftMultipliers" to snapshot.nightShiftMultipliers,
                "overtimeMealAmount" to snapshot.overtimeMealAmount,
                "saturdayHours" to snapshot.saturdayHours,
                "saturdayNightHours" to snapshot.saturdayNightHours,
                "overnightHours" to snapshot.overnightHours,
                "fridayCalcMode" to snapshot.fridayCalcMode,
                "fridayHours" to snapshot.fridayHours,
                "fridayMultiplier" to snapshot.fridayMultiplier,
                "fridayIncludeMeal" to snapshot.fridayIncludeMeal,
                "officialHolidayCalcMode" to snapshot.officialHolidayCalcMode,
                "officialHolidayHours" to snapshot.officialHolidayHours,
                "officialHolidayMultiplier" to snapshot.officialHolidayMultiplier,
                "officialHolidayIncludeMeal" to snapshot.officialHolidayIncludeMeal,
                "taxYear" to snapshot.taxYear,
                "personalExemptionAnnual" to snapshot.personalExemptionAnnual,
                "customTaxBracketsJson" to snapshot.customTaxBracketsJson,
                "mealAllowanceTaxExempt" to snapshot.isMealAllowanceTaxExempt,
                "specialAllowanceTaxExempt" to snapshot.isSpecialAllowanceTaxExempt,
                "finalized" to snapshot.isFinalized,
                "sickLeaveDeductionRate" to snapshot.sickLeaveDeductionRate.coerceIn(0.0, 1.0),
                "actualNote" to snapshot.actualNote.take(500),
                "clientUpdatedAt" to snapshot.updatedAt.coerceAtLeast(0L),
                "updatedByUid" to updatedByUid
            )
            snapshot.actualGrossSalary?.let { map["actualGrossSalary"] = it }
            snapshot.actualSocialInsurance?.let { map["actualSocialInsurance"] = it }
            snapshot.actualTax?.let { map["actualTax"] = it }
            snapshot.actualNetSalary?.let { map["actualNetSalary"] = it }
            return map
        }
    }
}
