package com.example.ui.dashboard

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Comment
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.EventBusy
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.cloud.CloudAuthCrypto
import com.example.data.cloud.CloudDayComment
import com.example.data.holidays.EgyptHolidaySyncEngine
import com.example.data.model.AttendanceRecord
import com.example.data.model.AttendanceSymbol
import com.example.data.model.AttendanceSymbolItem
import com.example.data.model.Employee
import com.example.data.repository.AttendanceRepository
import com.example.ui.MainViewModel
import com.example.ui.calendar.EditDayAttendanceDialog
import com.example.ui.components.AttendanceBadge
import com.example.ui.components.EmployeeAvatar
import com.example.ui.components.MonthYearSelector
import com.example.ui.components.NotificationRowCard
import com.example.ui.components.NotificationsDialog
import com.example.ui.components.StatCard
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.BlueInfo
import com.example.ui.theme.GreenEmerald
import com.example.ui.theme.LocalAppLocale
import com.example.ui.theme.LocalThemeHeroGradient
import com.example.ui.theme.NavyDark
import com.example.ui.theme.NavyLight
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.PurpleAccent
import com.example.ui.theme.RedCrimson
import com.example.ui.theme.TealAccent
import com.example.ui.theme.TealLight
import com.example.ui.theme.formatEgp
import com.example.ui.theme.t
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DashboardScreen(
    viewModel: MainViewModel,
    modifier: Modifier = Modifier,
    onNavigateToCalendar: () -> Unit,
    onNavigateToOvertime: () -> Unit,
    onNavigateToSalarySettings: () -> Unit = {},
    onNavigateToSalaryCalculator: () -> Unit = {},
    onNavigateToSalaryHistory: () -> Unit = {}
) {
    val context = LocalContext.current
    val isAr = LocalAppLocale.current.isArabic
    val isEmployeeMode by viewModel.isEmployeeMode.collectAsStateWithLifecycle()
    val cloudBoundCode by viewModel.cloudBoundCode.collectAsStateWithLifecycle()
    val dayComments by viewModel.dayComments.collectAsStateWithLifecycle()
    val pendingCommentsCount by viewModel.pendingCommentsCount.collectAsStateWithLifecycle()
    val cloudSyncBusy by viewModel.cloudSyncBusy.collectAsStateWithLifecycle()
    val lastCloudSyncTime by viewModel.lastCloudSyncTime.collectAsStateWithLifecycle()

    val employees by viewModel.allEmployees.collectAsStateWithLifecycle()
    val activeEmployees by viewModel.activeEmployees.collectAsStateWithLifecycle()
    val selectedEmployee by viewModel.selectedEmployee.collectAsStateWithLifecycle()
    val todayRecords by viewModel.todayRecords.collectAsStateWithLifecycle()
    val summaries by viewModel.monthlySummaries.collectAsStateWithLifecycle()
    val selectedMonth by viewModel.selectedMonth.collectAsStateWithLifecycle()
    val companyName by viewModel.companyName.collectAsStateWithLifecycle()
    val symbols by viewModel.allSymbols.collectAsStateWithLifecycle()
    val allHolidays by viewModel.allHolidays.collectAsStateWithLifecycle()
    val weeklyRestDays by viewModel.weeklyRestDays.collectAsStateWithLifecycle()
    val standardCheckOutTime by viewModel.standardCheckOutTime.collectAsStateWithLifecycle()
    val standardCheckInTime by viewModel.standardCheckInTime.collectAsStateWithLifecycle()
    val allSalaryProfiles by viewModel.allSalaryProfiles.collectAsStateWithLifecycle()
    val payrollBreakdown by viewModel.currentPayrollBreakdown.collectAsStateWithLifecycle()
    val dashboardTargetId by viewModel.dashboardPayrollTargetId.collectAsStateWithLifecycle()
    val dashboardPayrollBreakdown by viewModel.dashboardPayrollBreakdown.collectAsStateWithLifecycle()
    val dashboardAllEmployeePayrolls by viewModel.dashboardAllEmployeePayrolls.collectAsStateWithLifecycle()
    val cloudAccountsByCode by viewModel.cloudAccountsByCode.collectAsStateWithLifecycle()
    val adminAnnouncement by viewModel.adminAnnouncement.collectAsStateWithLifecycle()
    val isPinEnabled by viewModel.isPinEnabled.collectAsStateWithLifecycle()
    val inAppNotifications by viewModel.inAppNotifications.collectAsStateWithLifecycle()
    val unreadNotificationsCount by viewModel.unreadNotificationsCount.collectAsStateWithLifecycle()
    val heroGradient = LocalThemeHeroGradient.current

    var commentToReply by remember { mutableStateOf<CloudDayComment?>(null) }
    var showAnnouncementDialog by remember { mutableStateOf(false) }
    var showNotificationsDialog by remember { mutableStateOf(false) }
    var showAllAdminComments by remember { mutableStateOf(false) }
    var showAllEmployeeComments by remember { mutableStateOf(false) }
    var todaySearchQuery by remember { mutableStateOf("") }
    var todayStatusFilter by remember { mutableStateOf("ALL") } // ALL | UNLOGGED | PRESENT | ABSENT | LEAVES_OTHER
    var quickEditingEmployee by remember { mutableStateOf<Employee?>(null) }
    var quickEditingRecord by remember { mutableStateOf<AttendanceRecord?>(null) }

    val unreadNotifications = remember(inAppNotifications) { inAppNotifications.filter { !it.isRead } }
    val nextConfirmedHoliday = remember(allHolidays, viewModel.todayDate) {
        EgyptHolidaySyncEngine.computeNextConfirmedHoliday(allHolidays, viewModel.todayDate)
    }
    val sortedComments = remember(dayComments) {
        dayComments.sortedWith(
            compareBy<CloudDayComment> { if (it.status == "PENDING") 0 else 1 }
                .thenByDescending { it.updatedAt?.toDate()?.time ?: it.createdAt?.toDate()?.time ?: 0L }
                .thenByDescending { it.date }
        )
    }

    val todayRecordsMap = todayRecords.associateBy { it.employeeId }
    val employeesByNormCode = remember(employees) {
        employees.associateBy { CloudAuthCrypto.normalizeEmployeeCode(it.code) }
    }

    val presentCategories = remember {
        setOf(
            AttendanceSymbolItem.CAT_PRESENT,
            AttendanceSymbolItem.CAT_NIGHT_SHIFT,
            AttendanceSymbolItem.CAT_OVERNIGHT,
            AttendanceSymbolItem.CAT_CUSTOM_WORK
        )
    }
    val leaveCategories = remember {
        setOf(
            AttendanceSymbolItem.CAT_LEAVE_ANNUAL,
            AttendanceSymbolItem.CAT_LEAVE_CASUAL,
            AttendanceSymbolItem.CAT_LEAVE_SICK,
            AttendanceSymbolItem.CAT_LEAVE_FACTORY
        )
    }

    val presentTodayCount = remember(todayRecords, symbols) {
        todayRecords.count { AttendanceSymbolItem.resolveCategoryForCode(it.status, symbols) in presentCategories }
    }
    val absentTodayCount = remember(todayRecords, symbols) {
        todayRecords.count { AttendanceSymbolItem.resolveCategoryForCode(it.status, symbols) == AttendanceSymbolItem.CAT_ABSENT }
    }
    val leavesTodayCount = remember(todayRecords, symbols) {
        todayRecords.count { AttendanceSymbolItem.resolveCategoryForCode(it.status, symbols) in leaveCategories }
    }
    val lateTodayCount = remember(todayRecords, symbols) {
        todayRecords.count { AttendanceSymbolItem.resolveCategoryForCode(it.status, symbols) == AttendanceSymbolItem.CAT_LATE }
    }
    val halfDayTodayCount = remember(todayRecords, symbols) {
        todayRecords.count { AttendanceSymbolItem.resolveCategoryForCode(it.status, symbols) == AttendanceSymbolItem.CAT_HALF_DAY }
    }

    val filteredTodayEmployees = remember(activeEmployees, todayRecordsMap, todaySearchQuery, todayStatusFilter, symbols) {
        val q = todaySearchQuery.trim()
        activeEmployees.filter { emp ->
            val matchesQuery = q.isBlank() ||
                emp.name.contains(q, ignoreCase = true) ||
                emp.code.contains(q, ignoreCase = true) ||
                emp.department.contains(q, ignoreCase = true)
            if (!matchesQuery) return@filter false
            val rec = todayRecordsMap[emp.id]
            val cat = rec?.let { AttendanceSymbolItem.resolveCategoryForCode(it.status, symbols) }
            when (todayStatusFilter) {
                "UNLOGGED" -> rec == null
                "PRESENT" -> cat in presentCategories
                "ABSENT" -> cat == AttendanceSymbolItem.CAT_ABSENT
                "LEAVES_OTHER" -> cat in leaveCategories || cat == AttendanceSymbolItem.CAT_LATE || cat == AttendanceSymbolItem.CAT_HALF_DAY || cat == AttendanceSymbolItem.CAT_REST
                else -> true
            }
        }
    }

    val totalMonthOvertimeHours = dashboardPayrollBreakdown.totalOvertimeHours.takeIf { it > 0 } ?: summaries.sumOf { it.overtimeHoursTotal }
    val totalMonthNightHours = dashboardPayrollBreakdown.nightShiftHours.takeIf { it > 0 } ?: summaries.sumOf { it.nightShiftHoursTotal }
    val empMonthSummary = summaries.firstOrNull { it.employee.id == selectedEmployee?.id } ?: summaries.firstOrNull()

    val localeObj = if (isAr) Locale.Builder().setLanguage("ar").build() else Locale.US
    val dayName = SimpleDateFormat("EEEE", localeObj).format(Date())
    val formattedDate = SimpleDateFormat("d MMMM yyyy", localeObj).format(Date())

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Hero Header
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = Color.Transparent),
                elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Brush.linearGradient(heroGradient))
                        .padding(20.dp)
                ) {
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "Attendance Pro | حضور برو",
                                        fontSize = 12.sp,
                                        color = TealLight,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(Color.White.copy(alpha = 0.14f))
                                            .padding(horizontal = 7.dp, vertical = 2.dp)
                                            .testTag("dash_developer_badge")
                                    ) {
                                        Text(
                                            text = t("تطوير: M.Tal3t", "Dev: M.Tal3t", isAr),
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White.copy(alpha = 0.92f)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = if (companyName.isNotBlank()) companyName else t("لوحة إدارة الحضور والرواتب", "Attendance & Payroll Dashboard", isAr),
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.Black,
                                    color = Color.White
                                )
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = 0.18f))
                                        .clickable { showNotificationsDialog = true }
                                        .testTag("dash_notifications_btn"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    BadgedBox(
                                        badge = {
                                            if (unreadNotificationsCount > 0) {
                                                Badge(
                                                    containerColor = RedCrimson,
                                                    contentColor = Color.White,
                                                    modifier = Modifier.testTag("dash_notifications_badge")
                                                ) {
                                                    Text(
                                                        text = if (unreadNotificationsCount > 99) "99+" else unreadNotificationsCount.toString(),
                                                        fontSize = 9.sp,
                                                        fontWeight = FontWeight.Black
                                                    )
                                                }
                                            }
                                        }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Notifications,
                                            contentDescription = t("الإشعارات", "Notifications", isAr),
                                            tint = Color.White,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                if (isPinEnabled) {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .background(Color.White.copy(alpha = 0.16f))
                                            .clickable { viewModel.setAppLocked(true) }
                                            .testTag("dash_lock_now_btn"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Lock,
                                            contentDescription = t("قفل التطبيق الآن", "Lock Now", isAr),
                                            tint = Color.White,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Color.White.copy(alpha = 0.14f))
                                        .padding(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    Text(
                                        text = dayName,
                                        color = Color.White,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        if (isEmployeeMode && selectedEmployee != null) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                EmployeeAvatar(
                                    name = selectedEmployee!!.name,
                                    code = selectedEmployee!!.code,
                                    photoBase64 = selectedEmployee!!.photoBase64,
                                    size = 32.dp,
                                    borderColor = Color.White.copy(alpha = 0.6f),
                                    enablePhotoZoom = true
                                )
                                Text(
                                    text = t(
                                        "مرحباً ${selectedEmployee!!.name} (${selectedEmployee!!.code}) • $formattedDate",
                                        "Welcome ${selectedEmployee!!.name} (${selectedEmployee!!.code}) • $formattedDate",
                                        isAr
                                    ),
                                    fontSize = 12.sp,
                                    color = Color.White.copy(alpha = 0.90f),
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        } else {
                            Text(
                                text = if (isEmployeeMode) {
                                    t("مرحباً $cloudBoundCode • $formattedDate", "Welcome $cloudBoundCode • $formattedDate", isAr)
                                } else {
                                    t("تاريخ اليوم: $formattedDate (${viewModel.todayDate})", "Today: $formattedDate (${viewModel.todayDate})", isAr)
                                },
                                fontSize = 12.sp,
                                color = Color.White.copy(alpha = 0.82f)
                            )
                        }
                    }
                }
            }
        }

        // Unread Notifications Feed Card (shown for both Employee and Admin whenever unread items exist)
        if (unreadNotifications.isNotEmpty()) {
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dash_unread_notifications_card"),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = androidx.compose.foundation.BorderStroke(1.2.dp, TealAccent.copy(alpha = 0.55f))
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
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
                                    imageVector = Icons.Default.Notifications,
                                    contentDescription = null,
                                    tint = TealAccent,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = t(
                                        "أحدث الإشعارات والتحديثات (${unreadNotifications.size})",
                                        "Latest Updates & Alerts (${unreadNotifications.size})",
                                        isAr
                                    ),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                TextButton(
                                    onClick = { viewModel.markAllNotificationsRead() },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                    modifier = Modifier.testTag("dash_mark_all_notifs_btn")
                                ) {
                                    Text(
                                        text = t("قراءة الكل", "Read All", isAr),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = TealAccent
                                    )
                                }
                                TextButton(
                                    onClick = { showNotificationsDialog = true },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                    modifier = Modifier.testTag("dash_view_all_notifs_btn")
                                ) {
                                    Text(
                                        text = t("عرض الكل", "View All", isAr),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }

                        unreadNotifications.take(3).forEach { notif ->
                            NotificationRowCard(
                                item = notif,
                                isAr = isAr,
                                onClick = { viewModel.openNotification(notif) }
                            )
                        }
                    }
                }
            }
        }

        // Next Confirmed Official Holiday Countdown Banner
        nextConfirmedHoliday?.let { upcoming ->
            item {
                val hol = upcoming.holiday
                val dateLabel = if (hol.isMultiDay()) "${hol.date} → ${hol.effectiveEndDate()}" else hol.date
                val badgeText = when {
                    upcoming.isOngoingToday -> t("عطلة رسمية اليوم", "Official Holiday Today", isAr)
                    upcoming.daysUntil == 1 -> t("غداً", "Tomorrow", isAr)
                    else -> t("بعد ${upcoming.daysUntil} يوم", "In ${upcoming.daysUntil} days", isAr)
                }
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dash_upcoming_holiday_banner"),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = TealAccent.copy(alpha = 0.09f)),
                    border = androidx.compose.foundation.BorderStroke(1.dp, TealAccent.copy(alpha = 0.35f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(TealAccent.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.EventAvailable,
                                    contentDescription = null,
                                    tint = TealAccent,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Column {
                                Text(
                                    text = if (isAr || hol.nameEn.isBlank()) hol.name else hol.nameEn,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = buildString {
                                        append(dateLabel)
                                        if (hol.sourceName.isNotBlank()) append(" • ${hol.sourceName}")
                                    },
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(TealAccent)
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = badgeText,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        // Empty Salary Prompt & Admin Broadcast Notice for Employee OR Cloud Sync & Comments Inbox for Admin
        if (isEmployeeMode) {
            if (adminAnnouncement.isNotBlank()) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth().testTag("employee_announcement_banner"),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.32f)),
                        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                imageVector = Icons.Default.Campaign,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = t("تعميم من الإدارة", "Admin Announcement", isAr),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    text = adminAnnouncement,
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }
            if (payrollBreakdown.basicSalary <= 0.0) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth().clickable { onNavigateToSalarySettings() },
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = AmberWarning.copy(alpha = 0.12f)),
                        border = androidx.compose.foundation.BorderStroke(1.dp, AmberWarning.copy(alpha = 0.45f))
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = t("أدخل راتبك الأساسي والبدلات", "Enter Your Basic Salary & Allowances", isAr),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = t("خانة المرتب فارغة — أضف بياناتك الخاصة ليحسب التطبيق مرتبك تلقائياً من أيام حضورك.", "Salary is empty — enter your own salary details to auto-compute pay.", isAr),
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Button(
                                onClick = onNavigateToSalarySettings,
                                colors = ButtonDefaults.buttonColors(containerColor = AmberWarning),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text(t("إدخال المرتب", "Set Salary", isAr), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        } else {
            if (sortedComments.isNotEmpty()) {
                item {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("dash_comments_alert_card"),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = AmberWarning.copy(alpha = 0.08f)),
                        border = androidx.compose.foundation.BorderStroke(1.5.dp, AmberWarning.copy(alpha = 0.6f))
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Comment, contentDescription = null, tint = AmberWarning, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = t("تعليقات واستفسارات الأيام (${sortedComments.size})", "Employee Day Comments (${sortedComments.size})", isAr),
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                if (pendingCommentsCount > 0) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(AmberWarning)
                                            .padding(horizontal = 8.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = t("$pendingCommentsCount جديد", "$pendingCommentsCount New", isAr),
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White
                                        )
                                    }
                                }
                            }

                            val visibleAdminComments = if (showAllAdminComments) sortedComments else sortedComments.take(6)
                            visibleAdminComments.forEach { comment ->
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(MaterialTheme.colorScheme.surface)
                                        .border(
                                            width = 1.dp,
                                            color = if (comment.status == "PENDING") AmberWarning.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.25f),
                                            shape = RoundedCornerShape(12.dp)
                                        )
                                        .clickable {
                                            viewModel.focusEmployeeAndDate(comment.employeeCode, comment.date, openDialog = true)
                                            onNavigateToCalendar()
                                        }
                                        .padding(10.dp)
                                        .testTag("dash_comment_card_${comment.id}")
                                ) {
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            val commentEmp = employeesByNormCode[CloudAuthCrypto.normalizeEmployeeCode(comment.employeeCode)]
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                EmployeeAvatar(
                                                    name = comment.employeeName.ifBlank { comment.employeeCode },
                                                    code = comment.employeeCode,
                                                    photoBase64 = commentEmp?.photoBase64 ?: "",
                                                    size = 28.dp,
                                                    enablePhotoZoom = false
                                                )
                                                Column {
                                                    Text(
                                                        text = comment.employeeName.ifBlank { comment.employeeCode },
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = MaterialTheme.colorScheme.primary
                                                    )
                                                    Text(
                                                        text = t("كود: ${comment.employeeCode}", "Code: ${comment.employeeCode}", isAr),
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.Medium,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            }
                                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                                Box(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(6.dp))
                                                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f))
                                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                                ) {
                                                    Text(
                                                        text = comment.date,
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = MaterialTheme.colorScheme.primary
                                                    )
                                                }
                                                Text(
                                                    text = if (comment.status == "PENDING") t("جديد", "Pending", isAr) else t("تم الرد", "Resolved", isAr),
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (comment.status == "PENDING") AmberWarning else GreenEmerald
                                                )
                                            }
                                        }
                                        Text(comment.commentText, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface)
                                        if (comment.adminReply.isNotBlank()) {
                                            Text(t("ردك: ${comment.adminReply}", "Your reply: ${comment.adminReply}", isAr), fontSize = 10.sp, color = GreenEmerald)
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.End,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            TextButton(
                                                onClick = {
                                                    viewModel.deleteEmployeeCommentAsAdmin(comment.id) { res ->
                                                        res.fold(
                                                            onSuccess = {
                                                                Toast.makeText(context, t("تم حذف التعليق والاستفسار", "Comment deleted", isAr), Toast.LENGTH_SHORT).show()
                                                            },
                                                            onFailure = { err ->
                                                                Toast.makeText(context, err.localizedMessage ?: "Delete error", Toast.LENGTH_LONG).show()
                                                            }
                                                        )
                                                    }
                                                },
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                                modifier = Modifier.testTag("dash_delete_comment_btn_${comment.id}")
                                            ) {
                                                Icon(Icons.Default.Delete, contentDescription = null, tint = RedCrimson, modifier = Modifier.size(14.dp))
                                                Spacer(modifier = Modifier.width(3.dp))
                                                Text(t("حذف", "Delete", isAr), fontSize = 11.sp, color = RedCrimson, fontWeight = FontWeight.Bold)
                                            }
                                            TextButton(
                                                onClick = {
                                                    viewModel.focusEmployeeAndDate(comment.employeeCode, comment.date, openDialog = true)
                                                    onNavigateToCalendar()
                                                },
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                            ) {
                                                Text(t("فتح اليوم", "Open Day", isAr), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                            }
                                            TextButton(
                                                onClick = { commentToReply = comment },
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                            ) {
                                                Text(t("رد ومراجعة", "Reply", isAr), fontSize = 11.sp, color = GreenEmerald, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                }
                            }
                            if (sortedComments.size > 6) {
                                TextButton(
                                    onClick = { showAllAdminComments = !showAllAdminComments },
                                    modifier = Modifier.align(Alignment.CenterHorizontally)
                                ) {
                                    Text(
                                        text = if (showAllAdminComments) t("عرض أقل", "Show Less", isAr)
                                        else t("عرض كل التعليقات (${sortedComments.size})", "Show All (${sortedComments.size})", isAr),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = AmberWarning
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item {
                val lastSyncStr = if (lastCloudSyncTime > 0L) {
                    SimpleDateFormat("HH:mm • dd/MM", Locale.US).format(Date(lastCloudSyncTime))
                } else {
                    t("غير مزامن بعد", "Not synced yet", isAr)
                }
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = CardDefaults.outlinedCardBorder()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.CloudDone, contentDescription = null, tint = TealAccent, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = t("المركز السحابي للأدمن (${CloudAuthCrypto.ADMIN_CODE})", "Admin Cloud Hub (${CloudAuthCrypto.ADMIN_CODE})", isAr),
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Text(
                                    text = t("آخر مزامنة: $lastSyncStr • تعليقات معلقة: $pendingCommentsCount", "Last sync: $lastSyncStr • Pending comments: $pendingCommentsCount", isAr),
                                    fontSize = 11.sp,
                                    color = if (pendingCommentsCount > 0) AmberWarning else TealAccent
                                )
                            }
                            OutlinedButton(
                                onClick = {
                                    viewModel.syncAllAdminDataToCloud { res ->
                                        res.fold(
                                            onSuccess = { count ->
                                                Toast.makeText(context, t("تم رفع بيانات $count موظف للسحابة", "Synced $count employees", isAr), Toast.LENGTH_SHORT).show()
                                            },
                                            onFailure = { err ->
                                                Toast.makeText(context, err.localizedMessage ?: "Sync error", Toast.LENGTH_LONG).show()
                                            }
                                        )
                                    }
                                },
                                enabled = !cloudSyncBusy,
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                modifier = Modifier.testTag("dash_cloud_sync_btn")
                            ) {
                                Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(15.dp), tint = TealAccent)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(if (cloudSyncBusy) t("مزامنة...", "Sync...", isAr) else t("مزامنة", "Sync", isAr), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TealAccent)
                            }
                        }

                        // Admin Broadcast Notice Shortcut
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                                .clickable { showAnnouncementDialog = true }
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                                .testTag("dash_admin_announcement_row"),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.Campaign, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (adminAnnouncement.isBlank()) t("نشر تعميم للموظفين...", "Broadcast notice to employees...", isAr)
                                    else "${t("التعميم الحالي:", "Notice:", isAr)} $adminAnnouncement",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1
                                )
                            }
                            Text(
                                text = if (adminAnnouncement.isBlank()) t("إضافة", "Add", isAr) else t("تعديل", "Edit", isAr),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }

        // Live Expected Salary Forecast Card (Admin Personal Salary by default + Flip Between Employees)
        item {
            val carouselIds = remember(activeEmployees) { listOf(0L) + activeEmployees.map { it.id } }
            val currentIdx = carouselIds.indexOf(dashboardTargetId).let { if (it >= 0) it else 0 }
            val viewedEmployee = if (dashboardTargetId > 0L) activeEmployees.find { it.id == dashboardTargetId } else null

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        viewModel.setSalarySettingsTarget(dashboardTargetId)
                        if (dashboardTargetId == 0L) onNavigateToSalarySettings() else onNavigateToSalaryCalculator()
                    }
                    .testTag("dashboard_salary_forecast_card"),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
                border = CardDefaults.outlinedCardBorder()
            ) {
                Column {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Brush.horizontalGradient(heroGradient))
                            .padding(16.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                val targetName = when {
                                    isEmployeeMode -> selectedEmployee?.name ?: cloudBoundCode
                                    viewedEmployee != null -> "${viewedEmployee.name} (${viewedEmployee.code})"
                                    else -> t("مرتبي الشخصي (الأدمن ${CloudAuthCrypto.ADMIN_CODE})", "My Salary (Admin ${CloudAuthCrypto.ADMIN_CODE})", isAr)
                                }
                                Text(
                                    text = if (!isEmployeeMode && dashboardTargetId == 0L) {
                                        t("$targetName • $selectedMonth", "$targetName • $selectedMonth", isAr)
                                    } else {
                                        t("مرتب: $targetName ($selectedMonth)", "Salary: $targetName ($selectedMonth)", isAr)
                                    },
                                    fontSize = 12.sp,
                                    color = Color.White.copy(alpha = 0.88f),
                                    fontWeight = FontWeight.SemiBold
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = formatEgp(dashboardPayrollBreakdown.netSalary, isAr),
                                    fontSize = 24.sp,
                                    fontWeight = FontWeight.Black,
                                    color = Color.White
                                )
                                Text(
                                    text = if (!isEmployeeMode && dashboardTargetId == 0L && dashboardPayrollBreakdown.basicSalary <= 0.0) {
                                        t("أضف مرتبك الشخصي والبدلات من زر (المرتب) بالأسفل", "Tap Salary below to set your Admin salary", isAr)
                                    } else {
                                        t("صافي المرتب المتوقع بعد الضريبة والتأمين", "Expected Net Pay after Tax & Insurance", isAr)
                                    },
                                    fontSize = 10.sp,
                                    color = TealLight
                                )
                            }

                            Column(
                                horizontalAlignment = Alignment.End,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (!isEmployeeMode && carouselIds.size > 1) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Box(
                                            modifier = Modifier
                                                .size(30.dp)
                                                .clip(CircleShape)
                                                .background(Color.White.copy(alpha = 0.18f))
                                                .clickable {
                                                    val prevIdx = if (currentIdx - 1 < 0) carouselIds.lastIndex else currentIdx - 1
                                                    viewModel.selectDashboardPayrollTarget(carouselIds[prevIdx])
                                                }
                                                .testTag("dash_prev_payroll_btn"),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                                contentDescription = t("السابق", "Previous", isAr),
                                                tint = Color.White,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        Box(
                                            modifier = Modifier
                                                .size(30.dp)
                                                .clip(CircleShape)
                                                .background(Color.White.copy(alpha = 0.18f))
                                                .clickable {
                                                    val nextIdx = (currentIdx + 1) % carouselIds.size
                                                    viewModel.selectDashboardPayrollTarget(carouselIds[nextIdx])
                                                }
                                                .testTag("dash_next_payroll_btn"),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                                contentDescription = t("التالي", "Next", isAr),
                                                tint = Color.White,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Color.White.copy(alpha = 0.16f))
                                        .padding(horizontal = 10.dp, vertical = 5.dp)
                                ) {
                                    Text(
                                        text = t("ساعة: ${formatEgp(dashboardPayrollBreakdown.hourlyRate, isAr)}", "Hr: ${formatEgp(dashboardPayrollBreakdown.hourlyRate, isAr)}", isAr),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                }
                            }
                        }
                    }

                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (!isEmployeeMode) {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                item(key = "admin_self_0") {
                                    val isSel = dashboardTargetId == 0L
                                    FilterChip(
                                        selected = isSel,
                                        onClick = { viewModel.selectDashboardPayrollTarget(0L) },
                                        label = { Text(t("مرتبي (الأدمن)", "My Salary (Admin)", isAr), fontSize = 11.sp, fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = MaterialTheme.colorScheme.secondary,
                                            selectedLabelColor = MaterialTheme.colorScheme.onSecondary
                                        ),
                                        modifier = Modifier.testTag("dash_payroll_chip_admin")
                                    )
                                }
                                items(activeEmployees, key = { it.id }) { emp ->
                                    val isSel = dashboardTargetId == emp.id
                                    FilterChip(
                                        selected = isSel,
                                        onClick = { viewModel.selectDashboardPayrollTarget(emp.id) },
                                        leadingIcon = {
                                            EmployeeAvatar(
                                                name = emp.name,
                                                code = emp.code,
                                                photoBase64 = emp.photoBase64,
                                                size = 20.dp,
                                                enablePhotoZoom = false
                                            )
                                        },
                                        label = { Text(emp.name, fontSize = 11.sp, fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                                        ),
                                        modifier = Modifier.testTag("dash_payroll_chip_${emp.code}")
                                    )
                                }
                            }
                        }

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            ForecastMetricPill(t("إجمالي المستحقات", "Gross", isAr), formatEgp(dashboardPayrollBreakdown.grossSalary, isAr, 0), MaterialTheme.colorScheme.primary, Modifier.weight(1f))
                            ForecastMetricPill(t("الإضافي", "Overtime", isAr), formatEgp(dashboardPayrollBreakdown.totalOvertimePayExcludingMeals, isAr, 0), TealAccent, Modifier.weight(1f))
                            ForecastMetricPill(t("الوجبات", "Meals", isAr), formatEgp(dashboardPayrollBreakdown.overtimeMealsAmount, isAr, 0), PurpleAccent, Modifier.weight(1f))
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            ForecastMetricPill(t("التأمين المتوقع", "Insurance", isAr), formatEgp(dashboardPayrollBreakdown.socialInsurance, isAr, 0), AmberWarning, Modifier.weight(1f))
                            ForecastMetricPill(t("الضريبة المتوقعة", "Est. Tax", isAr), formatEgp(dashboardPayrollBreakdown.monthlyTax, isAr, 0), RedCrimson, Modifier.weight(1f))
                            ForecastMetricPill(t("إجمالي الخصومات", "Deductions", isAr), formatEgp(dashboardPayrollBreakdown.totalDeductions, isAr, 0), RedCrimson, Modifier.weight(1f))
                        }
                        val attDed = dashboardPayrollBreakdown.absenceDeduction +
                            dashboardPayrollBreakdown.lateDeduction +
                            dashboardPayrollBreakdown.halfDayDeduction +
                            dashboardPayrollBreakdown.sickDeduction
                        if (attDed > 0.0) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(RedCrimson.copy(alpha = 0.08f))
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = buildString {
                                        append(t("خصم الغياب (${dashboardPayrollBreakdown.absentDays} ي) والتأخير (${dashboardPayrollBreakdown.lateMinutesTotal} د)", "Absence (${dashboardPayrollBreakdown.absentDays}d) & Late (${dashboardPayrollBreakdown.lateMinutesTotal}m)", isAr))
                                        if (dashboardPayrollBreakdown.halfDays > 0) {
                                            append(t(" ونص يوم (${dashboardPayrollBreakdown.halfDays} ي)", " & Half Day (${dashboardPayrollBreakdown.halfDays}d)", isAr))
                                        }
                                        if (dashboardPayrollBreakdown.sickDays > 0) {
                                            append(t(" ومرضي 75% (${dashboardPayrollBreakdown.sickDays} ي)", " & Sick 75% (${dashboardPayrollBreakdown.sickDays}d)", isAr))
                                        }
                                    },
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = RedCrimson
                                )
                                Text(
                                    text = "- ${formatEgp(attDed, isAr)}",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = RedCrimson
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Button(
                                onClick = {
                                    viewModel.setSalarySettingsTarget(dashboardTargetId)
                                    onNavigateToSalaryCalculator()
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                modifier = Modifier.weight(1f).testTag("dash_open_calculator_btn")
                            ) {
                                Icon(Icons.Default.Calculate, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(t("الحاسبة", "Calculator", isAr), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = {
                                    viewModel.setSalarySettingsTarget(dashboardTargetId)
                                    onNavigateToSalarySettings()
                                },
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                modifier = Modifier.weight(1f).testTag("dash_open_salary_settings_btn")
                            ) {
                                Icon(Icons.Default.AccountBalanceWallet, contentDescription = null, modifier = Modifier.size(15.dp), tint = MaterialTheme.colorScheme.primary)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(t("المرتب", "Salary", isAr), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                            }
                            OutlinedButton(
                                onClick = {
                                    viewModel.setSalarySettingsTarget(dashboardTargetId)
                                    onNavigateToSalaryHistory()
                                },
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                modifier = Modifier.weight(1f).testTag("dash_open_salary_history_btn")
                            ) {
                                Icon(Icons.Default.History, contentDescription = null, modifier = Modifier.size(15.dp), tint = MaterialTheme.colorScheme.secondary)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(t("السجل", "History", isAr), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.secondary)
                            }
                        }
                    }
                }
            }
        }

        if (isEmployeeMode) {
            // Employee Personal Stats & Comments Card (Read-Only Attendance)
            item {
                Text(
                    text = t("ملخص حضوري الشهري ($selectedMonth)", "My Monthly Attendance ($selectedMonth)", isAr),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(modifier = Modifier.height(10.dp))

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        StatCard(
                            title = t("أيام الحضور", "Present Days", isAr),
                            value = "${empMonthSummary?.presentDays ?: 0}",
                            subtitle = t("هذا الشهر", "This month", isAr),
                            icon = Icons.Default.CheckCircle,
                            accentColor = GreenEmerald,
                            modifier = Modifier.weight(1f).clickable { onNavigateToCalendar() }
                        )
                        StatCard(
                            title = t("أيام الغياب", "Absent Days", isAr),
                            value = "${empMonthSummary?.absentDays ?: 0}",
                            subtitle = t("هذا الشهر", "This month", isAr),
                            icon = Icons.Default.Close,
                            accentColor = RedCrimson,
                            modifier = Modifier.weight(1f).clickable { onNavigateToCalendar() }
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        StatCard(
                            title = t("ساعات الإضافي", "OT Hours", isAr),
                            value = String.format(Locale.US, "%.1f", totalMonthOvertimeHours),
                            subtitle = t("ساعة", "Hrs", isAr),
                            icon = Icons.Default.Speed,
                            accentColor = TealAccent,
                            modifier = Modifier.weight(1f).clickable { onNavigateToCalendar() }
                        )
                        StatCard(
                            title = t("ساعات السهر", "Night Hrs", isAr),
                            value = String.format(Locale.US, "%.1f", totalMonthNightHours),
                            subtitle = t("ساعة", "Hrs", isAr),
                            icon = Icons.Default.NightsStay,
                            accentColor = PurpleAccent,
                            modifier = Modifier.weight(1f).clickable { onNavigateToCalendar() }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = onNavigateToCalendar,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().testTag("employee_open_calendar_comment_btn")
                ) {
                    Icon(Icons.Default.Comment, contentDescription = null, modifier = Modifier.size(16.dp), tint = AmberWarning)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = t("عرض جدولي الشهري وإرسال تعليق للأدمن", "Open Calendar & Comment to Admin", isAr),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            if (dayComments.isNotEmpty()) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = CardDefaults.outlinedCardBorder()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = t("تعليقاتي وردود الأدمن (${dayComments.size})", "My Comments & Admin Replies (${dayComments.size})", isAr),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                            val visibleEmpComments = if (showAllEmployeeComments) sortedComments else sortedComments.take(5)
                            visibleEmpComments.forEach { c ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                                        .clickable {
                                            viewModel.focusEmployeeAndDate(c.employeeCode, c.date)
                                            onNavigateToCalendar()
                                        }
                                        .padding(10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("${c.date} — ${c.commentText}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                        if (c.adminReply.isNotBlank()) {
                                            Text(t("رد الأدمن: ${c.adminReply}", "Reply: ${c.adminReply}", isAr), fontSize = 11.sp, color = GreenEmerald)
                                        }
                                    }
                                    Text(
                                        text = if (c.status == "PENDING") t("معلق", "Pending", isAr) else t("تم الرد", "Done", isAr),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (c.status == "PENDING") AmberWarning else GreenEmerald
                                    )
                                }
                            }
                            if (sortedComments.size > 5) {
                                TextButton(
                                    onClick = { showAllEmployeeComments = !showAllEmployeeComments },
                                    modifier = Modifier.align(Alignment.CenterHorizontally)
                                ) {
                                    Text(
                                        text = if (showAllEmployeeComments) t("عرض أقل", "Show Less", isAr)
                                        else t("عرض كل التعليقات (${sortedComments.size})", "Show All (${sortedComments.size})", isAr),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        } else {
            // Admin Key Metrics Grid
            item {
                Text(
                    text = t("إحصائيات اليوم والشهر الحالي", "Today & Current Month Stats", isAr),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(modifier = Modifier.height(10.dp))

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        StatCard(
                            title = t("إجمالي الموظفين", "Total Employees", isAr),
                            value = "${employees.size}",
                            subtitle = t("نشط: ${activeEmployees.size}", "Active: ${activeEmployees.size}", isAr),
                            icon = Icons.Default.People,
                            accentColor = NavyLight,
                            modifier = Modifier.weight(1f)
                        )
                        StatCard(
                            title = t("الحضور اليوم", "Present Today", isAr),
                            value = "$presentTodayCount",
                            subtitle = t("موظف", "Emp", isAr),
                            icon = Icons.Default.CheckCircle,
                            accentColor = GreenEmerald,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        val unloggedCount = (activeEmployees.size - todayRecords.size).coerceAtLeast(0)
                        StatCard(
                            title = t("الغياب اليوم", "Absent Today", isAr),
                            value = "$absentTodayCount",
                            subtitle = t("غير مسجل: $unloggedCount", "Unlogged: $unloggedCount", isAr),
                            icon = Icons.Default.Close,
                            accentColor = RedCrimson,
                            modifier = Modifier.weight(1f)
                        )
                        StatCard(
                            title = t("إجازات وتأخير ونص يوم", "Leaves, Late & Half", isAr),
                            value = "${leavesTodayCount + lateTodayCount + halfDayTodayCount}",
                            subtitle = t(
                                "تأخير: $lateTodayCount • نص يوم: $halfDayTodayCount",
                                "Late: $lateTodayCount • Half: $halfDayTodayCount",
                                isAr
                            ),
                            icon = Icons.Default.EventBusy,
                            accentColor = AmberWarning,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        StatCard(
                            title = t("إجمالي ساعات الإضافي", "Total OT Hours", isAr),
                            value = String.format(Locale.US, "%.1f", totalMonthOvertimeHours),
                            subtitle = t("ساعة", "Hrs", isAr),
                            icon = Icons.Default.Speed,
                            accentColor = Color(0xFF0D9488),
                            modifier = Modifier.weight(1f).clickable { onNavigateToOvertime() }
                        )
                        StatCard(
                            title = t("ساعات السهر", "Night Shift Hrs", isAr),
                            value = String.format(Locale.US, "%.1f", totalMonthNightHours),
                            subtitle = t("ساعة", "Hrs", isAr),
                            icon = Icons.Default.NightsStay,
                            accentColor = PurpleAccent,
                            modifier = Modifier.weight(1f).clickable { onNavigateToCalendar() }
                        )
                    }
                }
            }

            // Quick Attendance Action Bar (Admin Only)
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = t("التحضير السريع لليوم", "Today Quick Attendance", isAr),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = t(
                                    "تم تسجيل ${todayRecords.size} من أصل ${activeEmployees.size} موظف",
                                    "Logged ${todayRecords.size} of ${activeEmployees.size} employees",
                                    isAr
                                ),
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Button(
                            onClick = { viewModel.markAllActivePresentForDate(viewModel.todayDate) },
                            colors = ButtonDefaults.buttonColors(containerColor = GreenEmerald),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.testTag("mark_all_present_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.DoneAll,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(t("تحضير الكل (1)", "Mark All (1)", isAr), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // Active Employees Quick Status List + Live Search & Status Filter (Admin Only)
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = t("قائمة الموظفين - حالة اليوم", "Employees - Today Status", isAr),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    if (activeEmployees.isNotEmpty()) {
                        OutlinedTextField(
                            value = todaySearchQuery,
                            onValueChange = { todaySearchQuery = it },
                            placeholder = {
                                Text(
                                    t("بحث سريع بالاسم أو الكود أو القسم...", "Quick search name, code, or dept...", isAr),
                                    fontSize = 12.sp
                                )
                            },
                            leadingIcon = {
                                Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                            },
                            trailingIcon = {
                                if (todaySearchQuery.isNotBlank()) {
                                    IconButton(onClick = { todaySearchQuery = "" }) {
                                        Icon(Icons.Default.Close, contentDescription = t("مسح البحث", "Clear", isAr), modifier = Modifier.size(18.dp))
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("dash_today_search_input")
                        )

                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            val filters = listOf(
                                "ALL" to t("الكل (${activeEmployees.size})", "All (${activeEmployees.size})", isAr),
                                "UNLOGGED" to t("غير مسجل (${(activeEmployees.size - todayRecords.size).coerceAtLeast(0)})", "Unlogged (${(activeEmployees.size - todayRecords.size).coerceAtLeast(0)})", isAr),
                                "PRESENT" to t("حاضر ($presentTodayCount)", "Present ($presentTodayCount)", isAr),
                                "ABSENT" to t("غياب ($absentTodayCount)", "Absent ($absentTodayCount)", isAr),
                                "LEAVES_OTHER" to t("إجازات/تأخير/نص (${leavesTodayCount + lateTodayCount + halfDayTodayCount})", "Leaves/Late/Half (${leavesTodayCount + lateTodayCount + halfDayTodayCount})", isAr)
                            )
                            items(filters, key = { it.first }) { (key, label) ->
                                val isSel = todayStatusFilter == key
                                FilterChip(
                                    selected = isSel,
                                    onClick = { todayStatusFilter = key },
                                    label = { Text(label, fontSize = 11.sp, fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                                    ),
                                    modifier = Modifier.testTag("dash_filter_$key")
                                )
                            }
                        }
                    }
                }
            }

            if (activeEmployees.isEmpty()) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = CardDefaults.outlinedCardBorder()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.People,
                                    contentDescription = null,
                                    modifier = Modifier.size(30.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                            Spacer(modifier = Modifier.height(14.dp))
                            Text(
                                text = t("البرنامج فارغ وجاهز لإدخال الموظفين يدويًا", "Ready for your employee roster", isAr),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = t(
                                    "يمكنك الانتقال إلى تبويب (الموظفون) لإضافة موظفيك بسهولة.",
                                    "Go to the Employees tab to add your team members.",
                                    isAr
                                ),
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                        }
                    }
                }
            } else if (filteredTodayEmployees.isEmpty()) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = CardDefaults.outlinedCardBorder()
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = t("لا يوجد موظفون مطابقون للبحث أو التصفية الحالية.", "No employees match the current search or filter.", isAr),
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(filteredTodayEmployees, key = { it.id }) { employee ->
                    val currentRec = todayRecordsMap[employee.id]
                    val currentStatus = currentRec?.status

                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = CardDefaults.outlinedCardBorder()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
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
                                        name = employee.name,
                                        code = employee.code,
                                        photoBase64 = employee.photoBase64,
                                        size = 40.dp,
                                        enablePhotoZoom = true
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = employee.name,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = t("كود: ${employee.code}", "Code: ${employee.code}", isAr),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1
                                        )
                                        Text(
                                            text = "${employee.department} • ${employee.jobTitle}",
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.width(6.dp))

                                // Dynamic Status quick selector chips from Room database
                                val displayChips = if (symbols.isNotEmpty()) {
                                    symbols.filter {
                                        it.resolveCategory() != AttendanceSymbolItem.CAT_REST &&
                                            it.code != "OFF"
                                    }.take(4)
                                } else {
                                    listOf(
                                        AttendanceSymbolItem("1", "حضور", "حاضر", "#10B981", true, 1),
                                        AttendanceSymbolItem("0", "غياب", "غياب", "#EF4444", true, 2),
                                        AttendanceSymbolItem("S", "مرضية", "إجازة مرضية", "#F59E0B", true, 3),
                                        AttendanceSymbolItem("V", "عادية", "إجازة عادية", "#3B82F6", true, 4)
                                    )
                                }

                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    displayChips.forEach { symItem ->
                                        val isSelected = currentStatus == symItem.code
                                        val badgeColor = symItem.parseColor()

                                        Box(
                                            modifier = Modifier
                                                .size(32.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    if (isSelected) badgeColor
                                                    else MaterialTheme.colorScheme.surfaceVariant
                                                )
                                                .border(
                                                    width = if (isSelected) 2.dp else 1.dp,
                                                    color = if (isSelected) badgeColor else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
                                                    shape = CircleShape
                                                )
                                                .clickable {
                                                    viewModel.recordQuickAttendance(employee.id, symItem.code)
                                                },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = symItem.code,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Black,
                                                color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    IconButton(
                                        onClick = {
                                            quickEditingEmployee = employee
                                            quickEditingRecord = currentRec
                                        },
                                        modifier = Modifier.size(30.dp).testTag("quick_edit_today_${employee.code}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Edit,
                                            contentDescription = t("تعديل تفصيلي أو إذن نص يوم", "Detailed Edit / Half-Day Exit", isAr),
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                    if (currentStatus != null) {
                                        IconButton(
                                            onClick = { viewModel.deleteDayAttendance(employee.id, viewModel.todayDate) },
                                            modifier = Modifier.size(30.dp).testTag("quick_clear_today_${employee.code}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.DeleteOutline,
                                                contentDescription = t("مسح تحضير اليوم", "Clear Today", isAr),
                                                tint = RedCrimson,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            val empBreakdown = dashboardAllEmployeePayrolls[employee.id]
                            val empBasic = empBreakdown?.basicSalary ?: employee.baseSalary
                            val empNet = empBreakdown?.netSalary ?: empBasic
                            val empCanEdit = cloudAccountsByCode[CloudAuthCrypto.normalizeEmployeeCode(employee.code)]?.canEditSalary == true
                            val hasSalaryStrip = empBasic > 0.0 || empNet > 0.0 || empCanEdit
                            val hasExtras = currentRec != null && (currentRec.hasOvertime || currentRec.hasNightShift)

                            if (hasSalaryStrip || hasExtras) {
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (hasSalaryStrip) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(GreenEmerald.copy(alpha = 0.11f))
                                                .border(
                                                    width = 0.8.dp,
                                                    color = GreenEmerald.copy(alpha = 0.25f),
                                                    shape = RoundedCornerShape(10.dp)
                                                )
                                                .clickable { viewModel.selectDashboardPayrollTarget(employee.id) }
                                                .padding(horizontal = 10.dp, vertical = 6.dp)
                                                .testTag("dash_emp_salary_${employee.code}")
                                        ) {
                                            FlowRow(
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                verticalArrangement = Arrangement.spacedBy(2.dp)
                                            ) {
                                                Text(
                                                    text = t(
                                                        "الأساسي: ${formatEgp(empBasic, isAr, 0)}",
                                                        "Basic: ${formatEgp(empBasic, isAr, 0)}",
                                                        isAr
                                                    ),
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = GreenEmerald,
                                                    maxLines = 1,
                                                    softWrap = false
                                                )
                                                Text(
                                                    text = t(
                                                        "• صافي متوقع: ${formatEgp(empNet, isAr, 0)}",
                                                        "• Net: ${formatEgp(empNet, isAr, 0)}",
                                                        isAr
                                                    ),
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = GreenEmerald,
                                                    maxLines = 1,
                                                    softWrap = false
                                                )
                                            }
                                        }
                                    }
                                    if (empCanEdit) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.10f))
                                                .border(
                                                    width = 0.8.dp,
                                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.25f),
                                                    shape = RoundedCornerShape(10.dp)
                                                )
                                                .clickable { viewModel.selectDashboardPayrollTarget(employee.id) }
                                                .padding(horizontal = 8.dp, vertical = 6.dp)
                                                .testTag("dash_emp_editable_${employee.code}"),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = t("تعديل متاح", "Editable", isAr),
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.primary,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                    }
                                    if (currentRec != null && currentRec.hasOvertime) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(Color(0xFF0D9488).copy(alpha = 0.10f))
                                                .padding(horizontal = 8.dp, vertical = 6.dp)
                                        ) {
                                            Text(
                                                text = t("إضافي: ${currentRec.overtimeHours}س", "OT: ${currentRec.overtimeHours}h", isAr),
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color(0xFF0D9488),
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                    }
                                    if (currentRec != null && currentRec.hasNightShift) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(PurpleAccent.copy(alpha = 0.10f))
                                                .padding(horizontal = 8.dp, vertical = 6.dp)
                                        ) {
                                            Text(
                                                text = t("سهر: ${currentRec.nightShiftHours}س", "Night: ${currentRec.nightShiftHours}h", isAr),
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = PurpleAccent,
                                                maxLines = 1,
                                                softWrap = false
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

    if (commentToReply != null) {
        val targetComment = commentToReply!!
        var replyInput by remember(targetComment.id) { mutableStateOf(targetComment.adminReply) }
        AlertDialog(
            onDismissRequest = { commentToReply = null },
            title = {
                Text(
                    text = t("الرد على تعليق ${targetComment.employeeName}", "Reply to ${targetComment.employeeName}", isAr),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${targetComment.date} (${targetComment.employeeCode})", fontSize = 11.sp, color = NavyPrimary, fontWeight = FontWeight.Bold)
                    Text(targetComment.commentText, fontSize = 12.sp)
                    OutlinedTextField(
                        value = replyInput,
                        onValueChange = { replyInput = it },
                        label = { Text(t("رد الأدمن", "Admin Reply", isAr)) },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.replyToEmployeeComment(targetComment.id, replyInput.trim(), "RESOLVED") { res ->
                            res.fold(
                                onSuccess = {
                                    Toast.makeText(context, t("تم إرسال الرد بنجاح", "Reply saved", isAr), Toast.LENGTH_SHORT).show()
                                    commentToReply = null
                                },
                                onFailure = { err ->
                                    Toast.makeText(context, err.localizedMessage ?: "Error", Toast.LENGTH_LONG).show()
                                }
                            )
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = GreenEmerald),
                    modifier = Modifier.testTag("reply_save_btn")
                ) {
                    Text(t("حفظ الرد", "Save Reply", isAr))
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(
                        onClick = {
                            viewModel.deleteEmployeeCommentAsAdmin(targetComment.id) { res ->
                                res.fold(
                                    onSuccess = {
                                        Toast.makeText(context, t("تم حذف التعليق والاستفسار بالكامل", "Comment & inquiry deleted", isAr), Toast.LENGTH_SHORT).show()
                                        commentToReply = null
                                    },
                                    onFailure = { err ->
                                        Toast.makeText(context, err.localizedMessage ?: "Error", Toast.LENGTH_LONG).show()
                                    }
                                )
                            }
                        },
                        modifier = Modifier.testTag("reply_delete_comment_btn")
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = null, tint = RedCrimson, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(t("حذف التعليق كله", "Delete All", isAr), color = RedCrimson, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(onClick = { commentToReply = null }) {
                        Text(t("إلغاء", "Cancel", isAr))
                    }
                }
            }
        )
    }

    if (showAnnouncementDialog) {
        var noticeInput by remember(adminAnnouncement) { mutableStateOf(adminAnnouncement) }
        AlertDialog(
            onDismissRequest = { showAnnouncementDialog = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Campaign, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(t("تعميم إداري لجميع الموظفين", "Admin Broadcast Notice", isAr), fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = t("يظهر التعميم أعلى لوحة تحكم كل موظف مباشرة.", "Displayed at the top of every employee's dashboard.", isAr),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = noticeInput,
                        onValueChange = { if (it.length <= 500) noticeInput = it },
                        label = { Text(t("نص التعميم (حتى 500 حرف)", "Notice text", isAr)) },
                        minLines = 3,
                        maxLines = 5,
                        modifier = Modifier.fillMaxWidth().testTag("dash_announcement_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.publishAdminAnnouncement(noticeInput) { res ->
                            res.fold(
                                onSuccess = {
                                    Toast.makeText(
                                        context,
                                        if (noticeInput.isBlank()) t("تم مسح التعميم", "Notice cleared", isAr)
                                        else t("تم نشر التعميم بنجاح", "Notice published", isAr),
                                        Toast.LENGTH_SHORT
                                    ).show()
                                    showAnnouncementDialog = false
                                },
                                onFailure = { err ->
                                    Toast.makeText(context, err.localizedMessage ?: "Error", Toast.LENGTH_LONG).show()
                                }
                            )
                        }
                    },
                    modifier = Modifier.testTag("dash_announcement_save_btn")
                ) {
                    Text(t("نشر وحفظ", "Publish", isAr))
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (adminAnnouncement.isNotBlank()) {
                        TextButton(
                            onClick = {
                                viewModel.publishAdminAnnouncement("") {
                                    showAnnouncementDialog = false
                                }
                            }
                        ) {
                            Text(t("مسح", "Clear", isAr), color = RedCrimson)
                        }
                    }
                    OutlinedButton(onClick = { showAnnouncementDialog = false }) {
                        Text(t("إلغاء", "Cancel", isAr))
                    }
                }
            }
        )
    }

    if (showNotificationsDialog) {
        NotificationsDialog(
            notifications = inAppNotifications,
            unreadCount = unreadNotificationsCount,
            isAr = isAr,
            onSelectNotification = { item ->
                showNotificationsDialog = false
                viewModel.openNotification(item)
            },
            onMarkAllRead = { viewModel.markAllNotificationsRead() },
            onClearAll = { viewModel.clearAllNotifications() },
            onDismiss = { showNotificationsDialog = false }
        )
    }

    quickEditingEmployee?.let { emp ->
        val empProfile = remember(emp, allSalaryProfiles) {
            AttendanceRepository.resolveProfileForEmployee(emp, allSalaryProfiles)
        }
        EditDayAttendanceDialog(
            employee = emp,
            date = viewModel.todayDate,
            currentRecord = quickEditingRecord,
            symbols = symbols,
            weeklyRestDays = weeklyRestDays,
            holidays = allHolidays,
            standardCheckOutTime = standardCheckOutTime,
            standardCheckInTime = standardCheckInTime,
            salaryProfile = empProfile,
            onDismiss = {
                quickEditingEmployee = null
                quickEditingRecord = null
            },
            onSave = { updated ->
                viewModel.saveDayAttendance(updated) {
                    quickEditingEmployee = null
                    quickEditingRecord = null
                }
            },
            onDelete = {
                viewModel.deleteDayAttendance(emp.id, viewModel.todayDate) {
                    quickEditingEmployee = null
                    quickEditingRecord = null
                }
            }
        )
    }
}

@Composable
private fun ForecastMetricPill(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.padding(horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = label,
            fontSize = 10.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            fontSize = 12.sp,
            fontWeight = FontWeight.Black,
            color = color,
            maxLines = 1
        )
    }
}
