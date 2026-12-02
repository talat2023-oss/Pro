package com.example.ui.overtime

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.AttendanceRecord
import com.example.data.model.Employee
import com.example.data.model.SalaryProfile
import com.example.data.payroll.PayrollCalculator
import com.example.data.repository.AttendanceRepository
import com.example.ui.MainViewModel
import com.example.ui.calendar.EditDayAttendanceDialog
import com.example.ui.components.AttendanceBadge
import com.example.ui.components.ConfirmDeleteDialog
import com.example.ui.components.EmployeeAvatar
import com.example.ui.components.MonthYearSelector
import com.example.ui.components.StatCard
import com.example.ui.theme.GreenEmerald
import com.example.ui.theme.LocalAppLocale
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.PurpleAccent
import com.example.ui.theme.RedCrimson
import com.example.ui.theme.formatEgp
import com.example.ui.theme.t
import java.util.Locale

private data class OvertimeAggregatedStats(
    val totalOvertimeHours: Double = 0.0,
    val totalOvertimePayExcludingMeals: Double = 0.0,
    val overtimeMealsCount: Int = 0,
    val overtimeMealsAmount: Double = 0.0,
    val nightShiftCount: Int = 0,
    val nightShiftPay: Double = 0.0,
    val saturdayCount: Int = 0,
    val saturdayPay: Double = 0.0,
    val saturdayWithNightCount: Int = 0,
    val saturdayWithNightPay: Double = 0.0,
    val overnightCount: Int = 0,
    val overnightPay: Double = 0.0,
    val fridayHolidayCount: Int = 0,
    val fridayHolidayPay: Double = 0.0
)

@Composable
fun OvertimeScreen(
    viewModel: MainViewModel,
    onOpenSalaryCalculator: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val isAr = LocalAppLocale.current.isArabic
    val activeEmployees by viewModel.activeEmployees.collectAsStateWithLifecycle()
    val allEmployees by viewModel.allEmployees.collectAsStateWithLifecycle()
    val selectedMonth by viewModel.selectedMonth.collectAsStateWithLifecycle()
    val overtimeRecords by viewModel.overtimeAndNightRecords.collectAsStateWithLifecycle()
    val currentMonthRecords by viewModel.currentMonthRecords.collectAsStateWithLifecycle()
    val symbols by viewModel.allSymbols.collectAsStateWithLifecycle()
    val weeklyRestDays by viewModel.weeklyRestDays.collectAsStateWithLifecycle()
    val holidays by viewModel.allHolidays.collectAsStateWithLifecycle()
    val standardCheckOutTime by viewModel.standardCheckOutTime.collectAsStateWithLifecycle()
    val standardCheckInTime by viewModel.standardCheckInTime.collectAsStateWithLifecycle()
    val allSalaryProfiles by viewModel.allSalaryProfiles.collectAsStateWithLifecycle()
    val allCustomItems by viewModel.allSalaryItems.collectAsStateWithLifecycle()

    val employeeMap = remember(allEmployees) { allEmployees.associateBy { it.id } }
    val profileByEmpId = remember(allEmployees, allSalaryProfiles) {
        allEmployees.associate { emp ->
            emp.id to AttendanceRepository.resolveProfileForEmployee(emp, allSalaryProfiles)
        }
    }
    val defaultTemplateProfile = remember(allSalaryProfiles) {
        allSalaryProfiles.find { it.employeeId == 0L } ?: SalaryProfile(employeeId = 0L)
    }

    var selectedEmployeeFilter by remember { mutableStateOf<Long?>(null) }

    val filteredRecords = remember(overtimeRecords, selectedEmployeeFilter) {
        if (selectedEmployeeFilter == null) overtimeRecords
        else overtimeRecords.filter { it.employeeId == selectedEmployeeFilter }
    }

    val aggregatedStats = remember(
        selectedEmployeeFilter,
        activeEmployees,
        allEmployees,
        currentMonthRecords,
        allSalaryProfiles,
        allCustomItems,
        holidays,
        weeklyRestDays,
        standardCheckOutTime,
        standardCheckInTime,
        symbols,
        selectedMonth
    ) {
        val targetEmps = if (selectedEmployeeFilter != null) {
            allEmployees.filter { it.id == selectedEmployeeFilter }
        } else {
            activeEmployees
        }
        val bds = targetEmps.map { emp ->
            val prof = AttendanceRepository.resolveProfileForEmployee(emp, allSalaryProfiles)
            val empRecs = currentMonthRecords.filter { it.employeeId == emp.id }
            val empItems = allCustomItems.filter { it.employeeId == 0L || it.employeeId == emp.id }
            PayrollCalculator.calculateMonthlyPayroll(
                month = selectedMonth,
                profile = prof,
                records = empRecs,
                customItems = empItems,
                holidays = holidays,
                weeklyRestDays = weeklyRestDays,
                standardCheckOutTime = standardCheckOutTime,
                symbols = symbols,
                standardCheckInTime = standardCheckInTime
            )
        }
        OvertimeAggregatedStats(
            totalOvertimeHours = bds.sumOf { it.totalOvertimeHours },
            totalOvertimePayExcludingMeals = bds.sumOf { it.totalOvertimePayExcludingMeals },
            overtimeMealsCount = bds.sumOf { it.overtimeMealsCount },
            overtimeMealsAmount = bds.sumOf { it.overtimeMealsAmount },
            nightShiftCount = bds.sumOf { it.nightShiftCount },
            nightShiftPay = bds.sumOf { it.nightShiftPay },
            saturdayCount = bds.sumOf { it.saturdayCount },
            saturdayPay = bds.sumOf { it.saturdayPay },
            saturdayWithNightCount = bds.sumOf { it.saturdayWithNightCount },
            saturdayWithNightPay = bds.sumOf { it.saturdayWithNightPay },
            overnightCount = bds.sumOf { it.overnightCount },
            overnightPay = bds.sumOf { it.overnightPay },
            fridayHolidayCount = bds.sumOf { it.fridayWorkCount + it.officialHolidayWorkCount },
            fridayHolidayPay = bds.sumOf { it.fridayWorkPay + it.officialHolidayWorkPay }
        )
    }

    var recordToEdit by remember { mutableStateOf<AttendanceRecord?>(null) }
    var recordToDelete by remember { mutableStateOf<AttendanceRecord?>(null) }
    var showQuickLogDialog by remember { mutableStateOf(false) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        floatingActionButton = {
            Button(
                onClick = { showQuickLogDialog = true },
                colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.testTag("quick_log_overtime_btn")
            ) {
                Icon(imageVector = Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(t("تسجيل سهر / بيات / إضافي", "Log Overtime", isAr), fontWeight = FontWeight.Bold)
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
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

            // Employee Filter Carousel
            item {
                Column {
                    Text(
                        text = t("تصفية حسب الموظف:", "Filter by Employee:", isAr),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Spacer(modifier = Modifier.height(6.dp))

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            FilterChip(
                                selected = selectedEmployeeFilter == null,
                                onClick = { selectedEmployeeFilter = null },
                                label = { Text(t("جميع الموظفين", "All Employees", isAr)) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                                )
                            )
                        }
                        items(activeEmployees, key = { it.id }) { emp ->
                            val isSelected = selectedEmployeeFilter == emp.id
                            FilterChip(
                                selected = isSelected,
                                onClick = { selectedEmployeeFilter = emp.id },
                                leadingIcon = {
                                    EmployeeAvatar(
                                        name = emp.name,
                                        code = emp.code,
                                        photoBase64 = emp.photoBase64,
                                        size = 20.dp,
                                        enablePhotoZoom = false
                                    )
                                },
                                label = { Text("${emp.name} (${emp.code})") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                                )
                            )
                        }
                    }
                }
            }

            // Detailed Overtime & Meals Summary Card (Section 10)
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        StatCard(
                            title = t("إجمالي ساعات الإضافي", "Total OT Hours", isAr),
                            value = String.format(Locale.US, "%.1f", aggregatedStats.totalOvertimeHours),
                            subtitle = formatEgp(aggregatedStats.totalOvertimePayExcludingMeals, isAr),
                            icon = Icons.Default.Speed,
                            accentColor = Color(0xFF0D9488),
                            modifier = Modifier.weight(1f)
                        )
                        StatCard(
                            title = t("وجبات الإضافي", "Overtime Meals", isAr),
                            value = "${aggregatedStats.overtimeMealsCount}",
                            subtitle = formatEgp(aggregatedStats.overtimeMealsAmount, isAr),
                            icon = Icons.Default.Restaurant,
                            accentColor = PurpleAccent,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // Detailed Categories Breakdown Card
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = CardDefaults.outlinedCardBorder()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = t("تفصيل الإضافي والسهرات والبيات والسبت ($selectedMonth):", "Detailed Overtime Breakdown ($selectedMonth):", isAr),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            OvertimeDetailLine(t("السهرات العادية (3س = 4.40x)", "Night Shifts (3h = 4.40x)", isAr), "${aggregatedStats.nightShiftCount}", formatEgp(aggregatedStats.nightShiftPay, isAr), PurpleAccent)
                            OvertimeDetailLine(t("عمل السبت العادي (16س)", "Saturday Work (16h)", isAr), "${aggregatedStats.saturdayCount}", formatEgp(aggregatedStats.saturdayPay, isAr), Color(0xFF0D9488))
                            OvertimeDetailLine(t("السبت + السهرة (22س)", "Saturday + Night (22h)", isAr), "${aggregatedStats.saturdayWithNightCount}", formatEgp(aggregatedStats.saturdayWithNightPay, isAr), MaterialTheme.colorScheme.primary)
                            OvertimeDetailLine(t("البيات (25.5س بدون وجبة)", "Overnight (25.5h, 0 meal)", isAr), "${aggregatedStats.overnightCount}", formatEgp(aggregatedStats.overnightPay, isAr), Color(0xFF7C3AED))
                            OvertimeDetailLine(t("الجمعة والإجازات الرسمية", "Friday & Official Holidays", isAr), "${aggregatedStats.fridayHolidayCount}", formatEgp(aggregatedStats.fridayHolidayPay, isAr), GreenEmerald)

                            Spacer(modifier = Modifier.height(4.dp))
                            OutlinedButton(
                                onClick = onOpenSalaryCalculator,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth().testTag("overtime_open_calculator_btn")
                            ) {
                                Icon(Icons.Default.Calculate, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = t("عرض التأثير على صافي المرتب والضريبة", "View Salary & Tax Impact", isAr),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }

            // List Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = t("سجلات الإضافي والسهر والبيات (${filteredRecords.size})", "Overtime & Shift Logs (${filteredRecords.size})", isAr),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
            }

            if (filteredRecords.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = t("لا توجد سجلات إضافي أو سهر أو بيات في هذا الشهر.", "No overtime or shift records this month.", isAr),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp
                        )
                    }
                }
            } else {
                items(filteredRecords, key = { it.id }) { record ->
                    val emp = employeeMap[record.employeeId]
                    val empProf = profileByEmpId[record.employeeId] ?: defaultTemplateProfile
                    val workingHours = if (empProf.monthlyWorkingHours > 0) empProf.monthlyWorkingHours else 240.0
                    val empHourly = if (empProf.basicSalary > 0) empProf.basicSalary / workingHours else 0.0
                    OvertimeRecordCard(
                        record = record,
                        employee = emp,
                        symbolsList = symbols,
                        hourlyRate = empHourly,
                        salaryProfile = empProf,
                        isAr = isAr,
                        onEdit = { recordToEdit = record },
                        onDelete = { recordToDelete = record }
                    )
                }
            }
        }
    }

    if (recordToEdit != null) {
        val emp = employeeMap[recordToEdit!!.employeeId]
        if (emp != null) {
            val empProf = profileByEmpId[emp.id] ?: defaultTemplateProfile
            EditDayAttendanceDialog(
                employee = emp,
                date = recordToEdit!!.date,
                currentRecord = recordToEdit,
                symbols = symbols,
                weeklyRestDays = weeklyRestDays,
                holidays = holidays,
                standardCheckOutTime = standardCheckOutTime,
                standardCheckInTime = standardCheckInTime,
                salaryProfile = empProf,
                onDismiss = { recordToEdit = null },
                onSave = { updated ->
                    viewModel.saveDayAttendance(updated) {
                        recordToEdit = null
                    }
                },
                onDelete = {
                    viewModel.deleteDayAttendance(emp.id, recordToEdit!!.date) {
                        recordToEdit = null
                    }
                }
            )
        }
    }

    if (recordToDelete != null) {
        val emp = employeeMap[recordToDelete!!.employeeId]
        ConfirmDeleteDialog(
            title = t("مسح سجل السهر والإضافي", "Delete Overtime Record", isAr),
            message = t("هل تريد مسح سجل يوم ${recordToDelete!!.date} للموظف \"${emp?.name ?: ""}\"؟", "Delete record on ${recordToDelete!!.date}?", isAr),
            onConfirm = {
                viewModel.deleteDayAttendance(recordToDelete!!.employeeId, recordToDelete!!.date) {
                    recordToDelete = null
                }
            },
            onDismiss = { recordToDelete = null }
        )
    }

    if (showQuickLogDialog && activeEmployees.isNotEmpty()) {
        QuickLogOvertimeDialog(
            employees = activeEmployees,
            currentMonth = selectedMonth,
            isAr = isAr,
            onDismiss = { showQuickLogDialog = false },
            onSave = { rec ->
                viewModel.saveDayAttendance(rec) {
                    showQuickLogDialog = false
                }
            }
        )
    }
}

@Composable
private fun OvertimeDetailLine(label: String, count: String, amount: String, color: Color) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        Text(text = "× $count", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = color)
        Spacer(modifier = Modifier.width(10.dp))
        Text(text = amount, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
fun OvertimeRecordCard(
    record: AttendanceRecord,
    employee: Employee?,
    symbolsList: List<com.example.data.model.AttendanceSymbolItem> = emptyList(),
    hourlyRate: Double = 0.0,
    salaryProfile: SalaryProfile = SalaryProfile(),
    isAr: Boolean = true,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val mealAmt = salaryProfile.overtimeMealAmount
    val nightMultSum = PayrollCalculator.parseNightShiftMultipliers(salaryProfile).sum()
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
                        name = employee?.name ?: t("موظف", "Emp", isAr),
                        code = employee?.code ?: "",
                        photoBase64 = employee?.photoBase64 ?: "",
                        size = 36.dp,
                        enablePhotoZoom = true
                    )
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = employee?.name ?: t("موظف #${record.employeeId}", "Emp #${record.employeeId}", isAr),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "(${employee?.code ?: "-"})",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = t("تاريخ: ${record.date}  |  الحالة: ${record.status}", "Date: ${record.date} | Status: ${record.status}", isAr),
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    AttendanceBadge(symbolCode = record.status, symbolsList = symbolsList, size = 26.dp)
                    Spacer(modifier = Modifier.width(6.dp))
                    IconButton(onClick = onEdit, modifier = Modifier.size(30.dp)) {
                        Icon(imageVector = Icons.Default.Edit, contentDescription = t("تعديل", "Edit", isAr), tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(30.dp)) {
                        Icon(imageVector = Icons.Default.Delete, contentDescription = t("حذف", "Delete", isAr), tint = RedCrimson, modifier = Modifier.size(16.dp))
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Type tags (Overnight, Sat, Sat+Night, Night, Manual OT)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                when {
                    record.isOvernightWork || record.status.equals("Ns", ignoreCase = true) || record.status == "ON" -> {
                        val overnightHrs = salaryProfile.overnightHours
                        val pay = hourlyRate * overnightHrs
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xFF7C3AED).copy(alpha = 0.1f))
                                .padding(8.dp)
                        ) {
                            Column {
                                Text(t("بيات ($overnightHrs ساعة بدون وجبة)", "Overnight (${overnightHrs}h, 0 Meal)", isAr), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF7C3AED))
                                if (pay > 0) Text(formatEgp(pay, isAr), fontSize = 11.sp, color = Color(0xFF7C3AED))
                            }
                        }
                    }
                    record.isSaturdayWork || record.status == "SAT" -> {
                        val hrs = if (record.hasNightShift) salaryProfile.saturdayNightHours else salaryProfile.saturdayHours
                        val pay = (hourlyRate * hrs) + mealAmt
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xFF0D9488).copy(alpha = 0.1f))
                                .padding(8.dp)
                        ) {
                            Column {
                                Text(
                                    text = if (record.hasNightShift) t("السبت + سهرة ($hrs س + وجبة)", "Sat + Night (${hrs}h + Meal)", isAr)
                                    else t("عمل السبت ($hrs س + وجبة)", "Saturday (${hrs}h + Meal)", isAr),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF0D9488)
                                )
                                if (hourlyRate > 0) Text(formatEgp(pay, isAr), fontSize = 11.sp, color = Color(0xFF0D9488))
                            }
                        }
                    }
                    record.hasNightShift || record.status == "O" -> {
                        val pay = (hourlyRate * nightMultSum) + mealAmt
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(PurpleAccent.copy(alpha = 0.1f))
                                .padding(8.dp)
                        ) {
                            Column {
                                Text(
                                    t(
                                        "سهرة (${salaryProfile.nightShiftHours} ساعات ${String.format(Locale.US, "%.2f", nightMultSum)}x + وجبة ${mealAmt.toInt()} ج.م)",
                                        "Night Shift (${salaryProfile.nightShiftHours}h ${String.format(Locale.US, "%.2f", nightMultSum)}x + ${mealAmt.toInt()} EGP Meal)",
                                        isAr
                                    ),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = PurpleAccent
                                )
                                if (hourlyRate > 0) Text(formatEgp(pay, isAr), fontSize = 11.sp, color = PurpleAccent)
                            }
                        }
                    }
                    record.hasOvertime || record.overtimeHours > 0 -> {
                        val pay = record.overtimeHours * (hourlyRate.takeIf { it > 0 } ?: (employee?.hourlyOvertimeRate ?: 0.0))
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xFF0D9488).copy(alpha = 0.1f))
                                .padding(8.dp)
                        ) {
                            Column {
                                Text(t("عمل إضافي: ${String.format(Locale.US, "%.1f", record.overtimeHours)} ساعة", "Overtime: ${String.format(Locale.US, "%.1f", record.overtimeHours)}h", isAr), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0D9488))
                                if (pay > 0) Text(formatEgp(pay, isAr), fontSize = 11.sp, color = Color(0xFF0D9488))
                            }
                        }
                    }
                }
            }

            if (record.note.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = t("ملاحظة: ${record.note}", "Note: ${record.note}", isAr),
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun QuickLogOvertimeDialog(
    employees: List<Employee>,
    currentMonth: String,
    isAr: Boolean = true,
    onDismiss: () -> Unit,
    onSave: (AttendanceRecord) -> Unit
) {
    var selectedEmp by remember { mutableStateOf(employees.first()) }
    val today = java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US).format(java.util.Date())
    var date by remember { mutableStateOf(if (today.startsWith(currentMonth)) today else "$currentMonth-01") }
    var overtimeHours by remember { mutableStateOf("3.0") }
    var nightShiftHours by remember { mutableStateOf("0.0") }
    var note by remember { mutableStateOf(t("ساعات عمل إضافية", "Overtime Hours", isAr)) }

    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(t("تسجيل سهر أو إضافي سريع", "Quick Log Overtime / Night Shift", isAr), fontWeight = FontWeight.Bold, fontSize = 17.sp)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(t("الموظف:", "Employee:", isAr), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(employees) { emp ->
                        val isSel = selectedEmp.id == emp.id
                        FilterChip(
                            selected = isSel,
                            onClick = { selectedEmp = emp },
                            label = { Text(emp.name, fontSize = 11.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                            )
                        )
                    }
                }

                androidx.compose.material3.OutlinedTextField(
                    value = date,
                    onValueChange = { date = it },
                    label = { Text(t("التاريخ (YYYY-MM-DD)", "Date (YYYY-MM-DD)", isAr)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    androidx.compose.material3.OutlinedTextField(
                        value = overtimeHours,
                        onValueChange = { overtimeHours = it },
                        label = { Text(t("ساعات الإضافي", "OT Hours", isAr)) },
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                    androidx.compose.material3.OutlinedTextField(
                        value = nightShiftHours,
                        onValueChange = { nightShiftHours = it },
                        label = { Text(t("ساعات السهر", "Night Hours", isAr)) },
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                }

                androidx.compose.material3.OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text(t("البيان / الملاحظة", "Note / Reason", isAr)) },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val otH = overtimeHours.toDoubleOrNull() ?: 0.0
                    val nightH = nightShiftHours.toDoubleOrNull() ?: 0.0
                    val rec = AttendanceRecord(
                        employeeId = selectedEmp.id,
                        date = date.trim(),
                        status = "1",
                        hasOvertime = otH > 0,
                        overtimeHours = otH,
                        hasNightShift = nightH > 0,
                        nightShiftHours = nightH,
                        note = note.trim()
                    )
                    onSave(rec)
                },
                colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary)
            ) {
                Text(t("حفظ", "Save", isAr))
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) {
                Text(t("إلغاء", "Cancel", isAr))
            }
        }
    )
}
