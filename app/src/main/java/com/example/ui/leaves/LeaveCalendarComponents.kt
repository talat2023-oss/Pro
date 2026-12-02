package com.example.ui.leaves

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.cloud.CloudLeaveRequest
import com.example.data.leaves.LeaveCalculator
import com.example.data.leaves.LeaveImageHelper
import com.example.data.model.AttendanceSymbolItem
import com.example.data.model.Employee
import com.example.data.model.Holiday
import com.example.data.model.LocalLeaveRecordEntity
import com.example.ui.components.ConfirmDeleteDialog
import com.example.ui.components.EmployeeAvatar
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.BlueInfo
import com.example.ui.theme.GreenEmerald
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.RedCrimson
import com.example.ui.theme.TealAccent
import com.example.ui.theme.t
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

private val ARABIC_MONTH_NAMES = listOf(
    "يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو",
    "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر"
)
private val ENGLISH_MONTH_NAMES = listOf(
    "January", "February", "March", "April", "May", "June",
    "July", "August", "September", "October", "November", "December"
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EmployeeLeaveMonthCalendar(
    displayedMonth: String,
    onMonthChanged: (String) -> Unit,
    selectedDates: Set<String>,
    onSelectedDatesChanged: (Set<String>) -> Unit,
    existingLeaves: List<LocalLeaveRecordEntity>,
    holidays: List<Holiday>,
    weeklyRestDays: Set<Int>,
    todayDate: String,
    isAr: Boolean,
    onBlockedDayTapped: (dateStr: String, existing: LocalLeaveRecordEntity) -> Unit,
    modifier: Modifier = Modifier,
    symbols: List<AttendanceSymbolItem> = AttendanceSymbolItem.DEFAULT_SYMBOLS
) {
    var rangeMode by remember { mutableStateOf(false) }
    var rangeAnchor by remember { mutableStateOf<String?>(null) }

    val parts = displayedMonth.split("-")
    val year = parts.getOrNull(0)?.toIntOrNull() ?: 2026
    val monthInt = parts.getOrNull(1)?.toIntOrNull()?.coerceIn(1, 12) ?: 11

    val cal = remember(year, monthInt) {
        Calendar.getInstance(Locale.US).apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, monthInt - 1)
            set(Calendar.DAY_OF_MONTH, 1)
        }
    }
    val daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
    val firstDayOfWeek = cal.get(Calendar.DAY_OF_WEEK) // 1=Sun .. 7=Sat
    val emptyLeadingDays = firstDayOfWeek - 1

    // Map active PENDING & APPROVED leave days in this displayed month for fast visual lookup
    val activeLeaveByDate = remember(existingLeaves, displayedMonth) {
        val map = mutableMapOf<String, LocalLeaveRecordEntity>()
        existingLeaves
            .filter { it.status == LeaveCalculator.STATUS_APPROVED || it.status == LeaveCalculator.STATUS_PENDING }
            .forEach { leave ->
                LeaveCalculator.expandDateRange(leave.startDate, leave.endDate.ifBlank { leave.startDate })
                    .forEach { d ->
                        if (d.startsWith(displayedMonth)) {
                            map[d] = leave
                        }
                    }
            }
        map
    }

    val holidayDates = remember(holidays) {
        holidays
            .filter { it.isConfirmed() }
            .flatMap { LeaveCalculator.expandDateRange(it.date, it.effectiveEndDate()) }
            .toSet()
    }
    val monthTitle = remember(year, monthInt, isAr) {
        val mName = if (isAr) ARABIC_MONTH_NAMES.getOrElse(monthInt - 1) { "" }
        else ENGLISH_MONTH_NAMES.getOrElse(monthInt - 1) { "" }
        "$mName $year"
    }

    fun shiftMonth(delta: Int) {
        val sdf = SimpleDateFormat("yyyy-MM", Locale.US)
        val c = Calendar.getInstance(Locale.US).apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, monthInt - 1)
            set(Calendar.DAY_OF_MONTH, 1)
            add(Calendar.MONTH, delta)
        }
        onMonthChanged(sdf.format(c.time))
    }

    val tomorrowStr = remember(todayDate) {
        try {
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }
            val dt = sdf.parse(todayDate)
            if (dt != null) {
                Calendar.getInstance(Locale.US).apply {
                    time = dt
                    add(Calendar.DAY_OF_MONTH, 1)
                }.let { sdf.format(it.time) }
            } else todayDate
        } catch (_: Exception) {
            todayDate
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Selection Mode Toggle + Quick Actions
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = !rangeMode,
                onClick = {
                    rangeMode = false
                    rangeAnchor = null
                },
                label = {
                    Text(
                        t("اضغط على الأيام المطلوبة", "Tap Individual Days", isAr),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = TealAccent,
                    selectedLabelColor = Color.White
                ),
                modifier = Modifier.weight(1f).testTag("leave_calendar_mode_multi")
            )
            FilterChip(
                selected = rangeMode,
                onClick = {
                    rangeMode = true
                    rangeAnchor = selectedDates.minOrNull()
                },
                label = {
                    Text(
                        t("فترة متصلة (من → إلى)", "Date Range (From → To)", isAr),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = NavyPrimary,
                    selectedLabelColor = Color.White
                ),
                modifier = Modifier.weight(1f).testTag("leave_calendar_mode_range")
            )
        }

        // Month Header Navigator
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(NavyPrimary.copy(alpha = 0.08f))
                .padding(horizontal = 4.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = { shiftMonth(-1) },
                modifier = Modifier.size(48.dp).testTag("leave_calendar_prev_month")
            ) {
                Icon(Icons.Default.ChevronRight, contentDescription = t("الشهر السابق", "Previous Month", isAr), tint = NavyPrimary)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = monthTitle,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Black,
                    color = NavyPrimary
                )
                Text(
                    text = if (rangeMode) {
                        if (rangeAnchor == null) t("اضغط يوم البداية ثم يوم النهاية", "Tap start day then end day", isAr)
                        else t("البداية: $rangeAnchor — اضغط يوم النهاية", "Start: $rangeAnchor — tap end day", isAr)
                    } else {
                        t("اضغط مباشرة على أي يوم أو أيام في الشهر", "Tap any day(s) in the month to select", isAr)
                    },
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(
                onClick = { shiftMonth(1) },
                modifier = Modifier.size(48.dp).testTag("leave_calendar_next_month")
            ) {
                Icon(Icons.Default.ChevronLeft, contentDescription = t("الشهر التالي", "Next Month", isAr), tint = NavyPrimary)
            }
        }

        // Day-of-Week Header
        val dayHeaders = if (isAr) {
            listOf("أحد", "إثنين", "ثلاثاء", "أربعاء", "خميس", "جمعة", "سبت")
        } else {
            listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            dayHeaders.forEachIndexed { idx, label ->
                Text(
                    text = label,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (idx >= 5) RedCrimson else MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Full Month Grid
        val totalCells = emptyLeadingDays + daysInMonth
        val totalRows = (totalCells + 6) / 7
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            for (row in 0 until totalRows) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    for (col in 0 until 7) {
                        val cellIndex = row * 7 + col
                        val dayNum = cellIndex - emptyLeadingDays + 1
                        if (dayNum in 1..daysInMonth) {
                            val dateStr = String.format(Locale.US, "%s-%02d", displayedMonth, dayNum)
                            val dayCal = Calendar.getInstance(Locale.US).apply { set(year, monthInt - 1, dayNum) }
                            val dow = dayCal.get(Calendar.DAY_OF_WEEK)
                            val isRest = weeklyRestDays.contains(dow) || holidayDates.contains(dateStr)
                            val existingLeave = activeLeaveByDate[dateStr]
                            val isSelected = selectedDates.contains(dateStr)
                            val isToday = dateStr == todayDate

                            val cellBg = when {
                                isSelected -> NavyPrimary
                                existingLeave?.status == LeaveCalculator.STATUS_APPROVED -> GreenEmerald.copy(alpha = 0.16f)
                                existingLeave?.status == LeaveCalculator.STATUS_PENDING -> AmberWarning.copy(alpha = 0.18f)
                                isRest -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                                else -> MaterialTheme.colorScheme.surface
                            }
                            val borderColor = when {
                                isSelected -> TealAccent
                                existingLeave?.status == LeaveCalculator.STATUS_APPROVED -> GreenEmerald
                                existingLeave?.status == LeaveCalculator.STATUS_PENDING -> AmberWarning
                                isToday -> TealAccent
                                else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.28f)
                            }
                            val textColor = when {
                                isSelected -> Color.White
                                existingLeave?.status == LeaveCalculator.STATUS_APPROVED -> GreenEmerald
                                existingLeave?.status == LeaveCalculator.STATUS_PENDING -> AmberWarning
                                dow == Calendar.FRIDAY || dow == Calendar.SATURDAY -> RedCrimson
                                else -> MaterialTheme.colorScheme.onSurface
                            }

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(cellBg)
                                    .border(
                                        width = if (isSelected || isToday) 1.6.dp else 1.dp,
                                        color = borderColor,
                                        shape = RoundedCornerShape(10.dp)
                                    )
                                    .clickable {
                                        if (existingLeave != null) {
                                            onBlockedDayTapped(dateStr, existingLeave)
                                            return@clickable
                                        }
                                        if (rangeMode) {
                                            val anchor = rangeAnchor
                                            if (anchor == null || dateStr < anchor) {
                                                rangeAnchor = dateStr
                                                onSelectedDatesChanged(setOf(dateStr))
                                            } else if (dateStr == anchor) {
                                                rangeAnchor = null
                                                onSelectedDatesChanged(setOf(dateStr))
                                            } else {
                                                val range = LeaveCalculator.expandDateRange(anchor, dateStr)
                                                    .filterNot { d -> activeLeaveByDate.containsKey(d) }
                                                    .toSet()
                                                onSelectedDatesChanged(range)
                                                rangeAnchor = null
                                            }
                                        } else {
                                            rangeAnchor = null
                                            val next = selectedDates.toMutableSet()
                                            if (next.contains(dateStr)) next.remove(dateStr) else next.add(dateStr)
                                            onSelectedDatesChanged(next)
                                        }
                                    }
                                    .padding(vertical = 4.dp, horizontal = 2.dp)
                                    .testTag("emp_leave_cal_day_$dateStr"),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Text(
                                        text = dayNum.toString(),
                                        fontSize = 13.sp,
                                        fontWeight = if (isSelected || isToday) FontWeight.Black else FontWeight.Bold,
                                        color = textColor
                                    )
                                    when {
                                        isSelected -> {
                                            Icon(
                                                imageVector = Icons.Default.Check,
                                                contentDescription = null,
                                                tint = Color(0xFF5EEAD4),
                                                modifier = Modifier.size(11.dp)
                                            )
                                        }
                                        existingLeave?.status == LeaveCalculator.STATUS_APPROVED -> {
                                            val resolvedSymbol = LeaveCalculator.resolveAttendanceStatusForLeaveType(existingLeave.leaveType, symbols)
                                            val badge = when {
                                                resolvedSymbol != null -> resolvedSymbol
                                                existingLeave.leaveType == LeaveCalculator.TYPE_OTHER -> t("أخرى", "Other", isAr)
                                                else -> "✓"
                                            }
                                            val matchedSym = resolvedSymbol?.let { code ->
                                                symbols.firstOrNull { it.code.equals(code, ignoreCase = true) }
                                            }
                                            val badgeColor = matchedSym?.parseColor()
                                                ?: if (existingLeave.leaveType == LeaveCalculator.TYPE_OTHER) BlueInfo else GreenEmerald
                                            Box(
                                                modifier = Modifier
                                                    .padding(top = 1.dp)
                                                    .clip(RoundedCornerShape(5.dp))
                                                    .background(badgeColor.copy(alpha = 0.2f))
                                                    .padding(horizontal = 4.dp, vertical = 1.dp)
                                            ) {
                                                Text(
                                                    text = badge,
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.Black,
                                                    color = badgeColor,
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                        existingLeave?.status == LeaveCalculator.STATUS_PENDING -> {
                                            Text("⏳", fontSize = 9.sp)
                                        }
                                        isToday -> {
                                            Box(
                                                modifier = Modifier
                                                    .size(5.dp)
                                                    .clip(CircleShape)
                                                    .background(TealAccent)
                                            )
                                        }
                                    }
                                }
                            }
                        } else {
                            Spacer(modifier = Modifier.weight(1f).heightIn(min = 48.dp))
                        }
                    }
                }
            }
        }

        // Quick Day Chips & Legend
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            FilterChip(
                selected = selectedDates == setOf(todayDate),
                onClick = {
                    val existing = existingLeaves.firstOrNull {
                        (it.status == LeaveCalculator.STATUS_PENDING || it.status == LeaveCalculator.STATUS_APPROVED) &&
                            todayDate >= it.startDate && todayDate <= it.endDate.ifBlank { it.startDate }
                    }
                    if (existing != null) {
                        onBlockedDayTapped(todayDate, existing)
                    } else {
                        onMonthChanged(todayDate.take(7))
                        onSelectedDatesChanged(setOf(todayDate))
                        rangeAnchor = null
                    }
                },
                label = { Text(t("اليوم", "Today", isAr), fontSize = 11.sp) }
            )
            FilterChip(
                selected = selectedDates == setOf(tomorrowStr),
                onClick = {
                    val existing = existingLeaves.firstOrNull {
                        (it.status == LeaveCalculator.STATUS_PENDING || it.status == LeaveCalculator.STATUS_APPROVED) &&
                            tomorrowStr >= it.startDate && tomorrowStr <= it.endDate.ifBlank { it.startDate }
                    }
                    if (existing != null) {
                        onBlockedDayTapped(tomorrowStr, existing)
                    } else {
                        onMonthChanged(tomorrowStr.take(7))
                        onSelectedDatesChanged(setOf(tomorrowStr))
                        rangeAnchor = null
                    }
                },
                label = { Text(t("غداً", "Tomorrow", isAr), fontSize = 11.sp) }
            )
            if (selectedDates.isNotEmpty()) {
                FilterChip(
                    selected = false,
                    onClick = {
                        onSelectedDatesChanged(emptySet())
                        rangeAnchor = null
                    },
                    label = { Text(t("مسح التحديد (${selectedDates.size})", "Clear (${selectedDates.size})", isAr), fontSize = 11.sp, color = RedCrimson) }
                )
            }
        }

        // Selected Dates Summary Banner
        val grouped = remember(selectedDates) { LeaveCalculator.groupConsecutiveDates(selectedDates) }
        if (grouped.isNotEmpty()) {
            val summaryText = grouped.joinToString(" • ") { (s, e) ->
                if (s == e) s else "$s → $e"
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(TealAccent.copy(alpha = 0.12f))
                    .border(1.dp, TealAccent.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 10.dp, vertical = 8.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = t(
                            "الأيام المحددة: ${selectedDates.size} يوم (${grouped.size} طلب)",
                            "Selected: ${selectedDates.size} day(s) (${grouped.size} request(s))",
                            isAr
                        ),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Black,
                        color = TealAccent
                    )
                    Text(
                        text = summaryText,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        // Tiny Calendar Legend
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CalendarLegendDot(NavyPrimary, t("محدد", "Selected", isAr))
            CalendarLegendDot(GreenEmerald, t("معتمد", "Approved", isAr))
            CalendarLegendDot(AmberWarning, t("قيد المراجعة", "Pending", isAr))
        }
    }
}

@Composable
private fun CalendarLegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = Modifier.size(9.dp).clip(CircleShape).background(color))
        Spacer(modifier = Modifier.width(4.dp))
        Text(text = label, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdminLeaveMonthCalendar(
    displayedMonth: String,
    onMonthChanged: (String) -> Unit,
    employees: List<Employee>,
    selectedEmployeeCode: String?,
    onSelectEmployeeCode: (String?) -> Unit,
    leaves: List<LocalLeaveRecordEntity>,
    holidays: List<Holiday>,
    weeklyRestDays: Set<Int>,
    todayDate: String,
    symbols: List<AttendanceSymbolItem>,
    isAr: Boolean,
    onDayTapped: (dateStr: String, dayLeaves: List<LocalLeaveRecordEntity>) -> Unit,
    modifier: Modifier = Modifier
) {
    val parts = displayedMonth.split("-")
    val year = parts.getOrNull(0)?.toIntOrNull() ?: 2026
    val monthInt = parts.getOrNull(1)?.toIntOrNull()?.coerceIn(1, 12) ?: 11

    val cal = remember(year, monthInt) {
        Calendar.getInstance(Locale.US).apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, monthInt - 1)
            set(Calendar.DAY_OF_MONTH, 1)
        }
    }
    val daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
    val emptyLeadingDays = cal.get(Calendar.DAY_OF_WEEK) - 1
    val holidayDates = remember(holidays) {
        holidays
            .filter { it.isConfirmed() }
            .flatMap { LeaveCalculator.expandDateRange(it.date, it.effectiveEndDate()) }
            .toSet()
    }
    val monthTitle = remember(year, monthInt, isAr) {
        val mName = if (isAr) ARABIC_MONTH_NAMES.getOrElse(monthInt - 1) { "" }
        else ENGLISH_MONTH_NAMES.getOrElse(monthInt - 1) { "" }
        "$mName $year"
    }

    val normalizedFilter = selectedEmployeeCode?.takeIf { it.isNotBlank() }?.let { LeaveCalculator.normalizeCode(it) }
    val leavesByDate = remember(leaves, displayedMonth, normalizedFilter) {
        val map = mutableMapOf<String, MutableList<LocalLeaveRecordEntity>>()
        leaves
            .filter {
                (it.status == LeaveCalculator.STATUS_APPROVED || it.status == LeaveCalculator.STATUS_PENDING) &&
                    (normalizedFilter == null || LeaveCalculator.normalizeCode(it.employeeCode) == normalizedFilter)
            }
            .forEach { leave ->
                LeaveCalculator.expandDateRange(leave.startDate, leave.endDate.ifBlank { leave.startDate })
                    .forEach { d ->
                        if (d.startsWith(displayedMonth)) {
                            map.getOrPut(d) { mutableListOf() }.add(leave)
                        }
                    }
            }
        map
    }

    fun shiftMonth(delta: Int) {
        val sdf = SimpleDateFormat("yyyy-MM", Locale.US)
        val c = Calendar.getInstance(Locale.US).apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, monthInt - 1)
            set(Calendar.DAY_OF_MONTH, 1)
            add(Calendar.MONTH, delta)
        }
        onMonthChanged(sdf.format(c.time))
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        val selectedEmp = remember(employees, normalizedFilter) {
            if (normalizedFilter == null) null
            else employees.find { LeaveCalculator.normalizeCode(it.code) == normalizedFilter }
        }
        BalanceEmployeePickerCard(
            employees = employees,
            selectedEmployee = selectedEmp,
            onSelectEmployee = { emp -> onSelectEmployeeCode(LeaveCalculator.normalizeCode(emp.code)) },
            allowAllOption = true,
            onSelectAll = { onSelectEmployeeCode(null) },
            isAr = isAr,
            testTag = "admin_leave_cal_emp_picker_btn"
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(NavyPrimary.copy(alpha = 0.08f))
                .padding(horizontal = 4.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = { shiftMonth(-1) },
                modifier = Modifier.size(48.dp).testTag("admin_leave_calendar_prev_month")
            ) {
                Icon(Icons.Default.ChevronRight, contentDescription = t("الشهر السابق", "Previous Month", isAr), tint = NavyPrimary)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(monthTitle, fontSize = 15.sp, fontWeight = FontWeight.Black, color = NavyPrimary)
                Text(
                    text = t("تظهر أيام الإجازات المعتمدة برمز الإجازة", "Approved leaves show with leave symbol", isAr),
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(
                onClick = { shiftMonth(1) },
                modifier = Modifier.size(48.dp).testTag("admin_leave_calendar_next_month")
            ) {
                Icon(Icons.Default.ChevronLeft, contentDescription = t("الشهر التالي", "Next Month", isAr), tint = NavyPrimary)
            }
        }

        val dayHeaders = if (isAr) {
            listOf("أحد", "إثنين", "ثلاثاء", "أربعاء", "خميس", "جمعة", "سبت")
        } else {
            listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            dayHeaders.forEachIndexed { idx, label ->
                Text(
                    text = label,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (idx >= 5) RedCrimson else MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        val totalCells = emptyLeadingDays + daysInMonth
        val totalRows = (totalCells + 6) / 7
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            for (row in 0 until totalRows) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    for (col in 0 until 7) {
                        val cellIndex = row * 7 + col
                        val dayNum = cellIndex - emptyLeadingDays + 1
                        if (dayNum in 1..daysInMonth) {
                            val dateStr = String.format(Locale.US, "%s-%02d", displayedMonth, dayNum)
                            val dayCal = Calendar.getInstance(Locale.US).apply { set(year, monthInt - 1, dayNum) }
                            val dow = dayCal.get(Calendar.DAY_OF_WEEK)
                            val isRest = weeklyRestDays.contains(dow) || holidayDates.contains(dateStr)
                            val dayLeaves = leavesByDate[dateStr].orEmpty()
                            val approvedLeaves = dayLeaves.filter { it.status == LeaveCalculator.STATUS_APPROVED }
                            val pendingLeaves = dayLeaves.filter { it.status == LeaveCalculator.STATUS_PENDING }
                            val isToday = dateStr == todayDate

                            val cellBg = when {
                                approvedLeaves.isNotEmpty() -> GreenEmerald.copy(alpha = 0.14f)
                                pendingLeaves.isNotEmpty() -> AmberWarning.copy(alpha = 0.18f)
                                isRest -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                                else -> MaterialTheme.colorScheme.surface
                            }
                            val borderColor = when {
                                approvedLeaves.isNotEmpty() -> GreenEmerald
                                pendingLeaves.isNotEmpty() -> AmberWarning
                                isToday -> TealAccent
                                else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.28f)
                            }
                            val textColor = when {
                                approvedLeaves.isNotEmpty() -> GreenEmerald
                                pendingLeaves.isNotEmpty() -> AmberWarning
                                dow == Calendar.FRIDAY || dow == Calendar.SATURDAY -> RedCrimson
                                else -> MaterialTheme.colorScheme.onSurface
                            }

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(cellBg)
                                    .border(
                                        width = if (isToday || dayLeaves.isNotEmpty()) 1.4.dp else 1.dp,
                                        color = borderColor,
                                        shape = RoundedCornerShape(10.dp)
                                    )
                                    .clickable { onDayTapped(dateStr, dayLeaves) }
                                    .padding(vertical = 4.dp, horizontal = 2.dp)
                                    .testTag("admin_leave_cal_day_$dateStr"),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Text(
                                        text = dayNum.toString(),
                                        fontSize = 12.sp,
                                        fontWeight = if (isToday || dayLeaves.isNotEmpty()) FontWeight.Black else FontWeight.Bold,
                                        color = textColor
                                    )
                                    when {
                                        approvedLeaves.isNotEmpty() -> {
                                            val firstApproved = approvedLeaves.first()
                                            val resolvedSymbol = LeaveCalculator.resolveAttendanceStatusForLeaveType(firstApproved.leaveType, symbols)
                                            val symBadge = when {
                                                approvedLeaves.size > 1 -> "${resolvedSymbol ?: "✓"}+${approvedLeaves.size - 1}"
                                                resolvedSymbol != null -> resolvedSymbol
                                                firstApproved.leaveType == LeaveCalculator.TYPE_OTHER -> t("أخرى", "Other", isAr)
                                                else -> "✓"
                                            }
                                            val matchedSym = resolvedSymbol?.let { code ->
                                                symbols.firstOrNull { it.code.equals(code, ignoreCase = true) }
                                            }
                                            val badgeColor = matchedSym?.parseColor()
                                                ?: if (firstApproved.leaveType == LeaveCalculator.TYPE_OTHER) BlueInfo else GreenEmerald
                                            Box(
                                                modifier = Modifier
                                                    .padding(top = 1.dp)
                                                    .clip(RoundedCornerShape(5.dp))
                                                    .background(badgeColor.copy(alpha = 0.2f))
                                                    .padding(horizontal = 4.dp, vertical = 1.dp)
                                            ) {
                                                Text(
                                                    text = symBadge,
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.Black,
                                                    color = badgeColor,
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                        pendingLeaves.isNotEmpty() -> {
                                            Text(
                                                text = if (pendingLeaves.size > 1) "⏳${pendingLeaves.size}" else "⏳",
                                                fontSize = 9.sp
                                            )
                                        }
                                        isToday -> {
                                            Box(
                                                modifier = Modifier
                                                    .size(5.dp)
                                                    .clip(CircleShape)
                                                    .background(TealAccent)
                                            )
                                        }
                                    }
                                }
                            }
                        } else {
                            Spacer(modifier = Modifier.weight(1f).heightIn(min = 48.dp))
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CalendarLegendDot(GreenEmerald, t("معتمد (بالرمز)", "Approved (Symbol)", isAr))
            CalendarLegendDot(AmberWarning, t("قيد المراجعة", "Pending", isAr))
        }
    }
}

@Composable
fun LeaveAttachmentPreviewStrip(
    base64: String,
    isAr: Boolean,
    modifier: Modifier = Modifier
) {
    if (base64.isBlank()) return
    val bitmap: Bitmap? = remember(base64) { LeaveImageHelper.decodeBase64ToBitmap(base64) }
    var showFullViewer by remember { mutableStateOf(false) }

    if (bitmap != null) {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(TealAccent.copy(alpha = 0.08f))
                .border(1.dp, TealAccent.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                .clickable { showFullViewer = true }
                .padding(8.dp)
                .testTag("leave_attachment_preview_strip"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = t("صورة مرفقة مع طلب الإجازة", "Leave request attachment image", isAr),
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(54.dp)
                    .clip(RoundedCornerShape(8.dp))
            )
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.AttachFile, contentDescription = null, tint = TealAccent, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = t("صورة مرفقة للمراجعة", "Attached Image for Review", isAr),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = TealAccent
                    )
                }
                Text(
                    text = t("اضغط لعرض الصورة بالحجم الكامل", "Tap to view full-size image", isAr),
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                imageVector = Icons.Default.ZoomIn,
                contentDescription = t("تكبير الصورة", "Zoom image", isAr),
                tint = TealAccent,
                modifier = Modifier.size(20.dp)
            )
        }
    }

    if (showFullViewer && bitmap != null) {
        FullScreenLeaveImageDialog(
            bitmap = bitmap,
            isAr = isAr,
            onDismiss = { showFullViewer = false }
        )
    }
}

@Composable
fun FullScreenLeaveImageDialog(
    bitmap: Bitmap,
    isAr: Boolean,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.92f))
                .padding(16.dp)
        ) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = t("معاينة الصورة المرفقة", "Attached photo preview", isAr),
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .align(Alignment.Center)
            )
            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.2f))
                    .testTag("close_leave_image_viewer_btn")
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = t("إغلاق", "Close", isAr),
                    tint = Color.White
                )
            }
        }
    }
}

@Composable
fun EmployeeLeaveHistoryDialog(
    employeeCode: String,
    employeeName: String,
    employeePhotoBase64: String = "",
    leaves: List<CloudLeaveRequest>,
    isAdmin: Boolean,
    isAr: Boolean,
    onDismiss: () -> Unit,
    onApproveOrEdit: (CloudLeaveRequest) -> Unit = {},
    onDeleteLeave: (CloudLeaveRequest) -> Unit,
    symbols: List<AttendanceSymbolItem> = AttendanceSymbolItem.DEFAULT_SYMBOLS
) {
    var pendingDelete by remember { mutableStateOf<CloudLeaveRequest?>(null) }

    pendingDelete?.let { req ->
        ConfirmDeleteDialog(
            title = t("حذف الإجازة من السجل", "Delete Leave Record", isAr),
            message = t(
                "هل تريد حذف إجازة ${req.employeeName.ifBlank { employeeName }} (${req.startDate} → ${req.endDate}) نهائياً؟ سيتم حذفها من سجل الحضور والرصيد والخصومات إن كانت معتمدة.",
                "Permanently delete this leave (${req.startDate} → ${req.endDate})? Synced attendance & salary deductions will also be reverted.",
                isAr
            ),
            onConfirm = {
                onDeleteLeave(req)
                pendingDelete = null
            },
            onDismiss = { pendingDelete = null }
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                EmployeeAvatar(
                    name = employeeName.ifBlank { employeeCode },
                    code = employeeCode,
                    photoBase64 = employeePhotoBase64,
                    size = 40.dp,
                    enablePhotoZoom = true
                )
                Column {
                    Text(
                        text = t("سجل إجازات الموظف", "Employee Leave History", isAr),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Black
                    )
                    Text(
                        text = "$employeeName ($employeeCode) • ${leaves.size}",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (leaves.isEmpty()) {
                    Text(
                        text = t("لا توجد إجازات مسجلة لهذا الموظف حتى الآن.", "No leave records for this employee yet.", isAr),
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                } else {
                    leaves.forEach { req ->
                        EmployeeCompactLeaveHistoryRow(
                            request = req,
                            symbols = symbols,
                            isAdmin = isAdmin,
                            isAr = isAr,
                            onEditOrApprove = { onApproveOrEdit(req) },
                            onDeleteClick = { pendingDelete = req }
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(t("إغلاق", "Close", isAr), fontWeight = FontWeight.Bold)
            }
        }
    )
}

@Composable
fun EmployeeCompactLeaveHistoryRow(
    request: CloudLeaveRequest,
    isAdmin: Boolean,
    isAr: Boolean,
    onEditOrApprove: (() -> Unit)? = null,
    onDeleteClick: () -> Unit,
    symbols: List<AttendanceSymbolItem> = AttendanceSymbolItem.DEFAULT_SYMBOLS
) {
    val statusColor = when (request.status) {
        LeaveCalculator.STATUS_APPROVED -> GreenEmerald
        LeaveCalculator.STATUS_REJECTED -> RedCrimson
        LeaveCalculator.STATUS_CANCELLED -> MaterialTheme.colorScheme.onSurfaceVariant
        else -> AmberWarning
    }
    val statusLabel = when (request.status) {
        LeaveCalculator.STATUS_APPROVED -> t("مقبول", "Approved", isAr)
        LeaveCalculator.STATUS_REJECTED -> t("مرفوض", "Rejected", isAr)
        LeaveCalculator.STATUS_CANCELLED -> t("ملغى", "Cancelled", isAr)
        else -> t("قيد المراجعة", "Pending", isAr)
    }
    val dateRange = if (request.endDate.isBlank() || request.endDate == request.startDate) {
        request.startDate
    } else {
        "${request.startDate} → ${request.endDate}"
    }
    val days = if (request.daysCount > 0) request.daysCount
    else LeaveCalculator.countDaysInclusive(request.startDate, request.endDate.ifBlank { request.startDate }).coerceAtLeast(1)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f))
            .border(1.dp, statusColor.copy(alpha = 0.3f), RoundedCornerShape(12.dp))
            .padding(10.dp)
            .testTag("emp_page_leave_item_${request.id}"),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "$dateRange (${t("$days يوم", "${days}d", isAr)})",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "${leaveTypeDisplayLabel(request.leaveType, isAr, symbols)} • $statusLabel",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = statusColor
                )
            }
            if (isAdmin) {
                IconButton(
                    onClick = onDeleteClick,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("emp_page_delete_leave_btn_${request.id}")
                ) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = t("حذف الإجازة", "Delete Leave", isAr),
                        tint = RedCrimson,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
        if (request.reason.isNotBlank()) {
            Text(
                text = request.reason,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (request.attachmentImageBase64.isNotBlank()) {
            LeaveAttachmentPreviewStrip(base64 = request.attachmentImageBase64, isAr = isAr)
        }
        if (isAdmin && onEditOrApprove != null && request.status == LeaveCalculator.STATUS_PENDING) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f))
            OutlinedButton(
                onClick = onEditOrApprove,
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth().heightIn(min = 40.dp)
            ) {
                Text(t("مراجعة واعتماد", "Review & Approve", isAr), fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}
