package com.example.ui.calendar

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Comment
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.example.data.cloud.CloudAuthCrypto
import com.example.data.cloud.CloudDayComment
import com.example.data.cloud.CloudLeaveRequest
import com.example.data.leaves.LeaveCalculator
import com.example.data.model.AttendanceRecord
import com.example.data.model.AttendanceSymbol
import com.example.data.model.AttendanceSymbolItem
import com.example.data.model.Employee
import com.example.data.model.Holiday
import com.example.data.model.SalaryProfile
import com.example.data.payroll.PayrollCalculator
import com.example.data.repository.AttendanceRepository
import com.example.ui.MainViewModel
import com.example.ui.components.AttendanceBadge
import com.example.ui.components.ConfirmDeleteDialog
import com.example.ui.components.EmployeeAvatar
import com.example.ui.components.MonthYearSelector
import com.example.ui.components.NightShiftTag
import com.example.ui.components.OvertimeTag
import com.example.ui.leaves.EmployeeCompactLeaveHistoryRow
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.GreenEmerald
import com.example.ui.theme.LocalAppLocale
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.PurpleAccent
import com.example.ui.theme.RedCrimson
import com.example.ui.theme.TealAccent
import com.example.ui.theme.formatEgp
import com.example.ui.theme.t
import com.google.firebase.Timestamp
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun AttendanceCalendarScreen(
    viewModel: MainViewModel,
    onOpenSalaryCalculator: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isAr = LocalAppLocale.current.isArabic
    val isEmployeeMode by viewModel.isEmployeeMode.collectAsStateWithLifecycle()
    val cloudBoundCode by viewModel.cloudBoundCode.collectAsStateWithLifecycle()
    val dayComments by viewModel.dayComments.collectAsStateWithLifecycle()
    val activeEmployees by viewModel.activeEmployees.collectAsStateWithLifecycle()
    val selectedEmployee by viewModel.selectedEmployee.collectAsStateWithLifecycle()
    val selectedMonth by viewModel.selectedMonth.collectAsStateWithLifecycle()
    val monthRecords by viewModel.currentMonthRecords.collectAsStateWithLifecycle()
    val symbols by viewModel.allSymbols.collectAsStateWithLifecycle()
    val weeklyRestDays by viewModel.weeklyRestDays.collectAsStateWithLifecycle()
    val holidays by viewModel.allHolidays.collectAsStateWithLifecycle()
    val standardCheckOutTime by viewModel.standardCheckOutTime.collectAsStateWithLifecycle()
    val standardCheckInTime by viewModel.standardCheckInTime.collectAsStateWithLifecycle()
    val allSalaryProfiles by viewModel.allSalaryProfiles.collectAsStateWithLifecycle()
    val salaryProfile = remember(selectedEmployee, allSalaryProfiles) {
        AttendanceRepository.resolveProfileForEmployee(selectedEmployee, allSalaryProfiles)
    }
    val pendingOpenCommentDate by viewModel.pendingOpenCommentDate.collectAsStateWithLifecycle()
    val cloudLeaveRequests by viewModel.leaveRequests.collectAsStateWithLifecycle()
    val localLeaveRecords by viewModel.allLocalLeaveRecords.collectAsStateWithLifecycle()

    var editingDate by remember { mutableStateOf<String?>(null) }
    var editingRecord by remember { mutableStateOf<AttendanceRecord?>(null) }
    var showClearAttendanceDialog by remember { mutableStateOf(false) }
    var showManageSymbolsDialog by remember { mutableStateOf(false) }
    var pendingDeleteEmpLeave by remember { mutableStateOf<CloudLeaveRequest?>(null) }

    // Parse Year and Month
    val parts = selectedMonth.split("-")
    val year = parts.getOrNull(0)?.toIntOrNull() ?: 2026
    val monthInt = parts.getOrNull(1)?.toIntOrNull() ?: 11

    val calendar = Calendar.getInstance().apply {
        set(Calendar.YEAR, year)
        set(Calendar.MONTH, monthInt - 1)
        set(Calendar.DAY_OF_MONTH, 1)
    }
    val daysInMonth = calendar.getActualMaximum(Calendar.DAY_OF_MONTH)

    // Filter records & comments for currently selected employee
    val empRecords = monthRecords.filter { it.employeeId == selectedEmployee?.id }
    val recordsByDate = empRecords.associateBy { it.date }
    val activeEmpCodeNorm = CloudAuthCrypto.normalizeEmployeeCode(
        selectedEmployee?.code ?: if (isEmployeeMode) cloudBoundCode else ""
    )
    val empMonthComments = remember(dayComments, activeEmpCodeNorm, selectedMonth) {
        dayComments.filter {
            CloudAuthCrypto.normalizeEmployeeCode(it.employeeCode) == activeEmpCodeNorm &&
                it.date.startsWith(selectedMonth)
        }
    }
    val commentsByDate = remember(empMonthComments) {
        empMonthComments.groupBy { it.date }
    }
    val selectedEmpLeaves = remember(cloudLeaveRequests, localLeaveRecords, activeEmpCodeNorm) {
        if (activeEmpCodeNorm.isBlank()) emptyList()
        else {
            val cloudMap = cloudLeaveRequests.associateBy { it.id }
            val localMap = localLeaveRecords.map { rec ->
                CloudLeaveRequest(
                    id = rec.id,
                    employeeCode = rec.employeeCode,
                    employeeName = rec.employeeName,
                    employeeUid = rec.employeeUid,
                    startDate = rec.startDate,
                    endDate = rec.endDate,
                    daysCount = rec.daysCount,
                    leaveType = rec.leaveType,
                    reason = rec.reason,
                    attachmentImageBase64 = rec.attachmentImageBase64,
                    status = rec.status,
                    adminReply = rec.adminReply,
                    reviewedByUid = rec.reviewedByUid,
                    reviewedByName = rec.reviewedByName,
                    reviewedAtMs = rec.reviewedAtMs,
                    exceptionOverride = rec.exceptionOverride,
                    lastEditedByName = rec.lastEditedByName,
                    lastEditedAtMs = rec.lastEditedAtMs,
                    editHistory = rec.editHistory,
                    createdByRole = rec.createdByRole,
                    updatedAt = Timestamp(Date(rec.updatedAtMs.coerceAtLeast(1L)))
                )
            }.associateBy { it.id }
            (localMap + cloudMap).values
                .filter { LeaveCalculator.normalizeCode(it.employeeCode) == activeEmpCodeNorm }
                .sortedByDescending { it.startDate }
        }
    }

    val approvedLeaveByDate = remember(selectedEmpLeaves, selectedMonth) {
        val map = mutableMapOf<String, CloudLeaveRequest>()
        selectedEmpLeaves
            .filter { it.status == LeaveCalculator.STATUS_APPROVED }
            .forEach { req ->
                val end = req.endDate.ifBlank { req.startDate }
                LeaveCalculator.expandDateRange(req.startDate, end).forEach { d ->
                    if (d.startsWith(selectedMonth)) {
                        map[d] = req
                    }
                }
            }
        map
    }

    val effectiveRecordsByDate = remember(recordsByDate, approvedLeaveByDate, symbols, selectedEmployee?.id, isAr) {
        val merged = recordsByDate.toMutableMap()
        val empId = selectedEmployee?.id ?: 0L
        approvedLeaveByDate.forEach { (dateStr, req) ->
            val resolvedSymbol = LeaveCalculator.resolveAttendanceStatusForLeaveType(req.leaveType, symbols)
                ?: if (req.leaveType == LeaveCalculator.TYPE_OTHER) t("أخرى", "Other", isAr) else null
            if (!resolvedSymbol.isNullOrBlank()) {
                val existing = merged[dateStr]
                val existingIsLeave = existing != null &&
                    LeaveCalculator.resolveAttendanceLeaveType(existing.status, symbols) != null
                val shouldOverlay = existing == null ||
                    (!existingIsLeave && req.reviewedAtMs > existing.updatedAt)
                if (shouldOverlay) {
                    val leaveNote = req.reason.ifBlank { req.adminReply }
                    merged[dateStr] = existing?.copy(
                        status = resolvedSymbol,
                        note = existing.note.ifBlank { leaveNote }
                    ) ?: AttendanceRecord(
                        employeeId = empId,
                        date = dateStr,
                        status = resolvedSymbol,
                        note = leaveNote,
                        updatedAt = req.reviewedAtMs
                    )
                }
            }
        }
        merged
    }

    val effectiveRecordsForSummary = remember(empRecords, effectiveRecordsByDate, approvedLeaveByDate) {
        val empId = selectedEmployee?.id ?: return@remember empRecords
        val nonOtherOverlay = effectiveRecordsByDate.values.filter { rec ->
            val appLeave = approvedLeaveByDate[rec.date]
            appLeave == null || appLeave.leaveType != LeaveCalculator.TYPE_OTHER
        }
        val datesCovered = nonOtherOverlay.map { it.date }.toSet()
        empRecords.filter { it.employeeId == empId && it.date !in datesCovered } + nonOtherOverlay
    }

    LaunchedEffect(pendingOpenCommentDate, selectedEmployee) {
        val dateToOpen = pendingOpenCommentDate
        if (dateToOpen != null && selectedEmployee != null && dateToOpen.startsWith(selectedMonth)) {
            editingDate = dateToOpen
            editingRecord = effectiveRecordsByDate[dateToOpen]
            viewModel.consumePendingOpenCommentDate()
        }
    }

    // Calculate live employee monthly summary with automatic OT, O, Sat, Overnight, and Payroll
    val employeeSummary = selectedEmployee?.let {
        AttendanceRepository.calculateEmployeeMonthlySummary(
            employee = it,
            month = selectedMonth,
            records = effectiveRecordsForSummary,
            weeklyRestDays = weeklyRestDays,
            holidays = holidays,
            standardCheckOutTime = standardCheckOutTime,
            salaryProfile = salaryProfile,
            symbols = symbols,
            standardCheckInTime = standardCheckInTime
        )
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Month Selector Bar
        item {
            MonthYearSelector(
                currentMonth = selectedMonth,
                onMonthChanged = { viewModel.setSelectedMonth(it) }
            )
        }

        // Employee Selector Carousel (Admin) OR Read-Only Banner (Employee)
        item {
            if (isEmployeeMode) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f))
                        .padding(12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = t(
                                "جدول حضورك للقراءة فقط (يتم تحديثه من الأدمن). اضغط على أي يوم لإرسال تعليق أو استفسار للأدمن.",
                                "Your attendance is read-only (managed by Admin). Tap any day to send a comment to Admin.",
                                isAr
                            ),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
            } else {
                Column {
                    Text(
                        text = t("اختر الموظف لعرض الجدول:", "Select Employee:", isAr),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    if (activeEmployees.isEmpty()) {
                        Text(
                            text = t("لا يوجد موظفون في النظام حالياً.", "No employees added yet.", isAr),
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(activeEmployees, key = { it.id }) { emp ->
                                val isSelected = selectedEmployee?.id == emp.id
                                FilterChip(
                                    selected = isSelected,
                                    onClick = { viewModel.setSelectedEmployee(emp) },
                                    label = {
                                        Text(
                                            text = "${emp.name} (${emp.code})",
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                            fontSize = 12.sp
                                        )
                                    },
                                    leadingIcon = {
                                        EmployeeAvatar(
                                            name = emp.name,
                                            code = emp.code,
                                            photoBase64 = emp.photoBase64,
                                            size = 22.dp,
                                            enablePhotoZoom = false
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                                        selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimary
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }

        if (selectedEmployee != null && employeeSummary != null) {
            // Employee Month Summary Banner
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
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
                                    name = selectedEmployee!!.name,
                                    code = selectedEmployee!!.code,
                                    photoBase64 = selectedEmployee!!.photoBase64,
                                    size = 44.dp,
                                    enablePhotoZoom = true
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = t("ملخص: ${selectedEmployee!!.name}", "Summary: ${selectedEmployee!!.name}", isAr),
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "${selectedEmployee!!.department} • ${selectedEmployee!!.code}",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                if (salaryProfile.basicSalary > 0.0) {
                                    val dailyRate = salaryProfile.basicSalary / 30.0
                                    val hourlyRate = if (salaryProfile.monthlyWorkingHours > 0.0) {
                                        salaryProfile.basicSalary / salaryProfile.monthlyWorkingHours
                                    } else {
                                        salaryProfile.basicSalary / 240.0
                                    }
                                    Text(
                                        text = t(
                                            "الأساسي: ${formatEgp(salaryProfile.basicSalary, isAr, 0)} • اليوم: ${formatEgp(dailyRate, isAr, 0)} • الساعة: ${String.format(Locale.US, "%.2f", hourlyRate)}",
                                            "Basic: ${formatEgp(salaryProfile.basicSalary, isAr, 0)} • Day: ${formatEgp(dailyRate, isAr, 0)} • Hr: ${String.format(Locale.US, "%.2f", hourlyRate)}",
                                            isAr
                                        ),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = TealAccent
                                    )
                                }
                            }
                            }

                            // Quick bulk actions (Admin Only)
                            if (!isEmployeeMode) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    OutlinedButton(
                                        onClick = { showClearAttendanceDialog = true },
                                        shape = RoundedCornerShape(8.dp),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                        modifier = Modifier.testTag("open_clear_attendance_btn")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Delete,
                                            contentDescription = t("مسح الحضور", "Clear Attendance", isAr),
                                            tint = RedCrimson,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Spacer(modifier = Modifier.width(3.dp))
                                        Text(t("مسح", "Clear", isAr), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = RedCrimson)
                                    }

                                    Button(
                                        onClick = {
                                            val recordsToSave = mutableListOf<AttendanceRecord>()
                                            for (d in 1..daysInMonth) {
                                                val dateStr = String.format(Locale.US, "%s-%02d", selectedMonth, d)
                                                val isHolidayOrRest = AttendanceRepository.isHolidayOrRestDay(
                                                    dateStr = dateStr,
                                                    weeklyRestDays = weeklyRestDays,
                                                    holidays = holidays
                                                )
                                                val existing = recordsByDate[dateStr]
                                                if (existing == null) {
                                                    recordsToSave.add(
                                                        AttendanceRecord(
                                                            employeeId = selectedEmployee!!.id,
                                                            date = dateStr,
                                                            status = if (isHolidayOrRest) "OFF" else "1"
                                                        )
                                                    )
                                                }
                                            }
                                            if (recordsToSave.isNotEmpty()) {
                                                viewModel.saveBulkAttendanceRecords(recordsToSave)
                                            }
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
                                        shape = RoundedCornerShape(8.dp),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                        modifier = Modifier.testTag("fill_month_btn")
                                    ) {
                                        Text(t("ملء الشهر حضور", "Fill Month", isAr), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        // Row 1: Attendance & Leaves
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            SummaryPill(title = t("حضور", "Present", isAr), value = "${employeeSummary.presentDays}", color = GreenEmerald)
                            SummaryPill(title = t("غياب", "Absent", isAr), value = "${employeeSummary.absentDays}", color = RedCrimson)
                            SummaryPill(title = t("إجازات", "Leaves", isAr), value = "${employeeSummary.vacationDays + employeeSummary.casualLeaveDays + employeeSummary.sickDays + employeeSummary.factoryHolidayDays}", color = Color(0xFF3B82F6))
                            SummaryPill(title = t("عمل فعلي", "Worked", isAr), value = "${employeeSummary.actualWorkingDays}", color = MaterialTheme.colorScheme.primary)
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        // Row 2: Overtime Breakdown (Night, Sat, Sat+Night, Overnight, Hours)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            SummaryPill(title = t("سهرة", "Night", isAr), value = "${employeeSummary.nightShiftDays}", color = PurpleAccent)
                            SummaryPill(title = t("السبت", "Sat", isAr), value = "${employeeSummary.saturdayDays + employeeSummary.saturdayWithNightDays}", color = Color(0xFF0D9488))
                            SummaryPill(title = t("بيات", "Ns", isAr), value = "${employeeSummary.overnightDays}", color = Color(0xFF7C3AED))
                            SummaryPill(title = t("ساعات إضافي", "OT Hrs", isAr), value = String.format(Locale.US, "%.1f", employeeSummary.overtimeHoursTotal), color = GreenEmerald)
                        }

                        if (employeeSummary.halfDays > 0 || employeeSummary.lateDays > 0) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = listOfNotNull(
                                    if (employeeSummary.halfDays > 0) t("نص يوم: ${employeeSummary.halfDays} (${employeeSummary.halfDayMissedMinutesTotal} د خصم)", "Half Days: ${employeeSummary.halfDays} (${employeeSummary.halfDayMissedMinutesTotal}m missed)", isAr) else null,
                                    if (employeeSummary.lateDays > 0) t("تأخير: ${employeeSummary.lateDays} (${employeeSummary.lateMinutesTotal} د)", "Late: ${employeeSummary.lateDays} (${employeeSummary.lateMinutesTotal}m)", isAr) else null
                                ).joinToString(" • "),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = RedCrimson
                            )
                        }

                        if (employeeSummary.totalMealsAmount > 0) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = t(
                                    "إجمالي بدل الوجبات: ${formatEgp(employeeSummary.totalMealsAmount, isAr, 0)}",
                                    "Meals Allowance: ${formatEgp(employeeSummary.totalMealsAmount, isAr, 0)}",
                                    isAr
                                ),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF0D9488)
                            )
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = onOpenSalaryCalculator,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth().testTag("calendar_open_calculator_btn")
                        ) {
                            Icon(Icons.Default.Calculate, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = t("فتح حاسبة المرتب والضريبة لهذا الشهر", "Open Monthly Salary & Tax Breakdown", isAr),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            // Highlighted Commented Days Strip (Tap to jump directly to day & comment/reply)
            if (empMonthComments.isNotEmpty()) {
                item {
                    val commentedDates = remember(commentsByDate) { commentsByDate.keys.sorted() }
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Comment, contentDescription = null, tint = AmberWarning, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = t("أيام عليها تعليقات في هذا الشهر (اضغط لعرض التعليق والرد):", "Commented Days This Month (Tap to open):", isAr),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = AmberWarning
                            )
                        }
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(commentedDates) { cDate ->
                                val listForDate = commentsByDate[cDate].orEmpty()
                                val hasPending = listForDate.any { it.status == "PENDING" }
                                val chipColor = if (hasPending) AmberWarning else PurpleAccent
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(chipColor.copy(alpha = 0.18f))
                                        .border(1.dp, chipColor, RoundedCornerShape(10.dp))
                                        .clickable {
                                            editingDate = cDate
                                            editingRecord = effectiveRecordsByDate[cDate]
                                        }
                                        .padding(horizontal = 10.dp, vertical = 6.dp)
                                        .testTag("commented_day_chip_$cDate")
                                ) {
                                    Text(
                                        text = "${cDate.takeLast(2)} • ${if (hasPending) t("جديد", "New", isAr) else t("تم الرد", "Replied", isAr)}",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = chipColor
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Calendar Days Grid Header (Sun - Sat)
            item {
                val dayNames = if (isAr) {
                    listOf("الأحد", "الإثنين", "الثلاثاء", "الأربعاء", "الخميس", "الجمعة", "السبت")
                } else {
                    listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    dayNames.forEachIndexed { idx, name ->
                        Box(
                            modifier = Modifier.weight(1f),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = name,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (idx >= 5) RedCrimson else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Month Grid Cells
            item {
                val firstDayOfWeek = calendar.get(Calendar.DAY_OF_WEEK) // 1=Sunday, 2=Monday, ..., 7=Saturday
                val emptyLeadingDays = firstDayOfWeek - 1

                val totalCells = emptyLeadingDays + daysInMonth
                val totalRows = (totalCells + 6) / 7

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (row in 0 until totalRows) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            for (col in 0 until 7) {
                                val cellIndex = (row * 7) + col
                                val dayNum = cellIndex - emptyLeadingDays + 1

                                if (dayNum in 1..daysInMonth) {
                                    val dateStr = String.format(Locale.US, "%s-%02d", selectedMonth, dayNum)
                                    val record = effectiveRecordsByDate[dateStr]
                                    val dayCommentsList = commentsByDate[dateStr].orEmpty()
                                    val dayCal = Calendar.getInstance().apply {
                                        set(year, monthInt - 1, dayNum)
                                    }
                                    val dow = dayCal.get(Calendar.DAY_OF_WEEK)
                                    val isRestDay = dow in weeklyRestDays
                                    val isOfficialHoliday = holidays.any { it.isConfirmed() && it.coversDate(dateStr) }

                                    DayCalendarCell(
                                        dayNumber = dayNum,
                                        isWeekend = isRestDay || isOfficialHoliday,
                                        isOfficialHoliday = isOfficialHoliday,
                                        record = record,
                                        symbolsList = symbols,
                                        hasComment = dayCommentsList.isNotEmpty(),
                                        hasPendingComment = dayCommentsList.any { it.status == "PENDING" },
                                        modifier = Modifier
                                            .weight(1f)
                                            .clickable {
                                                editingDate = dateStr
                                                editingRecord = record
                                            }
                                            .testTag("calendar_day_$dateStr")
                                    )
                                } else {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }

            // Dynamic Symbol & Comment Highlight Legend Bar + Admin Edit Symbols Button
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = CardDefaults.outlinedCardBorder()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = t("دليل الرموز والألوان المعتمدة:", "Status & Color Legend:", isAr),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (!isEmployeeMode) {
                                OutlinedButton(
                                    onClick = { showManageSymbolsDialog = true },
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                    modifier = Modifier.testTag("calendar_manage_symbols_btn")
                                ) {
                                    Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(13.dp), tint = MaterialTheme.colorScheme.primary)
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = t("تعديل / إضافة رموز", "Edit / Add Symbols", isAr),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }

                        symbols.chunked(3).forEach { rowSyms ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                rowSyms.forEach { sym ->
                                    val c = sym.parseColor()
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(14.dp)
                                                .clip(CircleShape)
                                                .background(c)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = "${sym.code}: ${sym.displayTitle(isAr)}",
                                            fontSize = 10.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1
                                        )
                                    }
                                }
                                repeat(3 - rowSyms.size) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(14.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(AmberWarning.copy(alpha = 0.25f))
                                        .border(1.dp, AmberWarning, RoundedCornerShape(4.dp))
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(t("تعليق جديد", "New comment", isAr), fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = AmberWarning)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(14.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(PurpleAccent.copy(alpha = 0.18f))
                                        .border(1.dp, PurpleAccent, RoundedCornerShape(4.dp))
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(t("تعليق مُجاب", "Replied", isAr), fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = PurpleAccent)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFF2563EB))
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(t("ملاحظة الإدارة", "Admin note", isAr), fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF2563EB))
                            }
                        }

                        Text(
                            text = t(
                                "الحضور في السبت أو الجمعة أو الإجازة الرسمية يُحسب إضافي تلقائياً.",
                                "Working on Saturday, Friday, or Official Holiday auto-calculates overtime.",
                                isAr
                            ),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color(0xFF0D9488)
                        )
                    }
                }
            }

            // Monthly Comments Thread for Employee / Admin
            if (empMonthComments.isNotEmpty()) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = CardDefaults.outlinedCardBorder()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Comment, contentDescription = null, tint = AmberWarning, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = t("تعليقات واستفسارات الشهر (${empMonthComments.size})", "Monthly Comments (${empMonthComments.size})", isAr),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            empMonthComments.forEach { comment ->
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                                        .clickable {
                                            editingDate = comment.date
                                            editingRecord = effectiveRecordsByDate[comment.date]
                                        }
                                        .padding(10.dp)
                                ) {
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(comment.date, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = NavyPrimary)
                                            Text(
                                                text = if (comment.status == "PENDING") t("بانتظار الأدمن", "Pending", isAr)
                                                else t("تم الرد والمراجعة", "Resolved", isAr),
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (comment.status == "PENDING") AmberWarning else GreenEmerald
                                            )
                                        }
                                        Text(comment.commentText, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface)
                                        if (comment.adminReply.isNotBlank()) {
                                            Text(
                                                text = t("رد الأدمن: ${comment.adminReply}", "Admin Reply: ${comment.adminReply}", isAr),
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = GreenEmerald
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Admin-Manageable Employee Leave History Section directly on Employee's Page
            if (!isEmployeeMode) {
                item {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("employee_page_leave_history_card"),
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = CardDefaults.outlinedCardBorder()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    EmployeeAvatar(
                                        name = selectedEmployee!!.name,
                                        code = selectedEmployee!!.code,
                                        photoBase64 = selectedEmployee!!.photoBase64,
                                        size = 28.dp,
                                        enablePhotoZoom = true
                                    )
                                    Text(
                                        text = t(
                                            "سجل إجازات ${selectedEmployee!!.name} (${selectedEmpLeaves.size})",
                                            "${selectedEmployee!!.name} Leave History (${selectedEmpLeaves.size})",
                                            isAr
                                        ),
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Black,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                            if (selectedEmpLeaves.isEmpty()) {
                                Text(
                                    text = t("لا توجد إجازات مسجلة لهذا الموظف حتى الآن.", "No leave records for this employee yet.", isAr),
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                selectedEmpLeaves.forEach { leaveReq ->
                                    EmployeeCompactLeaveHistoryRow(
                                        request = leaveReq,
                                        symbols = symbols,
                                        isAdmin = true,
                                        isAr = isAr,
                                        onDeleteClick = { pendingDeleteEmpLeave = leaveReq }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    pendingDeleteEmpLeave?.let { req ->
        ConfirmDeleteDialog(
            title = t("حذف الإجازة من سجل الموظف", "Delete Employee Leave", isAr),
            message = t(
                "هل تريد حذف إجازة ${req.employeeName.ifBlank { selectedEmployee?.name.orEmpty() }} (${req.startDate} → ${req.endDate}) نهائياً؟ سيتم حذفها من جدول الحضور واسترجاع الرصيد إن كانت معتمدة.",
                "Permanently delete leave (${req.startDate} → ${req.endDate})? Synced attendance & quota deductions will also be reverted.",
                isAr
            ),
            onConfirm = {
                viewModel.deleteLeaveRequest(req.id) { res ->
                    pendingDeleteEmpLeave = null
                    res.fold(
                        onSuccess = {
                            Toast.makeText(context, t("تم حذف الإجازة وتحديث السجل", "Leave deleted", isAr), Toast.LENGTH_SHORT).show()
                        },
                        onFailure = { err ->
                            Toast.makeText(context, err.localizedMessage ?: "Error", Toast.LENGTH_LONG).show()
                        }
                    )
                }
            },
            onDismiss = { pendingDeleteEmpLeave = null }
        )
    }

    if (editingDate != null && selectedEmployee != null) {
        val currentEditingDate = editingDate!!
        val liveRecord = effectiveRecordsByDate[currentEditingDate] ?: editingRecord
        val dayCommentsForSelectedDate = commentsByDate[currentEditingDate].orEmpty()
        val approvedLeaveForDay = approvedLeaveByDate[currentEditingDate]
        if (isEmployeeMode) {
            EmployeeDayCommentDialog(
                employee = selectedEmployee!!,
                date = currentEditingDate,
                record = liveRecord,
                symbolsList = symbols,
                salaryProfile = salaryProfile,
                weeklyRestDays = weeklyRestDays,
                holidays = holidays,
                standardCheckOutTime = standardCheckOutTime,
                standardCheckInTime = standardCheckInTime,
                existingComments = dayCommentsForSelectedDate,
                approvedLeave = approvedLeaveForDay,
                isAr = isAr,
                onDismiss = {
                    editingDate = null
                    editingRecord = null
                },
                onSubmitComment = { text ->
                    viewModel.submitDayCommentToAdmin(currentEditingDate, text) { res ->
                        res.fold(
                            onSuccess = {
                                Toast.makeText(
                                    context,
                                    t("تم إرسال التعليق للأدمن", "Comment sent to Admin", isAr),
                                    Toast.LENGTH_SHORT
                                ).show()
                            },
                            onFailure = { err ->
                                Toast.makeText(context, err.localizedMessage ?: "Error", Toast.LENGTH_LONG).show()
                            }
                        )
                    }
                },
                onDeletePendingComment = { cid ->
                    viewModel.deletePendingComment(cid)
                }
            )
        } else {
            EditDayAttendanceDialog(
                employee = selectedEmployee!!,
                date = currentEditingDate,
                currentRecord = liveRecord,
                symbols = symbols,
                weeklyRestDays = weeklyRestDays,
                holidays = holidays,
                standardCheckOutTime = standardCheckOutTime,
                standardCheckInTime = standardCheckInTime,
                salaryProfile = salaryProfile,
                commentsForDay = dayCommentsForSelectedDate,
                approvedLeave = approvedLeaveForDay,
                onReplyComment = { cid, replyText ->
                    viewModel.replyToEmployeeComment(cid, replyText, "RESOLVED") { res ->
                        res.fold(
                            onSuccess = {
                                Toast.makeText(context, t("تم إرسال الرد للموظف", "Reply sent", isAr), Toast.LENGTH_SHORT).show()
                            },
                            onFailure = { err ->
                                Toast.makeText(context, err.localizedMessage ?: "Error", Toast.LENGTH_LONG).show()
                            }
                        )
                    }
                },
                onDeleteComment = { cid ->
                    viewModel.deleteEmployeeCommentAsAdmin(cid) { res ->
                        res.fold(
                            onSuccess = {
                                Toast.makeText(context, t("تم حذف التعليق والاستفسار", "Comment deleted", isAr), Toast.LENGTH_SHORT).show()
                            },
                            onFailure = { err ->
                                Toast.makeText(context, err.localizedMessage ?: "Error", Toast.LENGTH_LONG).show()
                            }
                        )
                    }
                },
                onDismiss = {
                    editingDate = null
                    editingRecord = null
                },
                onSave = { updatedRecord ->
                    viewModel.saveDayAttendance(updatedRecord) {
                        editingDate = null
                        editingRecord = null
                    }
                },
                onDelete = {
                    viewModel.deleteDayAttendance(selectedEmployee!!.id, editingDate!!) {
                        editingDate = null
                        editingRecord = null
                    }
                }
            )
        }
    }

    if (showClearAttendanceDialog && !isEmployeeMode) {
        ClearAttendanceDialog(
            selectedEmployee = selectedEmployee,
            selectedMonth = selectedMonth,
            defaultDate = if (viewModel.todayDate.startsWith(selectedMonth)) viewModel.todayDate else "$selectedMonth-01",
            isAr = isAr,
            onDismiss = { showClearAttendanceDialog = false },
            onClearEmployeeMonth = { emp ->
                viewModel.clearAttendanceForEmployeeMonth(emp.id, selectedMonth) {
                    showClearAttendanceDialog = false
                    Toast.makeText(
                        context,
                        t("تم مسح حضور ${emp.name} لشهر $selectedMonth", "Cleared $selectedMonth attendance for ${emp.name}", isAr),
                        Toast.LENGTH_SHORT
                    ).show()
                }
            },
            onClearEmployeeAll = { emp ->
                viewModel.clearAttendanceForEmployeeAllTime(emp.id) {
                    showClearAttendanceDialog = false
                    Toast.makeText(
                        context,
                        t("تم مسح جميع سجلات حضور ${emp.name}", "Cleared all attendance for ${emp.name}", isAr),
                        Toast.LENGTH_SHORT
                    ).show()
                }
            },
            onClearAllEmployeesMonth = {
                viewModel.clearAttendanceForAllEmployeesMonth(selectedMonth) {
                    showClearAttendanceDialog = false
                    Toast.makeText(
                        context,
                        t("تم مسح حضور جميع الموظفين لشهر $selectedMonth", "Cleared $selectedMonth attendance for all employees", isAr),
                        Toast.LENGTH_SHORT
                    ).show()
                }
            },
            onClearAllEmployeesAllTime = {
                viewModel.clearAttendanceForAllEmployeesAllTime {
                    showClearAttendanceDialog = false
                    Toast.makeText(
                        context,
                        t("تم مسح جميع سجلات الحضور لكل الموظفين", "Cleared all attendance records", isAr),
                        Toast.LENGTH_SHORT
                    ).show()
                }
            },
            onClearDaySingle = { emp, date ->
                viewModel.deleteDayAttendance(emp.id, date) {
                    showClearAttendanceDialog = false
                    Toast.makeText(
                        context,
                        t("تم مسح حضور ${emp.name} ليوم $date", "Cleared $date for ${emp.name}", isAr),
                        Toast.LENGTH_SHORT
                    ).show()
                }
            },
            onClearDayAll = { date ->
                viewModel.clearAttendanceForDateAllEmployees(date) {
                    showClearAttendanceDialog = false
                    Toast.makeText(
                        context,
                        t("تم مسح حضور جميع الموظفين ليوم $date", "Cleared $date for all employees", isAr),
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        )
    }

    if (showManageSymbolsDialog && !isEmployeeMode) {
        com.example.ui.settings.ManageSymbolsDialog(
            symbols = symbols,
            onDismiss = { showManageSymbolsDialog = false },
            onSaveSymbol = { oldCode, symbolItem ->
                viewModel.saveOrRenameSymbol(oldCode, symbolItem)
            },
            onDeleteSymbol = { code ->
                viewModel.deleteSymbol(code)
            },
            onResetDefaults = {
                viewModel.resetDefaultSymbols()
            }
        )
    }
}

@Composable
fun DayCalendarCell(
    dayNumber: Int,
    isWeekend: Boolean,
    isOfficialHoliday: Boolean = false,
    record: AttendanceRecord?,
    symbolsList: List<com.example.data.model.AttendanceSymbolItem> = emptyList(),
    hasComment: Boolean = false,
    hasPendingComment: Boolean = false,
    modifier: Modifier = Modifier
) {
    val status = record?.status
    val hasOvertime = (record?.hasOvertime == true || (record?.overtimeHours ?: 0.0) > 0)
    val hasNightShift = (record?.hasNightShift == true || (record?.nightShiftHours ?: 0.0) > 0)
    val hasAdminNote = !record?.note.isNullOrBlank()

    val backgroundColor = when {
        hasPendingComment -> AmberWarning.copy(alpha = 0.25f)
        hasComment -> PurpleAccent.copy(alpha = 0.16f)
        status != null -> MaterialTheme.colorScheme.surface
        isOfficialHoliday -> TealAccent.copy(alpha = 0.12f)
        isWeekend -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
        else -> MaterialTheme.colorScheme.surface
    }
    val borderColor = when {
        hasPendingComment -> AmberWarning
        hasComment -> PurpleAccent.copy(alpha = 0.85f)
        isOfficialHoliday && status == null -> TealAccent.copy(alpha = 0.55f)
        hasAdminNote -> Color(0xFF2563EB).copy(alpha = 0.65f)
        status != null -> NavyPrimary.copy(alpha = 0.25f)
        else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)
    }
    val borderWidth = if (hasPendingComment) 2.dp else if (hasComment) 1.5.dp else 1.dp

    Box(
        modifier = modifier
            .aspectRatio(0.85f)
            .clip(RoundedCornerShape(8.dp))
            .background(backgroundColor)
            .border(
                width = borderWidth,
                color = borderColor,
                shape = RoundedCornerShape(8.dp)
            )
            .padding(4.dp),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxSize()
        ) {
            // Day number + optional holiday/comment badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "$dayNumber",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = when {
                        hasPendingComment -> AmberWarning
                        hasComment -> PurpleAccent
                        isOfficialHoliday -> TealAccent
                        isWeekend -> RedCrimson
                        else -> MaterialTheme.colorScheme.onSurface
                    }
                )
                if (isOfficialHoliday) {
                    Spacer(modifier = Modifier.width(2.dp))
                    Icon(
                        imageVector = Icons.Default.EventAvailable,
                        contentDescription = null,
                        tint = TealAccent,
                        modifier = Modifier.size(9.dp)
                    )
                }
                if (hasComment) {
                    Spacer(modifier = Modifier.width(2.dp))
                    Icon(
                        imageVector = Icons.Default.Comment,
                        contentDescription = null,
                        tint = if (hasPendingComment) AmberWarning else PurpleAccent,
                        modifier = Modifier.size(9.dp)
                    )
                }
            }

            // Status Badge
            if (status != null) {
                AttendanceBadge(
                    symbolCode = status,
                    symbolsList = symbolsList,
                    size = 24.dp
                )
            } else {
                Text(
                    text = "-",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                )
            }

            // Micro Tags for Overtime / Night shift / Admin Note / Comments
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                if (hasOvertime) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF0D9488))
                    )
                }
                if (hasNightShift) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(PurpleAccent)
                    )
                }
                if (hasAdminNote) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF2563EB))
                    )
                }
                if (hasComment) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(if (hasPendingComment) AmberWarning else PurpleAccent)
                    )
                }
            }
        }
    }
}

@Composable
private fun EmployeeDayCommentDialog(
    employee: Employee,
    date: String,
    record: AttendanceRecord?,
    symbolsList: List<AttendanceSymbolItem>,
    salaryProfile: SalaryProfile = SalaryProfile(),
    weeklyRestDays: Set<Int> = emptySet(),
    holidays: List<Holiday> = emptyList(),
    standardCheckOutTime: String = "17:00",
    existingComments: List<CloudDayComment>,
    isAr: Boolean,
    onDismiss: () -> Unit,
    onSubmitComment: (String) -> Unit,
    onDeletePendingComment: (String) -> Unit,
    standardCheckInTime: String = "08:00",
    approvedLeave: CloudLeaveRequest? = null
) {
    var commentText by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }
    val statusLabel = record?.let { rec ->
        symbolsList.find { it.code.equals(rec.status, ignoreCase = true) }?.displayTitle(isAr) ?: rec.status
    } ?: t("غير مسجل", "Not Logged", isAr)
    val dayPayrollPreview = if (record != null && salaryProfile.basicSalary > 0.0) {
        PayrollCalculator.calculateMonthlyPayroll(
            month = date.take(7),
            profile = salaryProfile,
            records = listOf(record),
            holidays = holidays,
            weeklyRestDays = weeklyRestDays,
            standardCheckOutTime = standardCheckOutTime,
            symbols = symbolsList,
            standardCheckInTime = standardCheckInTime
        )
    } else null

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(
                    text = t("تفاصيل اليوم وإرسال تعليق للأدمن", "Day Details & Send Comment", isAr),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${employee.name} • $date",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (approvedLeave != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(GreenEmerald.copy(alpha = 0.14f))
                            .border(1.5.dp, GreenEmerald.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                            .padding(10.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = t(
                                    "إجازة معتمدة: ${com.example.ui.leaves.leaveTypeDisplayLabel(approvedLeave.leaveType, true, symbolsList)}",
                                    "Approved Leave: ${com.example.ui.leaves.leaveTypeDisplayLabel(approvedLeave.leaveType, false, symbolsList)}",
                                    isAr
                                ),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = GreenEmerald
                            )
                            if (approvedLeave.reviewedByName.isNotBlank()) {
                                Text(
                                    text = t("اعتمده: ${approvedLeave.reviewedByName}", "Reviewed by: ${approvedLeave.reviewedByName}", isAr),
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (approvedLeave.adminReply.isNotBlank()) {
                                Text(
                                    text = approvedLeave.adminReply,
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
                // Read-only attendance details from Admin
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                        .padding(10.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = t("الحالة المسجلة من الأدمن (للقراءة فقط): $statusLabel", "Admin Status (Read-Only): $statusLabel", isAr),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        if (record != null && (record.checkInTime.isNotBlank() || record.checkOutTime.isNotBlank())) {
                            Text(
                                text = t("الحضور: ${record.checkInTime.ifBlank { "-" }} | الانصراف: ${record.checkOutTime.ifBlank { "-" }}", "In: ${record.checkInTime.ifBlank { "-" }} | Out: ${record.checkOutTime.ifBlank { "-" }}", isAr),
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (record != null && (record.hasOvertime || record.hasNightShift || record.isOvernightWork)) {
                            Text(
                                text = t(
                                    "إضافي: ${record.overtimeHours}س | سهر: ${record.nightShiftHours}س${if (record.isOvernightWork) " | بيات" else ""}",
                                    "OT: ${record.overtimeHours}h | Night: ${record.nightShiftHours}h${if (record.isOvernightWork) " | Overnight" else ""}",
                                    isAr
                                ),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF0D9488)
                            )
                        }
                        if (salaryProfile.basicSalary > 0.0) {
                            val dailyBaseRate = salaryProfile.basicSalary / 30.0
                            val isAbsentRec = record != null && (
                                AttendanceSymbolItem.resolveCategoryForCode(record.status, symbolsList) == AttendanceSymbolItem.CAT_ABSENT ||
                                    record.status == "0"
                                )
                            val hasDeduction = isAbsentRec || (dayPayrollPreview != null && (dayPayrollPreview.halfDayDeduction > 0.0 || dayPayrollPreview.lateDeduction > 0.0))
                            val rateText = when {
                                isAbsentRec -> t(
                                    "أجر اليوم بالأساسي: ${formatEgp(dailyBaseRate, isAr)} • يوم غياب (بدون إضافي)",
                                    "Daily Base Value: ${formatEgp(dailyBaseRate, isAr)} • Absent Day (No OT)",
                                    isAr
                                )
                                dayPayrollPreview != null && dayPayrollPreview.halfDayDeduction > 0.0 -> t(
                                    "نص يوم — ناقص ${dayPayrollPreview.halfDayMissedMinutesTotal} د • خصم: ${formatEgp(dayPayrollPreview.halfDayDeduction, isAr)}",
                                    "Half Day — Missed ${dayPayrollPreview.halfDayMissedMinutesTotal}m • Deduct: ${formatEgp(dayPayrollPreview.halfDayDeduction, isAr)}",
                                    isAr
                                )
                                dayPayrollPreview != null && dayPayrollPreview.lateDeduction > 0.0 -> t(
                                    "تأخير ${dayPayrollPreview.lateMinutesTotal} د • خصم التأخير: ${formatEgp(dayPayrollPreview.lateDeduction, isAr)}",
                                    "Late ${dayPayrollPreview.lateMinutesTotal}m • Deduct: ${formatEgp(dayPayrollPreview.lateDeduction, isAr)}",
                                    isAr
                                )
                                dayPayrollPreview != null && dayPayrollPreview.totalOvertimePayIncludingMeals > 0.0 -> t(
                                    "أجر اليوم: ${formatEgp(dailyBaseRate, isAr)} • إضافي+وجبات اليوم: ${formatEgp(dayPayrollPreview.totalOvertimePayIncludingMeals, isAr)}",
                                    "Daily Base: ${formatEgp(dailyBaseRate, isAr)} • Today OT+Meals: ${formatEgp(dayPayrollPreview.totalOvertimePayIncludingMeals, isAr)}",
                                    isAr
                                )
                                else -> t(
                                    "الراتب الأساسي: ${formatEgp(salaryProfile.basicSalary, isAr, 0)} • أجر اليوم: ${formatEgp(dailyBaseRate, isAr)}",
                                    "Basic: ${formatEgp(salaryProfile.basicSalary, isAr, 0)} • Daily: ${formatEgp(dailyBaseRate, isAr)}",
                                    isAr
                                )
                            }
                            Text(
                                text = rateText,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (hasDeduction) RedCrimson else GreenEmerald
                            )
                        }
                        if (!record?.note.isNullOrBlank()) {
                            Text(
                                text = t("ملاحظة الأدمن: ${record!!.note}", "Admin Note: ${record!!.note}", isAr),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF2563EB)
                            )
                        }
                    }
                }

                // Existing comments for this day
                if (existingComments.isNotEmpty()) {
                    Text(
                        text = t("التعليقات السابقة لهذا اليوم:", "Your Comments on This Day:", isAr),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    existingComments.forEach { comment ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(AmberWarning.copy(alpha = 0.08f))
                                .border(1.dp, AmberWarning.copy(alpha = 0.3f), RoundedCornerShape(10.dp))
                                .padding(8.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (comment.status == "PENDING") t("قيد المراجعة", "Pending", isAr)
                                        else t("تمت المراجعة", "Reviewed", isAr),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (comment.status == "PENDING") AmberWarning else GreenEmerald
                                    )
                                    if (comment.status == "PENDING") {
                                        IconButton(
                                            onClick = { onDeletePendingComment(comment.id) },
                                            modifier = Modifier.size(24.dp)
                                        ) {
                                            Icon(Icons.Default.Delete, contentDescription = "Delete", tint = RedCrimson, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }
                                Text(comment.commentText, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface)
                                if (comment.adminReply.isNotBlank()) {
                                    Text(
                                        text = t("رد الأدمن: ${comment.adminReply}", "Admin Reply: ${comment.adminReply}", isAr),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = GreenEmerald
                                    )
                                }
                            }
                        }
                    }
                }

                // New Comment Box
                OutlinedTextField(
                    value = commentText,
                    onValueChange = { commentText = it; errorText = null },
                    label = { Text(t("اكتب تعليقك أو استفسارك للأدمن...", "Write your comment to Admin...", isAr), fontSize = 12.sp) },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth().testTag("employee_day_comment_input")
                )

                if (errorText != null) {
                    Text(errorText!!, color = RedCrimson, fontSize = 11.sp)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = commentText.trim()
                    if (trimmed.isEmpty()) {
                        errorText = t("اكتب نص التعليق أولاً", "Enter a comment first", isAr)
                        return@Button
                    }
                    onSubmitComment(trimmed)
                    commentText = ""
                },
                colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
                modifier = Modifier.testTag("send_day_comment_btn")
            ) {
                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(t("إرسال للأدمن", "Send to Admin", isAr), fontSize = 12.sp)
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) {
                Text(t("إغلاق", "Close", isAr))
            }
        }
    )
}

@Composable
private fun ClearAttendanceDialog(
    selectedEmployee: Employee?,
    selectedMonth: String,
    defaultDate: String,
    isAr: Boolean,
    onDismiss: () -> Unit,
    onClearEmployeeMonth: (Employee) -> Unit,
    onClearEmployeeAll: (Employee) -> Unit,
    onClearAllEmployeesMonth: () -> Unit,
    onClearAllEmployeesAllTime: () -> Unit,
    onClearDaySingle: (Employee, String) -> Unit,
    onClearDayAll: (String) -> Unit
) {
    var mode by remember { mutableStateOf(if (selectedEmployee != null) "EMP_MONTH" else "ALL_MONTH") }
    var targetDate by remember { mutableStateOf(defaultDate) }
    var dayForAllEmployees by remember { mutableStateOf(true) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val empName = selectedEmployee?.name ?: t("الموظف", "Employee", isAr)
    val options = buildList {
        if (selectedEmployee != null) {
            add("EMP_MONTH" to t("مسح شهر ($selectedMonth) لـ $empName", "Clear $selectedMonth for $empName", isAr))
            add("EMP_ALL" to t("مسح كل السجلات لـ $empName", "Clear ALL history for $empName", isAr))
        }
        add("ALL_MONTH" to t("مسح شهر ($selectedMonth) لجميع الموظفين", "Clear $selectedMonth for ALL employees", isAr))
        add("ALL_TIME" to t("مسح سجل الحضور بالكامل لجميع الموظفين", "Clear ALL attendance for ALL employees", isAr))
        add("SPECIFIC_DAY" to t("مسح يوم محدد (تاريخ معين)", "Clear Specific Day", isAr))
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Delete, contentDescription = null, tint = RedCrimson)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = t("مسح سجلات الحضور", "Clear Attendance Records", isAr),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = RedCrimson
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = t(
                        "اختر نطاق المسح المطلوب (سيتم التحديث محلياً وعلى السحابة):",
                        "Choose deletion scope (updates local & cloud records):",
                        isAr
                    ),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                options.forEach { (key, label) ->
                    val isSelected = mode == key
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                if (isSelected) RedCrimson.copy(alpha = 0.12f)
                                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                            )
                            .border(
                                width = 1.dp,
                                color = if (isSelected) RedCrimson else Color.Transparent,
                                shape = RoundedCornerShape(10.dp)
                            )
                            .clickable {
                                mode = key
                                errorMsg = null
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        Text(
                            text = label,
                            fontSize = 12.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = if (isSelected) RedCrimson else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                if (mode == "SPECIFIC_DAY") {
                    OutlinedTextField(
                        value = targetDate,
                        onValueChange = { targetDate = it; errorMsg = null },
                        label = { Text(t("التاريخ (YYYY-MM-DD)", "Date (YYYY-MM-DD)", isAr), fontSize = 12.sp) },
                        placeholder = { Text("2026-11-19") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("clear_specific_date_input")
                    )
                    if (selectedEmployee != null) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = dayForAllEmployees,
                                onClick = { dayForAllEmployees = true },
                                label = { Text(t("لجميع الموظفين", "All Employees", isAr), fontSize = 11.sp) }
                            )
                            FilterChip(
                                selected = !dayForAllEmployees,
                                onClick = { dayForAllEmployees = false },
                                label = { Text(t("لـ $empName فقط", "$empName Only", isAr), fontSize = 11.sp) }
                            )
                        }
                    }
                }

                if (errorMsg != null) {
                    Text(errorMsg!!, color = RedCrimson, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    when (mode) {
                        "EMP_MONTH" -> selectedEmployee?.let(onClearEmployeeMonth)
                        "EMP_ALL" -> selectedEmployee?.let(onClearEmployeeAll)
                        "ALL_MONTH" -> onClearAllEmployeesMonth()
                        "ALL_TIME" -> onClearAllEmployeesAllTime()
                        "SPECIFIC_DAY" -> {
                            val cleanDate = targetDate.trim()
                            if (!cleanDate.matches(Regex("^[0-9]{4}-[0-9]{2}-[0-9]{2}$"))) {
                                errorMsg = t("أدخل التاريخ بصيغة YYYY-MM-DD مثل 2026-11-19", "Use YYYY-MM-DD format", isAr)
                                return@Button
                            }
                            if (dayForAllEmployees || selectedEmployee == null) {
                                onClearDayAll(cleanDate)
                            } else {
                                onClearDaySingle(selectedEmployee, cleanDate)
                            }
                        }
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = RedCrimson),
                modifier = Modifier.testTag("confirm_clear_attendance_btn")
            ) {
                Text(t("تأكيد المسح", "Confirm Clear", isAr), fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) {
                Text(t("إلغاء", "Cancel", isAr))
            }
        }
    )
}

@Composable
fun SummaryPill(
    title: String,
    value: String,
    color: Color
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = title,
            fontSize = 10.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            fontSize = 12.sp,
            fontWeight = FontWeight.Black,
            color = color
        )
    }
}


