package com.example.data.model

import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class TaxBracketRule(
    val fromAmount: Double,
    val toAmount: Double?, // null means infinity
    val rate: Double // e.g., 0.10 for 10%
)

data class TaxBracketLine(
    val bracketLabel: String,
    val taxableAmountInBracket: Double,
    val rate: Double,
    val annualTaxForBracket: Double
)

data class TaxCalculationDetail(
    val taxYear: Int,
    val lawNameAr: String,
    val lawNameEn: String,
    val monthlyGrossIncome: Double,
    val monthlyTaxableEarnings: Double,
    val monthlyTaxExemptEarnings: Double,
    val monthlyDeductibleInsurance: Double,
    val monthlyIncomeAfterInsurance: Double,
    val annualProjectedIncome: Double,
    val annualPersonalExemption: Double,
    val annualTaxablePool: Double,
    val monthlyTaxablePool: Double,
    val annualTax: Double,
    val monthlyTax: Double,
    val effectiveTaxRatePercent: Double,
    val bracketLines: List<TaxBracketLine>,
    // Cumulative settlement fields
    val cumulativeMonthsCount: Int = 1,
    val ytdTaxableIncomeBeforeExemption: Double = 0.0,
    val ytdCumulativeTaxDue: Double = 0.0,
    val ytdPriorMonthsTaxPaid: Double = 0.0,
    val cumulativeAdjustmentThisMonth: Double = 0.0
)

data class MonthlyPayrollBreakdown(
    val month: String,
    val profile: SalaryProfile,
    val hourlyRate: Double,

    // Attendance Counts
    val presentDays: Int,
    val absentDays: Int,
    val annualLeaveDays: Int,
    val casualLeaveDays: Int,
    val sickDays: Int,
    val factoryHolidayDays: Int,
    val lateDays: Int,
    val lateMinutesTotal: Int,
    val actualWorkingDays: Int,

    // Overtime, Night Shift, Saturday, Overnight Breakdown (No duplication!)
    val nightShiftCount: Int,
    val nightShiftHours: Double,
    val nightShiftPay: Double,

    val saturdayCount: Int,
    val saturdayHours: Double,
    val saturdayPay: Double,

    val saturdayWithNightCount: Int,
    val saturdayWithNightHours: Double,
    val saturdayWithNightPay: Double,

    val overnightCount: Int,
    val overnightHours: Double,
    val overnightPay: Double,

    val fridayWorkCount: Int,
    val fridayWorkHours: Double,
    val fridayWorkPay: Double,

    val officialHolidayWorkCount: Int,
    val officialHolidayWorkHours: Double,
    val officialHolidayWorkPay: Double,

    val regularOvertimeHours: Double,
    val regularOvertimePay: Double,

    val totalOvertimeHours: Double,
    val totalOvertimePayExcludingMeals: Double,
    val overtimeMealsCount: Int,
    val overtimeMealsAmount: Double,
    val totalOvertimePayIncludingMeals: Double,

    // Salary Components (Monthly Earnings)
    val basicSalary: Double,
    val fixedAllowances: Double,
    val workAllowance: Double,
    val fixedMealAllowance: Double,
    val specialAllowance: Double,
    val attendanceBonus: Double,
    val otherFixedEarnings: Double,
    val customTaxableEarnings: Double,
    val customExemptEarnings: Double,
    val bonusesTotal: Double,
    val priorDuesTotal: Double,

    // Totals & Deductions
    val grossSalary: Double, // إجمالي المرتب / المستحقات
    val socialInsurance: Double, // التأمين الاجتماعي
    val customDeductionsTotal: Double,
    val otherDeductions: Double,
    val taxDetail: TaxCalculationDetail,
    val monthlyTax: Double, // ضريبة المرتبات
    val totalDeductions: Double, // إجمالي الخصومات
    val netSalary: Double, // صافي القبض المتوقع

    // Attendance-driven deductions (with defaults for backward compatibility)
    val dailyBaseRate: Double = 0.0,
    val absenceDeduction: Double = 0.0,
    val lateDeduction: Double = 0.0,
    val halfDays: Int = 0,
    val halfDayMissedMinutesTotal: Int = 0,
    val halfDayDeduction: Double = 0.0,
    val sickDeduction: Double = 0.0,
    val sickBillableDays: Int = sickDays,
    val sickNonDeductibleDays: Int = 0,
    val sickDeductionRatePercent: Double = 75.0,

    // Snapshot & Payslip Comparison metadata
    val isSnapshotFinalized: Boolean = false,
    val actualGrossSalary: Double? = null,
    val actualSocialInsurance: Double? = null,
    val actualTax: Double? = null,
    val actualNetSalary: Double? = null
)

data class PayslipComparisonResult(
    val month: String,
    val calculatedGross: Double,
    val actualGross: Double,
    val grossDiff: Double,
    val calculatedInsurance: Double,
    val actualInsurance: Double,
    val insuranceDiff: Double,
    val calculatedTax: Double,
    val actualTax: Double,
    val taxDiff: Double,
    val calculatedNet: Double,
    val actualNet: Double,
    val netDiff: Double
)
