package com.example.ui.calendar

import android.app.TimePickerDialog
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Print
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.cloud.CloudDayComment
import com.example.data.cloud.CloudLeaveRequest
import com.example.data.leaves.LeaveCalculator
import com.example.data.model.AttendanceRecord
import com.example.data.model.AttendanceSymbolItem
import com.example.data.model.Employee
import com.example.data.model.Holiday
import com.example.data.model.SalaryProfile
import com.example.data.model.ShinshinExitPermissionData
import com.example.data.payroll.PayrollCalculator
import com.example.data.repository.AttendanceRepository
import com.example.ui.leaves.leaveTypeDisplayLabel
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.GreenEmerald
import com.example.ui.theme.LocalAppLocale
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.PurpleAccent
import com.example.ui.theme.RedCrimson
import com.example.ui.theme.formatEgp
import com.example.ui.theme.t
import java.util.Locale

private fun showClockTimePicker(
    context: Context,
    currentValue: String,
    fallbackValue: String,
    onTimeSelected: (String) -> Unit
) {
    val parsed = AttendanceRepository.parseTimeMinutes(currentValue)
        ?: AttendanceRepository.parseTimeMinutes(fallbackValue)
        ?: (8 * 60)
    val initHour = (parsed / 60).coerceIn(0, 23)
    val initMinute = (parsed % 60).coerceIn(0, 59)
    TimePickerDialog(
        context,
        { _, hourOfDay, minute ->
            onTimeSelected(String.format(Locale.US, "%02d:%02d", hourOfDay, minute))
        },
        initHour,
        initMinute,
        false
    ).show()
}

@Composable
fun EditDayAttendanceDialog(
    employee: Employee,
    date: String, // YYYY-MM-DD
    currentRecord: AttendanceRecord?,
    symbols: List<AttendanceSymbolItem> = AttendanceSymbolItem.DEFAULT_SYMBOLS,
    weeklyRestDays: Set<Int> = emptySet(),
    holidays: List<Holiday> = emptyList(),
    standardCheckOutTime: String = "17:00",
    salaryProfile: SalaryProfile = SalaryProfile(),
    commentsForDay: List<CloudDayComment> = emptyList(),
    onReplyComment: (String, String) -> Unit = { _, _ -> },
    onDeleteComment: (String) -> Unit = {},
    onDismiss: () -> Unit,
    onSave: (AttendanceRecord) -> Unit,
    onDelete: () -> Unit,
    standardCheckInTime: String = "08:00",
    approvedLeave: CloudLeaveRequest? = null
) {
    val context = LocalContext.current
    val isAr = LocalAppLocale.current.isArabic
    val isRestOrHoliday = AttendanceRepository.isHolidayOrRestDay(date, weeklyRestDays, holidays)
    val isSatCalendar = PayrollCalculator.isDateSaturday(date)
    val dow = AttendanceRepository.getDayOfWeek(date)
    val isFriCalendar = (dow == java.util.Calendar.FRIDAY)
    val isOfficialHolidayCalendar = holidays.any { it.isConfirmed() && it.coversDate(date) }
    val defaultStatus = if (currentRecord != null) {
        if (currentRecord.status == "ON") "Ns" else currentRecord.status
    } else if (isRestOrHoliday) "OFF" else "1"

    var selectedStatus by remember { mutableStateOf(defaultStatus) }
    var checkInTime by remember { mutableStateOf(currentRecord?.checkInTime ?: standardCheckInTime) }
    var checkOutTime by remember { mutableStateOf(currentRecord?.checkOutTime ?: "") }

    val initCategory = AttendanceSymbolItem.resolveCategoryForCode(defaultStatus, symbols)
    val initIsHalfDay = initCategory == AttendanceSymbolItem.CAT_HALF_DAY || defaultStatus.equals("HD", ignoreCase = true)
    var isOvernightWork by remember {
        mutableStateOf(
            currentRecord?.isOvernightWork
                ?: (initCategory == AttendanceSymbolItem.CAT_OVERNIGHT || defaultStatus.equals("Ns", ignoreCase = true) || defaultStatus == "ON")
        )
    }
    val selectedCategory = AttendanceSymbolItem.resolveCategoryForCode(selectedStatus, symbols)
    val isHalfDaySelected = selectedCategory == AttendanceSymbolItem.CAT_HALF_DAY || selectedStatus.equals("HD", ignoreCase = true)
    val isLateSelected = selectedCategory == AttendanceSymbolItem.CAT_LATE || selectedStatus.equals("L", ignoreCase = true)
    val isAttended = selectedCategory !in AttendanceSymbolItem.ABSENT_OR_LEAVE_CATEGORIES
    var isSaturdayWork by remember {
        mutableStateOf(
            currentRecord?.isSaturdayWork
                ?: (isAttended && !initIsHalfDay && !isOvernightWork && isSatCalendar)
        )
    }
    var isFridayWork by remember {
        mutableStateOf(
            currentRecord?.isFridayWork
                ?: (isAttended && !initIsHalfDay && !isOvernightWork && !isSatCalendar && !isOfficialHolidayCalendar && isFriCalendar)
        )
    }
    var isOfficialHolidayWork by remember {
        mutableStateOf(
            currentRecord?.isOfficialHolidayWork
                ?: (isAttended && !initIsHalfDay && !isOvernightWork && !isSatCalendar && isOfficialHolidayCalendar)
        )
    }

    val defaultAutoOt = isRestOrHoliday && isAttended && !initIsHalfDay

    var hasOvertime by remember {
        mutableStateOf(currentRecord?.hasOvertime ?: defaultAutoOt)
    }
    var overtimeHours by remember {
        mutableStateOf(if (currentRecord != null && currentRecord.overtimeHours > 0.0) currentRecord.overtimeHours.toString() else "0")
    }

    val checkOutMins = AttendanceRepository.parseTimeMinutes(checkOutTime)
    val stdCheckOutMins = AttendanceRepository.parseTimeMinutes(standardCheckOutTime)
    val isCheckOutLate = !initIsHalfDay && checkOutMins != null && stdCheckOutMins != null && checkOutMins > stdCheckOutMins
    var hasNightShift by remember {
        mutableStateOf(currentRecord?.hasNightShift ?: (isCheckOutLate || defaultStatus == "O"))
    }
    var nightShiftHours by remember {
        mutableStateOf(
            if (currentRecord != null && currentRecord.nightShiftHours > 0.0) {
                currentRecord.nightShiftHours.toString()
            } else {
                salaryProfile.nightShiftHours.toString()
            }
        )
    }

    var delayMinutes by remember {
        mutableStateOf(if (currentRecord != null && currentRecord.delayMinutes > 0) currentRecord.delayMinutes.toString() else "")
    }
    var note by remember { mutableStateOf(currentRecord?.note ?: "") }
    var showExitPermissionDialog by remember { mutableStateOf(false) }
    var exitPermissionReason by remember {
        mutableStateOf(currentRecord?.note?.takeIf { it.isNotBlank() } ?: "إذن خروج نصف يوم")
    }

    // Live calculation preview using PayrollCalculator
    val previewRecord = AttendanceRecord(
        employeeId = employee.id,
        date = date,
        status = selectedStatus,
        checkInTime = checkInTime.trim(),
        checkOutTime = checkOutTime.trim(),
        isHoliday = isRestOrHoliday,
        hasOvertime = hasOvertime,
        overtimeHours = overtimeHours.toDoubleOrNull() ?: 0.0,
        hasNightShift = hasNightShift,
        nightShiftHours = if (hasNightShift) (nightShiftHours.toDoubleOrNull() ?: salaryProfile.nightShiftHours.toDouble()) else 0.0,
        isOvernightWork = isOvernightWork,
        isSaturdayWork = isSaturdayWork,
        isFridayWork = isFridayWork,
        isOfficialHolidayWork = isOfficialHolidayWork,
        delayMinutes = delayMinutes.toIntOrNull() ?: 0
    )
    val previewPayroll = PayrollCalculator.calculateMonthlyPayroll(
        month = date.take(7),
        profile = salaryProfile,
        records = listOf(previewRecord),
        holidays = holidays,
        weeklyRestDays = weeklyRestDays,
        standardCheckOutTime = standardCheckOutTime,
        symbols = symbols,
        standardCheckInTime = standardCheckInTime
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(
                    text = t("تسجيل الحضور: ${employee.name}", "Log Attendance: ${employee.name}", isAr),
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = t("التاريخ: $date", "Date: $date", isAr),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (isSatCalendar) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(Color(0xFF0D9488).copy(alpha = 0.15f))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(t("يوم سبت", "Saturday", isAr), fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0D9488))
                        }
                    } else if (isRestOrHoliday) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(RedCrimson.copy(alpha = 0.15f))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = t("يوم راحة / إجازة", "Rest / Holiday", isAr),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = RedCrimson
                            )
                        }
                    }
                }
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
                            .testTag("day_dialog_approved_leave_banner")
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = t(
                                    "إجازة معتمدة: ${leaveTypeDisplayLabel(approvedLeave.leaveType, true, symbols)}",
                                    "Approved Leave: ${leaveTypeDisplayLabel(approvedLeave.leaveType, false, symbols)}",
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
                            if (approvedLeave.adminReply.isNotBlank() || approvedLeave.reason.isNotBlank()) {
                                Text(
                                    text = approvedLeave.adminReply.ifBlank { approvedLeave.reason },
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
                // Employee Day Comments for Admin review (Always visible first when tapping a commented day!)
                if (commentsForDay.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(AmberWarning.copy(alpha = 0.14f))
                            .border(1.5.dp, AmberWarning.copy(alpha = 0.65f), RoundedCornerShape(12.dp))
                            .padding(10.dp)
                            .testTag("day_dialog_comments_section")
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = t("تعليقات واستفسارات الموظف (${commentsForDay.size}):", "Employee Comments (${commentsForDay.size}):", isAr),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = AmberWarning
                            )
                            commentsForDay.forEach { comment ->
                                var quickReply by remember(comment.id, comment.adminReply) { mutableStateOf(comment.adminReply) }
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(MaterialTheme.colorScheme.surface)
                                        .padding(9.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = comment.commentText,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = if (comment.status == "PENDING") t("بانتظار رد الأدمن", "Pending Review", isAr)
                                        else t("تمت المراجعة والرد", "Resolved", isAr),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (comment.status == "PENDING") AmberWarning else GreenEmerald
                                    )
                                    if (comment.adminReply.isNotBlank()) {
                                        Text(
                                            text = t("الرد الحالي: ${comment.adminReply}", "Current reply: ${comment.adminReply}", isAr),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = GreenEmerald
                                        )
                                    }
                                    OutlinedTextField(
                                        value = quickReply,
                                        onValueChange = { quickReply = it },
                                        label = { Text(t("اكتب أو عدّل رد الأدمن", "Write / Edit Admin Reply", isAr), fontSize = 11.sp) },
                                        singleLine = false,
                                        maxLines = 2,
                                        modifier = Modifier.fillMaxWidth().testTag("dialog_reply_input_${comment.id}")
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        TextButton(
                                            onClick = { onDeleteComment(comment.id) },
                                            modifier = Modifier.testTag("dialog_delete_comment_btn_${comment.id}")
                                        ) {
                                            Text(
                                                text = t("حذف التعليق كله", "Delete Comment", isAr),
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = RedCrimson
                                            )
                                        }
                                        TextButton(
                                            onClick = { onReplyComment(comment.id, quickReply.trim()) },
                                            modifier = Modifier.testTag("dialog_save_reply_btn_${comment.id}")
                                        ) {
                                            Text(
                                                text = t("حفظ الرد", "Save Reply", isAr),
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = GreenEmerald
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Live Salary, Overtime & Absence Preview Banner (applies updated salary to every logged day)
                if (salaryProfile.basicSalary > 0) {
                    val dailyBaseRate = salaryProfile.basicSalary / 30.0
                    val isAbsentStatus = selectedCategory == AttendanceSymbolItem.CAT_ABSENT ||
                        selectedStatus == "0"
                    val isUnpaidOrLeave = selectedCategory in AttendanceSymbolItem.ABSENT_OR_LEAVE_CATEGORIES
                    val bannerColor = when {
                        isAbsentStatus -> RedCrimson
                        isHalfDaySelected && previewPayroll.halfDayDeduction > 0 -> Color(0xFFEC4899)
                        previewPayroll.lateDeduction > 0 -> Color(0xFFEA580C)
                        previewPayroll.totalOvertimePayIncludingMeals > 0 -> GreenEmerald
                        else -> MaterialTheme.colorScheme.primary
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(bannerColor.copy(alpha = 0.11f))
                            .border(1.dp, bannerColor.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                            .padding(10.dp)
                            .testTag("day_dialog_salary_preview")
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = t("تطبيق المرتب الحالي على هذا اليوم:", "Current Salary Applied to This Day:", isAr),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = bannerColor
                            )
                            Text(
                                text = t(
                                    "أجر اليوم الأساسي: ${formatEgp(dailyBaseRate, isAr)} | الساعة: ${String.format(Locale.US, "%.3f", previewPayroll.hourlyRate)} ج.م",
                                    "Daily Base Rate: ${formatEgp(dailyBaseRate, isAr)} | Hourly: ${String.format(Locale.US, "%.3f", previewPayroll.hourlyRate)} EGP",
                                    isAr
                                ),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = when {
                                    isAbsentStatus -> t(
                                        "يوم غياب — يُخصم من صافي المرتب: ${formatEgp(dailyBaseRate, isAr)} | إضافي/وجبات: 0",
                                        "Absent Day — Deducted from Net: ${formatEgp(dailyBaseRate, isAr)} | OT/Meals: 0",
                                        isAr
                                    )
                                    isHalfDaySelected -> {
                                        val missedHrsStr = String.format(Locale.US, "%.1f", previewPayroll.halfDayMissedMinutesTotal / 60.0)
                                        if (previewPayroll.halfDayDeduction > 0) {
                                            t(
                                                "نص يوم — ناقص $missedHrsStr س (${previewPayroll.halfDayMissedMinutesTotal} د) — يُخصم من المرتب: ${formatEgp(previewPayroll.halfDayDeduction, isAr)}",
                                                "Half Day — Missed ${missedHrsStr}h (${previewPayroll.halfDayMissedMinutesTotal}m) — Deducted: ${formatEgp(previewPayroll.halfDayDeduction, isAr)}",
                                                isAr
                                            )
                                        } else {
                                            t(
                                                "نص يوم — استوفى ساعات الدوام كاملة (خصم: 0)",
                                                "Half Day — Full daily hours worked (Deduction: 0)",
                                                isAr
                                            )
                                        }
                                    }
                                    previewPayroll.lateDeduction > 0 -> t(
                                        "تأخير ${previewPayroll.lateMinutesTotal} د — خصم التأخير من المرتب: ${formatEgp(previewPayroll.lateDeduction, isAr)}",
                                        "Late ${previewPayroll.lateMinutesTotal}m — Deduction: ${formatEgp(previewPayroll.lateDeduction, isAr)}",
                                        isAr
                                    )
                                    isUnpaidOrLeave -> t(
                                        "يوم راحة / إجازة مسجل بدون إضافي — أجر اليوم بالأساسي: ${formatEgp(dailyBaseRate, isAr)}",
                                        "Rest / Leave Day — Daily Base: ${formatEgp(dailyBaseRate, isAr)} | OT: 0",
                                        isAr
                                    )
                                    previewPayroll.totalOvertimePayIncludingMeals > 0 -> t(
                                        "الساعات: ${String.format(Locale.US, "%.1f", previewPayroll.totalOvertimeHours)} س | الوجبات: ${previewPayroll.overtimeMealsCount} (${formatEgp(previewPayroll.overtimeMealsAmount, isAr, 0)}) | الإجمالي الإضافي: ${formatEgp(previewPayroll.totalOvertimePayIncludingMeals, isAr)}",
                                        "OT: ${String.format(Locale.US, "%.1f", previewPayroll.totalOvertimeHours)}h | Meals: ${previewPayroll.overtimeMealsCount} (${formatEgp(previewPayroll.overtimeMealsAmount, isAr, 0)}) | Total OT: ${formatEgp(previewPayroll.totalOvertimePayIncludingMeals, isAr)}",
                                        isAr
                                    )
                                    else -> t(
                                        "يوم حضور عادي — محسوب على أساس راتب ${formatEgp(salaryProfile.basicSalary, isAr, 0)}",
                                        "Regular Present Day — Calculated on ${formatEgp(salaryProfile.basicSalary, isAr, 0)} Basic",
                                        isAr
                                    )
                                },
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                Text(
                    text = t("اختر حالة اليوم:", "Select Day Status:", isAr),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )

                // Dynamic symbols list from database
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    symbols.chunked(2).forEach { rowSymbols ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            rowSymbols.forEach { sym ->
                                val isSelected = selectedStatus == sym.code
                                val badgeColor = sym.parseColor()
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(
                                            if (isSelected) badgeColor.copy(alpha = 0.2f)
                                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                                        )
                                        .border(
                                            width = if (isSelected) 2.dp else 1.dp,
                                            color = if (isSelected) badgeColor else MaterialTheme.colorScheme.outline.copy(alpha = 0.3f),
                                            shape = RoundedCornerShape(10.dp)
                                        )
                                        .clickable {
                                            val prevCat = AttendanceSymbolItem.resolveCategoryForCode(selectedStatus, symbols)
                                            selectedStatus = sym.code
                                            val cat = sym.resolveCategory()
                                            when {
                                                cat == AttendanceSymbolItem.CAT_NIGHT_SHIFT || sym.code == "O" -> {
                                                    hasNightShift = true
                                                    isOvernightWork = false
                                                    isSaturdayWork = isSatCalendar
                                                    isOfficialHolidayWork = !isSatCalendar && isOfficialHolidayCalendar
                                                    isFridayWork = !isSatCalendar && !isOfficialHolidayCalendar && isFriCalendar
                                                    hasOvertime = isRestOrHoliday || isSatCalendar || isFriCalendar || isOfficialHolidayCalendar
                                                }
                                                cat == AttendanceSymbolItem.CAT_OVERNIGHT || sym.code.equals("Ns", ignoreCase = true) || sym.code == "ON" -> {
                                                    isOvernightWork = true
                                                    hasOvertime = true
                                                    hasNightShift = false
                                                    isSaturdayWork = false
                                                    isFridayWork = false
                                                    isOfficialHolidayWork = false
                                                }
                                                cat == AttendanceSymbolItem.CAT_HALF_DAY || sym.code.equals("HD", ignoreCase = true) -> {
                                                    isOvernightWork = false
                                                    isSaturdayWork = false
                                                    isFridayWork = false
                                                    isOfficialHolidayWork = false
                                                    hasNightShift = false
                                                    hasOvertime = false
                                                    if (prevCat != AttendanceSymbolItem.CAT_HALF_DAY) {
                                                        val startMins = AttendanceRepository.parseTimeMinutes(checkInTime)
                                                            ?: AttendanceRepository.parseTimeMinutes(standardCheckInTime)
                                                            ?: (8 * 60)
                                                        if (checkInTime.isBlank()) {
                                                            checkInTime = AttendanceRepository.formatMinutesAsTime(startMins)
                                                        }
                                                        val dailyTarget = AttendanceRepository.standardDailyWorkingMinutes(salaryProfile.monthlyWorkingHours)
                                                        val suggestedOut = AttendanceRepository.formatMinutesAsTime(startMins + (dailyTarget / 2))
                                                        if (checkOutTime.isBlank() || checkOutTime == standardCheckOutTime) {
                                                            checkOutTime = suggestedOut
                                                        }
                                                        val missed = AttendanceRepository.calculateHalfDayMissedMinutes(
                                                            checkInTime = checkInTime,
                                                            checkOutTime = checkOutTime,
                                                            monthlyWorkingHours = salaryProfile.monthlyWorkingHours
                                                        )
                                                        delayMinutes = if (missed > 0) missed.toString() else "0"
                                                    }
                                                }
                                                cat == AttendanceSymbolItem.CAT_LATE || sym.code.equals("L", ignoreCase = true) -> {
                                                    isOvernightWork = false
                                                    isSaturdayWork = isSatCalendar
                                                    isOfficialHolidayWork = !isSatCalendar && isOfficialHolidayCalendar
                                                    isFridayWork = !isSatCalendar && !isOfficialHolidayCalendar && isFriCalendar
                                                    hasOvertime = isRestOrHoliday || isSatCalendar || isFriCalendar || isOfficialHolidayCalendar
                                                    if (prevCat != AttendanceSymbolItem.CAT_LATE) {
                                                        if (checkInTime.isBlank()) checkInTime = standardCheckInTime
                                                        if (checkOutTime.isBlank()) checkOutTime = standardCheckOutTime
                                                        val computedLate = AttendanceRepository.calculateLateMissedMinutes(
                                                            checkInTime = checkInTime,
                                                            checkOutTime = checkOutTime,
                                                            standardCheckInTime = standardCheckInTime,
                                                            standardCheckOutTime = standardCheckOutTime
                                                        )
                                                        if (delayMinutes.isBlank() || computedLate > 0) {
                                                            delayMinutes = if (computedLate > 0) computedLate.toString() else ""
                                                        }
                                                    }
                                                }
                                                cat in AttendanceSymbolItem.ABSENT_OR_LEAVE_CATEGORIES -> {
                                                    isOvernightWork = false
                                                    isSaturdayWork = false
                                                    isFridayWork = false
                                                    isOfficialHolidayWork = false
                                                    hasNightShift = false
                                                    hasOvertime = false
                                                }
                                                else -> {
                                                    isOvernightWork = false
                                                    isSaturdayWork = isSatCalendar
                                                    isOfficialHolidayWork = !isSatCalendar && isOfficialHolidayCalendar
                                                    isFridayWork = !isSatCalendar && !isOfficialHolidayCalendar && isFriCalendar
                                                    hasOvertime = isRestOrHoliday || isSatCalendar || isFriCalendar || isOfficialHolidayCalendar
                                                }
                                            }
                                        }
                                        .padding(horizontal = 8.dp, vertical = 8.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(
                                            modifier = Modifier
                                                .size(24.dp)
                                                .clip(CircleShape)
                                                .background(badgeColor),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = sym.code,
                                                color = Color.White,
                                                fontSize = if (sym.code.length >= 3) 7.sp else 9.sp,
                                                fontWeight = FontWeight.Black,
                                                maxLines = 1
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = sym.displayTitle(isAr),
                                            fontSize = 11.sp,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                            color = if (isSelected) badgeColor else MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                            if (rowSymbols.size == 1) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }

                // Dedicated Half-Day (HD) Work Window & Auto Deduction Card
                if (isHalfDaySelected) {
                    val hdColor = Color(0xFFEC4899)
                    val workedMins = AttendanceRepository.computeWorkedMinutes(checkInTime, checkOutTime)
                    val dailyTargetMins = AttendanceRepository.standardDailyWorkingMinutes(salaryProfile.monthlyWorkingHours)
                    val missedMins = AttendanceRepository.calculateHalfDayMissedMinutes(
                        checkInTime = checkInTime,
                        checkOutTime = checkOutTime,
                        monthlyWorkingHours = salaryProfile.monthlyWorkingHours,
                        explicitDelayMinutes = delayMinutes.toIntOrNull() ?: 0
                    )
                    val hourlyRate = if (salaryProfile.basicSalary > 0.0) {
                        val wh = if (salaryProfile.monthlyWorkingHours > 0.0) salaryProfile.monthlyWorkingHours else 240.0
                        salaryProfile.basicSalary / wh
                    } else 0.0
                    val hdDeductionEgp = (missedMins / 60.0) * hourlyRate

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(hdColor.copy(alpha = 0.09f))
                            .border(1.5.dp, hdColor.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                            .padding(10.dp)
                            .testTag("half_day_time_section")
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = t("تفاصيل ساعات العمل — نص يوم ($selectedStatus)", "Half-Day Work Hours ($selectedStatus)", isAr),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = hdColor
                            )
                            Text(
                                text = t(
                                    "حدد وقت بداية العمل والانصراف لحساب فرق الساعات وخصمه تلقائياً من المرتب (دوام اليوم = ${String.format(Locale.US, "%.1f", dailyTargetMins / 60.0)} س)",
                                    "Set work start & end time to auto-deduct missed hours (Daily target: ${String.format(Locale.US, "%.1f", dailyTargetMins / 60.0)}h)",
                                    isAr
                                ),
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = checkInTime,
                                    onValueChange = { newVal ->
                                        checkInTime = newVal
                                        val m = AttendanceRepository.calculateHalfDayMissedMinutes(
                                            checkInTime = newVal,
                                            checkOutTime = checkOutTime,
                                            monthlyWorkingHours = salaryProfile.monthlyWorkingHours
                                        )
                                        delayMinutes = m.toString()
                                    },
                                    label = { Text(t("اشتغل من إمتى", "Worked From", isAr), fontSize = 11.sp) },
                                    placeholder = { Text(standardCheckInTime) },
                                    trailingIcon = {
                                        IconButton(
                                            onClick = {
                                                showClockTimePicker(context, checkInTime, standardCheckInTime) { picked ->
                                                    checkInTime = picked
                                                    val m = AttendanceRepository.calculateHalfDayMissedMinutes(
                                                        checkInTime = picked,
                                                        checkOutTime = checkOutTime,
                                                        monthlyWorkingHours = salaryProfile.monthlyWorkingHours
                                                    )
                                                    delayMinutes = m.toString()
                                                }
                                            },
                                            modifier = Modifier.testTag("hd_checkin_picker_btn")
                                        ) {
                                            Icon(Icons.Default.AccessTime, contentDescription = t("اختر وقت البداية", "Pick start time", isAr), tint = hdColor)
                                        }
                                    },
                                    modifier = Modifier.weight(1f).testTag("hd_checkin_input"),
                                    singleLine = true
                                )
                                OutlinedTextField(
                                    value = checkOutTime,
                                    onValueChange = { newVal ->
                                        checkOutTime = newVal
                                        val m = AttendanceRepository.calculateHalfDayMissedMinutes(
                                            checkInTime = checkInTime,
                                            checkOutTime = newVal,
                                            monthlyWorkingHours = salaryProfile.monthlyWorkingHours
                                        )
                                        delayMinutes = m.toString()
                                    },
                                    label = { Text(t("مشي إمتى", "Left At", isAr), fontSize = 11.sp) },
                                    placeholder = { Text("12:00") },
                                    trailingIcon = {
                                        IconButton(
                                            onClick = {
                                                showClockTimePicker(context, checkOutTime, "12:00") { picked ->
                                                    checkOutTime = picked
                                                    val m = AttendanceRepository.calculateHalfDayMissedMinutes(
                                                        checkInTime = checkInTime,
                                                        checkOutTime = picked,
                                                        monthlyWorkingHours = salaryProfile.monthlyWorkingHours
                                                    )
                                                    delayMinutes = m.toString()
                                                }
                                            },
                                            modifier = Modifier.testTag("hd_checkout_picker_btn")
                                        ) {
                                            Icon(Icons.Default.AccessTime, contentDescription = t("اختر وقت الانصراف", "Pick end time", isAr), tint = hdColor)
                                        }
                                    },
                                    modifier = Modifier.weight(1f).testTag("hd_checkout_input"),
                                    singleLine = true
                                )
                            }
                            val workedLabel = if (workedMins != null) {
                                String.format(Locale.US, "%.1f", workedMins / 60.0)
                            } else "--"
                            val missedLabel = String.format(Locale.US, "%.1f", missedMins / 60.0)
                            Text(
                                text = t(
                                    "اشتغل: $workedLabel س | ناقص للخصم: $missedLabel س ($missedMins د)" +
                                        if (hourlyRate > 0.0) " | الخصم: ${formatEgp(hdDeductionEgp, isAr)}" else "",
                                    "Worked: ${workedLabel}h | Missed: ${missedLabel}h (${missedMins}m)" +
                                        if (hourlyRate > 0.0) " | Deduct: ${formatEgp(hdDeductionEgp, isAr)}" else "",
                                    isAr
                                ),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (missedMins > 0) RedCrimson else GreenEmerald
                            )
                            Button(
                                onClick = {
                                    if (exitPermissionReason.isBlank()) {
                                        exitPermissionReason = note.trim().ifBlank { "إذن خروج نصف يوم" }
                                    }
                                    showExitPermissionDialog = true
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary, contentColor = Color.White),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("generate_half_day_exit_permission_btn")
                            ) {
                                Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = t("إنشاء نموذج إذن خروج نصف يوم (SHINSHIN)", "Generate Half-Day Exit Permission", isAr),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                } else if (isLateSelected) {
                    // Dedicated Late (L) Arrival/Departure Time Card with Auto-Calculation
                    val lateColor = Color(0xFFEA580C)
                    val hourlyRate = if (salaryProfile.basicSalary > 0.0) {
                        val wh = if (salaryProfile.monthlyWorkingHours > 0.0) salaryProfile.monthlyWorkingHours else 240.0
                        salaryProfile.basicSalary / wh
                    } else 0.0
                    val activeLateMins = delayMinutes.toIntOrNull()
                        ?: AttendanceRepository.calculateLateMissedMinutes(
                            checkInTime = checkInTime,
                            checkOutTime = checkOutTime,
                            standardCheckInTime = standardCheckInTime,
                            standardCheckOutTime = standardCheckOutTime
                        )
                    val lateDedEgp = (activeLateMins / 60.0) * hourlyRate

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(lateColor.copy(alpha = 0.09f))
                            .border(1.5.dp, lateColor.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                            .padding(10.dp)
                            .testTag("late_time_section")
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = t("تفاصيل وقت الحضور والانصراف — تأخير ($selectedStatus)", "Arrival & Departure Times — Late ($selectedStatus)", isAr),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = lateColor
                            )
                            Text(
                                text = t(
                                    "مواعيد العمل الرسمية: $standardCheckInTime إلى $standardCheckOutTime — يُحسب التأخير والانصراف المبكر تلقائياً",
                                    "Official Schedule: $standardCheckInTime to $standardCheckOutTime — Auto-calculates late/early leave",
                                    isAr
                                ),
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = checkInTime,
                                    onValueChange = { newIn ->
                                        checkInTime = newIn
                                        val mins = AttendanceRepository.calculateLateMissedMinutes(
                                            checkInTime = newIn,
                                            checkOutTime = checkOutTime,
                                            standardCheckInTime = standardCheckInTime,
                                            standardCheckOutTime = standardCheckOutTime
                                        )
                                        delayMinutes = if (mins > 0) mins.toString() else "0"
                                    },
                                    label = { Text(t("جه إمتى", "Arrived At", isAr), fontSize = 11.sp) },
                                    placeholder = { Text(standardCheckInTime) },
                                    trailingIcon = {
                                        IconButton(
                                            onClick = {
                                                showClockTimePicker(context, checkInTime, standardCheckInTime) { picked ->
                                                    checkInTime = picked
                                                    val mins = AttendanceRepository.calculateLateMissedMinutes(
                                                        checkInTime = picked,
                                                        checkOutTime = checkOutTime,
                                                        standardCheckInTime = standardCheckInTime,
                                                        standardCheckOutTime = standardCheckOutTime
                                                    )
                                                    delayMinutes = if (mins > 0) mins.toString() else "0"
                                                }
                                            },
                                            modifier = Modifier.testTag("late_checkin_picker_btn")
                                        ) {
                                            Icon(Icons.Default.AccessTime, contentDescription = t("اختر وقت الحضور", "Pick arrival time", isAr), tint = lateColor)
                                        }
                                    },
                                    modifier = Modifier.weight(1f).testTag("late_checkin_input"),
                                    singleLine = true
                                )
                                OutlinedTextField(
                                    value = checkOutTime,
                                    onValueChange = { newOut ->
                                        checkOutTime = newOut
                                        val mins = AttendanceRepository.calculateLateMissedMinutes(
                                            checkInTime = checkInTime,
                                            checkOutTime = newOut,
                                            standardCheckInTime = standardCheckInTime,
                                            standardCheckOutTime = standardCheckOutTime
                                        )
                                        delayMinutes = if (mins > 0) mins.toString() else "0"
                                        val newMins = AttendanceRepository.parseTimeMinutes(newOut)
                                        val stdOut = AttendanceRepository.parseTimeMinutes(standardCheckOutTime)
                                        if (newMins != null && stdOut != null && newMins > stdOut && !isOvernightWork) {
                                            hasNightShift = true
                                        }
                                    },
                                    label = { Text(t("مشي إمتى", "Left At", isAr), fontSize = 11.sp) },
                                    placeholder = { Text(standardCheckOutTime) },
                                    trailingIcon = {
                                        IconButton(
                                            onClick = {
                                                showClockTimePicker(context, checkOutTime, standardCheckOutTime) { picked ->
                                                    checkOutTime = picked
                                                    val mins = AttendanceRepository.calculateLateMissedMinutes(
                                                        checkInTime = checkInTime,
                                                        checkOutTime = picked,
                                                        standardCheckInTime = standardCheckInTime,
                                                        standardCheckOutTime = standardCheckOutTime
                                                    )
                                                    delayMinutes = if (mins > 0) mins.toString() else "0"
                                                    val newMins = AttendanceRepository.parseTimeMinutes(picked)
                                                    val stdOut = AttendanceRepository.parseTimeMinutes(standardCheckOutTime)
                                                    if (newMins != null && stdOut != null && newMins > stdOut && !isOvernightWork) {
                                                        hasNightShift = true
                                                    }
                                                }
                                            },
                                            modifier = Modifier.testTag("late_checkout_picker_btn")
                                        ) {
                                            Icon(Icons.Default.AccessTime, contentDescription = t("اختر وقت الانصراف", "Pick departure time", isAr), tint = lateColor)
                                        }
                                    },
                                    modifier = Modifier.weight(1f).testTag("late_checkout_input"),
                                    singleLine = true
                                )
                            }
                            OutlinedTextField(
                                value = delayMinutes,
                                onValueChange = { delayMinutes = it },
                                label = { Text(t("إجمالي دقائق التأخير للخصم", "Total Late/Early Minutes to Deduct", isAr), fontSize = 11.sp) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.fillMaxWidth().testTag("late_delay_minutes_input"),
                                singleLine = true
                            )
                            Text(
                                text = t(
                                    "إجمالي التأخير: $activeLateMins د (${String.format(Locale.US, "%.2f", activeLateMins / 60.0)} س)" +
                                        if (hourlyRate > 0.0) " | الخصم التلقائي من المرتب: ${formatEgp(lateDedEgp, isAr)}" else "",
                                    "Total Delay: ${activeLateMins}m (${String.format(Locale.US, "%.2f", activeLateMins / 60.0)}h)" +
                                        if (hourlyRate > 0.0) " | Auto Deduct: ${formatEgp(lateDedEgp, isAr)}" else "",
                                    isAr
                                ),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (activeLateMins > 0) RedCrimson else GreenEmerald
                            )
                        }
                    }
                } else {
                    // Times Section for normal statuses
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = checkInTime,
                            onValueChange = { checkInTime = it },
                            label = { Text(t("الحضور", "Check-in", isAr), fontSize = 12.sp) },
                            placeholder = { Text(standardCheckInTime) },
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = checkOutTime,
                            onValueChange = {
                                checkOutTime = it
                                val newMins = AttendanceRepository.parseTimeMinutes(it)
                                val stdMins = AttendanceRepository.parseTimeMinutes(standardCheckOutTime)
                                if (newMins != null && stdMins != null && newMins > stdMins && !isOvernightWork) {
                                    hasNightShift = true
                                }
                            },
                            label = { Text(t("الانصراف", "Check-out", isAr), fontSize = 12.sp) },
                            placeholder = { Text(standardCheckOutTime) },
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                    }
                }

                // Special Shifts & Overtime Toggles with Anti-Duplication Rules
                Text(
                    text = t("خيارات السهر والبيات والإضافي:", "Shift & Overtime Options:", isAr),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )

                // Automatic Overtime Detection Banner for Saturday / Friday / Official Holiday
                if (isSatCalendar || isOfficialHolidayCalendar || isFriCalendar) {
                    val autoBannerColor = if (isSatCalendar) Color(0xFF0D9488) else NavyPrimary
                    val autoBannerTitle = when {
                        isSatCalendar -> t(
                            "يوم سبت — يُحسب إضافي تلقائياً عند الحضور (1)",
                            "Saturday — Auto Overtime on Present (1)",
                            isAr
                        )
                        isOfficialHolidayCalendar -> t(
                            "إجازة رسمية — يُحسب إضافي تلقائياً عند الحضور (1)",
                            "Official Holiday — Auto Overtime on Present (1)",
                            isAr
                        )
                        else -> t(
                            "يوم جمعة — يُحسب إضافي تلقائياً عند الحضور (1)",
                            "Friday — Auto Overtime on Present (1)",
                            isAr
                        )
                    }
                    val autoBannerSub = when {
                        isOvernightWork -> t(
                            "تم اختيار البيات (Ns): 25.5 ساعة بدون وجبة",
                            "Overnight (Ns) selected: 25.5h with 0 meal",
                            isAr
                        )
                        !isAttended -> t(
                            "اختر (1) حضور عادي لاحتساب الإضافي تلقائياً",
                            "Select (1) Present to apply automatic overtime",
                            isAr
                        )
                        isSatCalendar -> t(
                            "16 ساعة + وجبة 85 ج.م (أو 22 ساعة عند تفعيل السهرة)",
                            "16h + 85 EGP Meal (or 22h with Night Shift checked)",
                            isAr
                        )
                        else -> t(
                            "يُطبق معامل الإضافي المحدد في إعدادات المرتب تلقائياً",
                            "Applies configured overtime rules automatically",
                            isAr
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(autoBannerColor.copy(alpha = 0.08f))
                            .border(1.dp, autoBannerColor.copy(alpha = 0.3f), RoundedCornerShape(12.dp))
                            .padding(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Info,
                                contentDescription = null,
                                tint = autoBannerColor,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = autoBannerTitle,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = autoBannerColor
                                )
                                Text(
                                    text = autoBannerSub,
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                // 1. Night Shift Toggle (3 hours + 1 meal OR combines with Saturday to become 22h + 1 meal)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(PurpleAccent.copy(alpha = 0.08f))
                        .border(1.dp, PurpleAccent.copy(alpha = 0.3f), RoundedCornerShape(12.dp))
                        .clickable {
                            if (!isOvernightWork) hasNightShift = !hasNightShift
                        }
                        .padding(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = hasNightShift && !isOvernightWork,
                            enabled = !isOvernightWork,
                            onCheckedChange = { if (!isOvernightWork) hasNightShift = it },
                            colors = CheckboxDefaults.colors(checkedColor = PurpleAccent)
                        )
                        Column {
                            Text(
                                text = if ((isSatCalendar && isAttended) || isSaturdayWork) {
                                    t("دمج سهرة مع عمل السبت (يصبح الإجمالي 22 ساعة + وجبة واحدة)", "Combine Night Shift with Saturday (22h total + 1 meal)", isAr)
                                } else {
                                    t("احتساب سهرة (O) - 3 ساعات (1.70+1.35+1.35) + وجبة 85 ج.م", "Night Shift (O) - 3h (4.40x) + 85 EGP Meal", isAr)
                                },
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = PurpleAccent
                            )
                            if (isOvernightWork) {
                                Text(
                                    text = t("البيات يمنع تكرار السهرة والوجبة", "Disabled while Overnight (Ns) is selected", isAr),
                                    fontSize = 10.sp,
                                    color = RedCrimson
                                )
                            }
                        }
                    }
                }

                // 2. Overnight Work Toggle (Ns: 25.5h + ZERO meal)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF7C3AED).copy(alpha = 0.08f))
                        .border(1.dp, Color(0xFF7C3AED).copy(alpha = 0.3f), RoundedCornerShape(12.dp))
                        .clickable {
                            val next = !isOvernightWork
                            isOvernightWork = next
                            if (next) {
                                hasNightShift = false
                                isSaturdayWork = false
                                isFridayWork = false
                                isOfficialHolidayWork = false
                                hasOvertime = true
                            } else {
                                isSaturdayWork = isSatCalendar && isAttended
                                isOfficialHolidayWork = !isSatCalendar && isOfficialHolidayCalendar && isAttended
                                isFridayWork = !isSatCalendar && !isOfficialHolidayCalendar && isFriCalendar && isAttended
                                hasOvertime = (isRestOrHoliday || isSatCalendar || isFriCalendar || isOfficialHolidayCalendar) && isAttended
                            }
                        }
                        .padding(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = isOvernightWork,
                            onCheckedChange = { next ->
                                isOvernightWork = next
                                if (next) {
                                    hasNightShift = false
                                    isSaturdayWork = false
                                    isFridayWork = false
                                    isOfficialHolidayWork = false
                                    hasOvertime = true
                                } else {
                                    isSaturdayWork = isSatCalendar && isAttended
                                    isOfficialHolidayWork = !isSatCalendar && isOfficialHolidayCalendar && isAttended
                                    isFridayWork = !isSatCalendar && !isOfficialHolidayCalendar && isFriCalendar && isAttended
                                    hasOvertime = (isRestOrHoliday || isSatCalendar || isFriCalendar || isOfficialHolidayCalendar) && isAttended
                                }
                            },
                            colors = CheckboxDefaults.colors(checkedColor = Color(0xFF7C3AED))
                        )
                        Column {
                            Text(
                                text = t("بيات (Ns) - 25.5 ساعة إضافية (بدون وجبة)", "Overnight Work (Ns) - 25.5h (NO Meal)", isAr),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF7C3AED)
                            )
                            Text(
                                text = t("يُلغي أي وجبة إضافي أو سهرة لنفس اليوم منعاً للتكرار", "Zero meal allowance per policy", isAr),
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Manual Overtime Hours (only for normal attended weekdays without Sat/Fri/Holiday/Ns)
                if (!isOvernightWork && !isSatCalendar && !isFriCalendar && !isOfficialHolidayCalendar && isAttended) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(AmberWarning.copy(alpha = 0.08f))
                            .border(1.dp, AmberWarning.copy(alpha = 0.3f), RoundedCornerShape(12.dp))
                            .padding(8.dp)
                    ) {
                        Column {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { hasOvertime = !hasOvertime }
                            ) {
                                Checkbox(
                                    checked = hasOvertime,
                                    onCheckedChange = { hasOvertime = it },
                                    colors = CheckboxDefaults.colors(checkedColor = AmberWarning)
                                )
                                Text(
                                    text = t("ساعات إضافي عادية أخرى", "Extra Manual Overtime Hours", isAr),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = AmberWarning
                                )
                            }
                            if (hasOvertime) {
                                OutlinedTextField(
                                    value = overtimeHours,
                                    onValueChange = { overtimeHours = it },
                                    label = { Text(t("عدد الساعات الإضافية", "Overtime Hours", isAr), fontSize = 11.sp) },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    modifier = Modifier.fillMaxWidth(),
                                    singleLine = true
                                )
                            }
                        }
                    }
                }

                // Notes
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text(t("ملاحظات", "Notes", isAr)) },
                    modifier = Modifier.fillMaxWidth(),
                    maxLines = 2
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val otHoursVal = if (hasOvertime && !isOvernightWork && !isSaturdayWork) (overtimeHours.toDoubleOrNull() ?: 0.0) else 0.0
                    val nightHoursVal = if (hasNightShift && !isOvernightWork) (nightShiftHours.toDoubleOrNull() ?: salaryProfile.nightShiftHours.toDouble()) else 0.0
                    val resolvedCat = AttendanceSymbolItem.resolveCategoryForCode(selectedStatus, symbols)
                    val isLateCat = resolvedCat == AttendanceSymbolItem.CAT_LATE || selectedStatus.equals("L", ignoreCase = true)
                    val isHalfDayCat = resolvedCat == AttendanceSymbolItem.CAT_HALF_DAY || selectedStatus.equals("HD", ignoreCase = true)
                    val delayMinsVal = when {
                        isHalfDayCat -> AttendanceRepository.calculateHalfDayMissedMinutes(
                            checkInTime = checkInTime.trim(),
                            checkOutTime = checkOutTime.trim(),
                            monthlyWorkingHours = salaryProfile.monthlyWorkingHours,
                            explicitDelayMinutes = delayMinutes.toIntOrNull() ?: 0
                        )
                        isLateCat -> (delayMinutes.toIntOrNull() ?: AttendanceRepository.calculateLateMissedMinutes(
                            checkInTime = checkInTime.trim(),
                            checkOutTime = checkOutTime.trim(),
                            standardCheckInTime = standardCheckInTime,
                            standardCheckOutTime = standardCheckOutTime
                        ))
                        else -> 0
                    }

                    val record = AttendanceRecord(
                        id = currentRecord?.id ?: 0L,
                        employeeId = employee.id,
                        date = date,
                        status = selectedStatus,
                        checkInTime = checkInTime.trim(),
                        checkOutTime = checkOutTime.trim(),
                        isHoliday = isRestOrHoliday,
                        hasOvertime = hasOvertime || isOvernightWork || isSaturdayWork || isFridayWork || isOfficialHolidayWork,
                        overtimeHours = otHoursVal,
                        overtimeDaysCount = if (hasOvertime || isOvernightWork || isSaturdayWork || isFridayWork || isOfficialHolidayWork) 1 else 0,
                        hasNightShift = hasNightShift && !isOvernightWork,
                        nightShiftHours = nightHoursVal,
                        nightShiftDaysCount = if (hasNightShift && !isOvernightWork) 1 else 0,
                        isOvernightWork = isOvernightWork,
                        isSaturdayWork = isSaturdayWork,
                        isFridayWork = isFridayWork,
                        isOfficialHolidayWork = isOfficialHolidayWork,
                        delayMinutes = delayMinsVal,
                        note = note.trim(),
                        updatedAt = System.currentTimeMillis()
                    )
                    onSave(record)
                },
                colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.testTag("save_day_attendance_btn")
            ) {
                Text(t("حفظ التغييرات", "Save", isAr))
            }
        },
        dismissButton = {
            Row {
                if (currentRecord != null) {
                    TextButton(
                        onClick = onDelete,
                        colors = ButtonDefaults.textButtonColors(contentColor = RedCrimson)
                    ) {
                        Text(t("مسح السجل", "Delete", isAr))
                    }
                }
                OutlinedButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(t("إلغاء", "Cancel", isAr))
                }
            }
        }
    )

    if (showExitPermissionDialog) {
        ShinshinExitPermissionDialog(
            initialData = ShinshinExitPermissionData(
                employeeCode = employee.code,
                employeeName = employee.name,
                jobTitle = employee.jobTitle,
                department = employee.department,
                section = employee.section,
                date = date,
                timeFrom = checkOutTime.trim().ifBlank { "12:00" },
                timeTo = standardCheckOutTime,
                reason = exitPermissionReason.ifBlank { note.trim().ifBlank { "إذن خروج نصف يوم" } }
            ),
            isAr = isAr,
            onUpdateExitTimesAndReason = { updatedFrom, updatedReason ->
                checkOutTime = updatedFrom
                exitPermissionReason = updatedReason
                val m = AttendanceRepository.calculateHalfDayMissedMinutes(
                    checkInTime = checkInTime,
                    checkOutTime = updatedFrom,
                    monthlyWorkingHours = salaryProfile.monthlyWorkingHours
                )
                delayMinutes = m.toString()
            },
            onDismiss = { showExitPermissionDialog = false }
        )
    }
}
