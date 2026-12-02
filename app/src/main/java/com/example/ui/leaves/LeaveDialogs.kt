package com.example.ui.leaves

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.EventRepeat
import com.example.data.cloud.CloudLeaveRequest
import com.example.data.leaves.LeaveCalculator
import com.example.data.leaves.ShinshinFormHelper
import com.example.data.model.AttendanceRecord
import com.example.data.model.AttendanceSymbolItem
import com.example.data.model.Employee
import com.example.data.model.Holiday
import com.example.data.model.LeaveAdjustmentEntity
import com.example.data.model.LeaveBalanceEntity
import com.example.data.model.LocalLeaveRecordEntity
import com.example.ui.components.EmployeeAvatar
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.GreenEmerald
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.RedCrimson
import com.example.ui.theme.TealAccent
import com.example.ui.theme.t
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun LeaveApprovalEditDialog(
    request: CloudLeaveRequest,
    employees: List<Employee>,
    allLeaves: List<LocalLeaveRecordEntity>,
    balances: List<LeaveBalanceEntity>,
    adjustments: List<LeaveAdjustmentEntity>,
    attendanceRecords: List<AttendanceRecord>,
    symbols: List<AttendanceSymbolItem>,
    weeklyRestDays: Set<Int> = LeaveCalculator.DEFAULT_WEEKLY_REST_DAYS,
    holidays: List<Holiday> = emptyList(),
    sickLeaveDeductionRate: Double = LeaveCalculator.SICK_SALARY_DEDUCTION_RATE,
    isAr: Boolean,
    isSubmitting: Boolean = false,
    onDismiss: () -> Unit,
    onPreviewShinshinForm: ((
        leaveType: String,
        startDate: String,
        endDate: String,
        replacingEmployeeName: String,
        directManagerName: String,
        directSupervisorName: String,
        returnToWorkDate: String
    ) -> Unit)? = null,
    onConfirm: (
        leaveType: String,
        startDate: String,
        endDate: String,
        notes: String,
        adminReply: String,
        allowNegativeOverride: Boolean,
        replacingEmployeeName: String,
        directManagerName: String,
        directSupervisorName: String,
        returnToWorkDate: String
    ) -> Unit
) {
    val isEditingExisting = request.status == LeaveCalculator.STATUS_APPROVED
    val leaveTypeOptions = remember(symbols) { buildAdminLeaveTypeOptions(symbols, includeOther = true) }
    val initialType = remember(request.id, leaveTypeOptions) {
        val raw = request.leaveType.trim()
        if (raw.isBlank() || raw.equals(LeaveCalculator.TYPE_UNASSIGNED, ignoreCase = true)) {
            ""
        } else {
            leaveTypeOptions.firstOrNull { it.code.equals(raw, ignoreCase = true) }?.code
                ?: LeaveCalculator.resolveCanonicalLeaveBucket(raw, symbols)?.let { bucket ->
                    leaveTypeOptions.firstOrNull {
                        LeaveCalculator.resolveCanonicalLeaveBucket(it.code, symbols) == bucket
                    }?.code
                }
                ?: raw
        }
    }
    var selectedType by remember(request.id) { mutableStateOf(initialType) }
    var startDate by remember(request.id) { mutableStateOf(request.startDate) }
    var endDate by remember(request.id) { mutableStateOf(request.endDate.ifBlank { request.startDate }) }
    var durationInput by remember(request.id) {
        mutableStateOf(
            LeaveCalculator.countDaysInclusive(request.startDate, request.endDate.ifBlank { request.startDate })
                .coerceAtLeast(1)
                .toString()
        )
    }
    var notes by remember(request.id) { mutableStateOf(request.reason) }
    var adminReply by remember(request.id) { mutableStateOf(request.adminReply) }
    var replacingEmployeeName by remember(request.id) { mutableStateOf(request.replacingEmployeeName) }
    var directManagerName by remember(request.id) { mutableStateOf(request.directManagerName) }
    var directSupervisorName by remember(request.id) { mutableStateOf(request.directSupervisorName) }
    var allowOverride by remember(request.id) { mutableStateOf(request.exceptionOverride) }
    var pickingDateFor by remember { mutableStateOf<String?>(null) }

    val dateFormatter = remember {
        SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
    }

    if (pickingDateFor != null) {
        val currentVal = if (pickingDateFor == "START") startDate else endDate
        val initialMs = runCatching { dateFormatter.parse(currentVal)?.time }.getOrNull() ?: System.currentTimeMillis()
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = initialMs)
        DatePickerDialog(
            onDismissRequest = { pickingDateFor = null },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { ms ->
                        val picked = dateFormatter.format(Date(ms))
                        if (pickingDateFor == "START") {
                            startDate = picked
                            val d = durationInput.toIntOrNull()?.coerceIn(1, 365)
                            if (d != null) {
                                endDate = ShinshinFormHelper.calculateEndDateFromDuration(picked, d)
                            } else if (endDate < picked) {
                                endDate = picked
                            }
                            durationInput = LeaveCalculator.countDaysInclusive(startDate, endDate).coerceAtLeast(1).toString()
                        } else {
                            endDate = if (picked < startDate) startDate else picked
                            durationInput = LeaveCalculator.countDaysInclusive(startDate, endDate).coerceAtLeast(1).toString()
                        }
                    }
                    pickingDateFor = null
                }) { Text(t("تأكيد", "OK", isAr)) }
            },
            dismissButton = {
                TextButton(onClick = { pickingDateFor = null }) { Text(t("إلغاء", "Cancel", isAr)) }
            }
        ) { DatePicker(state = pickerState) }
    }

    val empCode = LeaveCalculator.normalizeCode(request.employeeCode)
    val emp = employees.find { LeaveCalculator.normalizeCode(it.code) == empCode }
    val empAtt = remember(emp?.id, attendanceRecords) {
        if (emp != null) attendanceRecords.filter { it.employeeId == emp.id } else emptyList()
    }
    val dayBreakdown = remember(startDate, endDate, weeklyRestDays, holidays) {
        LeaveCalculator.computeLeaveDayBreakdown(startDate, endDate, weeklyRestDays, holidays)
    }
    val daysCount = dayBreakdown.totalDays

    val validation = remember(selectedType, startDate, endDate, allowOverride, allLeaves, balances, adjustments, empAtt, weeklyRestDays, holidays) {
        if (selectedType.isBlank()) {
            null
        } else {
            LeaveCalculator.validateLeaveAction(
                employeeCode = empCode,
                employeeName = request.employeeName,
                startDate = startDate,
                endDate = endDate,
                assignedLeaveType = selectedType,
                existingLeaves = allLeaves,
                balances = balances,
                adjustments = adjustments,
                attendanceRecords = empAtt,
                symbols = symbols,
                excludeRequestId = request.id,
                allowExceptionOverride = allowOverride,
                weeklyRestDays = weeklyRestDays,
                holidays = holidays
            )
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (isEditingExisting) {
                    t("تعديل الإجازة المعتمدة", "Edit Approved Leave", isAr)
                } else {
                    t("اعتماد الإجازة وتحديد نوعها", "Approve Leave & Assign Type", isAr)
                },
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    EmployeeAvatar(
                        name = request.employeeName.ifBlank { empCode },
                        code = empCode,
                        photoBase64 = emp?.photoBase64 ?: "",
                        size = 40.dp,
                        enablePhotoZoom = true
                    )
                    Text(
                        text = "${request.employeeName.ifBlank { empCode }} ($empCode) • ${t("$daysCount يوم", "$daysCount days", isAr)}",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = TealAccent
                    )
                }

                if (request.attachmentImageBase64.isNotBlank()) {
                    LeaveAttachmentPreviewStrip(
                        base64 = request.attachmentImageBase64,
                        isAr = isAr
                    )
                }

                Text(
                    text = t("حدد نوع الإجازة (مطلوب من المسؤول):", "Select Leave Type (Admin Only):", isAr),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    leaveTypeOptions.forEach { opt ->
                        val isSel = selectedType.equals(opt.code, ignoreCase = true)
                        val chipText = if (opt.code == LeaveCalculator.TYPE_OTHER) {
                            t(opt.labelAr, opt.labelEn, isAr)
                        } else {
                            "${t(opt.labelAr, opt.labelEn, isAr)} (${opt.code})"
                        }
                        FilterChip(
                            selected = isSel,
                            onClick = { selectedType = opt.code },
                            label = {
                                Text(
                                    chipText,
                                    fontSize = 11.sp,
                                    fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = opt.color,
                                selectedLabelColor = Color.White
                            ),
                            modifier = Modifier.testTag("admin_assign_type_${opt.code}")
                        )
                    }
                }

                leaveTypeOptions.find { it.code.equals(selectedType, ignoreCase = true) }?.let { meta ->
                    val hintSuffix = if (meta.code != LeaveCalculator.TYPE_OTHER) {
                        t(" • رمز الحضور: ${meta.code}", " • Calendar symbol: ${meta.code}", isAr)
                    } else ""
                    Text(
                        text = t(meta.hintAr, meta.hintEn, isAr) + hintSuffix,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = meta.color
                    )
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { pickingDateFor = "START" },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Default.CalendarToday, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Column {
                            Text(t("من", "From", isAr), fontSize = 9.sp)
                            Text(startDate, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    OutlinedButton(
                        onClick = { pickingDateFor = "END" },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Default.CalendarToday, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Column {
                            Text(t("إلى", "To", isAr), fontSize = 9.sp)
                            Text(endDate, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                val returnDate = remember(endDate) {
                    ShinshinFormHelper.calculateReturnToWorkFromEndDate(endDate)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = durationInput,
                        onValueChange = { raw ->
                            val clean = raw.filter { it.isDigit() }.take(3)
                            durationInput = clean
                            val parsed = clean.toIntOrNull()
                            if (parsed != null && parsed in 1..365) {
                                endDate = ShinshinFormHelper.calculateEndDateFromDuration(startDate, parsed)
                            }
                        },
                        label = { Text(t("مدة الإجازة (أيام)", "Duration (days)", isAr), fontSize = 11.sp) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("leave_approve_duration_input")
                    )
                    Column(
                        modifier = Modifier
                            .weight(1.2f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(TealAccent.copy(alpha = 0.1f))
                            .padding(horizontal = 10.dp, vertical = 10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.EventRepeat, contentDescription = null, tint = TealAccent, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(t("تاريخ العودة:", "Back to work:", isAr), fontSize = 10.sp, fontWeight = FontWeight.Bold, color = TealAccent)
                        }
                        Text(
                            text = ShinshinFormHelper.formatDmySlash(returnDate),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Black,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                LeaveWorkingDayBreakdownBanner(
                    totalDays = dayBreakdown.totalDays,
                    workingDeductibleDays = dayBreakdown.workingDeductibleDays,
                    weekendDays = dayBreakdown.weekendDays,
                    officialHolidayDays = dayBreakdown.officialHolidayDays,
                    assignedLeaveType = selectedType,
                    symbols = symbols,
                    sickLeaveDeductionRate = sickLeaveDeductionRate,
                    isAr = isAr
                )

                // Replacing employee ("القائم بعمله") + quick colleague chips
                val colleagueSuggestions = remember(employees, empCode) {
                    employees.filter { LeaveCalculator.normalizeCode(it.code) != empCode && it.isActive }.take(8)
                }
                OutlinedTextField(
                    value = replacingEmployeeName,
                    onValueChange = { replacingEmployeeName = it },
                    label = { Text(t("القائم بعمله (اختياري)", "Replacing Employee (Optional)", isAr), fontSize = 11.sp) },
                    placeholder = { Text(t("اسم الزميل البديل...", "Colleague name...", isAr), fontSize = 11.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("leave_replacing_emp_input")
                )
                if (colleagueSuggestions.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        colleagueSuggestions.forEach { col ->
                            FilterChip(
                                selected = replacingEmployeeName.trim() == col.name.trim(),
                                onClick = { replacingEmployeeName = col.name },
                                label = { Text(col.name, fontSize = 10.sp) }
                            )
                        }
                    }
                }

                // Approved / Direct Supervisor ("يعتمد" / "الرئيس المباشر") and HR section stay blank on the printed SHINSHIN form.

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text(t("ملاحظات الإجازة", "Leave Notes", isAr), fontSize = 11.sp) },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = adminReply,
                    onValueChange = { adminReply = it },
                    label = { Text(t("رد أو سبب القرار للموظف (اختياري)", "Admin reply (optional)", isAr), fontSize = 11.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (onPreviewShinshinForm != null) {
                    OutlinedButton(
                        onClick = {
                            onPreviewShinshinForm(
                                selectedType.ifBlank { LeaveCalculator.TYPE_ANNUAL },
                                startDate,
                                endDate,
                                replacingEmployeeName,
                                "",
                                "",
                                returnDate
                            )
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("preview_shinshin_in_approve_dialog")
                    ) {
                        Icon(Icons.Default.Description, contentDescription = null, modifier = Modifier.size(16.dp), tint = NavyPrimary)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(t("معاينة نموذج الإجازة SHINSHIN", "Preview SHINSHIN Form", isAr), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = NavyPrimary)
                    }
                }

                if (validation != null && !validation.valid) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(RedCrimson.copy(alpha = 0.1f))
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = t(validation.errorMessageAr, validation.errorMessageEn, isAr),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = RedCrimson
                        )
                    }
                }

                if (validation?.requiresExceptionOverride == true || allowOverride) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(AmberWarning.copy(alpha = 0.12f))
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = allowOverride,
                            onCheckedChange = { allowOverride = it },
                            modifier = Modifier.testTag("leave_exception_override_checkbox")
                        )
                        Text(
                            text = t("موافقة استثنائية من المسؤول (السماح برصيد سالب)", "Exceptional Override (Allow negative balance)", isAr),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = AmberWarning
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val computedReturn = ShinshinFormHelper.calculateReturnToWorkFromEndDate(endDate)
                    onConfirm(
                        selectedType,
                        startDate,
                        endDate,
                        notes,
                        adminReply,
                        allowOverride,
                        replacingEmployeeName,
                        "",
                        "",
                        computedReturn
                    )
                },
                enabled = !isSubmitting && selectedType.isNotBlank() && (validation?.valid == true),
                colors = ButtonDefaults.buttonColors(containerColor = GreenEmerald, contentColor = Color.White),
                modifier = Modifier.testTag("confirm_approve_leave_dialog_btn")
            ) {
                if (isSubmitting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = Color.White
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Text(
                    if (isEditingExisting) t("حفظ التعديلات", "Save Changes", isAr)
                    else t("اعتماد الآن", "Approve Now", isAr)
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSubmitting) { Text(t("إلغاء", "Cancel", isAr)) }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DirectAdminLeaveDialog(
    employees: List<Employee>,
    initialEmployeeCode: String?,
    todayDate: String,
    allLeaves: List<LocalLeaveRecordEntity>,
    balances: List<LeaveBalanceEntity>,
    adjustments: List<LeaveAdjustmentEntity>,
    attendanceRecords: List<AttendanceRecord>,
    symbols: List<AttendanceSymbolItem>,
    weeklyRestDays: Set<Int> = LeaveCalculator.DEFAULT_WEEKLY_REST_DAYS,
    holidays: List<Holiday> = emptyList(),
    sickLeaveDeductionRate: Double = LeaveCalculator.SICK_SALARY_DEDUCTION_RATE,
    isAr: Boolean,
    isSubmitting: Boolean = false,
    onDismiss: () -> Unit,
    onPreviewShinshinForm: ((
        employee: Employee,
        leaveType: String,
        startDate: String,
        endDate: String,
        replacingEmployeeName: String,
        directManagerName: String,
        directSupervisorName: String,
        returnToWorkDate: String
    ) -> Unit)? = null,
    onConfirm: (
        employee: Employee,
        leaveType: String,
        startDate: String,
        endDate: String,
        notes: String,
        allowOverride: Boolean,
        replacingEmployeeName: String,
        directManagerName: String,
        directSupervisorName: String,
        returnToWorkDate: String
    ) -> Unit
) {
    var selectedEmp by remember(employees, initialEmployeeCode) {
        mutableStateOf(
            employees.find { LeaveCalculator.normalizeCode(it.code) == LeaveCalculator.normalizeCode(initialEmployeeCode.orEmpty()) }
                ?: employees.firstOrNull()
        )
    }
    val leaveTypeOptions = remember(symbols) { buildAdminLeaveTypeOptions(symbols, includeOther = true) }
    var selectedType by remember(leaveTypeOptions) {
        mutableStateOf(
            leaveTypeOptions.firstOrNull()?.code ?: LeaveCalculator.resolveDefaultLeaveTypeCode(symbols)
        )
    }
    var startDate by remember { mutableStateOf(todayDate) }
    var endDate by remember { mutableStateOf(todayDate) }
    var durationInput by remember { mutableStateOf("1") }
    var notes by remember { mutableStateOf("") }
    var replacingEmployeeName by remember { mutableStateOf("") }
    var directManagerName by remember { mutableStateOf("") }
    var directSupervisorName by remember { mutableStateOf("") }
    var allowOverride by remember { mutableStateOf(false) }
    var pickingDateFor by remember { mutableStateOf<String?>(null) }

    val dateFormatter = remember {
        SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
    }

    if (pickingDateFor != null) {
        val curVal = if (pickingDateFor == "START") startDate else endDate
        val initialMs = runCatching { dateFormatter.parse(curVal)?.time }.getOrNull() ?: System.currentTimeMillis()
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = initialMs)
        DatePickerDialog(
            onDismissRequest = { pickingDateFor = null },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { ms ->
                        val picked = dateFormatter.format(Date(ms))
                        if (pickingDateFor == "START") {
                            startDate = picked
                            val d = durationInput.toIntOrNull()?.coerceIn(1, 365)
                            if (d != null) {
                                endDate = ShinshinFormHelper.calculateEndDateFromDuration(picked, d)
                            } else if (endDate < picked) {
                                endDate = picked
                            }
                            durationInput = LeaveCalculator.countDaysInclusive(startDate, endDate).coerceAtLeast(1).toString()
                        } else {
                            endDate = if (picked < startDate) startDate else picked
                            durationInput = LeaveCalculator.countDaysInclusive(startDate, endDate).coerceAtLeast(1).toString()
                        }
                    }
                    pickingDateFor = null
                }) { Text(t("تأكيد", "OK", isAr)) }
            },
            dismissButton = { TextButton(onClick = { pickingDateFor = null }) { Text(t("إلغاء", "Cancel", isAr)) } }
        ) { DatePicker(state = pickerState) }
    }

    val empAtt = remember(selectedEmp?.id, attendanceRecords) {
        val emp = selectedEmp ?: return@remember emptyList()
        attendanceRecords.filter { it.employeeId == emp.id }
    }
    val dayBreakdown = remember(startDate, endDate, weeklyRestDays, holidays) {
        LeaveCalculator.computeLeaveDayBreakdown(startDate, endDate, weeklyRestDays, holidays)
    }
    val validation = remember(selectedEmp, selectedType, startDate, endDate, allowOverride, allLeaves, balances, adjustments, empAtt, weeklyRestDays, holidays) {
        val emp = selectedEmp ?: return@remember null
        LeaveCalculator.validateLeaveAction(
            employeeCode = emp.code,
            employeeName = emp.name,
            startDate = startDate,
            endDate = endDate,
            assignedLeaveType = selectedType,
            existingLeaves = allLeaves,
            balances = balances,
            adjustments = adjustments,
            attendanceRecords = empAtt,
            symbols = symbols,
            allowExceptionOverride = allowOverride,
            weeklyRestDays = weeklyRestDays,
            holidays = holidays
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(t("إضافة إجازة مباشرة لموظف", "Add Direct Employee Leave", isAr), fontSize = 16.sp, fontWeight = FontWeight.Bold)
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(t("اختر الموظف:", "Select Employee:", isAr), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    employees.forEach { emp ->
                        FilterChip(
                            selected = selectedEmp?.id == emp.id,
                            onClick = { selectedEmp = emp },
                            leadingIcon = {
                                EmployeeAvatar(
                                    name = emp.name,
                                    code = emp.code,
                                    photoBase64 = emp.photoBase64,
                                    size = 22.dp,
                                    enablePhotoZoom = false
                                )
                            },
                            label = { Text("${emp.name} (${emp.code})", fontSize = 11.sp) }
                        )
                    }
                }

                Text(t("نوع الإجازة:", "Leave Type:", isAr), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    leaveTypeOptions.forEach { opt ->
                        val chipText = if (opt.code == LeaveCalculator.TYPE_OTHER) {
                            t(opt.labelAr, opt.labelEn, isAr)
                        } else {
                            "${t(opt.labelAr, opt.labelEn, isAr)} (${opt.code})"
                        }
                        FilterChip(
                            selected = selectedType.equals(opt.code, ignoreCase = true),
                            onClick = { selectedType = opt.code },
                            label = { Text(chipText, fontSize = 11.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = opt.color,
                                selectedLabelColor = Color.White
                            )
                        )
                    }
                }
                leaveTypeOptions.find { it.code.equals(selectedType, ignoreCase = true) }?.let { meta ->
                    val hintSuffix = if (meta.code != LeaveCalculator.TYPE_OTHER) {
                        t(" • رمز الحضور: ${meta.code}", " • Calendar symbol: ${meta.code}", isAr)
                    } else ""
                    Text(
                        text = t(meta.hintAr, meta.hintEn, isAr) + hintSuffix,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = meta.color
                    )
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { pickingDateFor = "START" },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) {
                        Column {
                            Text(t("من تاريخ", "From", isAr), fontSize = 9.sp)
                            Text(startDate, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    OutlinedButton(
                        onClick = { pickingDateFor = "END" },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) {
                        Column {
                            Text(t("إلى تاريخ", "To", isAr), fontSize = 9.sp)
                            Text(endDate, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                val returnDate = remember(endDate) {
                    ShinshinFormHelper.calculateReturnToWorkFromEndDate(endDate)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = durationInput,
                        onValueChange = { raw ->
                            val clean = raw.filter { it.isDigit() }.take(3)
                            durationInput = clean
                            val parsed = clean.toIntOrNull()
                            if (parsed != null && parsed in 1..365) {
                                endDate = ShinshinFormHelper.calculateEndDateFromDuration(startDate, parsed)
                            }
                        },
                        label = { Text(t("المدة (أيام)", "Duration (d)", isAr), fontSize = 11.sp) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("direct_leave_duration_input")
                    )
                    Column(
                        modifier = Modifier
                            .weight(1.2f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(TealAccent.copy(alpha = 0.1f))
                            .padding(horizontal = 10.dp, vertical = 10.dp)
                    ) {
                        Text(t("تاريخ العودة:", "Back to work:", isAr), fontSize = 10.sp, fontWeight = FontWeight.Bold, color = TealAccent)
                        Text(
                            text = ShinshinFormHelper.formatDmySlash(returnDate),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Black,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                LeaveWorkingDayBreakdownBanner(
                    totalDays = dayBreakdown.totalDays,
                    workingDeductibleDays = dayBreakdown.workingDeductibleDays,
                    weekendDays = dayBreakdown.weekendDays,
                    officialHolidayDays = dayBreakdown.officialHolidayDays,
                    assignedLeaveType = selectedType,
                    symbols = symbols,
                    sickLeaveDeductionRate = sickLeaveDeductionRate,
                    isAr = isAr
                )

                val colleagueSuggestions = remember(employees, selectedEmp?.code) {
                    val selNorm = selectedEmp?.code?.let { LeaveCalculator.normalizeCode(it) }.orEmpty()
                    employees.filter { LeaveCalculator.normalizeCode(it.code) != selNorm && it.isActive }.take(8)
                }
                OutlinedTextField(
                    value = replacingEmployeeName,
                    onValueChange = { replacingEmployeeName = it },
                    label = { Text(t("القائم بعمله (اختياري)", "Replacing Employee (Optional)", isAr), fontSize = 11.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("direct_leave_replacing_input")
                )
                if (colleagueSuggestions.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        colleagueSuggestions.forEach { col ->
                            FilterChip(
                                selected = replacingEmployeeName.trim() == col.name.trim(),
                                onClick = { replacingEmployeeName = col.name },
                                label = { Text(col.name, fontSize = 10.sp) }
                            )
                        }
                    }
                }

                // Approved / Direct Supervisor ("يعتمد" / "الرئيس المباشر") and HR section stay blank on the printed SHINSHIN form.

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text(t("ملاحظات (اختياري)", "Notes (optional)", isAr), fontSize = 11.sp) },
                    modifier = Modifier.fillMaxWidth()
                )

                if (onPreviewShinshinForm != null && selectedEmp != null) {
                    OutlinedButton(
                        onClick = {
                            val emp = selectedEmp ?: return@OutlinedButton
                            onPreviewShinshinForm(
                                emp,
                                selectedType,
                                startDate,
                                endDate,
                                replacingEmployeeName,
                                "",
                                "",
                                returnDate
                            )
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("preview_shinshin_in_direct_dialog")
                    ) {
                        Icon(Icons.Default.Description, contentDescription = null, modifier = Modifier.size(16.dp), tint = NavyPrimary)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(t("معاينة وطباعة نموذج SHINSHIN", "Preview & Print SHINSHIN Form", isAr), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = NavyPrimary)
                    }
                }

                if (validation != null && !validation.valid) {
                    Text(
                        text = t(validation.errorMessageAr, validation.errorMessageEn, isAr),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = RedCrimson
                    )
                }

                if (validation?.requiresExceptionOverride == true || allowOverride) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = allowOverride, onCheckedChange = { allowOverride = it })
                        Text(
                            text = t("موافقة استثنائية (السماح برصيد سالب)", "Allow negative balance", isAr),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = AmberWarning
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val emp = selectedEmp ?: return@Button
                    val computedReturn = ShinshinFormHelper.calculateReturnToWorkFromEndDate(endDate)
                    onConfirm(
                        emp,
                        selectedType,
                        startDate,
                        endDate,
                        notes,
                        allowOverride,
                        replacingEmployeeName,
                        "",
                        "",
                        computedReturn
                    )
                },
                enabled = !isSubmitting && selectedEmp != null && (validation?.valid == true),
                colors = ButtonDefaults.buttonColors(containerColor = TealAccent, contentColor = Color.White),
                modifier = Modifier.testTag("confirm_direct_leave_btn")
            ) {
                if (isSubmitting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = Color.White
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Text(t("تسجيل واعتماد الإجازة", "Save Approved Leave", isAr))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSubmitting) { Text(t("إلغاء", "Cancel", isAr)) }
        }
    )
}

@Composable
fun LeaveWorkingDayBreakdownBanner(
    totalDays: Int,
    workingDeductibleDays: Int,
    weekendDays: Int,
    officialHolidayDays: Int,
    assignedLeaveType: String?,
    symbols: List<AttendanceSymbolItem>,
    sickLeaveDeductionRate: Double = LeaveCalculator.SICK_SALARY_DEDUCTION_RATE,
    isAr: Boolean,
    modifier: Modifier = Modifier
) {
    val bucket = assignedLeaveType?.let { LeaveCalculator.resolveCanonicalLeaveBucket(it, symbols) }
    val isSick = bucket == LeaveCalculator.TYPE_SICK
    val isQuotaDeducted = bucket in setOf(LeaveCalculator.TYPE_ANNUAL, LeaveCalculator.TYPE_CASUAL, LeaveCalculator.TYPE_FACTORY)
    val sickPct = (sickLeaveDeductionRate.coerceIn(0.0, 1.0) * 100.0).toInt()

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(NavyPrimary.copy(alpha = 0.08f))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = t(
                "تفصيل أيام الإجازة والخصم (SHINSHIN):",
                "Working-Day & Deduction Breakdown:",
                isAr
            ),
            fontSize = 11.sp,
            fontWeight = FontWeight.Black,
            color = NavyPrimary
        )
        Text(
            text = t(
                "إجمالي المدة: $totalDays يوم  •  الجمعة/السبت: $weekendDays  •  العطلات الرسمية: $officialHolidayDays",
                "Total duration: ${totalDays}d  •  Fri/Sat rest: $weekendDays  •  Official Holidays: $officialHolidayDays",
                isAr
            ),
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = when {
                isSick -> t(
                    "الأيام الخاضعة للخصم المالي: $workingDeductibleDays يوم عمل ($sickPct% من الأساسي، بدون خصم رصيد)",
                    "Billable working days: $workingDeductibleDays ($sickPct% daily basic, no quota deducted)",
                    isAr
                )
                isQuotaDeducted -> t(
                    "الأيام المخصومة فعلياً من الرصيد: $workingDeductibleDays يوم عمل فقط",
                    "Actual days deducted from balance: $workingDeductibleDays working day(s)",
                    isAr
                )
                else -> t(
                    "أيام العمل الفعلية (الأحد-الخميس عدا العطلات): $workingDeductibleDays يوم",
                    "Actual working days (Sun-Thu excl. holidays): $workingDeductibleDays day(s)",
                    isAr
                )
            },
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = if (isSick) AmberWarning else GreenEmerald
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdjustLeaveBalanceDialog(
    mode: String, // "QUOTA" or "ADJUSTMENT"
    employeeCode: String,
    employeeName: String,
    year: Int,
    currentAnnualQuota: Double,
    currentCasualQuota: Double,
    todayDate: String,
    isAr: Boolean,
    symbols: List<AttendanceSymbolItem> = AttendanceSymbolItem.DEFAULT_SYMBOLS,
    onDismiss: () -> Unit,
    onSaveQuotas: (annual: Double, casual: Double) -> Unit,
    onAddAdjustment: (leaveType: String, delta: Double, reason: String, date: String) -> Unit
) {
    val annualSym = remember(symbols) {
        symbols.filter { it.resolveCategory() == AttendanceSymbolItem.CAT_LEAVE_ANNUAL && it.code.isNotBlank() }
            .minByOrNull { it.sortOrder }
    }
    val casualSym = remember(symbols) {
        symbols.filter { it.resolveCategory() == AttendanceSymbolItem.CAT_LEAVE_CASUAL && it.code.isNotBlank() }
            .minByOrNull { it.sortOrder }
    }
    var annualInput by remember { mutableStateOf(LeaveCalculator.formatDaysText(currentAnnualQuota)) }
    var casualInput by remember { mutableStateOf(LeaveCalculator.formatDaysText(currentCasualQuota)) }

    var adjType by remember(annualSym, casualSym) {
        mutableStateOf(annualSym?.code ?: casualSym?.code ?: LeaveCalculator.TYPE_ANNUAL)
    }
    var adjSign by remember { mutableStateOf(1) } // +1 or -1
    var adjDaysInput by remember { mutableStateOf("1") }
    var adjReason by remember { mutableStateOf("") }
    var adjDate by remember { mutableStateOf(todayDate) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (mode == "QUOTA") {
                    t("تعديل الحصص السنوية ($year) — $employeeName", "Edit Quotas ($year) — $employeeName", isAr)
                } else {
                    t("تسوية يدوية للرصيد ($year) — $employeeName", "Manual Balance Adjustment ($year)", isAr)
                },
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (mode == "QUOTA") {
                    val annLabel = annualSym?.displayTitle(isAr) ?: t("الرصيد السنوي الأصلي", "Annual Quota", isAr)
                    OutlinedTextField(
                        value = annualInput,
                        onValueChange = { annualInput = it },
                        label = { Text("$annLabel (${t("الافتراضي 21", "default 21", isAr)})", fontSize = 11.sp) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("quota_annual_input")
                    )
                    if (casualSym != null) {
                        OutlinedTextField(
                            value = casualInput,
                            onValueChange = { casualInput = it },
                            label = { Text("${casualSym.displayTitle(isAr)} (${t("الافتراضي 7", "default 7", isAr)})", fontSize = 11.sp) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("quota_casual_input")
                        )
                    }
                } else {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val annCode = annualSym?.code ?: LeaveCalculator.TYPE_ANNUAL
                        FilterChip(
                            selected = adjType.equals(annCode, ignoreCase = true),
                            onClick = { adjType = annCode },
                            label = { Text(annualSym?.let { "${it.displayTitle(isAr)} (${it.code})" } ?: t("رصيد سنوي", "Annual", isAr), fontSize = 11.sp) }
                        )
                        if (casualSym != null) {
                            FilterChip(
                                selected = adjType.equals(casualSym.code, ignoreCase = true),
                                onClick = { adjType = casualSym.code },
                                label = { Text("${casualSym.displayTitle(isAr)} (${casualSym.code})", fontSize = 11.sp) }
                            )
                        }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = adjSign > 0,
                            onClick = { adjSign = 1 },
                            label = { Text(t("+ إضافة رصيد", "+ Add Days", isAr), fontSize = 11.sp) }
                        )
                        FilterChip(
                            selected = adjSign < 0,
                            onClick = { adjSign = -1 },
                            label = { Text(t("- خصم رصيد", "- Deduct Days", isAr), fontSize = 11.sp) }
                        )
                    }
                    OutlinedTextField(
                        value = adjDaysInput,
                        onValueChange = { adjDaysInput = it },
                        label = { Text(t("عدد الأيام", "Days count", isAr), fontSize = 11.sp) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("adj_days_input")
                    )
                    OutlinedTextField(
                        value = adjDate,
                        onValueChange = { adjDate = it },
                        label = { Text(t("تاريخ التسوية (YYYY-MM-DD)", "Adjustment Date", isAr), fontSize = 11.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = adjReason,
                        onValueChange = { adjReason = it },
                        label = { Text(t("سبب التسوية (مطلوب)", "Adjustment reason (required)", isAr), fontSize = 11.sp) },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth().testTag("adj_reason_input")
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (mode == "QUOTA") {
                        val ann = annualInput.toDoubleOrNull() ?: currentAnnualQuota
                        val cas = casualInput.toDoubleOrNull() ?: currentCasualQuota
                        onSaveQuotas(ann, cas)
                    } else {
                        val rawDays = adjDaysInput.toDoubleOrNull() ?: 0.0
                        val delta = rawDays * adjSign
                        onAddAdjustment(adjType, delta, adjReason, adjDate)
                    }
                },
                enabled = if (mode == "QUOTA") {
                    annualInput.toDoubleOrNull() != null && casualInput.toDoubleOrNull() != null
                } else {
                    (adjDaysInput.toDoubleOrNull() ?: 0.0) > 0.0 && adjReason.isNotBlank()
                },
                modifier = Modifier.testTag("confirm_balance_dialog_btn")
            ) {
                Text(t("حفظ", "Save", isAr))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(t("إلغاء", "Cancel", isAr)) }
        }
    )
}
