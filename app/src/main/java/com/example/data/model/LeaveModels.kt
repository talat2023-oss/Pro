package com.example.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
@Entity(tableName = "leave_balances")
data class LeaveBalanceEntity(
    @PrimaryKey
    val balanceKey: String, // "${normalizedCode}_${year}"
    val employeeCode: String,
    val year: Int,
    val annualQuota: Double = 21.0,
    val casualQuota: Double = 7.0,
    val updatedByName: String = "",
    val updatedAt: Long = System.currentTimeMillis()
) {
    companion object {
        fun keyFor(employeeCode: String, year: Int): String = "${employeeCode.trim().uppercase()}_$year"
    }
}

@JsonClass(generateAdapter = true)
@Entity(tableName = "leave_adjustments")
data class LeaveAdjustmentEntity(
    @PrimaryKey
    val id: String,
    val employeeCode: String,
    val year: Int,
    val leaveType: String, // "V" or "C"
    val deltaDays: Double,
    val reason: String,
    val adjustmentDate: String, // YYYY-MM-DD
    val adminName: String,
    val createdAt: Long = System.currentTimeMillis()
)

@JsonClass(generateAdapter = true)
@Entity(tableName = "local_leave_records")
data class LocalLeaveRecordEntity(
    @PrimaryKey
    val id: String,
    val employeeCode: String,
    val employeeName: String,
    val employeeUid: String = "",
    val leaveType: String = "UNASSIGNED", // UNASSIGNED, V, C, S, FH
    val startDate: String,
    val endDate: String,
    val daysCount: Int,
    val reason: String = "",
    val attachmentImageBase64: String = "",
    val status: String = "PENDING", // PENDING, APPROVED, REJECTED, CANCELLED
    val adminReply: String = "",
    val reviewedByUid: String = "",
    val reviewedByName: String = "",
    val reviewedAtMs: Long = 0L,
    val exceptionOverride: Boolean = false,
    val lastEditedByName: String = "",
    val lastEditedAtMs: Long = 0L,
    val editHistory: String = "",
    val createdByRole: String = "EMPLOYEE", // EMPLOYEE or ADMIN
    val replacingEmployeeName: String = "",
    val directManagerName: String = "",
    val directSupervisorName: String = "",
    val returnToWorkDate: String = "",
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis(),
    val deductedDays: Int = 0, // Actual working days deducted from balance / billable sick days
    val weekendDaysCount: Int = 0,
    val officialHolidayDaysCount: Int = 0
)

data class LeaveDayBreakdown(
    val startDate: String = "",
    val endDate: String = "",
    val totalDays: Int = 0,
    val workingDeductibleDays: Int = 0,
    val weekendDays: Int = 0,
    val officialHolidayDays: Int = 0,
    val workingDates: List<String> = emptyList(),
    val weekendDates: List<String> = emptyList(),
    val officialHolidayDates: List<String> = emptyList()
)

data class LeaveBalanceTableRow(
    val typeCode: String,
    val labelAr: String,
    val labelEn: String,
    val originalQuotaText: String,
    val usedText: String,
    val remainingText: String,
    val noteAr: String = "",
    val noteEn: String = ""
)

data class LeaveTypeBalanceCardData(
    val typeCode: String,
    val titleAr: String,
    val titleEn: String,
    val colorHex: String,
    val entitledTextAr: String,
    val entitledTextEn: String,
    val usedDays: Int,
    val remainingTextAr: String,
    val remainingTextEn: String,
    val isNegativeRemaining: Boolean = false,
    val approvedRequestsCount: Int,
    val ruleNoteAr: String = "",
    val ruleNoteEn: String = "",
    val totalCalendarDays: Int = usedDays,
    val excludedDays: Int = 0
)

data class EmployeeYearLeaveBalance(
    val employeeCode: String,
    val employeeName: String,
    val year: Int,
    val annualQuota: Double,
    val annualAdjustments: Double,
    val annualEffectiveQuota: Double,
    val casualQuota: Double,
    val casualAdjustments: Double,
    val casualEffectiveQuota: Double,
    val annualUsedDays: Int, // Working days deducted from annual balance
    val factoryUsedDays: Int, // Working days deducted from annual balance (factory)
    val casualUsedDays: Int, // Working days deducted from casual balance
    val sickUsedDays: Int, // Total calendar sick days
    val annualTotalDeducted: Int,
    val annualRemaining: Double,
    val casualRemaining: Double,
    val totalLeaveDays: Int, // Total calendar duration across all leave days
    val tableRows: List<LeaveBalanceTableRow>,
    val adjustments: List<LeaveAdjustmentEntity>,
    val annualCalendarDays: Int = annualUsedDays,
    val casualCalendarDays: Int = casualUsedDays,
    val factoryCalendarDays: Int = factoryUsedDays,
    val sickBillableDays: Int = sickUsedDays,
    val excludedWeekendDays: Int = 0,
    val excludedOfficialHolidayDays: Int = 0,
    val totalDeductedDays: Int = annualTotalDeducted + casualUsedDays
)

data class LeaveValidationResult(
    val valid: Boolean,
    val daysCount: Int = 0,
    val deductibleDaysCount: Int = daysCount,
    val weekendDaysCount: Int = 0,
    val officialHolidayDaysCount: Int = 0,
    val overlappingDates: List<String> = emptyList(),
    val insufficientAnnualBy: Double = 0.0,
    val insufficientCasualBy: Double = 0.0,
    val requiresExceptionOverride: Boolean = false,
    val errorMessageAr: String = "",
    val errorMessageEn: String = ""
)

data class EmployeeLeaveReportRow(
    val employeeCode: String,
    val employeeName: String,
    val department: String,
    val periodLabel: String,
    val yearForBalance: Int,
    val annualDays: Int,
    val casualDays: Int,
    val sickDays: Int,
    val factoryDays: Int,
    val totalLeaveDays: Int,
    val annualRemaining: Double,
    val casualRemaining: Double,
    val dailyBasicRate: Double,
    val sickSalaryDeduction: Double,
    val annualDeductedDays: Int = annualDays,
    val casualDeductedDays: Int = casualDays,
    val sickBillableDays: Int = sickDays,
    val factoryDeductedDays: Int = factoryDays,
    val excludedWeekendDays: Int = 0,
    val excludedOfficialHolidayDays: Int = 0,
    val totalDeductedDays: Int = annualDeductedDays + casualDeductedDays + factoryDeductedDays
)

data class LeaveReportSummary(
    val periodLabel: String,
    val isAnnualMode: Boolean,
    val year: Int,
    val rows: List<EmployeeLeaveReportRow>,
    val totalAnnualDays: Int,
    val totalCasualDays: Int,
    val totalSickDays: Int,
    val totalFactoryDays: Int,
    val totalAllLeaveDays: Int,
    val totalAnnualRemaining: Double,
    val totalCasualRemaining: Double,
    val totalSickSalaryDeduction: Double,
    val totalAnnualDeductedDays: Int = totalAnnualDays,
    val totalCasualDeductedDays: Int = totalCasualDays,
    val totalSickBillableDays: Int = totalSickDays,
    val totalFactoryDeductedDays: Int = totalFactoryDays,
    val totalExcludedWeekendDays: Int = 0,
    val totalExcludedOfficialHolidayDays: Int = 0,
    val totalAllDeductedDays: Int = totalAnnualDeductedDays + totalCasualDeductedDays + totalFactoryDeductedDays
)
