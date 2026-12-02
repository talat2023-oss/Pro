package com.example

import com.example.data.cloud.CloudAuthCrypto
import com.example.data.cloud.CloudCompanyPolicy
import com.example.data.cloud.CloudDayComment
import com.example.data.cloud.CloudDayRecord
import com.example.data.cloud.CloudEmployeeAccount
import com.example.data.cloud.CloudEmployeeMonth
import com.example.data.cloud.CloudLeaveAdjustment
import com.example.data.cloud.CloudLeaveBalance
import com.example.data.cloud.CloudLeaveRequest
import com.example.data.cloud.CloudSalaryProfile
import com.example.data.cloud.CloudSalarySnapshot
import com.example.data.export.BackupData
import com.example.data.leaves.LeaveCalculator
import com.example.data.leaves.LeaveCalculator.toLocalLeaveRecord
import com.example.data.notifications.NotificationDiffEngine
import com.example.data.notifications.NotificationFeedState
import com.example.data.model.AttendanceRecord
import com.example.data.model.AttendanceSymbol
import com.example.data.model.AttendanceSymbolItem
import com.example.data.model.Employee
import com.example.data.model.Holiday
import com.example.data.model.LeaveAdjustmentEntity
import com.example.data.model.LeaveBalanceEntity
import com.example.data.model.LocalLeaveRecordEntity
import com.example.data.model.MonthlySalarySnapshot
import com.example.data.model.SalaryItemEntity
import com.example.data.model.SalaryProfile
import com.example.data.payroll.EgyptianTaxEngine
import com.example.data.payroll.PayrollCalculator
import com.example.data.repository.AttendanceRepository
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class ExampleUnitTest {

    private fun sampleProfile(
        employeeId: Long = 1L,
        basic: Double = 8000.0,
        insurance: Double = 1210.0,
        mealAllowanceValue: Double = 85.0
    ) = SalaryProfile(
        employeeId = employeeId,
        basicSalary = basic,
        socialInsurance = insurance,
        monthlyWorkingHours = 240.0,
        nightShiftHours = 3,
        nightShiftMultipliers = "1.70,1.35,1.35",
        overtimeMealAmount = mealAllowanceValue,
        saturdayHours = 16.0,
        saturdayNightHours = 22.0,
        overnightHours = 25.5,
        taxYear = 2024,
        personalExemptionAnnual = 20000.0
    )

    @Test
    fun testAttendanceSymbolsMapping() {
        assertEquals(AttendanceSymbol.PRESENT, AttendanceSymbol.fromCode("1"))
        assertEquals(AttendanceSymbol.ABSENT, AttendanceSymbol.fromCode("0"))
        assertEquals(AttendanceSymbol.SICK, AttendanceSymbol.fromCode("S"))
        assertEquals(AttendanceSymbol.VACATION, AttendanceSymbol.fromCode("V"))
        assertEquals(AttendanceSymbol.LATE, AttendanceSymbol.fromCode("L"))
        assertEquals(AttendanceSymbol.NIGHT_SHIFT, AttendanceSymbol.fromCode("O"))
        assertEquals(AttendanceSymbol.OVERNIGHT, AttendanceSymbol.fromCode("Ns"))
        assertEquals(AttendanceSymbol.OFF, AttendanceSymbol.fromCode("OFF"))

        val defaultCodes = AttendanceSymbolItem.DEFAULT_SYMBOLS.map { it.code }.toSet()
        assertTrue(defaultCodes.contains("Ns"))
        assertFalse(defaultCodes.contains("ON"))
        assertFalse(defaultCodes.contains("SAT"))
        assertFalse(defaultCodes.contains("FRI"))
        assertFalse(defaultCodes.contains("OH"))
        assertFalse(defaultCodes.contains("OT"))
    }

    @Test
    fun test01_singleNormalNightShift_3HoursPlus85Meal() {
        // Basic 8000 -> hourlyRate = 33.3333...
        // 3h Night Shift = (1.70 + 1.35 + 1.35) * 33.3333... = 4.40 * 33.3333... = 146.6667
        // + 85 EGP Meal = 231.6667 EGP
        val profile = sampleProfile()
        val records = listOf(
            AttendanceRecord(employeeId = 1, date = "2026-08-03", status = "O", hasNightShift = true, nightShiftHours = 3.0)
        )
        val result = PayrollCalculator.calculateMonthlyPayroll("2026-08", profile, records)

        assertEquals(33.3333, result.hourlyRate, 0.01)
        assertEquals(1, result.nightShiftCount)
        assertEquals(3.0, result.nightShiftHours, 0.01)
        assertEquals(146.67, result.nightShiftPay, 0.05)
        assertEquals(1, result.overtimeMealsCount)
        assertEquals(85.0, result.overtimeMealsAmount, 0.01)
        assertEquals(231.67, result.totalOvertimePayIncludingMeals, 0.05)
    }

    @Test
    fun test02_multipleNightShiftsInMonth() {
        val profile = sampleProfile()
        val records = listOf(
            AttendanceRecord(employeeId = 1, date = "2026-08-03", status = "O"),
            AttendanceRecord(employeeId = 1, date = "2026-08-04", status = "1", hasNightShift = true, checkOutTime = "20:00"),
            AttendanceRecord(employeeId = 1, date = "2026-08-05", status = "O")
        )
        val result = PayrollCalculator.calculateMonthlyPayroll("2026-08", profile, records)

        assertEquals(3, result.nightShiftCount)
        assertEquals(9.0, result.nightShiftHours, 0.01)
        assertEquals(440.0, result.nightShiftPay, 0.05) // 3 * 146.6667
        assertEquals(3, result.overtimeMealsCount)
        assertEquals(255.0, result.overtimeMealsAmount, 0.01)
        assertEquals(695.0, result.totalOvertimePayIncludingMeals, 0.05)
    }

    @Test
    fun test03_regularSaturdayWork_autoFromPresent_16HoursPlusOneMeal() {
        val profile = sampleProfile()
        // 2026-08-01 is a Saturday -> marking "1" (Present) automatically calculates Saturday overtime!
        val records = listOf(
            AttendanceRecord(employeeId = 1, date = "2026-08-01", status = "1")
        )
        val result = PayrollCalculator.calculateMonthlyPayroll("2026-08", profile, records)

        assertEquals(1, result.saturdayCount)
        assertEquals(0, result.saturdayWithNightCount)
        assertEquals(16.0, result.saturdayHours, 0.01)
        assertEquals(533.33, result.saturdayPay, 0.05) // 16 * 33.3333
        assertEquals(1, result.overtimeMealsCount)
        assertEquals(85.0, result.overtimeMealsAmount, 0.01)
        assertEquals(618.33, result.totalOvertimePayIncludingMeals, 0.05)
    }

    @Test
    fun test04_saturdayWithNightShift_22HoursAndNoDuplication() {
        val profile = sampleProfile()
        // Saturday + Night Shift MUST be 22h ONLY (NOT 16+3=19 or 22+3=25) and ONE 85 meal
        val records = listOf(
            AttendanceRecord(
                employeeId = 1,
                date = "2026-08-01",
                status = "1",
                hasNightShift = true
            )
        )
        val result = PayrollCalculator.calculateMonthlyPayroll("2026-08", profile, records)

        assertEquals(0, result.saturdayCount)
        assertEquals(1, result.saturdayWithNightCount)
        assertEquals(0, result.nightShiftCount) // NOT counted separately!
        assertEquals(22.0, result.totalOvertimeHours, 0.01)
        assertEquals(733.33, result.saturdayWithNightPay, 0.05) // 22 * 33.3333
        assertEquals(1, result.overtimeMealsCount) // ONE meal only!
        assertEquals(85.0, result.overtimeMealsAmount, 0.01)
        assertEquals(818.33, result.totalOvertimePayIncludingMeals, 0.05)
    }

    @Test
    fun test05_overnightWork_Ns_25_5HoursAndZeroMeal() {
        val profile = sampleProfile()
        val records = listOf(
            AttendanceRecord(
                employeeId = 1,
                date = "2026-08-10",
                status = "Ns",
                isOvernightWork = true,
                hasNightShift = true // Even if flag set, overnight forbids duplicate meal/night
            )
        )
        val result = PayrollCalculator.calculateMonthlyPayroll("2026-08", profile, records)

        assertEquals(1, result.overnightCount)
        assertEquals(25.5, result.overnightHours, 0.01)
        assertEquals(850.0, result.overnightPay, 0.05) // 25.5 * 33.3333
        assertEquals(0, result.overtimeMealsCount) // STRICT ZERO meal
        assertEquals(0.0, result.overtimeMealsAmount, 0.01)
        assertEquals(850.0, result.totalOvertimePayIncludingMeals, 0.05)
    }

    @Test
    fun test06_saturdayWithoutNightShift_strictly16HoursNot22() {
        val profile = sampleProfile()
        val records = listOf(
            AttendanceRecord(
                employeeId = 1,
                date = "2026-08-08", // Saturday
                status = "1",
                checkOutTime = "16:30", // Before 17:00 standard checkout
                hasNightShift = false
            )
        )
        val result = PayrollCalculator.calculateMonthlyPayroll("2026-08", profile, records)

        assertEquals(1, result.saturdayCount)
        assertEquals(0, result.saturdayWithNightCount)
        assertEquals(16.0, result.totalOvertimeHours, 0.01)
    }

    @Test
    fun test07_saturdayPlusNightShift_strictlyOneMealOnly() {
        val profile = sampleProfile()
        val records = listOf(
            AttendanceRecord(employeeId = 1, date = "2026-08-08", status = "1", hasNightShift = true, checkOutTime = "20:00")
        )
        val result = PayrollCalculator.calculateMonthlyPayroll("2026-08", profile, records)

        assertEquals(1, result.saturdayWithNightCount)
        assertEquals(1, result.overtimeMealsCount)
        assertEquals(85.0, result.overtimeMealsAmount, 0.01)
    }

    @Test
    fun test08_sickLeaveDayCount_andZeroOvertimePay() {
        val profile = sampleProfile()
        val records = listOf(
            AttendanceRecord(employeeId = 1, date = "2026-08-11", status = "S", hasOvertime = true, hasNightShift = true)
        )
        val result = PayrollCalculator.calculateMonthlyPayroll("2026-08", profile, records)

        assertEquals(1, result.sickDays)
        assertEquals(0.0, result.totalOvertimeHours, 0.01)
        assertEquals(0, result.overtimeMealsCount)
        assertEquals(0.0, result.totalOvertimePayIncludingMeals, 0.01)
    }

    @Test
    fun test09_absentDayCount_andZeroOvertimePay() {
        val profile = sampleProfile()
        val records = listOf(
            AttendanceRecord(employeeId = 1, date = "2026-08-12", status = "0", hasOvertime = true, hasNightShift = true)
        )
        val result = PayrollCalculator.calculateMonthlyPayroll("2026-08", profile, records)

        assertEquals(1, result.absentDays)
        assertEquals(0.0, result.totalOvertimeHours, 0.01)
        assertEquals(0, result.overtimeMealsCount)
        assertEquals(0.0, result.totalOvertimePayIncludingMeals, 0.01)
    }

    @Test
    fun test10_officialHolidayAndFridayWork_autoFromPresent_configurableFromSettings() {
        val holidays = listOf(Holiday(date = "2026-07-23", name = "ثورة 23 يوليو"))
        // 2026-07-23 is Official Holiday, 2026-07-24 is Friday -> both marked as "1" (Present)
        val records = listOf(
            AttendanceRecord(employeeId = 1, date = "2026-07-23", status = "1"),
            AttendanceRecord(employeeId = 1, date = "2026-07-24", status = "1")
        )

        // Default unconfigured ("NONE"/0) assumes ZERO unstated multiplier
        val defaultProfile = sampleProfile()
        val defaultRes = PayrollCalculator.calculateMonthlyPayroll("2026-07", defaultProfile, records, holidays = holidays)
        assertEquals(1, defaultRes.officialHolidayWorkCount)
        assertEquals(1, defaultRes.fridayWorkCount)
        assertEquals(0.0, defaultRes.officialHolidayWorkPay, 0.01)
        assertEquals(0.0, defaultRes.fridayWorkPay, 0.01)

        // User configures 16 hours * 1.0x multiplier + meal for Official Holiday and 8h * 2.0x for Friday
        val configuredProfile = defaultProfile.copy(
            officialHolidayCalcMode = "HOURS_MULTIPLIER",
            officialHolidayHours = 16.0,
            officialHolidayMultiplier = 1.0,
            officialHolidayIncludeMeal = true,
            fridayCalcMode = "HOURS_MULTIPLIER",
            fridayHours = 8.0,
            fridayMultiplier = 2.0,
            fridayIncludeMeal = true
        )
        val configuredRes = PayrollCalculator.calculateMonthlyPayroll("2026-07", configuredProfile, records, holidays = holidays)
        assertEquals(16.0, configuredRes.officialHolidayWorkHours, 0.01)
        assertEquals(533.33, configuredRes.officialHolidayWorkPay, 0.05)
        assertEquals(8.0, configuredRes.fridayWorkHours, 0.01)
        assertEquals(533.33, configuredRes.fridayWorkPay, 0.05)
        assertEquals(2, configuredRes.overtimeMealsCount)
        assertEquals(170.0, configuredRes.overtimeMealsAmount, 0.01)
    }

    @Test
    fun test11_updatingBasicSalary_autoUpdatesHourlyRateAndAllOvertimePay() {
        val records = listOf(
            AttendanceRecord(employeeId = 1, date = "2026-08-03", status = "O"),
            AttendanceRecord(employeeId = 1, date = "2026-08-10", status = "Ns")
        )
        val res8000 = PayrollCalculator.calculateMonthlyPayroll("2026-08", sampleProfile(basic = 8000.0), records)
        val res12000 = PayrollCalculator.calculateMonthlyPayroll("2026-08", sampleProfile(basic = 12000.0), records)

        assertEquals(33.3333, res8000.hourlyRate, 0.01)
        assertEquals(50.0, res12000.hourlyRate, 0.01) // 12000 / 240 = 50
        assertEquals(1275.0, res12000.overnightPay, 0.01) // 25.5 * 50
        assertEquals(220.0, res12000.nightShiftPay, 0.01) // 4.40 * 50
        assertTrue(res12000.totalOvertimePayExcludingMeals > res8000.totalOvertimePayExcludingMeals)
    }

    @Test
    fun test12_updatingSocialInsurance_updatesTaxAndNetSalary() {
        val resLowIns = PayrollCalculator.calculateMonthlyPayroll("2026-08", sampleProfile(basic = 15000.0, insurance = 500.0), emptyList())
        val resHighIns = PayrollCalculator.calculateMonthlyPayroll("2026-08", sampleProfile(basic = 15000.0, insurance = 2000.0), emptyList())

        // Higher social insurance reduces taxable base, hence lowers monthly income tax
        assertTrue(resHighIns.monthlyTax < resLowIns.monthlyTax)
        assertTrue(resHighIns.netSalary != resLowIns.netSalary)
    }

    @Test
    fun test13_updatingMealAllowance_updatesMealTotalAndGrossNet() {
        val records = listOf(
            AttendanceRecord(employeeId = 1, date = "2026-08-03", status = "O"),
            AttendanceRecord(employeeId = 1, date = "2026-08-04", status = "O")
        )
        val res85 = PayrollCalculator.calculateMonthlyPayroll("2026-08", sampleProfile(mealAllowanceValue = 85.0), records)
        val res100 = PayrollCalculator.calculateMonthlyPayroll("2026-08", sampleProfile(mealAllowanceValue = 100.0), records)

        assertEquals(170.0, res85.overtimeMealsAmount, 0.01)
        assertEquals(200.0, res100.overtimeMealsAmount, 0.01)
        assertEquals(30.0, res100.grossSalary - res85.grossSalary, 0.01)
        assertTrue(res100.netSalary > res85.netSalary)
    }

    @Test
    fun test14_taxIncreasesWhenOvertimeIncreases() {
        val baseProfile = sampleProfile(basic = 12000.0, insurance = 1210.0)
        val noOvertime = PayrollCalculator.calculateMonthlyPayroll("2026-08", baseProfile, emptyList())
        val heavyOvertime = PayrollCalculator.calculateMonthlyPayroll(
            "2026-08",
            baseProfile,
            listOf(
                AttendanceRecord(employeeId = 1, date = "2026-08-01", status = "1", hasNightShift = true),
                AttendanceRecord(employeeId = 1, date = "2026-08-08", status = "1", hasNightShift = true),
                AttendanceRecord(employeeId = 1, date = "2026-08-10", status = "Ns"),
                AttendanceRecord(employeeId = 1, date = "2026-08-15", status = "1"),
                AttendanceRecord(employeeId = 1, date = "2026-08-22", status = "1")
            )
        )

        assertTrue(heavyOvertime.grossSalary > noOvertime.grossSalary)
        assertTrue(heavyOvertime.monthlyTax > noOvertime.monthlyTax)
    }

    @Test
    fun test15_referencePayslipComparison_augustAndSeptember_egyptianTaxLaw() {
        // August reference: Gross 21,202 | Social Insurance 1,210 -> Tax ~2,852 | Net ~17,140
        val augTax = EgyptianTaxEngine.calculateMonthlyPayrollTax(
            taxYear = 2024,
            monthlyGrossIncome = 21202.0,
            monthlyTaxableEarnings = 21202.0,
            monthlyTaxExemptEarnings = 0.0,
            monthlyDeductibleInsurance = 1210.0,
            annualPersonalExemption = 20000.0
        )
        assertEquals(2852.37, augTax.monthlyTax, 1.0)
        assertEquals(17140.0, 21202.0 - 1210.0 - augTax.monthlyTax, 1.0)

        // September reference: Gross 18,675 | Social Insurance 1,210 -> Tax ~2,305 | Net ~15,160
        val sepTax = EgyptianTaxEngine.calculateMonthlyPayrollTax(
            taxYear = 2024,
            monthlyGrossIncome = 18675.0,
            monthlyTaxableEarnings = 18675.0,
            monthlyTaxExemptEarnings = 0.0,
            monthlyDeductibleInsurance = 1210.0,
            annualPersonalExemption = 20000.0
        )
        assertEquals(2305.50, sepTax.monthlyTax, 1.0)
        assertEquals(15160.0, 18675.0 - 1210.0 - sepTax.monthlyTax, 1.0)

        // Verify Payslip Comparison helper
        val profile = sampleProfile(basic = 21202.0, insurance = 1210.0)
        val augBreakdown = PayrollCalculator.calculateMonthlyPayroll("2026-08", profile, emptyList())
        val comparison = PayrollCalculator.compareWithActualPayslip(
            breakdown = augBreakdown,
            actualGross = 21202.0,
            actualInsurance = 1210.0,
            actualTax = 2852.0,
            actualNet = 17140.0
        )
        assertEquals(0.0, comparison.grossDiff, 0.01)
        assertEquals(0.0, comparison.insuranceDiff, 0.01)
        assertTrue(kotlin.math.abs(comparison.taxDiff) < 1.0)
        assertTrue(kotlin.math.abs(comparison.netDiff) < 1.0)
    }

    @Test
    fun test16_historicalSnapshotIsolation_keepsPastMonthsIntact() {
        val oldProfile = sampleProfile(basic = 8000.0, insurance = 1210.0)
        val frozenSnapshot = MonthlySalarySnapshot.fromProfile("2026-08", oldProfile).copy(isFinalized = true)
        val updatedCurrentProfile = sampleProfile(basic = 12000.0, insurance = 1500.0)

        // Evaluating August with updated current profile + frozen snapshot MUST use 8000 basic!
        val augResult = PayrollCalculator.calculateMonthlyPayroll(
            month = "2026-08",
            profile = updatedCurrentProfile,
            records = listOf(AttendanceRecord(employeeId = 1, date = "2026-08-03", status = "O")),
            snapshot = frozenSnapshot
        )
        assertEquals(8000.0, augResult.basicSalary, 0.01)
        assertEquals(33.3333, augResult.hourlyRate, 0.01)
        assertEquals(1210.0, augResult.socialInsurance, 0.01)
    }

    @Test
    fun test17_employeeMonthlySummaryIntegration() {
        val employee = Employee(
            id = 1,
            code = "EMP-101",
            name = "أحمد محمد",
            department = "الإنتاج",
            jobTitle = "مشرف",
            hourlyOvertimeRate = 33.33,
            hourlyNightShiftRate = 48.89
        )
        val records = listOf(
            AttendanceRecord(employeeId = 1, date = "2026-08-02", status = "1"),
            AttendanceRecord(employeeId = 1, date = "2026-08-03", status = "O"),
            AttendanceRecord(employeeId = 1, date = "2026-08-04", status = "0"),
            AttendanceRecord(employeeId = 1, date = "2026-08-05", status = "S"),
            AttendanceRecord(employeeId = 1, date = "2026-08-06", status = "C"),
            AttendanceRecord(employeeId = 1, date = "2026-08-07", status = "V"),
            AttendanceRecord(employeeId = 1, date = "2026-08-08", status = "1", hasNightShift = true),
            AttendanceRecord(employeeId = 1, date = "2026-08-09", status = "Ns")
        )

        val summary = AttendanceRepository.calculateEmployeeMonthlySummary(
            employee = employee,
            month = "2026-08",
            records = records,
            weeklyRestDays = setOf(Calendar.FRIDAY, Calendar.SATURDAY),
            holidays = emptyList(),
            standardCheckOutTime = "17:00",
            salaryProfile = sampleProfile()
        )

        assertEquals(2, summary.presentDays) // 08-02 + 08-08 (Sat Present)
        assertEquals(1, summary.absentDays)
        assertEquals(1, summary.sickDays)
        assertEquals(1, summary.casualLeaveDays)
        assertEquals(1, summary.vacationDays)
        assertEquals(1, summary.saturdayWithNightDays)
        assertEquals(1, summary.overnightDays)
        assertEquals(50.5, summary.overtimeHoursTotal, 0.05) // 3 + 22 + 25.5
        assertEquals(170.0, summary.totalMealsAmount, 0.01) // 1 night meal + 1 Sat+Night meal + 0 overnight meal
    }

    @Test
    fun test18_perEmployeeSalaryAndAllowances_isolatedCalculations() {
        val profileEmp1 = sampleProfile(employeeId = 1L, basic = 8000.0, insurance = 1000.0).copy(
            fixedAllowances = 600.0,
            mealAllowance = 400.0
        )
        val profileEmp2 = sampleProfile(employeeId = 2L, basic = 16000.0, insurance = 1800.0).copy(
            fixedAllowances = 2000.0,
            workAllowance = 1000.0
        )

        val items = listOf(
            SalaryItemEntity(id = 1, employeeId = 0L, name = "بدل موحد للجميع", amount = 500.0),
            SalaryItemEntity(id = 2, employeeId = 1L, name = "حافز خط ١", amount = 300.0),
            SalaryItemEntity(id = 3, employeeId = 2L, name = "بدل إشراف", amount = 1200.0)
        )

        val recordsEmp1 = listOf(AttendanceRecord(employeeId = 1L, date = "2026-08-03", status = "O"))
        val recordsEmp2 = listOf(AttendanceRecord(employeeId = 2L, date = "2026-08-03", status = "O"))

        val res1 = PayrollCalculator.calculateMonthlyPayroll("2026-08", profileEmp1, recordsEmp1, customItems = items)
        val res2 = PayrollCalculator.calculateMonthlyPayroll("2026-08", profileEmp2, recordsEmp2, customItems = items)

        // Employee 1 hourly = 8000 / 240 = 33.33, gross excludes Employee 2's 1200 item
        assertEquals(33.3333, res1.hourlyRate, 0.01)
        // 8000 + (600 + 400) + (500 + 300) + nightShiftPay(146.67) + meal(85) = 10031.67
        assertEquals(10031.67, res1.grossSalary, 0.2)

        // Employee 2 hourly = 16000 / 240 = 66.67, gross excludes Employee 1's 300 item
        assertEquals(66.6667, res2.hourlyRate, 0.01)
        // 16000 + (2000 + 1000) + (500 + 1200) + nightShiftPay(293.33) + meal(85) = 21078.33
        assertEquals(21078.33, res2.grossSalary, 0.2)
        assertTrue(res2.netSalary > res1.netSalary)
    }

    @Test
    fun test19_snapshotKeyPerEmployeeIsolation() {
        val snap1 = MonthlySalarySnapshot.fromProfile("2026-08", sampleProfile(employeeId = 1L, basic = 8000.0), employeeId = 1L)
        val snap2 = MonthlySalarySnapshot.fromProfile("2026-08", sampleProfile(employeeId = 2L, basic = 14000.0), employeeId = 2L)

        assertEquals("1_2026-08", snap1.snapshotKey)
        assertEquals("2_2026-08", snap2.snapshotKey)
        assertEquals(8000.0, snap1.basicSalary, 0.01)
        assertEquals(14000.0, snap2.basicSalary, 0.01)
    }

    @Test
    fun test20_backupDataV3SerializationRoundTrip() {
        val moshi = Moshi.Builder().add(KotlinJsonAdapterFactory()).build()
        val adapter = moshi.adapter(BackupData::class.java)

        val backup = BackupData(
            version = 3,
            backupDate = "2026-08-01_12-00-00",
            employeesCount = 2,
            recordsCount = 1,
            employees = listOf(
                Employee(id = 1, code = "E1", name = "أحمد", department = "إنتاج", jobTitle = "فني", baseSalary = 8000.0),
                Employee(id = 2, code = "E2", name = "محمود", department = "صيانة", jobTitle = "مهندس", baseSalary = 15000.0)
            ),
            records = listOf(AttendanceRecord(id = 1, employeeId = 1, date = "2026-08-01", status = "1")),
            salaryProfiles = listOf(
                sampleProfile(employeeId = 0L, basic = 7000.0),
                sampleProfile(employeeId = 1L, basic = 8000.0),
                sampleProfile(employeeId = 2L, basic = 15000.0)
            ),
            holidays = listOf(Holiday(date = "2026-07-23", name = "عيد الثورة")),
            symbols = AttendanceSymbolItem.DEFAULT_SYMBOLS
        )

        val json = adapter.toJson(backup)
        val decoded = adapter.fromJson(json)
        assertNotNull(decoded)
        assertEquals(3, decoded!!.version)
        assertEquals(3, decoded.salaryProfiles.size)
        assertEquals(15000.0, decoded.salaryProfiles.find { it.employeeId == 2L }!!.basicSalary, 0.01)
        assertEquals(1, decoded.holidays.size)
        assertEquals(AttendanceSymbolItem.DEFAULT_SYMBOLS.size, decoded.symbols.size)
    }

    @Test
    fun test21_cloudAuthCryptoAndAdminCode1001Guard() {
        assertEquals("1001", CloudAuthCrypto.ADMIN_CODE)
        assertTrue(CloudAuthCrypto.isValidAdminPassword("6792"))
        assertFalse(CloudAuthCrypto.isValidAdminPassword("1234"))
        assertFalse(CloudAuthCrypto.isValidAdminPassword("441"))
        assertEquals("1001", CloudAuthCrypto.salaryScopeCodeForEmployee("1001"))
        assertEquals("441", CloudAuthCrypto.salaryScopeCodeForEmployee("441"))
        assertEquals("6792", CloudAuthCrypto.salaryScopeCodeForEmployee("6792"))
        assertFalse(CloudAuthCrypto.isValidEmployeeCodeFormat("1001"))
        assertFalse(CloudAuthCrypto.isValidEmployeeCodeFormat(" 1001 "))
        assertTrue(CloudAuthCrypto.isValidEmployeeCodeFormat("441"))
        assertTrue(CloudAuthCrypto.isValidEmployeeCodeFormat(" 441 "))
        assertTrue(CloudAuthCrypto.isValidEmployeeCodeFormat("6792"))
        assertFalse(CloudAuthCrypto.isValidEmployeeCodeFormat(""))
        assertFalse(CloudAuthCrypto.isValidEmployeeCodeFormat("EMP/1"))
        assertTrue(CloudAuthCrypto.isValidEmployeeCodeFormat("EMP_101"))
        assertEquals("EMP-101", CloudAuthCrypto.normalizeEmployeeCode(" emp-101 "))

        val hash1 = CloudAuthCrypto.sha256Password("emp101", "secret123")
        val hash1Again = CloudAuthCrypto.sha256Password("EMP101", "secret123")
        val hashDifferentCode = CloudAuthCrypto.sha256Password("emp102", "secret123")

        assertEquals(64, hash1.length)
        assertEquals(hash1, hash1Again)
        assertNotEquals(hash1, hashDifferentCode)
    }

    @Test
    fun test22_appIconPresetsUniqueAliases() {
        val presets = com.example.ui.settings.AppIconPreset.entries
        assertEquals(6, presets.size)
        assertEquals(6, presets.map { it.key }.toSet().size)
        assertEquals(6, presets.map { it.aliasClassName }.toSet().size)
        assertEquals(com.example.ui.settings.AppIconPreset.DEFAULT, com.example.ui.settings.AppIconPreset.fromKey("UNKNOWN"))
        assertEquals(com.example.ui.settings.AppIconPreset.GOLD, com.example.ui.settings.AppIconPreset.fromKey("GOLD"))
    }

    @Test
    fun test23_driveBackupErrorFormatting() {
        val err401 = com.example.data.export.DriveHttpException(401, "Unauthorized")
        val err403 = com.example.data.export.DriveHttpException(403, "Forbidden")
        assertTrue(com.example.data.export.GoogleDriveBackupHelper.formatDriveError(err401).contains("صلاحية"))
        assertTrue(com.example.data.export.GoogleDriveBackupHelper.formatDriveError(err403).contains("403"))
    }

    @Test
    fun test24_salaryBasicUpdateAffectsDailyHourlyPresentAndAbsentMetrics() {
        val records = listOf(
            AttendanceRecord(employeeId = 1L, date = "2026-08-02", status = "1"), // Present
            AttendanceRecord(employeeId = 1L, date = "2026-08-03", status = "O"), // Present + Night shift
            AttendanceRecord(employeeId = 1L, date = "2026-08-04", status = "0")  // Absent
        )
        val percentItem = SalaryItemEntity(
            id = 10L,
            employeeId = 1L,
            name = "حافز نسبة",
            amount = 10.0, // 10% of basic
            category = "BONUS",
            calculationMethod = "PERCENT_OF_BASIC"
        )
        val perDayItem = SalaryItemEntity(
            id = 11L,
            employeeId = 1L,
            name = "بدل حضور يومي",
            amount = 50.0,
            category = "EARNING",
            calculationMethod = "PER_ATTENDED_DAY"
        )

        val lowRes = PayrollCalculator.calculateMonthlyPayroll(
            month = "2026-08",
            profile = sampleProfile(employeeId = 1L, basic = 6000.0),
            records = records,
            customItems = listOf(percentItem, perDayItem)
        )
        val highRes = PayrollCalculator.calculateMonthlyPayroll(
            month = "2026-08",
            profile = sampleProfile(employeeId = 1L, basic = 9000.0),
            records = records,
            customItems = listOf(percentItem, perDayItem)
        )

        assertEquals(25.0, lowRes.hourlyRate, 0.01) // 6000 / 240
        assertEquals(37.5, highRes.hourlyRate, 0.01) // 9000 / 240
        assertEquals(200.0, lowRes.basicSalary / 30.0, 0.01)
        assertEquals(300.0, highRes.basicSalary / 30.0, 0.01)
        assertEquals(1, highRes.absentDays)
        assertEquals(2, highRes.actualWorkingDays) // 08-02 + 08-03
        assertEquals(600.0, lowRes.bonusesTotal, 0.01) // 10% of 6000
        assertEquals(900.0, highRes.bonusesTotal, 0.01) // 10% of 9000
        assertEquals(165.0, highRes.nightShiftPay, 0.05) // 4.40 * 37.5
        assertEquals(250.0, highRes.totalOvertimePayIncludingMeals, 0.05) // 165 + 85
        assertTrue(highRes.netSalary > lowRes.netSalary)
    }

    @Test
    fun test25_absentDaysDeductDailyBaseRate_andReduceTaxAndNetSalary() {
        val profile = sampleProfile(basic = 9000.0, insurance = 0.0)
        // dailyBaseRate = 9000 / 30 = 300.0
        val cleanRes = PayrollCalculator.calculateMonthlyPayroll("2026-08", profile, emptyList())
        val absentRes = PayrollCalculator.calculateMonthlyPayroll(
            month = "2026-08",
            profile = profile,
            records = listOf(
                AttendanceRecord(employeeId = 1L, date = "2026-08-03", status = "0"),
                AttendanceRecord(employeeId = 1L, date = "2026-08-04", status = "0")
            )
        )

        assertEquals(2, absentRes.absentDays)
        assertEquals(300.0, absentRes.dailyBaseRate, 0.01)
        assertEquals(600.0, absentRes.absenceDeduction, 0.01)
        assertTrue(absentRes.monthlyTax <= cleanRes.monthlyTax)
        assertTrue(absentRes.totalDeductions > cleanRes.totalDeductions)
        assertTrue(absentRes.netSalary < cleanRes.netSalary)
    }

    @Test
    fun test26_lateMinutesDeductHourlyProportion_andReduceNetSalary() {
        val profile = sampleProfile(basic = 6000.0, insurance = 0.0)
        // hourlyRate = 6000 / 240 = 25.0 -> 120 mins = 2h -> 50.0 EGP deduction
        val cleanRes = PayrollCalculator.calculateMonthlyPayroll("2026-08", profile, emptyList())
        val lateRes = PayrollCalculator.calculateMonthlyPayroll(
            month = "2026-08",
            profile = profile,
            records = listOf(
                AttendanceRecord(employeeId = 1L, date = "2026-08-03", status = "L", delayMinutes = 90),
                AttendanceRecord(employeeId = 1L, date = "2026-08-04", status = "L", delayMinutes = 30)
            )
        )

        assertEquals(2, lateRes.lateDays)
        assertEquals(120, lateRes.lateMinutesTotal)
        assertEquals(50.0, lateRes.lateDeduction, 0.01)
        assertTrue(lateRes.netSalary < cleanRes.netSalary)
    }

    @Test
    fun test27_paidLeavesAndRest_doNotDeductNetSalary() {
        val profile = sampleProfile(basic = 9000.0, insurance = 1000.0)
        val cleanRes = PayrollCalculator.calculateMonthlyPayroll("2026-08", profile, emptyList())
        val leaveRes = PayrollCalculator.calculateMonthlyPayroll(
            month = "2026-08",
            profile = profile,
            records = listOf(
                AttendanceRecord(employeeId = 1L, date = "2026-08-03", status = "V"),
                AttendanceRecord(employeeId = 1L, date = "2026-08-04", status = "C"),
                AttendanceRecord(employeeId = 1L, date = "2026-08-06", status = "FH"),
                AttendanceRecord(employeeId = 1L, date = "2026-08-07", status = "OFF")
            )
        )

        assertEquals(0, leaveRes.absentDays)
        assertEquals(0.0, leaveRes.absenceDeduction, 0.01)
        assertEquals(0.0, leaveRes.lateDeduction, 0.01)
        assertEquals(0.0, leaveRes.sickDeduction, 0.01)
        assertEquals(cleanRes.netSalary, leaveRes.netSalary, 0.01)
    }

    @Test
    fun test28_unfinalizedSnapshotDoesNotOverrideUpdatedProfile_whileFinalizedDoes() {
        val oldProfile = sampleProfile(basic = 6000.0, insurance = 500.0)
        val newProfile = sampleProfile(basic = 10000.0, insurance = 1000.0)

        val unfinalizedSnap = MonthlySalarySnapshot.fromProfile("2026-08", oldProfile).copy(isFinalized = false)
        val liveRes = PayrollCalculator.calculateMonthlyPayroll(
            month = "2026-08",
            profile = newProfile,
            records = emptyList(),
            snapshot = unfinalizedSnap
        )
        assertEquals(10000.0, liveRes.basicSalary, 0.01)
        assertFalse(liveRes.isSnapshotFinalized)

        val finalizedSnap = unfinalizedSnap.copy(isFinalized = true)
        val frozenRes = PayrollCalculator.calculateMonthlyPayroll(
            month = "2026-08",
            profile = newProfile,
            records = emptyList(),
            snapshot = finalizedSnap
        )
        assertEquals(6000.0, frozenRes.basicSalary, 0.01)
        assertTrue(frozenRes.isSnapshotFinalized)
    }

    @Test
    fun test29_parseTimeMinutes_preventsFalseNightShiftForUnpaddedTime() {
        assertEquals(540, AttendanceRepository.parseTimeMinutes("9:00"))
        assertEquals(1020, AttendanceRepository.parseTimeMinutes("17:00"))
        assertEquals(1050, AttendanceRepository.parseTimeMinutes("17:30"))

        val earlyUnpadded = AttendanceRepository.applyAutoOvertimeAndNightShift(
            record = AttendanceRecord(employeeId = 1L, date = "2026-08-03", status = "1", checkOutTime = "9:00"),
            weeklyRestDays = setOf(Calendar.FRIDAY, Calendar.SATURDAY),
            holidays = emptyList(),
            standardCheckOutTime = "17:00"
        )
        assertFalse(earlyUnpadded.hasNightShift)

        val lateCheckout = AttendanceRepository.applyAutoOvertimeAndNightShift(
            record = AttendanceRecord(employeeId = 1L, date = "2026-08-03", status = "1", checkOutTime = "17:30"),
            weeklyRestDays = setOf(Calendar.FRIDAY, Calendar.SATURDAY),
            holidays = emptyList(),
            standardCheckOutTime = "17:00"
        )
        assertTrue(lateCheckout.hasNightShift)
    }

    @Test
    fun test30_halfDaySymbol_deductsMissedHoursAutomatically_andReducesTaxAndNetSalary() {
        assertEquals(
            AttendanceSymbolItem.CAT_HALF_DAY,
            AttendanceSymbolItem.resolveCategoryForCode("HD", AttendanceSymbolItem.DEFAULT_SYMBOLS)
        )

        val profile = sampleProfile(basic = 6000.0, insurance = 0.0)
        // hourlyRate = 6000 / 240 = 25.0 EGP/hr; standard daily = 8h (480 min)
        val cleanRes = PayrollCalculator.calculateMonthlyPayroll(
            month = "2026-08",
            profile = profile,
            records = emptyList()
        )

        // Half day 08:00 -> 12:00 (4h worked -> 4h = 240m missed -> 100.0 EGP)
        val halfDayRec = AttendanceRecord(
            employeeId = 1L,
            date = "2026-08-03",
            status = "HD",
            checkInTime = "08:00",
            checkOutTime = "12:00"
        )
        val halfRes = PayrollCalculator.calculateMonthlyPayroll(
            month = "2026-08",
            profile = profile,
            records = listOf(halfDayRec)
        )
        assertEquals(1, halfRes.halfDays)
        assertEquals(240, halfRes.halfDayMissedMinutesTotal)
        assertEquals(100.0, halfRes.halfDayDeduction, 0.01)
        assertTrue(halfRes.netSalary < cleanRes.netSalary)

        // Worked 08:00 -> 15:00 (7h worked -> 1h = 60m missed -> 25.0 EGP)
        val shortDayRec = AttendanceRecord(
            employeeId = 1L,
            date = "2026-08-04",
            status = "HD",
            checkInTime = "08:00",
            checkOutTime = "15:00"
        )
        val shortRes = PayrollCalculator.calculateMonthlyPayroll(
            month = "2026-08",
            profile = profile,
            records = listOf(shortDayRec)
        )
        assertEquals(1, shortRes.halfDays)
        assertEquals(60, shortRes.halfDayMissedMinutesTotal)
        assertEquals(25.0, shortRes.halfDayDeduction, 0.01)
        assertTrue(shortRes.netSalary < cleanRes.netSalary)

        // HD on a Saturday (2026-08-01) must NOT trigger 16h Saturday overtime or meals
        val saturdayHd = AttendanceRepository.applyAutoOvertimeAndNightShift(
            record = AttendanceRecord(
                employeeId = 1L,
                date = "2026-08-01",
                status = "HD",
                checkInTime = "08:00",
                checkOutTime = "12:00",
                isSaturdayWork = true,
                isHoliday = true
            ),
            weeklyRestDays = setOf(Calendar.FRIDAY, Calendar.SATURDAY),
            holidays = emptyList(),
            standardCheckOutTime = "17:00"
        )
        val satHdRes = PayrollCalculator.calculateMonthlyPayroll(
            month = "2026-08",
            profile = profile,
            records = listOf(saturdayHd),
            weeklyRestDays = setOf(Calendar.FRIDAY, Calendar.SATURDAY)
        )
        assertEquals(0, satHdRes.saturdayCount)
        assertEquals(0.0, satHdRes.saturdayHours, 0.01)
        assertEquals(0, satHdRes.overtimeMealsCount)
        assertEquals(100.0, satHdRes.halfDayDeduction, 0.01)
    }

    @Test
    fun test31_lateSymbol_autoCalculatesFromArrivalAndDepartureTimes() {
        val profile = sampleProfile(basic = 6000.0, insurance = 0.0)
        // Standard 08:00 - 17:00; arrived 09:30 (90m late), left 16:30 (30m early) => 120m = 50.0 EGP
        val lateRec = AttendanceRecord(
            employeeId = 1L,
            date = "2026-08-05",
            status = "L",
            checkInTime = "09:30",
            checkOutTime = "16:30",
            delayMinutes = 0
        )
        val res = PayrollCalculator.calculateMonthlyPayroll(
            month = "2026-08",
            profile = profile,
            records = listOf(lateRec),
            standardCheckInTime = "08:00",
            standardCheckOutTime = "17:00"
        )
        assertEquals(1, res.lateDays)
        assertEquals(120, res.lateMinutesTotal)
        assertEquals(50.0, res.lateDeduction, 0.01)

        // Single-side lateness helper: 08:45 - 17:00 => 45 minutes
        assertEquals(
            45,
            AttendanceRepository.calculateLateMissedMinutes(
                checkInTime = "08:45",
                checkOutTime = "17:00",
                standardCheckInTime = "08:00",
                standardCheckOutTime = "17:00"
            )
        )

        // Manual delayMinutes > 0 override still takes precedence
        val manualLateRec = lateRec.copy(delayMinutes = 90)
        val manualRes = PayrollCalculator.calculateMonthlyPayroll(
            month = "2026-08",
            profile = profile,
            records = listOf(manualLateRec),
            standardCheckInTime = "08:00",
            standardCheckOutTime = "17:00"
        )
        assertEquals(90, manualRes.lateMinutesTotal)
        assertEquals(37.5, manualRes.lateDeduction, 0.01)
    }

    @Test
    fun test32_sickLeaveDeducts75PercentOfBasicDailySalaryOnly() {
        // Basic 6000 => daily base 200 EGP => 1 sick day deducts 150 EGP; allowances & overtime unaffected
        val profile = sampleProfile(basic = 6000.0, insurance = 0.0).copy(
            fixedAllowances = 1500.0,
            workAllowance = 500.0
        )
        val sickRes = PayrollCalculator.calculateMonthlyPayroll(
            month = "2026-08",
            profile = profile,
            records = listOf(
                AttendanceRecord(employeeId = 1L, date = "2026-08-05", status = "S"),
                AttendanceRecord(employeeId = 1L, date = "2026-08-06", status = "S")
            )
        )
        assertEquals(2, sickRes.sickDays)
        assertEquals(200.0, sickRes.dailyBaseRate, 0.01)
        assertEquals(300.0, sickRes.sickDeduction, 0.01)
        assertEquals(8000.0, sickRes.grossSalary, 0.01)
        assertTrue(sickRes.totalDeductions >= 300.0)
    }

    @Test
    fun test33_leaveBalances_defaultsFactoryDeductionAndAdjustments() {
        val leaves = listOf(
            LocalLeaveRecordEntity(
                id = "L1", employeeCode = "101", employeeName = "Ahmed",
                leaveType = LeaveCalculator.TYPE_ANNUAL, startDate = "2026-03-01", endDate = "2026-03-03",
                daysCount = 3, status = LeaveCalculator.STATUS_APPROVED
            ),
            LocalLeaveRecordEntity(
                id = "L2", employeeCode = "101", employeeName = "Ahmed",
                leaveType = LeaveCalculator.TYPE_FACTORY, startDate = "2026-04-12", endDate = "2026-04-13",
                daysCount = 2, status = LeaveCalculator.STATUS_APPROVED
            ),
            LocalLeaveRecordEntity(
                id = "L3", employeeCode = "101", employeeName = "Ahmed",
                leaveType = LeaveCalculator.TYPE_CASUAL, startDate = "2026-05-05", endDate = "2026-05-05",
                daysCount = 1, status = LeaveCalculator.STATUS_APPROVED
            ),
            LocalLeaveRecordEntity(
                id = "L4", employeeCode = "101", employeeName = "Ahmed",
                leaveType = LeaveCalculator.TYPE_SICK, startDate = "2026-06-01", endDate = "2026-06-02",
                daysCount = 2, status = LeaveCalculator.STATUS_APPROVED
            )
        )
        val adjustments = listOf(
            LeaveAdjustmentEntity(
                id = "A1", employeeCode = "101", year = 2026,
                leaveType = LeaveCalculator.TYPE_ANNUAL, deltaDays = 4.0,
                reason = "رصيد مرحل", adjustmentDate = "2026-01-05", adminName = "Admin"
            )
        )

        val bal = LeaveCalculator.calculateEmployeeYearBalance(
            employeeCode = "101",
            employeeName = "Ahmed",
            year = 2026,
            balances = emptyList(),
            adjustments = adjustments,
            leaves = leaves
        )

        assertEquals(21.0, bal.annualQuota, 0.01)
        assertEquals(25.0, bal.annualEffectiveQuota, 0.01)
        assertEquals(7.0, bal.casualQuota, 0.01)
        assertEquals(3, bal.annualUsedDays)
        assertEquals(2, bal.factoryUsedDays)
        assertEquals(5, bal.annualTotalDeducted)
        assertEquals(20.0, bal.annualRemaining, 0.01) // 25 - (3 annual + 2 factory)
        assertEquals(1, bal.casualUsedDays)
        assertEquals(6.0, bal.casualRemaining, 0.01)
        assertEquals(2, bal.sickUsedDays)
        assertEquals(8, bal.totalLeaveDays)
        assertEquals(4, bal.tableRows.size)
    }

    @Test
    fun test34_leaveValidation_blocksOverlapAndNegativeBalanceWithoutOverride() {
        val existing = listOf(
            LocalLeaveRecordEntity(
                id = "EX1", employeeCode = "102", employeeName = "Mona",
                leaveType = LeaveCalculator.TYPE_CASUAL, startDate = "2026-07-01", endDate = "2026-07-06",
                daysCount = 6, status = LeaveCalculator.STATUS_APPROVED
            )
        )

        // Overlap check
        val overlap = LeaveCalculator.validateLeaveAction(
            employeeCode = "102", employeeName = "Mona",
            startDate = "2026-07-05", endDate = "2026-07-08",
            assignedLeaveType = LeaveCalculator.TYPE_UNASSIGNED,
            existingLeaves = existing,
            balances = emptyList(),
            adjustments = emptyList()
        )
        assertFalse(overlap.valid)
        assertEquals(listOf("2026-07-05", "2026-07-06"), overlap.overlappingDates)

        // Negative balance check: 6 of 7 casual used (ignoring rest days for raw quota limit check), requesting 2 more (exceeds by 1)
        val blockedNeg = LeaveCalculator.validateLeaveAction(
            employeeCode = "102", employeeName = "Mona",
            startDate = "2026-08-01", endDate = "2026-08-02",
            assignedLeaveType = LeaveCalculator.TYPE_CASUAL,
            existingLeaves = existing,
            balances = emptyList(),
            adjustments = emptyList(),
            allowExceptionOverride = false,
            weeklyRestDays = emptySet()
        )
        assertFalse(blockedNeg.valid)
        assertTrue(blockedNeg.requiresExceptionOverride)
        assertEquals(1.0, blockedNeg.insufficientCasualBy, 0.01)

        // With Admin Exceptional Override enabled
        val allowedNeg = LeaveCalculator.validateLeaveAction(
            employeeCode = "102", employeeName = "Mona",
            startDate = "2026-08-01", endDate = "2026-08-02",
            assignedLeaveType = LeaveCalculator.TYPE_CASUAL,
            existingLeaves = existing,
            balances = emptyList(),
            adjustments = emptyList(),
            allowExceptionOverride = true,
            weeklyRestDays = emptySet()
        )
        assertTrue(allowedNeg.valid)
    }

    @Test
    fun test35_leaveDeduplication_preventsDoubleDeductionWhenSyncedToAttendance() {
        val leave = LocalLeaveRecordEntity(
            id = "DUP1", employeeCode = "103", employeeName = "Omar",
            leaveType = LeaveCalculator.TYPE_ANNUAL, startDate = "2026-08-10", endDate = "2026-08-11",
            daysCount = 2, status = LeaveCalculator.STATUS_APPROVED
        )
        // Same dates also synced into AttendanceRecords as status="V"
        val att = listOf(
            AttendanceRecord(employeeId = 5L, date = "2026-08-10", status = "V"),
            AttendanceRecord(employeeId = 5L, date = "2026-08-11", status = "V")
        )
        val bal = LeaveCalculator.calculateEmployeeYearBalance(
            employeeCode = "103",
            employeeName = "Omar",
            year = 2026,
            balances = emptyList(),
            adjustments = emptyList(),
            leaves = listOf(leave),
            attendanceRecords = att
        )
        assertEquals(2, bal.annualUsedDays)
        assertEquals(19.0, bal.annualRemaining, 0.01)
    }

    @Test
    fun test36_leaveReportMonthlyAndAnnual_andMultiYearSplit() {
        val emp = Employee(id = 10L, code = "201", name = "Hany", department = "IT", jobTitle = "Dev", baseSalary = 6000.0)
        val leaves = listOf(
            LocalLeaveRecordEntity(
                id = "R1", employeeCode = "201", employeeName = "Hany",
                leaveType = LeaveCalculator.TYPE_SICK, startDate = "2026-08-02", endDate = "2026-08-03",
                daysCount = 2, status = LeaveCalculator.STATUS_APPROVED
            ),
            LocalLeaveRecordEntity(
                id = "R2", employeeCode = "201", employeeName = "Hany",
                leaveType = LeaveCalculator.TYPE_ANNUAL, startDate = "2026-12-30", endDate = "2027-01-02",
                daysCount = 4, status = LeaveCalculator.STATUS_APPROVED
            )
        )
        val monthly = LeaveCalculator.buildLeaveReport(
            periodLabel = "2026-08",
            employees = listOf(emp),
            leaves = leaves,
            attendanceRecords = emptyList(),
            balances = listOf(LeaveBalanceEntity("201_2026", "201", 2026, annualQuota = 25.0, casualQuota = 7.0)),
            adjustments = emptyList(),
            salaryProfiles = emptyList()
        )
        assertEquals(2, monthly.totalSickDays)
        assertEquals(300.0, monthly.totalSickSalaryDeduction, 0.01) // 2 * (6000/30) * 0.75

        val annual2026 = LeaveCalculator.buildLeaveReport(
            periodLabel = "2026",
            employees = listOf(emp),
            leaves = leaves,
            attendanceRecords = emptyList(),
            balances = listOf(LeaveBalanceEntity("201_2026", "201", 2026, annualQuota = 25.0, casualQuota = 7.0)),
            adjustments = emptyList(),
            salaryProfiles = emptyList()
        )
        assertEquals(2, annual2026.totalAnnualDays) // Dec 30 & Dec 31 in 2026
        assertEquals(2, annual2026.totalSickDays)
        assertEquals(4, annual2026.totalAllLeaveDays)
        assertEquals(23.0, annual2026.totalAnnualRemaining, 0.01)
    }

    @Test
    fun test37_groupConsecutiveDates_splitsNonContiguousDaysAndMergesContiguous() {
        val grouped = LeaveCalculator.groupConsecutiveDates(
            listOf("2026-11-12", "2026-11-05", "2026-11-06", "2026-11-07", "2026-11-10")
        )
        assertEquals(
            listOf(
                "2026-11-05" to "2026-11-07",
                "2026-11-10" to "2026-11-10",
                "2026-11-12" to "2026-11-12"
            ),
            grouped
        )
        assertTrue(LeaveCalculator.groupConsecutiveDates(emptyList()).isEmpty())
    }

    @Test
    fun test38_cloudLeaveRequestToLocalLeaveRecord_preservesAttachmentImageBase64() {
        val sampleBase64 = "/9j/4AAQSkZJRgABAQAAAQABAAD"
        val cloud = CloudLeaveRequest(
            id = "REQ_IMG_1",
            employeeCode = "105",
            employeeName = "Nadia",
            startDate = "2026-11-15",
            endDate = "2026-11-16",
            daysCount = 2,
            leaveType = LeaveCalculator.TYPE_UNASSIGNED,
            reason = "Medical report",
            attachmentImageBase64 = sampleBase64,
            status = LeaveCalculator.STATUS_PENDING
        )
        val local = cloud.toLocalLeaveRecord()
        assertEquals(sampleBase64, local.attachmentImageBase64)
        assertEquals("105", local.employeeCode)
        assertEquals(2, local.daysCount)
    }

    @Test
    fun test39_buildLeaveTypeBalanceCards_countsOnlyApprovedLeaves_andIncludesCustomLeaveSymbols() {
        val customSymbol = AttendanceSymbolItem(
            code = "TR",
            titleAr = "إجازة تدريب",
            titleEn = "Training Leave",
            descriptionAr = "تدريب سنوي",
            colorHex = "#0EA5E9",
            isSystem = false,
            sortOrder = 30,
            category = AttendanceSymbolItem.CAT_LEAVE_ANNUAL
        )
        val symbols = AttendanceSymbolItem.DEFAULT_SYMBOLS + customSymbol

        val leaves = listOf(
            // Approved Annual (2 days) -> counts in Annual + 1 approved request
            LocalLeaveRecordEntity(
                id = "L1", employeeCode = "301", employeeName = "Sara",
                leaveType = LeaveCalculator.TYPE_ANNUAL, startDate = "2026-03-01", endDate = "2026-03-02",
                daysCount = 2, status = LeaveCalculator.STATUS_APPROVED
            ),
            // Pending, Rejected, Cancelled -> MUST NOT be deducted or counted as approved
            LocalLeaveRecordEntity(
                id = "L2", employeeCode = "301", employeeName = "Sara",
                leaveType = LeaveCalculator.TYPE_ANNUAL, startDate = "2026-03-05", endDate = "2026-03-07",
                daysCount = 3, status = LeaveCalculator.STATUS_PENDING
            ),
            LocalLeaveRecordEntity(
                id = "L3", employeeCode = "301", employeeName = "Sara",
                leaveType = LeaveCalculator.TYPE_CASUAL, startDate = "2026-03-10", endDate = "2026-03-11",
                daysCount = 2, status = LeaveCalculator.STATUS_REJECTED
            ),
            LocalLeaveRecordEntity(
                id = "L4", employeeCode = "301", employeeName = "Sara",
                leaveType = LeaveCalculator.TYPE_CASUAL, startDate = "2026-03-12", endDate = "2026-03-12",
                daysCount = 1, status = LeaveCalculator.STATUS_CANCELLED
            ),
            // Approved Factory (1 day) -> deducts Annual, tracked separately
            LocalLeaveRecordEntity(
                id = "L5", employeeCode = "301", employeeName = "Sara",
                leaveType = LeaveCalculator.TYPE_FACTORY, startDate = "2026-04-01", endDate = "2026-04-01",
                daysCount = 1, status = LeaveCalculator.STATUS_APPROVED
            ),
            // Approved Sick (2 working days: Mon & Tue) -> no quota deduction
            LocalLeaveRecordEntity(
                id = "L6", employeeCode = "301", employeeName = "Sara",
                leaveType = LeaveCalculator.TYPE_SICK, startDate = "2026-05-04", endDate = "2026-05-05",
                daysCount = 2, status = LeaveCalculator.STATUS_APPROVED
            ),
            // Approved Casual (1 day)
            LocalLeaveRecordEntity(
                id = "L7", employeeCode = "301", employeeName = "Sara",
                leaveType = LeaveCalculator.TYPE_CASUAL, startDate = "2026-06-04", endDate = "2026-06-04",
                daysCount = 1, status = LeaveCalculator.STATUS_APPROVED
            ),
            // Approved Custom leave symbol TR (2 days)
            LocalLeaveRecordEntity(
                id = "L8", employeeCode = "301", employeeName = "Sara",
                leaveType = "TR", startDate = "2026-07-01", endDate = "2026-07-02",
                daysCount = 2, status = LeaveCalculator.STATUS_APPROVED
            )
        )

        val balances = listOf(
            LeaveBalanceEntity("301_2026", "301", 2026, annualQuota = 22.0, casualQuota = 6.0)
        )
        val adjustments = listOf(
            LeaveAdjustmentEntity(
                id = "ADJ1", employeeCode = "301", year = 2026,
                leaveType = LeaveCalculator.TYPE_ANNUAL, deltaDays = 2.0,
                reason = "Carry over", adjustmentDate = "2026-01-05", adminName = "Admin"
            )
        )

        val summary = LeaveCalculator.calculateEmployeeYearBalance(
            employeeCode = "301",
            employeeName = "Sara",
            year = 2026,
            balances = balances,
            adjustments = adjustments,
            leaves = leaves,
            attendanceRecords = emptyList(),
            symbols = symbols
        )
        // Effective Annual = 22 + 2 = 24; used: V(2) + TR(2) = 4, FH = 1 -> annualTotalDeducted = 5, remaining = 19
        assertEquals(24.0, summary.annualEffectiveQuota, 0.01)
        assertEquals(19.0, summary.annualRemaining, 0.01)
        assertEquals(1, summary.casualUsedDays)
        assertEquals(5.0, summary.casualRemaining, 0.01)
        assertEquals(2, summary.sickUsedDays)

        val cards = LeaveCalculator.buildLeaveTypeBalanceCards(
            employeeCode = "301",
            year = 2026,
            balance = summary,
            leaves = leaves,
            attendanceRecords = emptyList(),
            symbols = symbols
        )

        val annualCard = cards.first { it.typeCode == LeaveCalculator.TYPE_ANNUAL }
        val casualCard = cards.first { it.typeCode == LeaveCalculator.TYPE_CASUAL }
        val sickCard = cards.first { it.typeCode == LeaveCalculator.TYPE_SICK }
        val factoryCard = cards.first { it.typeCode == LeaveCalculator.TYPE_FACTORY }
        val customCard = cards.first { it.typeCode == "TR" }

        assertEquals(1, annualCard.approvedRequestsCount)
        assertEquals("24 يوم", annualCard.entitledTextAr)
        assertEquals("19 يوم", annualCard.remainingTextAr)

        assertEquals(1, casualCard.approvedRequestsCount)
        assertEquals(1, casualCard.usedDays)
        assertEquals("5 يوم", casualCard.remainingTextAr)

        assertEquals(1, sickCard.approvedRequestsCount)
        assertEquals(2, sickCard.usedDays)

        assertEquals(1, factoryCard.approvedRequestsCount)
        assertEquals(1, factoryCard.usedDays)

        assertEquals(1, customCard.approvedRequestsCount)
        assertEquals(2, customCard.usedDays)
        assertEquals("إجازة تدريب", customCard.titleAr)
    }

    @Test
    fun test40_employeePhotoBase64_linkedByIdAndCode_moshiRoundTrip() {
        val emp1 = Employee(id = 11L, code = "801", name = "محمد أحمد", department = "الإنتاج", jobTitle = "فني", photoBase64 = "PHOTO_ONE")
        val emp2 = Employee(id = 12L, code = "802", name = "محمد أحمد", department = "الجودة", jobTitle = "مراقب", photoBase64 = "PHOTO_TWO")
        val byCode = listOf(emp1, emp2).associate { it.code.trim().uppercase() to it.photoBase64 }
        assertEquals("PHOTO_ONE", byCode["801"])
        assertEquals("PHOTO_TWO", byCode["802"])

        val moshi = Moshi.Builder().add(KotlinJsonAdapterFactory()).build()
        val adapter = moshi.adapter(BackupData::class.java)
        val backup = BackupData(
            backupDate = "2026-11-25",
            employeesCount = 2,
            recordsCount = 0,
            employees = listOf(emp1, emp2),
            records = emptyList()
        )
        val json = adapter.toJson(backup)
        val restored = adapter.fromJson(json)
        assertNotNull(restored)
        assertEquals("PHOTO_ONE", restored!!.employees.first { it.id == 11L }.photoBase64)
        assertEquals("PHOTO_TWO", restored.employees.first { it.code == "802" }.photoBase64)
    }

    @Test
    fun test41_shinshinFormHelper_returnToWorkAndMonthYearBoundaries() {
        // Sample case: 2026-12-01 + 5 days -> end 2026-12-05, return 2026-12-06
        val endDate = com.example.data.leaves.ShinshinFormHelper.calculateEndDateFromDuration("2026-12-01", 5)
        assertEquals("2026-12-05", endDate)
        val returnDate = com.example.data.leaves.ShinshinFormHelper.calculateReturnToWorkDate("2026-12-01", 5)
        assertEquals("2026-12-06", returnDate)
        assertEquals("2026-12-06", com.example.data.leaves.ShinshinFormHelper.calculateReturnToWorkFromEndDate(endDate))
        assertEquals(Triple("06", "12", "2026"), com.example.data.leaves.ShinshinFormHelper.splitYmdParts(returnDate))

        // Month & Year rollover: 2026-12-30 + 3 days -> end 2027-01-01, return 2027-01-02
        val rolloverEnd = com.example.data.leaves.ShinshinFormHelper.calculateEndDateFromDuration("2026-12-30", 3)
        assertEquals("2027-01-01", rolloverEnd)
        val rolloverReturn = com.example.data.leaves.ShinshinFormHelper.calculateReturnToWorkDate("2026-12-30", 3)
        assertEquals("2027-01-02", rolloverReturn)
        assertEquals(Triple("02", "01", "2027"), com.example.data.leaves.ShinshinFormHelper.splitYmdParts(rolloverReturn))
        assertEquals("5 أيام", com.example.data.leaves.ShinshinFormHelper.formatDurationArabic(5))
    }

    @Test
    fun test42_shinshinSnapshotBalancesAcrossAllTypes_andCalibrationRoundTrip() {
        val emp = Employee(
            id = 45L,
            code = "1045",
            name = "أحمد محمد علي",
            department = "الإنتاج",
            section = "الوردية أ",
            jobTitle = "فني تشغيل",
            baseSalary = 9000.0
        )

        // 1. Annual (V) Tue..Sat: 5 total days, Fri+Sat rest -> 3 working days deducted (21 -> 18), Casual stays 7
        val snapV = com.example.data.leaves.ShinshinFormHelper.buildSnapshot(
            employee = emp,
            employeeCodeFallback = emp.code,
            employeeNameFallback = emp.name,
            leaveType = LeaveCalculator.TYPE_ANNUAL,
            startDate = "2026-12-01",
            endDate = "2026-12-05",
            requestDate = "2026-11-26",
            replacingEmployeeName = "محمد حسن",
            allLeaves = emptyList(),
            balances = emptyList(),
            adjustments = emptyList(),
            attendanceRecords = emptyList(),
            symbols = AttendanceSymbolItem.DEFAULT_SYMBOLS
        )
        assertEquals("21", snapV.annualBeforeText)
        assertEquals("18", snapV.annualAfterText)
        assertEquals("7", snapV.casualBeforeText)
        assertEquals("7", snapV.casualAfterText)
        assertEquals("2026-12-06", snapV.returnToWorkDate)

        // 2. Casual (C) Thu..Fri: 2 total days, Fri rest -> 1 working day deducted (7 -> 6), Annual stays 21
        val snapC = com.example.data.leaves.ShinshinFormHelper.buildSnapshot(
            employee = emp,
            employeeCodeFallback = emp.code,
            employeeNameFallback = emp.name,
            leaveType = LeaveCalculator.TYPE_CASUAL,
            startDate = "2026-12-10",
            endDate = "2026-12-11",
            requestDate = "2026-11-26",
            allLeaves = emptyList(),
            balances = emptyList(),
            adjustments = emptyList(),
            attendanceRecords = emptyList(),
            symbols = AttendanceSymbolItem.DEFAULT_SYMBOLS
        )
        assertEquals("21", snapC.annualBeforeText)
        assertEquals("21", snapC.annualAfterText)
        assertEquals("7", snapC.casualBeforeText)
        assertEquals("6", snapC.casualAfterText)

        // 3. Sick (S) & Other (OTHER): Neither Annual nor Casual changes
        val snapS = com.example.data.leaves.ShinshinFormHelper.buildSnapshot(
            employee = emp,
            employeeCodeFallback = emp.code,
            employeeNameFallback = emp.name,
            leaveType = LeaveCalculator.TYPE_SICK,
            startDate = "2026-12-12",
            endDate = "2026-12-13",
            requestDate = "2026-11-26",
            allLeaves = emptyList(),
            balances = emptyList(),
            adjustments = emptyList(),
            attendanceRecords = emptyList(),
            symbols = AttendanceSymbolItem.DEFAULT_SYMBOLS
        )
        assertEquals("21", snapS.annualBeforeText)
        assertEquals("21", snapS.annualAfterText)
        assertEquals("7", snapS.casualBeforeText)
        assertEquals("7", snapS.casualAfterText)

        val snapOther = com.example.data.leaves.ShinshinFormHelper.buildSnapshot(
            employee = emp,
            employeeCodeFallback = emp.code,
            employeeNameFallback = emp.name,
            leaveType = LeaveCalculator.TYPE_OTHER,
            startDate = "2026-12-15",
            endDate = "2026-12-16",
            requestDate = "2026-11-26",
            allLeaves = emptyList(),
            balances = emptyList(),
            adjustments = emptyList(),
            attendanceRecords = emptyList(),
            symbols = AttendanceSymbolItem.DEFAULT_SYMBOLS
        )
        assertEquals("21", snapOther.annualBeforeText)
        assertEquals("21", snapOther.annualAfterText)
        assertEquals("7", snapOther.casualBeforeText)
        assertEquals("7", snapOther.casualAfterText)

        // 4. Calibration JSON round-trip
        val defaultCal = com.example.data.model.ShinshinFormCalibration.default()
        val updated = defaultCal.withUpdatedField(defaultCal.empName.copy(x = 0.745f, y = 0.295f, fontSize = 22f))
        val parsed = com.example.data.model.ShinshinFormCalibration.fromJson(updated.toJson())
        assertEquals(0.745f, parsed.empName.x, 0.0001f)
        assertEquals(0.295f, parsed.empName.y, 0.0001f)
        assertEquals(22f, parsed.empName.fontSize, 0.0001f)
    }

    @Test
    fun test43_customLeaveSymbolResolution_forCalendarDisplayAndSync() {
        val customCasual = AttendanceSymbolItem(
            code = "ع",
            titleAr = "عارضة",
            titleEn = "Casual",
            descriptionAr = "Custom casual symbol",
            colorHex = "#3B82F6",
            isSystem = false,
            sortOrder = 99,
            category = AttendanceSymbolItem.CAT_LEAVE_CASUAL
        )
        val customAnnual = AttendanceSymbolItem(
            code = "سن",
            titleAr = "سنوية",
            titleEn = "Annual",
            descriptionAr = "Custom annual symbol",
            colorHex = "#10B981",
            isSystem = false,
            sortOrder = 98,
            category = AttendanceSymbolItem.CAT_LEAVE_ANNUAL
        )
        val symbols = AttendanceSymbolItem.DEFAULT_SYMBOLS + customCasual + customAnnual

        assertEquals("ع", LeaveCalculator.resolveAttendanceStatusForLeaveType(LeaveCalculator.TYPE_CASUAL, symbols))
        assertEquals("سن", LeaveCalculator.resolveAttendanceStatusForLeaveType(LeaveCalculator.TYPE_ANNUAL, symbols))
        assertEquals("S", LeaveCalculator.resolveAttendanceStatusForLeaveType(LeaveCalculator.TYPE_SICK, symbols))
        assertEquals("FH", LeaveCalculator.resolveAttendanceStatusForLeaveType(LeaveCalculator.TYPE_FACTORY, symbols))
        assertEquals(null, LeaveCalculator.resolveAttendanceStatusForLeaveType(LeaveCalculator.TYPE_OTHER, symbols))
        assertEquals(null, LeaveCalculator.resolveAttendanceStatusForLeaveType(LeaveCalculator.TYPE_UNASSIGNED, symbols))

        // Reverse lookup from custom attendance symbol code back to canonical leave type
        assertEquals(LeaveCalculator.TYPE_CASUAL, LeaveCalculator.resolveAttendanceLeaveType("ع", symbols))
        assertEquals(LeaveCalculator.TYPE_ANNUAL, LeaveCalculator.resolveAttendanceLeaveType("سن", symbols))
    }

    @Test
    fun test44_adminNotifications_newPendingLeave_triggersUnreadAndAutoResolvesOnDecision() {
        val pendingReq = CloudLeaveRequest(
            id = "req_1",
            employeeCode = "441",
            employeeName = "سارة علي",
            startDate = "2026-12-10",
            endDate = "2026-12-11",
            daysCount = 2,
            reason = "ظرف عائلي",
            status = LeaveCalculator.STATUS_PENDING
        )
        val firstOutcome = NotificationDiffEngine.evaluateAdminNotifications(
            previousState = NotificationFeedState(),
            scopeKey = "ADMIN:1001",
            leaveRequests = listOf(pendingReq),
            dayComments = emptyList(),
            nowMs = 1_000_000L
        )
        assertEquals(1, firstOutcome.newlyTriggered.size)
        assertEquals(1, firstOutcome.nextState.unreadCount)
        assertTrue(firstOutcome.newlyTriggered.first().titleAr.contains("سارة علي"))
        assertEquals("leaves", firstOutcome.newlyTriggered.first().targetTab)

        // Repeating the same snapshot must NOT duplicate
        val repeatOutcome = NotificationDiffEngine.evaluateAdminNotifications(
            previousState = firstOutcome.nextState,
            scopeKey = "ADMIN:1001",
            leaveRequests = listOf(pendingReq),
            dayComments = emptyList(),
            nowMs = 1_001_000L
        )
        assertEquals(0, repeatOutcome.newlyTriggered.size)
        assertEquals(1, repeatOutcome.nextState.unreadCount)

        // When Admin approves it, notification auto-resolves (read & badge clears)
        val approvedReq = pendingReq.copy(status = LeaveCalculator.STATUS_APPROVED, leaveType = LeaveCalculator.TYPE_CASUAL)
        val resolvedOutcome = NotificationDiffEngine.evaluateAdminNotifications(
            previousState = repeatOutcome.nextState,
            scopeKey = "ADMIN:1001",
            leaveRequests = listOf(approvedReq),
            dayComments = emptyList(),
            nowMs = 1_002_000L
        )
        assertEquals(0, resolvedOutcome.nextState.unreadCount)
        assertTrue(resolvedOutcome.autoResolvedIds.contains("admin_leave_req_1"))
    }

    @Test
    fun test45_employeeNotifications_allAdminChanges_andNoDuplicateAttendanceOnApprovedLeave() {
        val empUid = "emp_uid_441"
        val baseAcc = CloudEmployeeAccount(
            employeeCode = "441",
            employeeName = "سارة علي",
            department = "الإنتاج",
            jobTitle = "مشرف",
            claimedUid = empUid,
            canEditSalary = false
        )
        val initialMonth = CloudEmployeeMonth(
            employeeCode = "441",
            employeeName = "سارة علي",
            month = "2026-12",
            records = listOf(CloudDayRecord(date = "2026-12-01", status = "1"))
        )
        val initialPendingLeave = CloudLeaveRequest(
            id = "req_2",
            employeeCode = "441",
            employeeName = "سارة علي",
            startDate = "2026-12-05",
            endDate = "2026-12-05",
            daysCount = 1,
            status = LeaveCalculator.STATUS_PENDING
        )

        // 1. Baseline initialization on old data (old timestamps -> not surfaced as spurious unread alerts)
        val baselineOutcome = NotificationDiffEngine.evaluateEmployeeNotifications(
            previousState = NotificationFeedState(),
            scopeKey = "EMPLOYEE:441",
            currentUid = empUid,
            symbols = AttendanceSymbolItem.DEFAULT_SYMBOLS,
            account = baseAcc,
            months = listOf(initialMonth),
            policy = CloudCompanyPolicy(companyName = "شركتي"),
            leaveRequests = listOf(initialPendingLeave),
            leaveBalances = emptyList(),
            leaveAdjustments = emptyList(),
            dayComments = emptyList(),
            salaryProfile = null,
            salaryItems = emptyList(),
            salarySnapshots = emptyList(),
            nowMs = 10_000_000L
        )
        assertEquals(0, baselineOutcome.nextState.unreadCount)

        // 2. Admin approves leave (with reply) AND syncs attendance for 2026-12-05, PLUS edits another attendance day & updates announcement & salary
        val approvedLeave = initialPendingLeave.copy(
            status = LeaveCalculator.STATUS_APPROVED,
            leaveType = LeaveCalculator.TYPE_CASUAL,
            adminReply = "تمت الموافقة بالتوفيق",
            reviewedByName = "Admin 1001",
            reviewedAtMs = 10_005_000L
        )
        val updatedMonth = initialMonth.copy(
            records = listOf(
                CloudDayRecord(date = "2026-12-01", status = "1"),
                CloudDayRecord(date = "2026-12-05", status = "C") // covered by leave above
            )
        )
        val step1 = NotificationDiffEngine.evaluateEmployeeNotifications(
            previousState = baselineOutcome.nextState,
            scopeKey = "EMPLOYEE:441",
            currentUid = empUid,
            symbols = AttendanceSymbolItem.DEFAULT_SYMBOLS,
            account = baseAcc.copy(canEditSalary = true),
            months = listOf(updatedMonth),
            policy = CloudCompanyPolicy(companyName = "شركتي", adminAnnouncement = "اجتماع هام غداً"),
            leaveRequests = listOf(approvedLeave),
            leaveBalances = listOf(CloudLeaveBalance(employeeCode = "441", year = 2026, annualQuota = 22.0, casualQuota = 7.0)),
            leaveAdjustments = listOf(CloudLeaveAdjustment(id = "adj1", employeeCode = "441", year = 2026, leaveType = "V", deltaDays = 2.0, reason = "ترحيل", adjustmentDate = "2026-12-02")),
            dayComments = listOf(CloudDayComment(id = "c1", employeeCode = "441", date = "2026-12-01", commentText = "تأخير", adminReply = "تم التعديل", status = "RESOLVED")),
            salaryProfile = CloudSalaryProfile(employeeCode = "441", basicSalary = 9000.0, updatedByUid = "admin_uid"),
            salaryItems = emptyList(),
            salarySnapshots = listOf(CloudSalarySnapshot(employeeCode = "441", month = "2026-12", finalized = true, updatedByUid = "admin_uid")),
            nowMs = 10_006_000L
        )

        val categories = step1.newlyTriggered.map { it.category }.toSet()
        assertTrue(categories.contains("LEAVE"))
        assertTrue(categories.contains("COMMENT"))
        assertTrue(categories.contains("BALANCE"))
        assertTrue(categories.contains("SALARY"))
        assertTrue(categories.contains("POLICY"))
        assertTrue(categories.contains("PROFILE"))
        // Attendance notification for 2026-12-05 is suppressed because leave already explained that exact day
        assertFalse(categories.contains("ATTENDANCE"))

        val leaveNotif = step1.newlyTriggered.first { it.category == "LEAVE" }
        assertTrue(leaveNotif.titleAr.contains("(C)"))
        assertTrue(leaveNotif.bodyAr.contains("تمت الموافقة بالتوفيق"))

        // 3. Own salary edit (updatedByUid == empUid) must NOT notify employee about their own edit, whereas manual attendance change DOES
        val step2 = NotificationDiffEngine.evaluateEmployeeNotifications(
            previousState = step1.nextState,
            scopeKey = "EMPLOYEE:441",
            currentUid = empUid,
            symbols = AttendanceSymbolItem.DEFAULT_SYMBOLS,
            account = baseAcc.copy(canEditSalary = true),
            months = listOf(updatedMonth.copy(records = updatedMonth.records + CloudDayRecord(date = "2026-12-07", status = "O"))),
            policy = CloudCompanyPolicy(companyName = "شركتي", adminAnnouncement = "اجتماع هام غداً"),
            leaveRequests = listOf(approvedLeave),
            leaveBalances = listOf(CloudLeaveBalance(employeeCode = "441", year = 2026, annualQuota = 22.0, casualQuota = 7.0)),
            leaveAdjustments = listOf(CloudLeaveAdjustment(id = "adj1", employeeCode = "441", year = 2026, leaveType = "V", deltaDays = 2.0, reason = "ترحيل", adjustmentDate = "2026-12-02")),
            dayComments = listOf(CloudDayComment(id = "c1", employeeCode = "441", date = "2026-12-01", commentText = "تأخير", adminReply = "تم التعديل", status = "RESOLVED")),
            salaryProfile = CloudSalaryProfile(employeeCode = "441", basicSalary = 9500.0, updatedByUid = empUid),
            salaryItems = emptyList(),
            salarySnapshots = listOf(CloudSalarySnapshot(employeeCode = "441", month = "2026-12", finalized = true, updatedByUid = "admin_uid")),
            nowMs = 10_010_000L
        )
        assertEquals(listOf("ATTENDANCE"), step2.newlyTriggered.map { it.category })
        assertTrue(step2.newlyTriggered.first().bodyAr.contains("2026-12-07"))
    }

    @Test
    fun test46_customAndDeletedLeaveSymbols_strictAdherenceAndLinking() {
        // 1. User deletes C (Casual) and FH (Factory), leaving only Annual ("V") and Sick ("S")
        val withoutCasualOrFactory = AttendanceSymbolItem.DEFAULT_SYMBOLS.filter {
            it.code != "C" && it.code != "FH"
        }
        val balanceWithoutCFH = LeaveCalculator.calculateEmployeeYearBalance(
            employeeCode = "200",
            employeeName = "خالد",
            year = 2026,
            balances = emptyList(),
            adjustments = emptyList(),
            leaves = emptyList(),
            attendanceRecords = emptyList(),
            symbols = withoutCasualOrFactory
        )
        assertEquals(listOf("V", "S"), balanceWithoutCFH.tableRows.map { it.typeCode })
        val cardsWithoutCFH = LeaveCalculator.buildLeaveTypeBalanceCards(
            employeeCode = "200",
            year = 2026,
            balance = balanceWithoutCFH,
            leaves = emptyList(),
            symbols = withoutCasualOrFactory
        )
        assertEquals(listOf("V", "S"), cardsWithoutCFH.map { it.typeCode })

        // 2. User renames leave symbols to custom codes ("ANN", "EMG", "MED", "FAC2")
        val customSymbols = AttendanceSymbolItem.DEFAULT_SYMBOLS.filter {
            it.resolveCategory() !in LeaveCalculator.LEAVE_CATEGORIES
        } + listOf(
            AttendanceSymbolItem(
                code = "ANN",
                titleAr = "سنوية مخصصة",
                descriptionAr = "",
                colorHex = "#0D9488",
                sortOrder = 10,
                titleEn = "Custom Annual",
                category = AttendanceSymbolItem.CAT_LEAVE_ANNUAL
            ),
            AttendanceSymbolItem(
                code = "EMG",
                titleAr = "طارئة مخصصة",
                descriptionAr = "",
                colorHex = "#3B82F6",
                sortOrder = 11,
                titleEn = "Custom Casual",
                category = AttendanceSymbolItem.CAT_LEAVE_CASUAL
            ),
            AttendanceSymbolItem(
                code = "MED",
                titleAr = "طبية مخصصة",
                descriptionAr = "",
                colorHex = "#F59E0B",
                sortOrder = 12,
                titleEn = "Custom Medical",
                category = AttendanceSymbolItem.CAT_LEAVE_SICK
            ),
            AttendanceSymbolItem(
                code = "FAC2",
                titleAr = "توقف خط",
                descriptionAr = "",
                colorHex = "#8B5CF6",
                sortOrder = 13,
                titleEn = "Line Stop",
                category = AttendanceSymbolItem.CAT_LEAVE_FACTORY
            )
        )

        assertEquals("ANN", LeaveCalculator.resolveAttendanceStatusForLeaveType("ANN", customSymbols))
        assertEquals("EMG", LeaveCalculator.resolveAttendanceStatusForLeaveType("EMG", customSymbols))
        assertEquals("ANN", LeaveCalculator.resolveAttendanceStatusForLeaveType("V", customSymbols))
        assertEquals(LeaveCalculator.TYPE_ANNUAL, LeaveCalculator.resolveCanonicalLeaveBucket("ANN", customSymbols))
        assertEquals(LeaveCalculator.TYPE_CASUAL, LeaveCalculator.resolveCanonicalLeaveBucket("EMG", customSymbols))
        assertEquals(LeaveCalculator.TYPE_SICK, LeaveCalculator.resolveCanonicalLeaveBucket("MED", customSymbols))
        assertEquals(LeaveCalculator.TYPE_FACTORY, LeaveCalculator.resolveCanonicalLeaveBucket("FAC2", customSymbols))

        val customLeaves = listOf(
            LocalLeaveRecordEntity(
                id = "CL1", employeeCode = "201", employeeName = "عمر",
                leaveType = "ANN", startDate = "2026-09-01", endDate = "2026-09-03",
                daysCount = 3, status = LeaveCalculator.STATUS_APPROVED
            ),
            LocalLeaveRecordEntity(
                id = "CL2", employeeCode = "201", employeeName = "عمر",
                leaveType = "FAC2", startDate = "2026-09-09", endDate = "2026-09-10",
                daysCount = 2, status = LeaveCalculator.STATUS_APPROVED
            ),
            LocalLeaveRecordEntity(
                id = "CL3", employeeCode = "201", employeeName = "عمر",
                leaveType = "EMG", startDate = "2026-09-15", endDate = "2026-09-15",
                daysCount = 1, status = LeaveCalculator.STATUS_APPROVED
            )
        )
        val customAdj = listOf(
            LeaveAdjustmentEntity(
                id = "CA1", employeeCode = "201", year = 2026,
                leaveType = "EMG", deltaDays = -6.0,
                reason = "تسوية", adjustmentDate = "2026-01-10", adminName = "Admin"
            )
        )

        val customBal = LeaveCalculator.calculateEmployeeYearBalance(
            employeeCode = "201",
            employeeName = "عمر",
            year = 2026,
            balances = emptyList(),
            adjustments = customAdj,
            leaves = customLeaves,
            attendanceRecords = emptyList(),
            symbols = customSymbols
        )
        assertEquals(3, customBal.annualUsedDays)
        assertEquals(2, customBal.factoryUsedDays)
        assertEquals(16.0, customBal.annualRemaining, 0.01) // 21 - (3 + 2)
        assertEquals(0.0, customBal.casualRemaining, 0.01)  // (7 - 6) - 1 = 0
        assertEquals(listOf("ANN", "EMG", "MED", "FAC2"), customBal.tableRows.map { it.typeCode })

        val customCards = LeaveCalculator.buildLeaveTypeBalanceCards(
            employeeCode = "201",
            year = 2026,
            balance = customBal,
            leaves = customLeaves,
            symbols = customSymbols
        )
        assertEquals(listOf("ANN", "EMG", "MED", "FAC2"), customCards.map { it.typeCode })
        assertEquals("سنوية مخصصة", customCards.first().titleAr)

        // Validation blocks another "EMG" day since casualRemaining == 0
        val emgBlocked = LeaveCalculator.validateLeaveAction(
            employeeCode = "201",
            employeeName = "عمر",
            startDate = "2026-09-20",
            endDate = "2026-09-20",
            assignedLeaveType = "EMG",
            existingLeaves = customLeaves,
            balances = emptyList(),
            adjustments = customAdj,
            attendanceRecords = emptyList(),
            symbols = customSymbols,
            allowExceptionOverride = false
        )
        assertFalse(emgBlocked.valid)
        assertTrue(emgBlocked.requiresExceptionOverride)
    }

    @Test
    fun test47_shinshinMandatoryTuesdayToSaturdayExample_excludesFridaySaturday() {
        // Mandatory Example: Tue 2026-12-01 -> Sat 2026-12-05
        // Total duration = 5 days, Fri+Sat = 2 rest days, Official Holidays = 0, Deducted = 3 working days
        val breakdown = LeaveCalculator.computeLeaveDayBreakdown(
            startDate = "2026-12-01",
            endDate = "2026-12-05"
        )
        assertEquals(5, breakdown.totalDays)
        assertEquals(2, breakdown.weekendDays)
        assertEquals(0, breakdown.officialHolidayDays)
        assertEquals(3, breakdown.workingDeductibleDays)
        assertEquals(listOf("2026-12-01", "2026-12-02", "2026-12-03"), breakdown.workingDates)
        assertEquals(listOf("2026-12-04", "2026-12-05"), breakdown.weekendDates)

        val leave = LocalLeaveRecordEntity(
            id = "SHIN_EX1",
            employeeCode = "501",
            employeeName = "طارق",
            leaveType = LeaveCalculator.TYPE_ANNUAL,
            startDate = "2026-12-01",
            endDate = "2026-12-05",
            daysCount = 5,
            deductedDays = 3,
            weekendDaysCount = 2,
            officialHolidayDaysCount = 0,
            status = LeaveCalculator.STATUS_APPROVED
        )
        val bal = LeaveCalculator.calculateEmployeeYearBalance(
            employeeCode = "501",
            employeeName = "طارق",
            year = 2026,
            balances = emptyList(),
            adjustments = emptyList(),
            leaves = listOf(leave)
        )
        assertEquals(5, bal.totalLeaveDays)
        assertEquals(3, bal.annualUsedDays)
        assertEquals(5, bal.annualCalendarDays)
        assertEquals(2, bal.excludedWeekendDays)
        assertEquals(18.0, bal.annualRemaining, 0.01) // 21 - 3 = 18
    }

    @Test
    fun test48_shinshinConfirmedOfficialHolidayExcluded_andExpectedHolidayNotExcluded() {
        // Mandatory Example 2: Sun 2026-10-04 -> Wed 2026-10-07 (Tue Oct 6 confirmed holiday; Sat/Sun/Mon/Tue/Wed no Fri/Sat)
        val confirmedOct6 = Holiday(
            id = 1L,
            date = "2026-10-06",
            endDate = "2026-10-06",
            name = "عيد القوات المسلحة",
            holidayType = Holiday.TYPE_NATIONAL,
            status = Holiday.STATUS_CONFIRMED
        )
        val unconfirmedOct5 = Holiday(
            id = 2L,
            date = "2026-10-05",
            endDate = "2026-10-05",
            name = "عطلة متوقعة غير مؤكدة",
            holidayType = Holiday.TYPE_RELIGIOUS,
            status = Holiday.STATUS_EXPECTED
        )
        val confirmedOnFriday = Holiday(
            id = 3L,
            date = "2026-10-09",
            endDate = "2026-10-09",
            name = "عطلة على يوم جمعة",
            holidayType = Holiday.TYPE_NATIONAL,
            status = Holiday.STATUS_CONFIRMED
        )

        // With 1 confirmed (Oct 6) + 1 unconfirmed (Oct 5) in Sun Oct 4 .. Wed Oct 7:
        // Total = 4, only Oct 6 is excluded -> 3 deducted!
        val b1 = LeaveCalculator.computeLeaveDayBreakdown(
            startDate = "2026-10-04",
            endDate = "2026-10-07",
            holidays = listOf(confirmedOct6, unconfirmedOct5)
        )
        assertEquals(4, b1.totalDays)
        assertEquals(0, b1.weekendDays)
        assertEquals(1, b1.officialHolidayDays)
        assertEquals(3, b1.workingDeductibleDays)

        // Multi-day span Oct 4 (Sun) .. Oct 10 (Sat) with confirmed Fri Oct 9 + confirmed Tue Oct 6:
        // Total = 7, Fri+Sat = 2, confirmed workday holiday Oct 6 = 1 (Oct 9 NOT double-counted!), working = 4
        val b2 = LeaveCalculator.computeLeaveDayBreakdown(
            startDate = "2026-10-04",
            endDate = "2026-10-10",
            holidays = listOf(confirmedOct6, confirmedOnFriday)
        )
        assertEquals(7, b2.totalDays)
        assertEquals(2, b2.weekendDays)
        assertEquals(1, b2.officialHolidayDays)
        assertEquals(4, b2.workingDeductibleDays)
    }

    @Test
    fun test49_sickLeaveWorkingDaysOnlyAndConfigurableDeductionRate() {
        val emp = Employee(id = 77L, code = "707", name = "رامي", department = "الإنتاج", jobTitle = "فني", baseSalary = 9000.0)
        // Daily base = 9000 / 30 = 300 EGP
        val confirmedMonHol = Holiday(
            date = "2026-11-09",
            endDate = "2026-11-09",
            name = "عطلة رسمية",
            holidayType = Holiday.TYPE_NATIONAL,
            status = Holiday.STATUS_CONFIRMED
        )
        // Sick leave Sun 2026-11-08 .. Sat 2026-11-14 (7 calendar days: Fri 13 + Sat 14 rest, Mon 9 holiday -> 4 billable working days)
        val sickLeave = LocalLeaveRecordEntity(
            id = "SICK_W1",
            employeeCode = "707",
            employeeName = "رامي",
            leaveType = LeaveCalculator.TYPE_SICK,
            startDate = "2026-11-08",
            endDate = "2026-11-14",
            daysCount = 7,
            status = LeaveCalculator.STATUS_APPROVED
        )

        // Default 75%: 4 working days * 300 * 0.75 = 900 EGP
        val defaultReport = LeaveCalculator.buildLeaveReport(
            periodLabel = "2026-11",
            employees = listOf(emp),
            leaves = listOf(sickLeave),
            attendanceRecords = emptyList(),
            balances = emptyList(),
            adjustments = emptyList(),
            salaryProfiles = emptyList(),
            holidays = listOf(confirmedMonHol)
        )
        assertEquals(7, defaultReport.totalSickDays)
        assertEquals(4, defaultReport.totalSickBillableDays)
        assertEquals(900.0, defaultReport.totalSickSalaryDeduction, 0.01)

        // Custom 50% rate profile: 4 working days * 300 * 0.50 = 600 EGP
        val halfRateProfile = SalaryProfile(employeeId = 77L, basicSalary = 9000.0, sickLeaveDeductionRate = 0.50)
        val halfRateReport = LeaveCalculator.buildLeaveReport(
            periodLabel = "2026-11",
            employees = listOf(emp),
            leaves = listOf(sickLeave),
            attendanceRecords = emptyList(),
            balances = emptyList(),
            adjustments = emptyList(),
            salaryProfiles = listOf(halfRateProfile),
            holidays = listOf(confirmedMonHol)
        )
        assertEquals(4, halfRateReport.totalSickBillableDays)
        assertEquals(600.0, halfRateReport.totalSickSalaryDeduction, 0.01)

        // PayrollCalculator uses the exact same billable working-day & rate logic
        val dayRecs = LeaveCalculator.expandDateRange("2026-11-08", "2026-11-14").map { d ->
            AttendanceRecord(employeeId = 77L, date = d, status = "S")
        }
        val payrollRes = PayrollCalculator.calculateMonthlyPayroll(
            month = "2026-11",
            profile = halfRateProfile,
            records = dayRecs,
            holidays = listOf(confirmedMonHol)
        )
        assertEquals(7, payrollRes.sickDays)
        assertEquals(4, payrollRes.sickBillableDays)
        assertEquals(3, payrollRes.sickNonDeductibleDays)
        assertEquals(50.0, payrollRes.sickDeductionRatePercent, 0.01)
        assertEquals(600.0, payrollRes.sickDeduction, 0.01)
    }

    @Test
    fun test50_cancelledLeaveRestoresBalanceAndPreventsDuplicateDeduction() {
        val approved = LocalLeaveRecordEntity(
            id = "CAN1",
            employeeCode = "808",
            employeeName = "سعيد",
            leaveType = LeaveCalculator.TYPE_ANNUAL,
            startDate = "2026-12-01",
            endDate = "2026-12-05",
            daysCount = 5,
            deductedDays = 3,
            status = LeaveCalculator.STATUS_APPROVED
        )
        val syncedAttendance = listOf(
            AttendanceRecord(employeeId = 1L, date = "2026-12-01", status = "V"),
            AttendanceRecord(employeeId = 1L, date = "2026-12-02", status = "V"),
            AttendanceRecord(employeeId = 1L, date = "2026-12-03", status = "V"),
            AttendanceRecord(employeeId = 1L, date = "2026-12-04", status = "V"),
            AttendanceRecord(employeeId = 1L, date = "2026-12-05", status = "V")
        )
        // Approved + synced into attendance -> deducted ONCE (3 working days, remaining = 18)
        val balBeforeCancel = LeaveCalculator.calculateEmployeeYearBalance(
            employeeCode = "808",
            employeeName = "سعيد",
            year = 2026,
            balances = emptyList(),
            adjustments = emptyList(),
            leaves = listOf(approved),
            attendanceRecords = syncedAttendance
        )
        assertEquals(3, balBeforeCancel.annualUsedDays)
        assertEquals(18.0, balBeforeCancel.annualRemaining, 0.01)

        // Cancelled & attendance leave markers cleared -> balance restored to 21
        val cancelled = approved.copy(status = LeaveCalculator.STATUS_CANCELLED)
        val balAfterCancel = LeaveCalculator.calculateEmployeeYearBalance(
            employeeCode = "808",
            employeeName = "سعيد",
            year = 2026,
            balances = emptyList(),
            adjustments = emptyList(),
            leaves = listOf(cancelled),
            attendanceRecords = emptyList()
        )
        assertEquals(0, balAfterCancel.annualUsedDays)
        assertEquals(21.0, balAfterCancel.annualRemaining, 0.01)
    }

    @Test
    fun test51_egyptHolidaySyncEngine_parsingAndNonDestructiveMerge() {
        val nagerSample = """
            [
              {"date":"2026-01-07","localName":"عيد الميلاد المجيد","name":"Coptic Christmas Day","countryCode":"EG","fixed":true,"types":["Public"]},
              {"date":"2026-03-20","localName":"عيد الفطر","name":"Eid al-Fitr","countryCode":"EG","fixed":false,"types":["Public"]}
            ]
        """.trimIndent()
        val parsedNager = com.example.data.holidays.EgyptHolidaySyncEngine.parseNagerDateJson(nagerSample, 1000L)
        assertEquals(2, parsedNager.size)
        val coptic = parsedNager.first { it.date == "2026-01-07" }
        val eid = parsedNager.first { it.date == "2026-03-20" }
        assertEquals(Holiday.STATUS_CONFIRMED, coptic.status)
        assertEquals(Holiday.STATUS_EXPECTED, eid.status)

        val cabinetShiftHtml = """
            <html><body>
            <p>أصدر رئيس مجلس الوزراء قراراً بشأن ترحيل إجازة عيد تحرير سيناء لتكون يوم الخميس 30 أبريل 2026 بدلاً من السبت 25 أبريل 2026.</p>
            </body></html>
        """.trimIndent()
        val shifted = com.example.data.holidays.EgyptHolidaySyncEngine.parseEgyptOfficialAnnouncementsHtml(
            html = cabinetShiftHtml,
            sourceUrl = "https://www.sis.gov.eg/",
            sourceLabel = "مجلس الوزراء",
            nowMs = 2000L
        )
        assertTrue(shifted.any { it.date == "2026-04-30" && it.isConfirmed() && it.isShifted() })

        // Existing holidays contain:
        // 1. Admin manually modified Sinai Liberation Day on 2026-04-25 -> must NEVER be overwritten!
        // 2. Company exceptional holiday -> must NEVER be overwritten!
        // 3. Expected Eid al-Fitr -> upgraded when confirmed official decree arrives!
        val manualSinai = Holiday(
            id = 10L,
            date = "2026-04-25",
            endDate = "2026-04-25",
            name = "عيد تحرير سيناء",
            status = Holiday.STATUS_CONFIRMED,
            isManuallyModified = true,
            uidKey = "cabinet_shift_2026_عيد_تحرير_سيناء"
        )
        val companyDay = Holiday(
            id = 11L,
            date = "2026-06-15",
            endDate = "2026-06-15",
            name = "تأسيس الشركة",
            holidayType = Holiday.TYPE_COMPANY_EXCEPTIONAL,
            status = Holiday.STATUS_CONFIRMED,
            isCompanyException = true,
            uidKey = "company_2026_06_15"
        )
        val outcome = com.example.data.holidays.EgyptHolidaySyncEngine.mergeHolidays(
            existing = listOf(manualSinai, companyDay),
            remote = parsedNager + shifted,
            dismissedKeys = setOf(eid.normalizedUidKey()),
            nowMs = 3000L,
            syncSourceSummary = "Test"
        )
        // Admin's manual 2026-04-25 kept untouched despite incoming shift
        assertTrue(outcome.mergedHolidays.any { it.date == "2026-04-25" && it.isManuallyModified })
        // Company holiday kept
        assertTrue(outcome.mergedHolidays.any { it.date == "2026-06-15" && it.isCompanyException })
        // Dismissed Eid stays dismissed
        assertFalse(outcome.mergedHolidays.any { it.date == "2026-03-20" })
        // Confirmed Coptic Christmas added + audit log recorded
        assertTrue(outcome.mergedHolidays.any { it.date == "2026-01-07" && it.isConfirmed() })
        assertTrue(outcome.auditLogs.isNotEmpty())
    }
}

