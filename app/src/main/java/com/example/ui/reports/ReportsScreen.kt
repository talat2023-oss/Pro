package com.example.ui.reports

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.export.ExcelExportHelper
import com.example.data.leaves.ShinshinExitPermissionRenderer
import com.example.data.model.AttendanceRecord
import com.example.data.model.AttendanceSymbolItem
import com.example.data.model.MonthlySummary
import com.example.data.repository.AttendanceRepository
import com.example.ui.MainViewModel
import com.example.ui.components.EmployeeAvatar
import com.example.ui.components.MonthYearSelector
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.GreenEmerald
import com.example.ui.theme.LocalAppLocale
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.PurpleAccent
import com.example.ui.theme.RedCrimson
import com.example.ui.theme.TealAccent
import com.example.ui.theme.formatEgp
import com.example.ui.theme.t
import java.util.Calendar
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReportsScreen(
    viewModel: MainViewModel,
    onOpenSalaryHistory: () -> Unit = {},
    onOpenCalendar: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isAr = LocalAppLocale.current.isArabic
    val isEmployeeMode by viewModel.isEmployeeMode.collectAsStateWithLifecycle()
    val summaries by viewModel.monthlySummaries.collectAsStateWithLifecycle()
    val allDepartments by viewModel.allDepartments.collectAsStateWithLifecycle()
    val activeEmployees by viewModel.activeEmployees.collectAsStateWithLifecycle()
    val selectedEmployee by viewModel.selectedEmployee.collectAsStateWithLifecycle()
    val selectedMonth by viewModel.selectedMonth.collectAsStateWithLifecycle()
    val currentPayroll by viewModel.currentPayrollBreakdown.collectAsStateWithLifecycle()
    val currentMonthRecords by viewModel.currentMonthRecords.collectAsStateWithLifecycle()
    val symbols by viewModel.allSymbols.collectAsStateWithLifecycle()
    val allSalaryProfiles by viewModel.allSalaryProfiles.collectAsStateWithLifecycle()

    var selectedDeptFilter by remember { mutableStateOf("الكل") }
    var isExporting by remember { mutableStateOf(false) }

    val filteredSummaries = if (selectedDeptFilter == "الكل") {
        summaries
    } else {
        summaries.filter { it.employee.department == selectedDeptFilter }
    }

    val halfDayRecordsByEmployee = remember(currentMonthRecords, symbols) {
        currentMonthRecords
            .filter { rec ->
                val cat = AttendanceSymbolItem.resolveCategoryForCode(rec.status, symbols)
                val hasExplicit = symbols.any { it.code.equals(rec.status.trim(), ignoreCase = true) }
                cat == AttendanceSymbolItem.CAT_HALF_DAY || (!hasExplicit && rec.status.equals("HD", ignoreCase = true))
            }
            .sortedBy { it.date }
            .groupBy { it.employeeId }
    }
    val profilesByEmployeeId = remember(allSalaryProfiles) {
        allSalaryProfiles.associateBy { it.employeeId }
    }

    val totalPresentDays = filteredSummaries.sumOf { it.presentDays }
    val totalAbsentDays = filteredSummaries.sumOf { it.absentDays }
    val totalLateDays = filteredSummaries.sumOf { it.lateDays }
    val totalHalfDays = filteredSummaries.sumOf { it.halfDays }
    val totalHalfDayMissedMins = filteredSummaries.sumOf { it.halfDayMissedMinutesTotal }
    val totalActualWorkingDays = filteredSummaries.sumOf { it.actualWorkingDays }
    val totalOvertimeDays = filteredSummaries.sumOf { it.overtimeDays }
    val totalNightShiftDays = filteredSummaries.sumOf { it.nightShiftDays }
    val totalOvertimeAndNightHours = filteredSummaries.sumOf { it.overtimeHoursTotal + it.nightShiftHoursTotal }
    val totalLeaveDays = filteredSummaries.sumOf { it.vacationDays + it.sickDays + it.casualLeaveDays + it.factoryHolidayDays }
    val totalEstimatedOtPay = filteredSummaries.sumOf { it.estimatedOvertimePay }
    val totalEstimatedNightPay = filteredSummaries.sumOf { it.estimatedNightShiftPay }

    val halfDayEmployees = remember(filteredSummaries, halfDayRecordsByEmployee) {
        filteredSummaries.filter {
            it.halfDays > 0 || (halfDayRecordsByEmployee[it.employee.id]?.isNotEmpty() == true)
        }
    }

    // Calculate days in month
    val parts = selectedMonth.split("-")
    val year = parts.getOrNull(0)?.toIntOrNull() ?: 2026
    val monthInt = parts.getOrNull(1)?.toIntOrNull() ?: 11
    val cal = Calendar.getInstance().apply {
        set(Calendar.YEAR, year)
        set(Calendar.MONTH, monthInt - 1)
        set(Calendar.DAY_OF_MONTH, 1)
    }
    val daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Month Selector
        item {
            MonthYearSelector(
                currentMonth = selectedMonth,
                onMonthChanged = { viewModel.setSelectedMonth(it) }
            )
        }

        // Export Action Buttons Card (Attendance + Payroll Monthly & Annual)
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = t("تصدير تقارير الحضور (شهري):", "Export Attendance Reports:", isAr),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                isExporting = true
                                viewModel.exportReportToPdf { file ->
                                    isExporting = false
                                    if (file != null) {
                                        ExcelExportHelper.shareExportedFile(context, file, "application/pdf")
                                    } else {
                                        Toast.makeText(context, t("خطأ في تصدير PDF", "PDF Export Error", isAr), Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = RedCrimson),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f).testTag("export_pdf_button")
                        ) {
                            Icon(imageVector = Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(t("حضور PDF", "Att. PDF", isAr), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }

                        Button(
                            onClick = {
                                isExporting = true
                                viewModel.exportReportToCsv { file ->
                                    isExporting = false
                                    if (file != null) {
                                        ExcelExportHelper.shareExportedFile(context, file, "text/csv")
                                    } else {
                                        Toast.makeText(context, t("خطأ في تصدير Excel", "Excel Export Error", isAr), Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = GreenEmerald),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f).testTag("export_excel_button")
                        ) {
                            Icon(imageVector = Icons.Default.TableChart, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(t("حضور Excel", "Att. Excel", isAr), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    if (!isEmployeeMode) {
                        OutlinedButton(
                            onClick = {
                                isExporting = true
                                viewModel.exportDailyMatrixToCsv(daysInMonth) { file ->
                                    isExporting = false
                                    if (file != null) {
                                        ExcelExportHelper.shareExportedFile(context, file, "text/csv")
                                    } else {
                                        Toast.makeText(context, t("خطأ في استخراج المصفوفة", "Matrix Export Error", isAr), Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth().testTag("export_matrix_csv_btn")
                        ) {
                            Icon(imageVector = Icons.Default.GridOn, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(t("تصدير جدول الأيام الكامل (مصفوفة 1-31)", "Export 1-31 Daily Matrix (CSV)", isAr), fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
                        }
                    }

                    Text(
                        text = t("تقارير المرتبات والضرائب (شهري وسنوي):", "Payroll & Tax Reports (Monthly & Annual):", isAr),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                isExporting = true
                                viewModel.exportPayrollPdf(annual = false) { file ->
                                    isExporting = false
                                    if (file != null) {
                                        ExcelExportHelper.shareExportedFile(context, file, "application/pdf")
                                    } else {
                                        Toast.makeText(context, t("تعذر تصدير كشف مرتب الشهر PDF", "Monthly Payroll PDF Export Failed", isAr), Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f).testTag("export_payroll_monthly_pdf_btn")
                        ) {
                            Text(t("مرتب الشهر PDF", "Month Pay PDF", isAr), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                        Button(
                            onClick = {
                                isExporting = true
                                viewModel.exportPayrollPdf(annual = true) { file ->
                                    isExporting = false
                                    if (file != null) {
                                        ExcelExportHelper.shareExportedFile(context, file, "application/pdf")
                                    } else {
                                        Toast.makeText(context, t("تعذر تصدير التقرير السنوي PDF", "Annual Payroll PDF Export Failed", isAr), Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = PurpleAccent),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f).testTag("export_payroll_annual_pdf_btn")
                        ) {
                            Text(t("التقرير السنوي PDF", "Annual PDF", isAr), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                isExporting = true
                                viewModel.exportPayrollCsv(annual = false) { file ->
                                    isExporting = false
                                    if (file != null) {
                                        ExcelExportHelper.shareExportedFile(context, file, "text/csv")
                                    } else {
                                        Toast.makeText(context, t("تعذر تصدير مرتب الشهر Excel", "Monthly Payroll CSV Export Failed", isAr), Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(t("مرتب الشهر Excel", "Month CSV", isAr), fontSize = 11.sp, color = MaterialTheme.colorScheme.primary)
                        }
                        OutlinedButton(
                            onClick = {
                                isExporting = true
                                viewModel.exportPayrollCsv(annual = true) { file ->
                                    isExporting = false
                                    if (file != null) {
                                        ExcelExportHelper.shareExportedFile(context, file, "text/csv")
                                    } else {
                                        Toast.makeText(context, t("تعذر تصدير التقرير السنوي Excel", "Annual Payroll CSV Export Failed", isAr), Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(t("السنوي Excel", "Annual CSV", isAr), fontSize = 11.sp, color = MaterialTheme.colorScheme.secondary)
                        }
                    }

                    OutlinedButton(
                        onClick = onOpenSalaryHistory,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().testTag("reports_open_history_btn")
                    ) {
                        Icon(Icons.Default.History, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.secondary)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(t("السجل الشهري ومطابقة مفردات المرتب", "Open Salary History & Payslip Match", isAr), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.secondary)
                    }

                    if (isExporting) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(t("جاري إنشاء الملف...", "Generating file...", isAr), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }

        // Payroll Summary Banner (Per Selected Employee)
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = CardDefaults.outlinedCardBorder()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    val empTitle = selectedEmployee?.name ?: t("القالب الافتراضي", "Default Policy", isAr)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        selectedEmployee?.let { selEmp ->
                            EmployeeAvatar(
                                name = selEmp.name,
                                code = selEmp.code,
                                photoBase64 = selEmp.photoBase64,
                                size = 34.dp,
                                enablePhotoZoom = true
                            )
                        }
                        Text(
                            text = t("ملخص المرتب والضرائب — $empTitle ($selectedMonth)", "Payroll & Tax — $empTitle ($selectedMonth)", isAr),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    if (!isEmployeeMode && activeEmployees.size > 1) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(activeEmployees, key = { it.id }) { emp ->
                                val isSel = selectedEmployee?.id == emp.id
                                FilterChip(
                                    selected = isSel,
                                    onClick = { viewModel.setSelectedEmployee(emp) },
                                    leadingIcon = {
                                        EmployeeAvatar(
                                            name = emp.name,
                                            code = emp.code,
                                            photoBase64 = emp.photoBase64,
                                            size = 20.dp,
                                            enablePhotoZoom = false
                                        )
                                    },
                                    label = { Text(emp.name, fontSize = 11.sp) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                                    )
                                )
                            }
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(t("الإجمالي:", "Gross:", isAr), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(formatEgp(currentPayroll.grossSalary, isAr), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(t("التأمين + الضريبة:", "Insurance + Tax:", isAr), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(formatEgp(currentPayroll.socialInsurance + currentPayroll.monthlyTax, isAr), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = RedCrimson)
                    }
                    if (currentPayroll.sickDeduction > 0.0) {
                        val pct = currentPayroll.sickDeductionRatePercent.toInt()
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(
                                t(
                                    "خصم الإجازة المرضية (${currentPayroll.sickBillableDays} عمل × $pct%):",
                                    "Sick Leave Deduction (${currentPayroll.sickBillableDays}d × $pct%):",
                                    isAr
                                ),
                                fontSize = 12.sp,
                                color = RedCrimson
                            )
                            Text("- ${formatEgp(currentPayroll.sickDeduction, isAr)}", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = RedCrimson)
                        }
                    }
                    if (currentPayroll.halfDayDeduction > 0.0 || currentPayroll.halfDays > 0) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(
                                t(
                                    "خروج نص يوم (${currentPayroll.halfDays} ي • ${currentPayroll.halfDayMissedMinutesTotal} د):",
                                    "Half-Day Leave (${currentPayroll.halfDays}d • ${currentPayroll.halfDayMissedMinutesTotal}m):",
                                    isAr
                                ),
                                fontSize = 12.sp,
                                color = Color(0xFFEC4899)
                            )
                            Text(
                                "- ${formatEgp(currentPayroll.halfDayDeduction, isAr)}",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFEC4899)
                            )
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(t("صافي المرتب المتوقع:", "Expected Net:", isAr), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        Text(formatEgp(currentPayroll.netSalary, isAr), fontSize = 14.sp, fontWeight = FontWeight.Black, color = GreenEmerald)
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    OutlinedButton(
                        onClick = {
                            isExporting = true
                            viewModel.exportSinglePayslipPdf { file ->
                                isExporting = false
                                if (file != null) {
                                    ExcelExportHelper.shareExportedFile(context, file, "application/pdf")
                                } else {
                                    Toast.makeText(
                                        context,
                                        t("تعذر تصدير مفردات المرتب PDF", "Payslip PDF Export Failed", isAr),
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("reports_single_payslip_pdf_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Description,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = t("مفردات المرتب PDF", "Official Payslip PDF", isAr),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        // Department Filter Carousel (Admin Only)
        if (!isEmployeeMode && allDepartments.size > 1) {
            item {
                val depts = listOf("الكل") + allDepartments
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(depts) { dept ->
                        val isSel = selectedDeptFilter == dept
                        FilterChip(
                            selected = isSel,
                            onClick = { selectedDeptFilter = dept },
                            label = { Text(if (dept == "الكل" && !isAr) "All" else dept, fontSize = 12.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                            )
                        )
                    }
                }
            }
        }

        // Report Grand Totals Banner
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = NavyPrimary)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = t("إجمالي إحصائيات تقرير شهر $selectedMonth", "Monthly Totals ($selectedMonth)", isAr),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        ReportTotalPill(t("حضور", "Present", isAr), "$totalPresentDays", GreenEmerald)
                        ReportTotalPill(t("غياب", "Absent", isAr), "$totalAbsentDays", RedCrimson)
                        ReportTotalPill(t("نص يوم", "Half Day", isAr), "$totalHalfDays", Color(0xFFEC4899))
                        ReportTotalPill(t("عمل فعلي", "Worked", isAr), "$totalActualWorkingDays", Color.White)
                        ReportTotalPill(t("إضافي", "Overtime", isAr), "$totalOvertimeDays", Color(0xFF0D9488))
                        ReportTotalPill(t("سهر O", "Night", isAr), "$totalNightShiftDays", PurpleAccent)
                    }

                    if (totalHalfDays > 0) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = t(
                                "خروج نص يوم هذا الشهر: $totalHalfDays يوم ($totalHalfDayMissedMins دقيقة ناقصة)",
                                "Half-Day Exits This Month: $totalHalfDays days ($totalHalfDayMissedMins mins missed)",
                                isAr
                            ),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFF9A8D4)
                        )
                    }

                    if (totalEstimatedOtPay > 0 || totalEstimatedNightPay > 0) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = t("مستحقات الإضافي: ${formatEgp(totalEstimatedOtPay, isAr, 0)}", "OT Pay: ${formatEgp(totalEstimatedOtPay, isAr, 0)}", isAr),
                                fontSize = 11.sp,
                                color = Color.White.copy(alpha = 0.9f)
                            )
                            Text(
                                text = t("مستحقات السهر: ${formatEgp(totalEstimatedNightPay, isAr, 0)}", "Night Pay: ${formatEgp(totalEstimatedNightPay, isAr, 0)}", isAr),
                                fontSize = 11.sp,
                                color = Color.White.copy(alpha = 0.9f)
                            )
                        }
                    }
                }
            }
        }

        // Monthly Discipline & Attendance Rate Analytics Card
        if (filteredSummaries.isNotEmpty()) {
            item {
                val attendedDays = totalPresentDays + totalLateDays + totalHalfDays
                val attendanceDenominator = attendedDays + totalAbsentDays
                val attendanceRate = if (attendanceDenominator > 0) {
                    (attendedDays.toFloat() / attendanceDenominator.toFloat()).coerceIn(0f, 1f)
                } else 0f
                val punctualityRate = if (attendedDays > 0) {
                    (totalPresentDays.toFloat() / attendedDays.toFloat()).coerceIn(0f, 1f)
                } else 0f
                val attendancePercent = (attendanceRate * 100f).roundToInt()
                val punctualityPercent = (punctualityRate * 100f).roundToInt()

                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("reports_discipline_analytics_card"),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = CardDefaults.outlinedCardBorder()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = t("مؤشرات الانضباط ونسب الحضور الشهرية", "Monthly Discipline & Attendance Analytics", isAr),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )

                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(t("نسبة الحضور الفعلية", "Attendance Rate", isAr), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                Text("$attendancePercent%", fontSize = 11.sp, fontWeight = FontWeight.Black, color = GreenEmerald)
                            }
                            LinearProgressIndicator(
                                progress = { attendanceRate },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(7.dp)
                                    .clip(RoundedCornerShape(4.dp)),
                                color = GreenEmerald,
                                trackColor = GreenEmerald.copy(alpha = 0.16f)
                            )
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(t("نسبة الالتزام بالمواعيد (بدون تأخير/نصف يوم)", "Punctuality Rate (On-Time)", isAr), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                Text("$punctualityPercent%", fontSize = 11.sp, fontWeight = FontWeight.Black, color = TealAccent)
                            }
                            LinearProgressIndicator(
                                progress = { punctualityRate },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(7.dp)
                                    .clip(RoundedCornerShape(4.dp)),
                                color = TealAccent,
                                trackColor = TealAccent.copy(alpha = 0.16f)
                            )
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(t("ساعات الإضافي", "OT Hours", isAr), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    text = "${String.format(Locale.US, "%.1f", totalOvertimeAndNightHours)} ${t("س", "h", isAr)}",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = TealAccent
                                )
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(t("أيام الإجازات", "Leaves", isAr), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    text = "$totalLeaveDays ${t("ي", "d", isAr)}",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = AmberWarning
                                )
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(t("نقص نص يوم", "Half Missed", isAr), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    text = "$totalHalfDayMissedMins ${t("د", "m", isAr)}",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFFEC4899)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Dedicated Admin Monthly Half-Day Exits Card (shows automatically when any employee left half-day in the month)
        if (!isEmployeeMode && halfDayEmployees.isNotEmpty()) {
            item {
                val halfDayColor = Color(0xFFEC4899)
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_half_day_report_card"),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = halfDayColor.copy(alpha = 0.08f)),
                    border = androidx.compose.foundation.BorderStroke(1.2.dp, halfDayColor.copy(alpha = 0.45f))
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AccessTime,
                                    contentDescription = null,
                                    tint = halfDayColor,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = t(
                                        "موظفو انصراف نصف يوم — شهر $selectedMonth",
                                        "Half-Day Early Departures — $selectedMonth",
                                        isAr
                                    ),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = halfDayColor
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(halfDayColor)
                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = t("${halfDayEmployees.size} موظف • $totalHalfDays ي", "${halfDayEmployees.size} emp • ${totalHalfDays}d", isAr),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                            }
                        }

                        halfDayEmployees.forEach { empSum ->
                            val empHalfRecords = halfDayRecordsByEmployee[empSum.employee.id].orEmpty()
                            val empProfile = profilesByEmployeeId[empSum.employee.id] ?: profilesByEmployeeId[0L]
                            val monthlyHours = empProfile?.monthlyWorkingHours ?: 240.0
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.surface)
                                    .border(1.dp, halfDayColor.copy(alpha = 0.28f), RoundedCornerShape(10.dp))
                                    .padding(10.dp)
                                    .testTag("admin_half_day_emp_${empSum.employee.code}")
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            modifier = Modifier.weight(1f),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            EmployeeAvatar(
                                                name = empSum.employee.name,
                                                code = empSum.employee.code,
                                                photoBase64 = empSum.employee.photoBase64,
                                                size = 30.dp,
                                                enablePhotoZoom = false
                                            )
                                            Column {
                                                Text(
                                                    text = "${empSum.employee.name} (${empSum.employee.code})",
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                                Text(
                                                    text = "${empSum.employee.department} • ${empSum.employee.jobTitle}",
                                                    fontSize = 10.sp,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                        Text(
                                            text = t(
                                                "${empSum.halfDays} يوم (${empSum.halfDayMissedMinutesTotal} د)",
                                                "${empSum.halfDays}d (${empSum.halfDayMissedMinutesTotal}m)",
                                                isAr
                                            ),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = halfDayColor
                                        )
                                    }

                                    if (empHalfRecords.isNotEmpty()) {
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            empHalfRecords.forEach { rec ->
                                                val exitTimeFormatted = rec.checkOutTime.trim().takeIf { it.isNotBlank() }?.let {
                                                    ShinshinExitPermissionRenderer.formatArabicTime12h(it)
                                                }
                                                val missedMins = AttendanceRepository.calculateHalfDayMissedMinutes(
                                                    checkInTime = rec.checkInTime,
                                                    checkOutTime = rec.checkOutTime,
                                                    monthlyWorkingHours = monthlyHours,
                                                    explicitDelayMinutes = rec.delayMinutes
                                                )
                                                val chipText = buildString {
                                                    append(rec.date)
                                                    if (!exitTimeFormatted.isNullOrBlank()) {
                                                        append(t(" • مشي $exitTimeFormatted", " • Left $exitTimeFormatted", isAr))
                                                    }
                                                    if (missedMins > 0) {
                                                        append(t(" (ناقص ${missedMins}د)", " (-${missedMins}m)", isAr))
                                                    }
                                                }
                                                Box(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(8.dp))
                                                        .background(halfDayColor.copy(alpha = 0.12f))
                                                        .clickable {
                                                            viewModel.focusEmployeeAndDate(empSum.employee.code, rec.date, openDialog = true)
                                                            onOpenCalendar()
                                                        }
                                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                                        .testTag("admin_half_day_date_${empSum.employee.code}_${rec.date}")
                                                ) {
                                                    Text(
                                                        text = chipText,
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = halfDayColor
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // List of Employee Summaries
        item {
            Text(
                text = t("كشف الموظفين المفصل (${filteredSummaries.size} موظف):", "Employee Breakdown (${filteredSummaries.size}):", isAr),
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        if (filteredSummaries.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = t("لا توجد بيانات متاحة لهذا القسم أو الشهر.", "No data for this department or month.", isAr),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.sp
                    )
                }
            }
        } else {
            items(filteredSummaries, key = { it.employee.id }) { summary ->
                val empHalfRecs = halfDayRecordsByEmployee[summary.employee.id].orEmpty()
                val empMonthlyHours = (profilesByEmployeeId[summary.employee.id] ?: profilesByEmployeeId[0L])?.monthlyWorkingHours ?: 240.0
                EmployeeSummaryCard(
                    summary = summary,
                    isAr = isAr,
                    halfDayRecords = empHalfRecs,
                    monthlyWorkingHours = empMonthlyHours,
                    onOpenHalfDayDate = { dateStr ->
                        viewModel.focusEmployeeAndDate(summary.employee.code, dateStr, openDialog = true)
                        onOpenCalendar()
                    }
                )
            }
        }
    }
}

@Composable
fun ReportTotalPill(
    title: String,
    value: String,
    accentColor: Color
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text = title, fontSize = 10.sp, color = Color.White.copy(alpha = 0.7f))
        Text(text = value, fontSize = 14.sp, fontWeight = FontWeight.Black, color = accentColor)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EmployeeSummaryCard(
    summary: MonthlySummary,
    isAr: Boolean = true,
    halfDayRecords: List<AttendanceRecord> = emptyList(),
    monthlyWorkingHours: Double = 240.0,
    onOpenHalfDayDate: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val halfDayColor = Color(0xFFEC4899)
    val effectiveHalfDays = maxOf(summary.halfDays, halfDayRecords.size)
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        border = CardDefaults.outlinedCardBorder()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    EmployeeAvatar(
                        name = summary.employee.name,
                        code = summary.employee.code,
                        photoBase64 = summary.employee.photoBase64,
                        size = 42.dp,
                        enablePhotoZoom = true
                    )
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = summary.employee.name,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "(${summary.employee.code})",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = "${summary.employee.department} • ${summary.employee.jobTitle}",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(GreenEmerald.copy(alpha = 0.12f))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = t("${summary.presentDays} يوم حضور", "${summary.presentDays} Present", isAr),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = GreenEmerald
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                    .padding(8.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(t("حضور", "Pres.", isAr), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("${summary.presentDays}", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = GreenEmerald)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(t("غياب", "Abs.", isAr), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("${summary.absentDays}", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (summary.absentDays > 0) RedCrimson else MaterialTheme.colorScheme.onSurface)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(t("نص يوم", "Half", isAr), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("$effectiveHalfDays", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (effectiveHalfDays > 0) halfDayColor else MaterialTheme.colorScheme.onSurface)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(t("عمل فعلي", "Worked", isAr), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("${summary.actualWorkingDays}", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(t("إضافي", "Overtime", isAr), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("${summary.overtimeDays}", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0D9488))
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(t("سهر O", "Night", isAr), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("${summary.nightShiftDays}", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = PurpleAccent)
                }
            }

            if (effectiveHalfDays > 0) {
                Spacer(modifier = Modifier.height(8.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(halfDayColor.copy(alpha = 0.10f))
                        .border(0.8.dp, halfDayColor.copy(alpha = 0.3f), RoundedCornerShape(8.dp))
                        .padding(8.dp)
                        .testTag("report_emp_half_day_${summary.employee.code}")
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = t(
                                "خروج نصف يوم: $effectiveHalfDays يوم (${summary.halfDayMissedMinutesTotal} د ناقصة)",
                                "Half-Day Exits: $effectiveHalfDays days (${summary.halfDayMissedMinutesTotal}m missed)",
                                isAr
                            ),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = halfDayColor
                        )
                        if (halfDayRecords.isNotEmpty()) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                halfDayRecords.forEach { rec ->
                                    val leaveTime = rec.checkOutTime.trim().takeIf { it.isNotBlank() }?.let {
                                        ShinshinExitPermissionRenderer.formatArabicTime12h(it)
                                    }
                                    val missed = AttendanceRepository.calculateHalfDayMissedMinutes(
                                        checkInTime = rec.checkInTime,
                                        checkOutTime = rec.checkOutTime,
                                        monthlyWorkingHours = monthlyWorkingHours,
                                        explicitDelayMinutes = rec.delayMinutes
                                    )
                                    val label = buildString {
                                        append(rec.date)
                                        if (!leaveTime.isNullOrBlank()) {
                                            append(t(" • مشي $leaveTime", " • Left $leaveTime", isAr))
                                        }
                                        if (missed > 0) {
                                            append(" (-${missed}د)")
                                        }
                                    }
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(halfDayColor.copy(alpha = 0.14f))
                                            .clickable { onOpenHalfDayDate(rec.date) }
                                            .padding(horizontal = 6.dp, vertical = 3.dp)
                                    ) {
                                        Text(
                                            text = label,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = halfDayColor
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (summary.estimatedOvertimePay > 0 || summary.estimatedNightShiftPay > 0 || summary.totalMealsAmount > 0) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    if (summary.estimatedOvertimePay > 0) {
                        Text(
                            text = t("بدل إضافي: ${formatEgp(summary.estimatedOvertimePay, isAr, 0)}", "OT Pay: ${formatEgp(summary.estimatedOvertimePay, isAr, 0)}", isAr),
                            fontSize = 11.sp,
                            color = Color(0xFF0D9488),
                            fontWeight = FontWeight.Medium
                        )
                    }
                    if (summary.estimatedNightShiftPay > 0) {
                        Text(
                            text = t("بدل سهر: ${formatEgp(summary.estimatedNightShiftPay, isAr, 0)}", "Night Pay: ${formatEgp(summary.estimatedNightShiftPay, isAr, 0)}", isAr),
                            fontSize = 11.sp,
                            color = PurpleAccent,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }
    }
}
