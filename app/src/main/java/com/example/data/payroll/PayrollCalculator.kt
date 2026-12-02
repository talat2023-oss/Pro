package com.example.data.payroll

import com.example.data.leaves.LeaveCalculator
import com.example.data.model.AttendanceRecord
import com.example.data.model.AttendanceSymbolItem
import com.example.data.model.Holiday
import com.example.data.model.MonthlyPayrollBreakdown
import com.example.data.model.MonthlySalarySnapshot
import com.example.data.model.PayslipComparisonResult
import com.example.data.model.SalaryItemEntity
import com.example.data.model.SalaryProfile
import com.example.data.repository.AttendanceRepository
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.max

/**
 * محرك حساب المرتب الشهري والإضافي والسهر والسبت والبيات والضرائب
 * يطبق كافة القواعد بدقة مع منع تكرار احتساب الساعات أو الوجبات
 */
object PayrollCalculator {

    /**
     * تحليل معاملات ساعات السهرة (افتراضياً: 1.70، 1.35، 1.35 -> المجموع 4.40)
     */
    fun parseNightShiftMultipliers(profile: SalaryProfile): List<Double> {
        val parsed = profile.nightShiftMultipliers
            .split(",")
            .mapNotNull { it.trim().toDoubleOrNull() }
            .filter { it > 0.0 }
        return if (parsed.isNotEmpty()) {
            parsed.take(max(1, profile.nightShiftHours))
        } else {
            listOf(1.70, 1.35, 1.35)
        }
    }

    /**
     * التحقق من يوم السبت من التاريخ
     */
    fun isDateSaturday(dateStr: String): Boolean {
        return try {
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val date = sdf.parse(dateStr) ?: return false
            val cal = Calendar.getInstance().apply { time = date }
            cal.get(Calendar.DAY_OF_WEEK) == Calendar.SATURDAY
        } catch (_: Exception) {
            false
        }
    }

    /**
     * حساب قيمة العمل ليوم الجمعة أو الإجازات الرسمية حسب إعدادات المستخدم فقط
     * (لا يتم افتراض أي معامل مالي غير محدد)
     */
    private fun calculateConfigurableSpecialDayPay(
        hourlyRate: Double,
        dailyBaseRate: Double,
        mode: String,
        hours: Double,
        multiplier: Double
    ): Pair<Double, Double> {
        return when (mode) {
            "HOURS_MULTIPLIER" -> {
                val pay = hourlyRate * hours * multiplier
                hours to pay
            }
            "FIXED_HOURS" -> {
                val pay = hourlyRate * hours
                hours to pay
            }
            "DAY_MULTIPLE" -> {
                val pay = dailyBaseRate * multiplier
                hours to pay
            }
            else -> 0.0 to 0.0
        }
    }

    /**
     * حساب التفاصيل الكاملة لمرتب الشهر وإضافياته وضرائبه
     */
    fun calculateMonthlyPayroll(
        month: String,
        profile: SalaryProfile,
        records: List<AttendanceRecord>,
        customItems: List<SalaryItemEntity> = emptyList(),
        holidays: List<Holiday> = emptyList(),
        weeklyRestDays: Set<Int> = setOf(Calendar.FRIDAY, Calendar.SATURDAY),
        standardCheckOutTime: String = "17:00",
        snapshot: MonthlySalarySnapshot? = null,
        priorMonthsIncomeAfterInsurance: List<Double> = emptyList(),
        priorMonthsTaxPaid: Double = 0.0,
        symbols: List<AttendanceSymbolItem> = AttendanceSymbolItem.DEFAULT_SYMBOLS,
        standardCheckInTime: String = "08:00"
    ): MonthlyPayrollBreakdown {
        val activeProfile = snapshot?.takeIf { it.isFinalized }?.toProfile() ?: profile
        val workingHours = if (activeProfile.monthlyWorkingHours > 0) activeProfile.monthlyWorkingHours else 240.0
        val hourlyRate = if (activeProfile.basicSalary > 0) activeProfile.basicSalary / workingHours else 0.0
        val dailyBaseRate = if (activeProfile.basicSalary > 0) activeProfile.basicSalary / 30.0 else 0.0

        val nightMultipliers = parseNightShiftMultipliers(activeProfile)
        val nightWeightSum = nightMultipliers.sum()
        val nightHoursPerShift = nightMultipliers.size.toDouble()

        var presentDays = 0
        var absentDays = 0
        var annualLeaveDays = 0
        var casualLeaveDays = 0
        var sickDays = 0
        var sickBillableDays = 0
        var factoryHolidayDays = 0
        var lateDays = 0
        var lateMinutesTotal = 0
        var halfDays = 0
        var halfDayMissedMinutesTotal = 0
        var actualWorkingDays = 0

        var nightShiftCount = 0
        var nightShiftHours = 0.0
        var nightShiftPay = 0.0

        var saturdayCount = 0
        var saturdayHours = 0.0
        var saturdayPay = 0.0

        var saturdayWithNightCount = 0
        var saturdayWithNightHours = 0.0
        var saturdayWithNightPay = 0.0

        var overnightCount = 0
        var overnightHours = 0.0
        var overnightPay = 0.0

        var fridayWorkCount = 0
        var fridayWorkHours = 0.0
        var fridayWorkPay = 0.0

        var officialHolidayWorkCount = 0
        var officialHolidayWorkHours = 0.0
        var officialHolidayWorkPay = 0.0

        var regularOvertimeHours = 0.0
        var regularOvertimePay = 0.0

        var overtimeMealsCount = 0

        // Ensure strict one-record-per-day deduplication by date
        val uniqueDailyRecords = records.associateBy { it.date }.values

        for (raw in uniqueDailyRecords) {
            val rec = AttendanceRepository.applyAutoOvertimeAndNightShift(
                record = raw,
                weeklyRestDays = weeklyRestDays,
                holidays = holidays,
                standardCheckOutTime = standardCheckOutTime,
                symbols = symbols
            )

            val symCat = AttendanceSymbolItem.resolveCategoryForCode(rec.status, symbols)
            val hasExplicitSymbolDef = symbols.any { it.code.equals(rec.status.trim(), ignoreCase = true) }
            val isHalfDay = symCat == AttendanceSymbolItem.CAT_HALF_DAY || (!hasExplicitSymbolDef && rec.status.equals("HD", ignoreCase = true))
            val isAbsentOrLeave = symCat in AttendanceSymbolItem.ABSENT_OR_LEAVE_CATEGORIES ||
                (!hasExplicitSymbolDef && rec.status in setOf("0", "OFF", "S", "V", "C", "FH"))

            // Count Attendance & Leave Statuses
            when (symCat) {
                AttendanceSymbolItem.CAT_PRESENT -> {
                    presentDays++
                    actualWorkingDays++
                }
                AttendanceSymbolItem.CAT_ABSENT -> absentDays++
                AttendanceSymbolItem.CAT_LEAVE_ANNUAL -> annualLeaveDays++
                AttendanceSymbolItem.CAT_LEAVE_CASUAL -> casualLeaveDays++
                AttendanceSymbolItem.CAT_LEAVE_SICK -> {
                    sickDays++
                    if (LeaveCalculator.isDeductibleWorkDate(rec.date, weeklyRestDays, holidays)) {
                        sickBillableDays++
                    }
                }
                AttendanceSymbolItem.CAT_LEAVE_FACTORY -> factoryHolidayDays++
                AttendanceSymbolItem.CAT_LATE -> {
                    lateDays++
                    val effLateMins = if (rec.delayMinutes > 0) {
                        rec.delayMinutes
                    } else {
                        AttendanceRepository.calculateLateMissedMinutes(
                            checkInTime = rec.checkInTime,
                            checkOutTime = rec.checkOutTime,
                            standardCheckInTime = standardCheckInTime,
                            standardCheckOutTime = standardCheckOutTime
                        )
                    }
                    lateMinutesTotal += effLateMins
                    actualWorkingDays++
                }
                AttendanceSymbolItem.CAT_HALF_DAY -> {
                    halfDays++
                    halfDayMissedMinutesTotal += AttendanceRepository.calculateHalfDayMissedMinutes(
                        checkInTime = rec.checkInTime,
                        checkOutTime = rec.checkOutTime,
                        monthlyWorkingHours = workingHours,
                        explicitDelayMinutes = rec.delayMinutes
                    )
                    actualWorkingDays++
                }
                AttendanceSymbolItem.CAT_REST -> Unit
                else -> {
                    if (!isAbsentOrLeave) actualWorkingDays++
                }
            }

            // Mutual Exclusion Priority for Overtime & Meals (Section 9: Anti-Duplication Rules)
            val isOvernight = !isAbsentOrLeave && !isHalfDay && (symCat == AttendanceSymbolItem.CAT_OVERNIGHT || rec.status.equals("Ns", ignoreCase = true) || rec.status == "ON" || rec.isOvernightWork)
            val isSaturdayWork = !isAbsentOrLeave && !isHalfDay && !isOvernight && (rec.status == "SAT" || rec.isSaturdayWork ||
                (isDateSaturday(rec.date) && (symCat in setOf(AttendanceSymbolItem.CAT_PRESENT, AttendanceSymbolItem.CAT_NIGHT_SHIFT, AttendanceSymbolItem.CAT_LATE) || rec.status == "1" || rec.status == "OT" || rec.status == "O" || rec.status == "L")))
            val isFridayWork = !isAbsentOrLeave && !isHalfDay && !isOvernight && !isSaturdayWork && (rec.status == "FRI" || rec.isFridayWork)
            val isOfficialHolidayWork = !isAbsentOrLeave && !isHalfDay && !isOvernight && !isSaturdayWork && (rec.status == "OH" || rec.isOfficialHolidayWork)
            val hasNight = !isAbsentOrLeave && !isHalfDay && (symCat == AttendanceSymbolItem.CAT_NIGHT_SHIFT || rec.status == "O" || rec.hasNightShift)

            when {
                // 1. البيات (Overnight Work): 25.5 ساعة بدون وجبة
                isOvernight -> {
                    overnightCount++
                    val hrs = activeProfile.overnightHours
                    overnightHours += hrs
                    overnightPay += hourlyRate * hrs
                    // مهمة جداً: لا يتم إضافة بدل وجبة للبيات!
                }

                // 2. السبت (Saturday Work) أو السبت مع السهرة (Saturday + Night Shift)
                isSaturdayWork -> {
                    if (hasNight) {
                        // السبت مع السهرة: 22 ساعة إجمالي + وجبة واحدة فقط (85 جنيه)
                        // لا يتم إضافة ساعات السهرة منفصلة أو وجبة ثانية!
                        saturdayWithNightCount++
                        val hrs = activeProfile.saturdayNightHours // 22.0
                        saturdayWithNightHours += hrs
                        saturdayWithNightPay += hourlyRate * hrs
                        overtimeMealsCount++ // وجبة واحدة فقط
                    } else {
                        // السبت العادي: 16 ساعة إضافية + وجبة واحدة (85 جنيه)
                        saturdayCount++
                        val hrs = activeProfile.saturdayHours // 16.0
                        saturdayHours += hrs
                        saturdayPay += hourlyRate * hrs
                        overtimeMealsCount++ // وجبة واحدة
                    }
                }

                // 3. عمل الجمعة (حساب حسب إعدادات المستخدم)
                isFridayWork -> {
                    fridayWorkCount++
                    val (hrs, pay) = calculateConfigurableSpecialDayPay(
                        hourlyRate = hourlyRate,
                        dailyBaseRate = dailyBaseRate,
                        mode = activeProfile.fridayCalcMode,
                        hours = activeProfile.fridayHours,
                        multiplier = activeProfile.fridayMultiplier
                    )
                    fridayWorkHours += hrs
                    fridayWorkPay += pay
                    if (activeProfile.fridayIncludeMeal) {
                        overtimeMealsCount++
                    }
                    // إذا سجل سهرة إضافية مع الجمعة بدون تداخل وجبات:
                    if (hasNight) {
                        nightShiftCount++
                        nightShiftHours += nightHoursPerShift
                        nightShiftPay += hourlyRate * nightWeightSum
                        if (!activeProfile.fridayIncludeMeal) {
                            overtimeMealsCount++
                        }
                    }
                }

                // 4. عمل في إجازة رسمية / مصنع (حساب حسب إعدادات المستخدم)
                isOfficialHolidayWork -> {
                    officialHolidayWorkCount++
                    val (hrs, pay) = calculateConfigurableSpecialDayPay(
                        hourlyRate = hourlyRate,
                        dailyBaseRate = dailyBaseRate,
                        mode = activeProfile.officialHolidayCalcMode,
                        hours = activeProfile.officialHolidayHours,
                        multiplier = activeProfile.officialHolidayMultiplier
                    )
                    officialHolidayWorkHours += hrs
                    officialHolidayWorkPay += pay
                    if (activeProfile.officialHolidayIncludeMeal) {
                        overtimeMealsCount++
                    }
                    if (hasNight) {
                        nightShiftCount++
                        nightShiftHours += nightHoursPerShift
                        nightShiftPay += hourlyRate * nightWeightSum
                        if (!activeProfile.officialHolidayIncludeMeal) {
                            overtimeMealsCount++
                        }
                    }
                }

                // 5. السهرة العادية (Night Shift): 3 ساعات (1.70 + 1.35 + 1.35) + وجبة واحدة (85 جنيه)
                hasNight -> {
                    nightShiftCount++
                    nightShiftHours += nightHoursPerShift
                    nightShiftPay += hourlyRate * nightWeightSum
                    overtimeMealsCount++
                    // إذا كان هناك ساعات إضافي عادية يدوية إضافية غير السهرة
                    if (rec.hasOvertime && rec.overtimeHours > 0 && rec.status != "OT") {
                        regularOvertimeHours += rec.overtimeHours
                        regularOvertimePay += hourlyRate * rec.overtimeHours
                    }
                }

                // 6. إضافي عادي أو يوم راحة آخر
                rec.hasOvertime || rec.status == "OT" -> {
                    val hrs = if (rec.overtimeHours > 0) rec.overtimeHours else 0.0
                    if (hrs > 0) {
                        regularOvertimeHours += hrs
                        regularOvertimePay += hourlyRate * hrs
                    }
                }
            }
        }

        val overtimeMealsAmount = overtimeMealsCount * activeProfile.overtimeMealAmount
        val totalOvertimeHours = nightShiftHours + saturdayHours + saturdayWithNightHours +
            overnightHours + fridayWorkHours + officialHolidayWorkHours + regularOvertimeHours
        val totalOvertimePayExcludingMeals = nightShiftPay + saturdayPay + saturdayWithNightPay +
            overnightPay + fridayWorkPay + officialHolidayWorkPay + regularOvertimePay
        val totalOvertimePayIncludingMeals = totalOvertimePayExcludingMeals + overtimeMealsAmount

        // Custom Salary Items filtering for this employee & month (global employeeId=0 or exact employeeId, and global month "" or exact month "YYYY-MM")
        val applicableItems = customItems.filter { item ->
            val matchesEmployee = item.employeeId == 0L || item.employeeId == activeProfile.employeeId
            val matchesMonth = item.monthScope.isBlank() || item.monthScope == month
            item.isEnabled && matchesEmployee && matchesMonth
        }

        fun evaluateItemAmount(item: SalaryItemEntity): Double {
            return when (item.calculationMethod) {
                "PERCENT_OF_BASIC" -> activeProfile.basicSalary * (item.amount / 100.0)
                "PER_ATTENDED_DAY" -> item.amount * actualWorkingDays
                "PER_HOUR" -> item.amount * totalOvertimeHours
                else -> item.amount // FIXED_AMOUNT
            }
        }

        var customTaxableEarnings = 0.0
        var customExemptEarnings = 0.0
        var bonusesTotal = 0.0
        var priorDuesTotal = 0.0
        var customDeductionsTotal = 0.0

        for (item in applicableItems) {
            val valAmount = evaluateItemAmount(item)
            if (item.isDeduction || item.category == "DEDUCTION") {
                customDeductionsTotal += valAmount
            } else {
                when (item.category) {
                    "BONUS" -> bonusesTotal += valAmount
                    "PRIOR_DUES" -> priorDuesTotal += valAmount
                    else -> Unit
                }
                if (item.isTaxable) {
                    customTaxableEarnings += valAmount
                } else {
                    customExemptEarnings += valAmount
                }
            }
        }

        // Core Salary Components
        val coreFixedTaxable = activeProfile.basicSalary +
            activeProfile.fixedAllowances +
            activeProfile.workAllowance +
            activeProfile.attendanceBonus +
            activeProfile.otherFixedEarnings +
            (if (!activeProfile.isMealAllowanceTaxExempt) activeProfile.mealAllowance else 0.0) +
            (if (!activeProfile.isSpecialAllowanceTaxExempt) activeProfile.specialAllowance else 0.0)

        val coreFixedExempt = (if (activeProfile.isMealAllowanceTaxExempt) activeProfile.mealAllowance else 0.0) +
            (if (activeProfile.isSpecialAllowanceTaxExempt) activeProfile.specialAllowance else 0.0)

        val grossSalary = activeProfile.basicSalary +
            activeProfile.fixedAllowances +
            activeProfile.workAllowance +
            activeProfile.mealAllowance +
            activeProfile.specialAllowance +
            activeProfile.attendanceBonus +
            activeProfile.otherFixedEarnings +
            totalOvertimePayIncludingMeals +
            customTaxableEarnings +
            customExemptEarnings

        val absenceDeduction = absentDays * dailyBaseRate
        val lateDeduction = (lateMinutesTotal / 60.0) * hourlyRate
        val halfDayDeduction = (halfDayMissedMinutesTotal / 60.0) * hourlyRate
        val sickDeductionRate = activeProfile.sickLeaveDeductionRate.coerceIn(0.0, 1.0)
        val sickDeduction = LeaveCalculator.calculateSickLeaveDeduction(
            sickBillableDays = sickBillableDays,
            basicSalary = activeProfile.basicSalary,
            deductionRate = sickDeductionRate
        )
        val sickNonDeductibleDays = (sickDays - sickBillableDays).coerceAtLeast(0)
        val attendanceDeductions = absenceDeduction + lateDeduction + halfDayDeduction + sickDeduction

        val totalTaxableEarnings = coreFixedTaxable + totalOvertimePayIncludingMeals + customTaxableEarnings
        val totalExemptEarnings = coreFixedExempt + customExemptEarnings

        val effectiveGrossForTax = max(0.0, grossSalary - attendanceDeductions)
        val effectiveTaxableForTax = max(0.0, totalTaxableEarnings - attendanceDeductions)

        val taxDetail = EgyptianTaxEngine.calculateMonthlyPayrollTax(
            taxYear = activeProfile.taxYear,
            monthlyGrossIncome = effectiveGrossForTax,
            monthlyTaxableEarnings = effectiveTaxableForTax,
            monthlyTaxExemptEarnings = totalExemptEarnings,
            monthlyDeductibleInsurance = activeProfile.socialInsurance,
            annualPersonalExemption = activeProfile.personalExemptionAnnual,
            customBracketsJson = activeProfile.customTaxBracketsJson,
            priorMonthsIncomeAfterInsurance = priorMonthsIncomeAfterInsurance,
            priorMonthsTaxPaid = priorMonthsTaxPaid
        )

        val monthlyTax = taxDetail.monthlyTax
        val totalDeductions = attendanceDeductions + activeProfile.socialInsurance + monthlyTax + activeProfile.otherDeductions + customDeductionsTotal
        val netSalary = max(0.0, grossSalary - totalDeductions)

        return MonthlyPayrollBreakdown(
            month = month,
            profile = activeProfile,
            hourlyRate = hourlyRate,
            presentDays = presentDays,
            absentDays = absentDays,
            annualLeaveDays = annualLeaveDays,
            casualLeaveDays = casualLeaveDays,
            sickDays = sickDays,
            factoryHolidayDays = factoryHolidayDays,
            lateDays = lateDays,
            lateMinutesTotal = lateMinutesTotal,
            actualWorkingDays = actualWorkingDays,
            nightShiftCount = nightShiftCount,
            nightShiftHours = nightShiftHours,
            nightShiftPay = nightShiftPay,
            saturdayCount = saturdayCount,
            saturdayHours = saturdayHours,
            saturdayPay = saturdayPay,
            saturdayWithNightCount = saturdayWithNightCount,
            saturdayWithNightHours = saturdayWithNightHours,
            saturdayWithNightPay = saturdayWithNightPay,
            overnightCount = overnightCount,
            overnightHours = overnightHours,
            overnightPay = overnightPay,
            fridayWorkCount = fridayWorkCount,
            fridayWorkHours = fridayWorkHours,
            fridayWorkPay = fridayWorkPay,
            officialHolidayWorkCount = officialHolidayWorkCount,
            officialHolidayWorkHours = officialHolidayWorkHours,
            officialHolidayWorkPay = officialHolidayWorkPay,
            regularOvertimeHours = regularOvertimeHours,
            regularOvertimePay = regularOvertimePay,
            totalOvertimeHours = totalOvertimeHours,
            totalOvertimePayExcludingMeals = totalOvertimePayExcludingMeals,
            overtimeMealsCount = overtimeMealsCount,
            overtimeMealsAmount = overtimeMealsAmount,
            totalOvertimePayIncludingMeals = totalOvertimePayIncludingMeals,
            basicSalary = activeProfile.basicSalary,
            fixedAllowances = activeProfile.fixedAllowances,
            workAllowance = activeProfile.workAllowance,
            fixedMealAllowance = activeProfile.mealAllowance,
            specialAllowance = activeProfile.specialAllowance,
            attendanceBonus = activeProfile.attendanceBonus,
            otherFixedEarnings = activeProfile.otherFixedEarnings,
            customTaxableEarnings = customTaxableEarnings,
            customExemptEarnings = customExemptEarnings,
            bonusesTotal = bonusesTotal,
            priorDuesTotal = priorDuesTotal,
            grossSalary = grossSalary,
            socialInsurance = activeProfile.socialInsurance,
            customDeductionsTotal = customDeductionsTotal,
            otherDeductions = activeProfile.otherDeductions,
            taxDetail = taxDetail,
            monthlyTax = monthlyTax,
            totalDeductions = totalDeductions,
            netSalary = netSalary,
            dailyBaseRate = dailyBaseRate,
            absenceDeduction = absenceDeduction,
            lateDeduction = lateDeduction,
            halfDays = halfDays,
            halfDayMissedMinutesTotal = halfDayMissedMinutesTotal,
            halfDayDeduction = halfDayDeduction,
            sickDeduction = sickDeduction,
            sickBillableDays = sickBillableDays,
            sickNonDeductibleDays = sickNonDeductibleDays,
            sickDeductionRatePercent = sickDeductionRate * 100.0,
            isSnapshotFinalized = snapshot?.isFinalized ?: false,
            actualGrossSalary = snapshot?.actualGrossSalary,
            actualSocialInsurance = snapshot?.actualSocialInsurance,
            actualTax = snapshot?.actualTax,
            actualNetSalary = snapshot?.actualNetSalary
        )
    }

    fun compareWithActualPayslip(
        breakdown: MonthlyPayrollBreakdown,
        actualGross: Double,
        actualInsurance: Double,
        actualTax: Double,
        actualNet: Double
    ): PayslipComparisonResult {
        return PayslipComparisonResult(
            month = breakdown.month,
            calculatedGross = breakdown.grossSalary,
            actualGross = actualGross,
            grossDiff = breakdown.grossSalary - actualGross,
            calculatedInsurance = breakdown.socialInsurance,
            actualInsurance = actualInsurance,
            insuranceDiff = breakdown.socialInsurance - actualInsurance,
            calculatedTax = breakdown.monthlyTax,
            actualTax = actualTax,
            taxDiff = breakdown.monthlyTax - actualTax,
            calculatedNet = breakdown.netSalary,
            actualNet = actualNet,
            netDiff = breakdown.netSalary - actualNet
        )
    }
}
