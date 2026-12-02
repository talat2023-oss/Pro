package com.example.ui.payroll

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.cloud.CloudAuthCrypto
import com.example.data.export.ExcelExportHelper
import com.example.data.repository.AttendanceRepository
import com.example.ui.MainViewModel
import com.example.ui.components.EmployeeSalarySelectorStrip
import com.example.ui.components.MonthYearSelector
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.GreenEmerald
import com.example.ui.theme.LocalAppLocale
import com.example.ui.theme.LocalThemeHeroGradient
import com.example.ui.theme.NavyDark
import com.example.ui.theme.NavyLight
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.PurpleAccent
import com.example.ui.theme.RedCrimson
import com.example.ui.theme.TealAccent
import com.example.ui.theme.formatEgp
import com.example.ui.theme.t
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SalaryCalculatorScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onOpenSalarySettings: () -> Unit,
    onOpenSalaryHistory: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val isAr = LocalAppLocale.current.isArabic
    val isEmployeeMode by viewModel.isEmployeeMode.collectAsStateWithLifecycle()
    val selectedMonth by viewModel.selectedMonth.collectAsStateWithLifecycle()
    val breakdown by viewModel.currentPayrollBreakdown.collectAsStateWithLifecycle()
    val targetId by viewModel.salarySettingsTargetId.collectAsStateWithLifecycle()
    val allEmployees by viewModel.allEmployees.collectAsStateWithLifecycle()
    val allProfiles by viewModel.allSalaryProfiles.collectAsStateWithLifecycle()
    val monthRecords by viewModel.currentMonthRecords.collectAsStateWithLifecycle()
    val symbols by viewModel.allSymbols.collectAsStateWithLifecycle()
    val weeklyRestDays by viewModel.weeklyRestDays.collectAsStateWithLifecycle()
    val holidays by viewModel.allHolidays.collectAsStateWithLifecycle()
    val standardCheckOutTime by viewModel.standardCheckOutTime.collectAsStateWithLifecycle()
    val standardCheckInTime by viewModel.standardCheckInTime.collectAsStateWithLifecycle()
    val targetEmployee = allEmployees.find { it.id == targetId }
    val empAttendanceSummary = remember(targetEmployee, selectedMonth, monthRecords, breakdown.profile, weeklyRestDays, holidays, standardCheckOutTime, standardCheckInTime, symbols) {
        targetEmployee?.let { emp ->
            AttendanceRepository.calculateEmployeeMonthlySummary(
                employee = emp,
                month = selectedMonth,
                records = monthRecords.filter { it.employeeId == emp.id },
                weeklyRestDays = weeklyRestDays,
                holidays = holidays,
                standardCheckOutTime = standardCheckOutTime,
                salaryProfile = breakdown.profile,
                symbols = symbols,
                standardCheckInTime = standardCheckInTime
            )
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets.navigationBars,
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0, 0, 0, 0),
                title = {
                    Column {
                        Text(
                            text = t("حاسبة المرتب الشهري والضرائب", "Monthly Salary & Tax Calculator", isAr),
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp
                        )
                        val subtitleText = when {
                            targetEmployee != null -> "${targetEmployee.name} (${targetEmployee.code})"
                            !isEmployeeMode -> t("مرتبي الشخصي (الأدمن ${CloudAuthCrypto.ADMIN_CODE})", "My Salary (Admin ${CloudAuthCrypto.ADMIN_CODE})", isAr)
                            else -> null
                        }
                        if (subtitleText != null) {
                            Text(
                                text = subtitleText,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.secondary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = {
                        viewModel.setSalarySettingsTarget(targetId)
                        onOpenSalarySettings()
                    }) {
                        Icon(Icons.Default.Settings, contentDescription = "Settings", tint = MaterialTheme.colorScheme.primary)
                    }
                    IconButton(onClick = onOpenSalaryHistory) {
                        Icon(Icons.Default.History, contentDescription = "History", tint = MaterialTheme.colorScheme.secondary)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(MaterialTheme.colorScheme.background),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                MonthYearSelector(
                    currentMonth = selectedMonth,
                    onMonthChanged = { viewModel.setSelectedMonth(it) }
                )
            }

            if (!isEmployeeMode) {
                item {
                    EmployeeSalarySelectorStrip(
                        employees = allEmployees,
                        allProfiles = allProfiles,
                        selectedTargetId = targetId,
                        onSelectTarget = { id ->
                            viewModel.setSalarySettingsTarget(id)
                        },
                        includeDefaultTemplateChip = true,
                        isAr = isAr
                    )
                }
            }

            // Hero Card: Expected Net Salary
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(
                            Brush.linearGradient(LocalThemeHeroGradient.current)
                        )
                        .padding(20.dp)
                ) {
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = t("صافي القبض المتوقع", "Expected Net Salary", isAr),
                                fontSize = 13.sp,
                                color = Color.White.copy(alpha = 0.85f),
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${t("سعر الساعة:", "Hourly:", isAr)} ${String.format(Locale.US, "%.3f", breakdown.hourlyRate)} ${if (isAr) "ج.م" else "EGP"}",
                                fontSize = 11.sp,
                                color = Color.White.copy(alpha = 0.8f)
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = formatEgp(breakdown.netSalary, isAr),
                            fontSize = 28.sp,
                            fontWeight = FontWeight.Black,
                            color = GreenEmerald,
                            modifier = Modifier.testTag("net_salary_hero_text")
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            HeroMetric(t("إجمالي المستحقات", "Gross Earnings", isAr), formatEgp(breakdown.grossSalary, isAr, 0), Color.White)
                            HeroMetric(t("إجمالي الإضافي+وجبات", "Overtime+Meals", isAr), formatEgp(breakdown.totalOvertimePayIncludingMeals, isAr, 0), Color(0xFF5EEAD4))
                            HeroMetric(t("إجمالي الخصومات", "Total Deductions", isAr), formatEgp(breakdown.totalDeductions, isAr, 0), Color(0xFFFCA5A5))
                        }
                    }
                }
            }

            // Attendance & Daily Rate Application Card (shows how Basic Salary maps across Present & Absent days)
            if (breakdown.basicSalary > 0.0) {
                item {
                    val dailyBaseRate = breakdown.basicSalary / 30.0
                    LedgerCard(title = t("تطبيق المرتب على أيام الحضور والغياب", "Salary Applied to Attendance & Absence", isAr)) {
                        LedgerRow(
                            t("الراتب الأساسي الشهري المعتمد", "Applied Basic Salary", isAr),
                            formatEgp(breakdown.basicSalary, isAr),
                            MaterialTheme.colorScheme.primary,
                            isBold = true
                        )
                        LedgerRow(
                            t("أجر اليوم الأساسي (الأساسي ÷ 30 يوم)", "Daily Base Rate (Basic / 30)", isAr),
                            formatEgp(dailyBaseRate, isAr),
                            TealAccent
                        )
                        LedgerRow(
                            t("سعر الساعة الأساسي (÷ ${breakdown.profile.monthlyWorkingHours.toInt()} ساعة)", "Hourly Base Rate", isAr),
                            "${String.format(Locale.US, "%.3f", breakdown.hourlyRate)} ${if (isAr) "ج.م" else "EGP"}"
                        )
                        if (empAttendanceSummary != null) {
                            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                            LedgerRow(
                                t("أيام الحضور والعمل الفعلي", "Present & Actual Worked Days", isAr),
                                t("${empAttendanceSummary.presentDays} حضور • ${empAttendanceSummary.actualWorkingDays} فعلي", "${empAttendanceSummary.presentDays} Present • ${empAttendanceSummary.actualWorkingDays} Worked", isAr),
                                GreenEmerald
                            )
                            LedgerRow(
                                t("أيام الغياب المسجلة", "Logged Absent Days", isAr),
                                "${empAttendanceSummary.absentDays} ${t("يوم", "days", isAr)}",
                                if (empAttendanceSummary.absentDays > 0) RedCrimson else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (empAttendanceSummary.absentDays > 0 || breakdown.absenceDeduction > 0) {
                                LedgerRow(
                                    t("خصم أيام الغياب (${breakdown.absentDays} × أجر اليوم)", "Absent Days Deduction (${breakdown.absentDays} × Daily)", isAr),
                                    "- ${formatEgp(breakdown.absenceDeduction, isAr)}",
                                    RedCrimson,
                                    isBold = true
                                )
                            }
                            if (breakdown.lateDeduction > 0) {
                                LedgerRow(
                                    t("خصم دقائق التأخير (${breakdown.lateMinutesTotal} د)", "Late Minutes Deduction (${breakdown.lateMinutesTotal}m)", isAr),
                                    "- ${formatEgp(breakdown.lateDeduction, isAr)}",
                                    RedCrimson,
                                    isBold = true
                                )
                            }
                            if (breakdown.halfDays > 0 || breakdown.halfDayDeduction > 0) {
                                LedgerRow(
                                    t("خصم نص يوم (${breakdown.halfDays} ي • ${breakdown.halfDayMissedMinutesTotal} د)", "Half Day Deduction (${breakdown.halfDays}d • ${breakdown.halfDayMissedMinutesTotal}m)", isAr),
                                    "- ${formatEgp(breakdown.halfDayDeduction, isAr)}",
                                    RedCrimson,
                                    isBold = true
                                )
                            }
                            if (breakdown.sickDays > 0 || breakdown.sickDeduction > 0) {
                                val pct = breakdown.sickDeductionRatePercent.toInt()
                                val exclNote = if (breakdown.sickNonDeductibleDays > 0) {
                                    t(" • مستبعد ${breakdown.sickNonDeductibleDays} راحة/عطلة", " • ${breakdown.sickNonDeductibleDays} rest/hol excl.", isAr)
                                } else ""
                                LedgerRow(
                                    t(
                                        "خصم إجازة مرضية (${breakdown.sickBillableDays} عمل من ${breakdown.sickDays} ي × $pct%$exclNote)",
                                        "Sick Leave (${breakdown.sickBillableDays}/${breakdown.sickDays}d × $pct%$exclNote)",
                                        isAr
                                    ),
                                    "- ${formatEgp(breakdown.sickDeduction, isAr)}",
                                    RedCrimson,
                                    isBold = true
                                )
                            }
                        }
                    }
                }
            }

            // Automatic Overtime, Night Shifts, Saturdays, Overnights & Meals Breakdown
            item {
                LedgerCard(title = t("تفصيل السهر والسبت والبيات والإضافي", "Overtime, Night Shift, Sat & Overnight Breakdown", isAr)) {
                    LedgerRow(
                        t("عدد السهرات العادية (${breakdown.nightShiftCount} سهرة • ${String.format(Locale.US, "%.1f", breakdown.nightShiftHours)} س)", "Normal Night Shifts (${breakdown.nightShiftCount} • ${String.format(Locale.US, "%.1f", breakdown.nightShiftHours)}h)", isAr),
                        formatEgp(breakdown.nightShiftPay, isAr),
                        PurpleAccent
                    )
                    LedgerRow(
                        t("أيام السبت العادية (${breakdown.saturdayCount} يوم • ${String.format(Locale.US, "%.1f", breakdown.saturdayHours)} س)", "Regular Saturdays (${breakdown.saturdayCount} • ${String.format(Locale.US, "%.1f", breakdown.saturdayHours)}h)", isAr),
                        formatEgp(breakdown.saturdayPay, isAr),
                        TealAccent
                    )
                    LedgerRow(
                        t("السبت مع السهرة (${breakdown.saturdayWithNightCount} يوم • ${String.format(Locale.US, "%.1f", breakdown.saturdayWithNightHours)} س)", "Saturday + Night Shift (${breakdown.saturdayWithNightCount} • ${String.format(Locale.US, "%.1f", breakdown.saturdayWithNightHours)}h)", isAr),
                        formatEgp(breakdown.saturdayWithNightPay, isAr),
                        Color(0xFF0F766E)
                    )
                    LedgerRow(
                        t("أيام البيات (${breakdown.overnightCount} يوم • ${String.format(Locale.US, "%.1f", breakdown.overnightHours)} س / بدون وجبة)", "Overnight Work (${breakdown.overnightCount} • ${String.format(Locale.US, "%.1f", breakdown.overnightHours)}h / No Meal)", isAr),
                        formatEgp(breakdown.overnightPay, isAr),
                        Color(0xFF7C3AED)
                    )
                    if (breakdown.fridayWorkCount > 0 || breakdown.fridayWorkPay > 0) {
                        LedgerRow(
                            t("عمل الجمعة (${breakdown.fridayWorkCount} يوم • ${String.format(Locale.US, "%.1f", breakdown.fridayWorkHours)} س)", "Friday Work (${breakdown.fridayWorkCount} • ${String.format(Locale.US, "%.1f", breakdown.fridayWorkHours)}h)", isAr),
                            formatEgp(breakdown.fridayWorkPay, isAr)
                        )
                    }
                    if (breakdown.officialHolidayWorkCount > 0 || breakdown.officialHolidayWorkPay > 0) {
                        LedgerRow(
                            t("عمل الإجازات الرسمية (${breakdown.officialHolidayWorkCount} يوم • ${String.format(Locale.US, "%.1f", breakdown.officialHolidayWorkHours)} س)", "Official Holiday Work (${breakdown.officialHolidayWorkCount} • ${String.format(Locale.US, "%.1f", breakdown.officialHolidayWorkHours)}h)", isAr),
                            formatEgp(breakdown.officialHolidayWorkPay, isAr)
                        )
                    }
                    if (breakdown.regularOvertimeHours > 0) {
                        LedgerRow(
                            t("الإضافي العادي (${String.format(Locale.US, "%.1f", breakdown.regularOvertimeHours)} س)", "Regular Overtime (${String.format(Locale.US, "%.1f", breakdown.regularOvertimeHours)}h)", isAr),
                            formatEgp(breakdown.regularOvertimePay, isAr)
                        )
                    }
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    LedgerRow(
                        t("إجمالي ساعات العمل الإضافي", "Total Overtime Hours", isAr),
                        "${String.format(Locale.US, "%.1f", breakdown.totalOvertimeHours)} ${t("ساعة", "hrs", isAr)}",
                        isBold = true
                    )
                    LedgerRow(
                        t("إجمالي بدل الوجبات (${breakdown.overtimeMealsCount} وجبة × ${breakdown.profile.overtimeMealAmount.toInt()})", "Total Overtime Meals (${breakdown.overtimeMealsCount} × ${breakdown.profile.overtimeMealAmount.toInt()})", isAr),
                        formatEgp(breakdown.overtimeMealsAmount, isAr),
                        AmberWarning,
                        isBold = true
                    )
                    LedgerRow(
                        t("إجمالي قيمة الإضافي والوجبات", "Total Overtime Pay (incl. Meals)", isAr),
                        formatEgp(breakdown.totalOvertimePayIncludingMeals, isAr),
                        GreenEmerald,
                        isBold = true
                    )
                }
            }

            // Complete Monthly Earnings & Deductions Ledger
            item {
                LedgerCard(title = t("مستحقات واستقطاعات الشهر الكاملة", "Full Monthly Earnings & Deductions", isAr)) {
                    LedgerRow(t("الراتب الأساسي", "Basic Salary", isAr), formatEgp(breakdown.basicSalary, isAr))
                    LedgerRow(t("البدلات الثابتة", "Fixed Allowances", isAr), formatEgp(breakdown.fixedAllowances, isAr))
                    LedgerRow(t("بدل العمل", "Work Allowance", isAr), formatEgp(breakdown.workAllowance, isAr))
                    LedgerRow(t("بدل الوجبة الثابت", "Fixed Meal Allowance", isAr), formatEgp(breakdown.fixedMealAllowance, isAr))
                    LedgerRow(t("البدل الخاص", "Special Allowance", isAr), formatEgp(breakdown.specialAllowance, isAr))
                    LedgerRow(t("حافز الحضور", "Attendance Bonus", isAr), formatEgp(breakdown.attendanceBonus, isAr))
                    if (breakdown.otherFixedEarnings > 0) {
                        LedgerRow(t("مستحقات ثابتة أخرى", "Other Fixed Earnings", isAr), formatEgp(breakdown.otherFixedEarnings, isAr))
                    }
                    LedgerRow(t("إجمالي الإضافي (سهرات+سبت+بيات+غيره)", "Total Overtime Hours Pay", isAr), formatEgp(breakdown.totalOvertimePayExcludingMeals, isAr))
                    LedgerRow(t("بدل وجبات الإضافي", "Overtime Meals", isAr), formatEgp(breakdown.overtimeMealsAmount, isAr))
                    if (breakdown.bonusesTotal > 0) {
                        LedgerRow(t("المكافآت", "Bonuses", isAr), formatEgp(breakdown.bonusesTotal, isAr))
                    }
                    if (breakdown.priorDuesTotal > 0) {
                        LedgerRow(t("المستحقات السابقة", "Prior Dues", isAr), formatEgp(breakdown.priorDuesTotal, isAr))
                    }
                    val remainingCustom = (breakdown.customTaxableEarnings + breakdown.customExemptEarnings) - breakdown.bonusesTotal - breakdown.priorDuesTotal
                    if (remainingCustom > 0) {
                        LedgerRow(t("البدلات والمستحقات الأخرى", "Other Custom Earnings", isAr), formatEgp(remainingCustom, isAr))
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    LedgerRow(t("إجمالي المرتب (Gross)", "Gross Salary", isAr), formatEgp(breakdown.grossSalary, isAr), MaterialTheme.colorScheme.primary, isBold = true)

                    Spacer(modifier = Modifier.height(4.dp))
                    if (breakdown.absenceDeduction > 0) {
                        LedgerRow(
                            t("خصم أيام الغياب (${breakdown.absentDays} يوم)", "Absence Deduction (${breakdown.absentDays} days)", isAr),
                            "- ${formatEgp(breakdown.absenceDeduction, isAr)}",
                            RedCrimson
                        )
                    }
                    if (breakdown.lateDeduction > 0) {
                        LedgerRow(
                            t("خصم التأخير (${breakdown.lateMinutesTotal} د)", "Late Deduction (${breakdown.lateMinutesTotal}m)", isAr),
                            "- ${formatEgp(breakdown.lateDeduction, isAr)}",
                            RedCrimson
                        )
                    }
                    if (breakdown.halfDayDeduction > 0) {
                        LedgerRow(
                            t("خصم نص يوم (${breakdown.halfDays} ي • ${breakdown.halfDayMissedMinutesTotal} د)", "Half Day Deduction (${breakdown.halfDays}d • ${breakdown.halfDayMissedMinutesTotal}m)", isAr),
                            "- ${formatEgp(breakdown.halfDayDeduction, isAr)}",
                            RedCrimson
                        )
                    }
                    if (breakdown.sickDeduction > 0) {
                        val pct = breakdown.sickDeductionRatePercent.toInt()
                        LedgerRow(
                            t(
                                "خصم إجازة مرضية (${breakdown.sickBillableDays} عمل × $pct% أساسي)",
                                "Sick Leave (${breakdown.sickBillableDays} work d × $pct% Basic)",
                                isAr
                            ),
                            "- ${formatEgp(breakdown.sickDeduction, isAr)}",
                            RedCrimson
                        )
                    }
                    LedgerRow(t("التأمين الاجتماعي", "Social Insurance", isAr), "- ${formatEgp(breakdown.socialInsurance, isAr)}", RedCrimson)
                    LedgerRow(t("ضريبة المرتبات الشهرية", "Payroll Income Tax", isAr), "- ${formatEgp(breakdown.monthlyTax, isAr)}", RedCrimson)
                    if (breakdown.otherDeductions + breakdown.customDeductionsTotal > 0) {
                        LedgerRow(
                            t("الخصومات الأخرى", "Other Deductions", isAr),
                            "- ${formatEgp(breakdown.otherDeductions + breakdown.customDeductionsTotal, isAr)}",
                            RedCrimson
                        )
                    }
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    LedgerRow(t("إجمالي الخصومات", "Total Deductions", isAr), formatEgp(breakdown.totalDeductions, isAr), RedCrimson, isBold = true)
                    LedgerRow(t("صافي القبض المتوقع", "Net Expected Salary", isAr), formatEgp(breakdown.netSalary, isAr), GreenEmerald, isBold = true)
                }
            }

            // Detailed Egyptian Tax Calculation Card
            item {
                val tax = breakdown.taxDetail
                LedgerCard(title = t("تفاصيل حساب الضريبة المصرية", "Egyptian Payroll Tax Breakdown", isAr)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.AccountBalance, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isAr) tax.lawNameAr else tax.lawNameEn, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    }
                    LedgerRow(t("البنود الخاضعة للضريبة (شهرياً)", "Taxable Monthly Earnings", isAr), formatEgp(tax.monthlyTaxableEarnings, isAr))
                    if (tax.monthlyTaxExemptEarnings > 0) {
                        LedgerRow(t("البنود المعفاة من الضريبة", "Tax-Exempt Earnings", isAr), formatEgp(tax.monthlyTaxExemptEarnings, isAr), GreenEmerald)
                    }
                    LedgerRow(t("(-) التأمينات الاجتماعية المخصومة", "(-) Deductible Insurance", isAr), formatEgp(tax.monthlyDeductibleInsurance, isAr))
                    LedgerRow(t("الدخل السنوي المتوقع بعد التأمين", "Projected Annual Income", isAr), formatEgp(tax.annualProjectedIncome, isAr))
                    LedgerRow(t("(-) الإعفاء الشخصي القانوني السنوي", "(-) Annual Personal Exemption", isAr), formatEgp(tax.annualPersonalExemption, isAr))
                    LedgerRow(t("الوعاء الضريبي السنوي", "Annual Taxable Pool", isAr), formatEgp(tax.annualTaxablePool, isAr), MaterialTheme.colorScheme.primary, isBold = true)
                    LedgerRow(t("الوعاء الضريبي الشهري", "Monthly Taxable Pool", isAr), formatEgp(tax.monthlyTaxablePool, isAr))

                    if (tax.bracketLines.isNotEmpty()) {
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                        Text(t("تفصيل الشرائح التصاعدية السنوية:", "Annual Progressive Brackets:", isAr), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        tax.bracketLines.forEach { line ->
                            LedgerRow(
                                "${line.bracketLabel} @ ${(line.rate * 100)}%",
                                formatEgp(line.annualTaxForBracket, isAr),
                                MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    LedgerRow(t("الضريبة السنوية المحسوبة", "Calculated Annual Tax", isAr), formatEgp(tax.annualTax, isAr), isBold = true)
                    LedgerRow(t("الضريبة الشهرية (السنوية ÷ 12)", "Monthly Tax (Annual / 12)", isAr), formatEgp(tax.monthlyTax, isAr), RedCrimson, isBold = true)

                    if (tax.cumulativeMonthsCount > 1) {
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                        Text(
                            text = t("التسوية التراكمية (${tax.cumulativeMonthsCount} شهور في السنة):", "YTD Cumulative Settlement (${tax.cumulativeMonthsCount} months):", isAr),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = PurpleAccent
                        )
                        LedgerRow(t("الضريبة التراكمية المستحقة حتى الآن", "Cumulative YTD Tax Due", isAr), formatEgp(tax.ytdCumulativeTaxDue, isAr))
                        LedgerRow(t("(-) المسدد بالشهور السابقة", "(-) Tax Paid Prior Months", isAr), formatEgp(tax.ytdPriorMonthsTaxPaid, isAr))
                        LedgerRow(t("التسوية المستحقة لهذا الشهر", "Cumulative Settlement This Month", isAr), formatEgp(tax.cumulativeAdjustmentThisMonth, isAr), PurpleAccent, isBold = true)
                    }
                }
            }

            // Export Actions for Current Month Payroll
            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            viewModel.exportPayrollPdf(annual = false) { file ->
                                if (file != null) ExcelExportHelper.shareExportedFile(context, file, "application/pdf")
                                else Toast.makeText(context, t("تعذر تصدير PDF", "PDF Export Failed", isAr), Toast.LENGTH_SHORT).show()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = RedCrimson),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(t("تصدير PDF", "Export PDF", isAr), fontSize = 12.sp)
                    }
                    Button(
                        onClick = {
                            viewModel.exportPayrollCsv(annual = false) { file ->
                                if (file != null) ExcelExportHelper.shareExportedFile(context, file, "text/csv")
                                else Toast.makeText(context, t("تعذر تصدير Excel", "Excel Export Failed", isAr), Toast.LENGTH_SHORT).show()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = GreenEmerald),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.TableChart, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(t("تصدير Excel", "Export Excel", isAr), fontSize = 12.sp)
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                OutlinedButton(
                    onClick = {
                        viewModel.exportSinglePayslipPdf { file ->
                            if (file != null) ExcelExportHelper.shareExportedFile(context, file, "application/pdf")
                            else Toast.makeText(context, t("تعذر تصدير مفردات المرتب PDF", "Payslip PDF Export Failed", isAr), Toast.LENGTH_SHORT).show()
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("calc_single_payslip_pdf_btn")
                ) {
                    Icon(Icons.Default.Description, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(t("مفردات المرتب PDF (فردي شامل)", "Individual Official Payslip (PDF)", isAr), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }

                Spacer(modifier = Modifier.height(6.dp))

                OutlinedButton(
                    onClick = onOpenSalaryHistory,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.History, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(t("مقارنة الشهور ومفردات المرتب الفعلية", "Monthly History & Payslip Comparison", isAr), fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun HeroMetric(label: String, value: String, color: Color) {
    Column {
        Text(label, fontSize = 10.sp, color = Color.White.copy(alpha = 0.7f))
        Text(value, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = color)
    }
}

@Composable
private fun LedgerCard(title: String, content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = CardDefaults.outlinedCardBorder()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            Spacer(modifier = Modifier.height(2.dp))
            content()
        }
    }
}

@Composable
private fun LedgerRow(
    label: String,
    value: String,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
    isBold: Boolean = false
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            fontSize = if (isBold) 13.sp else 12.sp,
            fontWeight = if (isBold) FontWeight.Bold else FontWeight.Normal,
            color = if (isBold) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = value,
            fontSize = if (isBold) 13.sp else 12.sp,
            fontWeight = if (isBold) FontWeight.Black else FontWeight.SemiBold,
            color = valueColor
        )
    }
}
