package com.example.ui.payroll

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.cloud.CloudAuthCrypto
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.export.ExcelExportHelper
import com.example.data.model.MonthlyPayrollBreakdown
import com.example.data.payroll.EgyptianTaxEngine
import com.example.data.payroll.PayrollCalculator
import com.example.ui.MainViewModel
import com.example.ui.components.EmployeeSalarySelectorStrip
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.GreenEmerald
import com.example.ui.theme.LocalAppLocale
import com.example.ui.theme.PurpleAccent
import com.example.ui.theme.RedCrimson
import com.example.ui.theme.TealAccent
import com.example.ui.theme.formatEgp
import com.example.ui.theme.t
import java.util.Locale
import kotlin.math.max

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SalaryHistoryScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val isAr = LocalAppLocale.current.isArabic
    val isEmployeeMode by viewModel.isEmployeeMode.collectAsStateWithLifecycle()
    val employeeCanEditSalary by viewModel.employeeCanEditSalary.collectAsStateWithLifecycle()
    val canEditSalary = !isEmployeeMode || employeeCanEditSalary
    val history by viewModel.yearlyPayrollHistory.collectAsStateWithLifecycle()
    val selectedYear by viewModel.selectedYear.collectAsStateWithLifecycle()
    val currentBreakdown by viewModel.currentPayrollBreakdown.collectAsStateWithLifecycle()
    val targetId by viewModel.salarySettingsTargetId.collectAsStateWithLifecycle()
    val allEmployees by viewModel.allEmployees.collectAsStateWithLifecycle()
    val allProfiles by viewModel.allSalaryProfiles.collectAsStateWithLifecycle()
    val targetEmployee = allEmployees.find { it.id == targetId }

    var payslipTargetBreakdown by remember { mutableStateOf<MonthlyPayrollBreakdown?>(null) }
    var showReferenceTestDialog by remember { mutableStateOf(false) }

    Scaffold(
        contentWindowInsets = WindowInsets.navigationBars,
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0, 0, 0, 0),
                title = {
                    Column {
                        Text(
                            text = t("سجل المرتبات ومقارنة المفردات ($selectedYear)", "Salary History & Payslips ($selectedYear)", isAr),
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
                    IconButton(onClick = { showReferenceTestDialog = true }) {
                        Icon(Icons.Default.Science, contentDescription = "Payslip Benchmark", tint = MaterialTheme.colorScheme.secondary)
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

            // Visual Bar Chart Comparison
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = CardDefaults.outlinedCardBorder()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = t("مقارنة الشهور بالرسم البياني (الإجمالي vs الصافي)", "Monthly Gross vs Net Comparison Chart", isAr),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            LegendDot(t("إجمالي المرتب", "Gross", isAr), MaterialTheme.colorScheme.primary)
                            LegendDot(t("صافي القبض", "Net Pay", isAr), GreenEmerald)
                            LegendDot(t("الضريبة", "Tax", isAr), RedCrimson)
                        }
                        Spacer(modifier = Modifier.height(12.dp))

                        if (history.isEmpty()) {
                            Text(
                                text = t("لا توجد بيانات شهور مسجلة بعد لعرض الرسم البياني.", "No monthly records available yet.", isAr),
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 24.dp)
                            )
                        } else {
                            SalaryComparisonChart(breakdowns = history, grossBarColor = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }

            // Actual Payslip Comparison Card
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)),
                    border = CardDefaults.outlinedCardBorder()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = t("مطابقة مفردات المرتب الفعلية والبيانات المرجعية", "Actual Payslip Comparison & Reference Check", isAr),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = t("أدخل أرقام مفردات مرتبك الفعلية لأي شهر لمقارنتها بحساب التطبيق، أو اختبر الضريبة على بيانات أغسطس وسبتمبر المرجعية.", "Enter your actual payslip numbers for any month to compare against app calculations, or run the August/September legal tax verification.", isAr),
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            if (canEditSalary) {
                                Button(
                                    onClick = { payslipTargetBreakdown = currentBreakdown },
                                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.CompareArrows, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(t("مطابقة الشهر الحالي", "Compare Current", isAr), fontSize = 11.sp)
                                }
                            }
                            OutlinedButton(
                                onClick = { showReferenceTestDialog = true },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.Science, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(t("اختبار أغسطس/سبتمبر", "Test Aug/Sep", isAr), fontSize = 11.sp)
                            }
                        }
                    }
                }
            }

            // Annual Export Buttons
            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            viewModel.exportPayrollPdf(annual = true) { file ->
                                if (file != null) ExcelExportHelper.shareExportedFile(context, file, "application/pdf")
                                else Toast.makeText(context, t("فشل تصدير التقرير السنوي", "Annual PDF Export Failed", isAr), Toast.LENGTH_SHORT).show()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = RedCrimson),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(t("التقرير السنوي PDF", "Annual PDF", isAr), fontSize = 11.sp)
                    }
                    Button(
                        onClick = {
                            viewModel.exportPayrollCsv(annual = true) { file ->
                                if (file != null) ExcelExportHelper.shareExportedFile(context, file, "text/csv")
                                else Toast.makeText(context, t("فشل تصدير Excel", "Annual Excel Export Failed", isAr), Toast.LENGTH_SHORT).show()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = GreenEmerald),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.TableChart, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(t("التقرير السنوي Excel", "Annual Excel", isAr), fontSize = 11.sp)
                    }
                }
            }

            // Monthly History Breakdown Cards
            items(history.reversed(), key = { it.month }) { item ->
                HistoryMonthCard(
                    item = item,
                    canEditSalary = canEditSalary,
                    isAr = isAr,
                    onComparePayslip = { payslipTargetBreakdown = item }
                )
            }
        }
    }

    if (payslipTargetBreakdown != null) {
        PayslipComparisonDialog(
            breakdown = payslipTargetBreakdown!!,
            isAr = isAr,
            onDismiss = { payslipTargetBreakdown = null },
            onSaveActual = { g, ins, tx, nt ->
                viewModel.saveActualPayslipForMonth(
                    month = payslipTargetBreakdown!!.month,
                    actualGross = g,
                    actualInsurance = ins,
                    actualTax = tx,
                    actualNet = nt
                ) {
                    payslipTargetBreakdown = null
                }
            }
        )
    }

    if (showReferenceTestDialog) {
        ReferencePayslipVerificationDialog(
            isAr = isAr,
            onDismiss = { showReferenceTestDialog = false }
        )
    }
}

@Composable
private fun LegendDot(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = Modifier.size(10.dp).background(color, RoundedCornerShape(3.dp)))
        Spacer(modifier = Modifier.width(4.dp))
        Text(label, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SalaryComparisonChart(breakdowns: List<MonthlyPayrollBreakdown>, grossBarColor: Color) {
    val maxVal = max(1.0, breakdowns.maxOfOrNull { max(it.grossSalary, it.netSalary) } ?: 1.0)
    Column {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(160.dp)
        ) {
            val count = breakdowns.size.coerceAtLeast(1)
            val groupWidth = size.width / count
            val barWidth = (groupWidth * 0.24f).coerceAtMost(28f)
            val chartHeight = size.height - 16f

            drawLine(
                color = Color.Gray.copy(alpha = 0.3f),
                start = Offset(0f, chartHeight),
                end = Offset(size.width, chartHeight),
                strokeWidth = 2f
            )

            breakdowns.forEachIndexed { idx, b ->
                val centerX = idx * groupWidth + groupWidth / 2f
                val grossH = ((b.grossSalary / maxVal) * (chartHeight - 10f)).toFloat()
                val netH = ((b.netSalary / maxVal) * (chartHeight - 10f)).toFloat()
                val taxH = ((b.monthlyTax / maxVal) * (chartHeight - 10f)).toFloat()

                drawRoundRect(
                    color = grossBarColor,
                    topLeft = Offset(centerX - barWidth * 1.6f, chartHeight - grossH),
                    size = Size(barWidth, grossH),
                    cornerRadius = CornerRadius(4f, 4f)
                )
                drawRoundRect(
                    color = GreenEmerald,
                    topLeft = Offset(centerX - barWidth * 0.4f, chartHeight - netH),
                    size = Size(barWidth, netH),
                    cornerRadius = CornerRadius(4f, 4f)
                )
                drawRoundRect(
                    color = RedCrimson,
                    topLeft = Offset(centerX + barWidth * 0.8f, chartHeight - taxH),
                    size = Size(barWidth, taxH),
                    cornerRadius = CornerRadius(4f, 4f)
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            breakdowns.forEach { b ->
                Text(b.month.takeLast(2), fontSize = 10.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun HistoryMonthCard(
    item: MonthlyPayrollBreakdown,
    canEditSalary: Boolean = true,
    isAr: Boolean,
    onComparePayslip: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = CardDefaults.outlinedCardBorder()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(item.month, fontSize = 16.sp, fontWeight = FontWeight.Black, color = MaterialTheme.colorScheme.primary)
                if (canEditSalary) {
                    OutlinedButton(onClick = onComparePayslip, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)) {
                        Text(t("مطابقة مفردات", "Compare Payslip", isAr), fontSize = 11.sp)
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                StatChip(t("الإجمالي", "Gross", isAr), formatEgp(item.grossSalary, isAr, 0), MaterialTheme.colorScheme.primary)
                StatChip(t("الضريبة", "Tax", isAr), formatEgp(item.monthlyTax, isAr, 0), RedCrimson)
                StatChip(t("التأمين", "Insurance", isAr), formatEgp(item.socialInsurance, isAr, 0), AmberWarning)
                StatChip(t("الصافي", "Net", isAr), formatEgp(item.netSalary, isAr, 0), GreenEmerald)
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("${t("سهرات:", "Night:", isAr)} ${item.nightShiftCount}", fontSize = 11.sp, color = PurpleAccent)
                Text("${t("سبت:", "Sat:", isAr)} ${item.saturdayCount + item.saturdayWithNightCount}", fontSize = 11.sp, color = TealAccent)
                Text("${t("بيات:", "Overnight:", isAr)} ${item.overnightCount}", fontSize = 11.sp, color = Color(0xFF7C3AED))
                Text("${t("س. إضافي:", "OT Hrs:", isAr)} ${String.format(Locale.US, "%.1f", item.totalOvertimeHours)}", fontSize = 11.sp)
                Text("${t("وجبات:", "Meals:", isAr)} ${formatEgp(item.overtimeMealsAmount, isAr, 0)}", fontSize = 11.sp, color = AmberWarning)
            }

            if (item.actualNetSalary != null) {
                val diff = item.netSalary - item.actualNetSalary
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(GreenEmerald.copy(alpha = 0.08f), RoundedCornerShape(8.dp))
                        .padding(8.dp)
                ) {
                    Text(
                        text = "${t("المفردات الفعلية — الإجمالي:", "Actual Payslip — Gross:", isAr)} ${formatEgp(item.actualGrossSalary ?: 0.0, isAr, 0)} | ${t("الصافي:", "Net:", isAr)} ${formatEgp(item.actualNetSalary, isAr, 0)} (${t("الفرق:", "Diff:", isAr)} ${String.format(Locale.US, "%+.2f", diff)})",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
private fun StatChip(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = color)
    }
}

@Composable
private fun PayslipComparisonDialog(
    breakdown: MonthlyPayrollBreakdown,
    isAr: Boolean,
    onDismiss: () -> Unit,
    onSaveActual: (Double?, Double?, Double?, Double?) -> Unit
) {
    var actualGross by remember { mutableStateOf(breakdown.actualGrossSalary?.toString() ?: "") }
    var actualIns by remember { mutableStateOf(breakdown.actualSocialInsurance?.toString() ?: "") }
    var actualTax by remember { mutableStateOf(breakdown.actualTax?.toString() ?: "") }
    var actualNet by remember { mutableStateOf(breakdown.actualNetSalary?.toString() ?: "") }

    val g = actualGross.toDoubleOrNull()
    val ins = actualIns.toDoubleOrNull()
    val tx = actualTax.toDoubleOrNull()
    val nt = actualNet.toDoubleOrNull()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${t("مطابقة مفردات", "Payslip Match", isAr)} ${breakdown.month}", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("${t("حساب التطبيق — الصافي:", "App Net:", isAr)} ${formatEgp(breakdown.netSalary, isAr)} | ${t("الضريبة:", "Tax:", isAr)} ${formatEgp(breakdown.monthlyTax, isAr)}", fontSize = 11.sp, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)

                OutlinedTextField(value = actualGross, onValueChange = { actualGross = it }, label = { Text(t("الإجمالي الفعلي", "Actual Gross", isAr)) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
                OutlinedTextField(value = actualIns, onValueChange = { actualIns = it }, label = { Text(t("التأمين الفعلي", "Actual Insurance", isAr)) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
                OutlinedTextField(value = actualTax, onValueChange = { actualTax = it }, label = { Text(t("الضريبة الفعلية", "Actual Tax", isAr)) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
                OutlinedTextField(value = actualNet, onValueChange = { actualNet = it }, label = { Text(t("الصافي الفعلي", "Actual Net", isAr)) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)

                if (g != null && tx != null && nt != null) {
                    val comp = PayrollCalculator.compareWithActualPayslip(breakdown, g, ins ?: 0.0, tx, nt)
                    Text(
                        text = "${t("الفرق: إجمالي", "Diff: Gross", isAr)} ${String.format(Locale.US, "%+.2f", comp.grossDiff)} | ${t("ضريبة", "Tax", isAr)} ${String.format(Locale.US, "%+.2f", comp.taxDiff)} | ${t("صافي", "Net", isAr)} ${String.format(Locale.US, "%+.2f", comp.netDiff)}",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (kotlin.math.abs(comp.netDiff) < 5.0) GreenEmerald else AmberWarning
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = { onSaveActual(g, ins, tx, nt) }, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)) {
                Text(t("حفظ المطابقة", "Save Comparison", isAr))
            }
        },
        dismissButton = { OutlinedButton(onClick = onDismiss) { Text(t("إغلاق", "Close", isAr)) } }
    )
}

@Composable
private fun ReferencePayslipVerificationDialog(isAr: Boolean, onDismiss: () -> Unit) {
    val augTax = EgyptianTaxEngine.calculateMonthlyPayrollTax(
        taxYear = 2025,
        monthlyGrossIncome = 21202.0,
        monthlyTaxableEarnings = 21202.0,
        monthlyTaxExemptEarnings = 0.0,
        monthlyDeductibleInsurance = 1210.0
    )
    val augNet = 21202.0 - 1210.0 - augTax.monthlyTax

    val sepTax = EgyptianTaxEngine.calculateMonthlyPayrollTax(
        taxYear = 2025,
        monthlyGrossIncome = 18675.0,
        monthlyTaxableEarnings = 18675.0,
        monthlyTaxExemptEarnings = 0.0,
        monthlyDeductibleInsurance = 1210.0
    )
    val sepNet = 18675.0 - 1210.0 - sepTax.monthlyTax

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(t("نتائج اختبار البيانات المرجعية (أغسطس وسبتمبر)", "Reference Payslips Legal Verification", isAr), fontWeight = FontWeight.Bold, fontSize = 15.sp) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(t("القانون المطبق: قانون الضرائب المصري 7 لسنة 2024 (إعفاء شخصي 20,000 ج.م + الشريحة المعفاة 40,000 ج.م):", "Applied Law: Egyptian Law 7/2024 (20,000 Personal Exemption + 40,000 0% Bracket):", isAr), fontSize = 11.sp)
                HorizontalDivider()
                Text(t("أغسطس (المرجعي: إجمالي 21202 | تأمين 1210 | ضريبة 2852 | صافي 17140):", "August (Ref: Gross 21202 | Ins 1210 | Tax 2852 | Net 17140):", isAr), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Text(
                    "${t("محسوب التطبيق -> ضريبة:", "App Tax:", isAr)} ${String.format(Locale.US, "%.2f", augTax.monthlyTax)} ${t("ج.م", "EGP", isAr)} | ${t("صافي:", "Net:", isAr)} ${String.format(Locale.US, "%.2f", augNet)} ${t("ج.م", "EGP", isAr)}",
                    fontSize = 12.sp,
                    color = GreenEmerald,
                    fontWeight = FontWeight.Black
                )
                HorizontalDivider()
                Text(t("سبتمبر (المرجعي: إجمالي 18675 | تأمين 1210 | ضريبة 2305 | صافي 15160):", "September (Ref: Gross 18675 | Ins 1210 | Tax 2305 | Net 15160):", isAr), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Text(
                    "${t("محسوب التطبيق -> ضريبة:", "App Tax:", isAr)} ${String.format(Locale.US, "%.2f", sepTax.monthlyTax)} ${t("ج.م", "EGP", isAr)} | ${t("صافي:", "Net:", isAr)} ${String.format(Locale.US, "%.2f", sepNet)} ${t("ج.م", "EGP", isAr)}",
                    fontSize = 12.sp,
                    color = GreenEmerald,
                    fontWeight = FontWeight.Black
                )
            }
        },
        confirmButton = {
            Button(onClick = onDismiss, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)) {
                Text(t("تم", "OK", isAr))
            }
        }
    )
}
