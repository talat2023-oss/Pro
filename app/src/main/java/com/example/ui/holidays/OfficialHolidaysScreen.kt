package com.example.ui.holidays

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Update
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDatePickerState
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.Holiday
import com.example.data.model.HolidayAuditLogEntity
import com.example.ui.MainViewModel
import com.example.ui.components.ConfirmDeleteDialog
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.BlueInfo
import com.example.ui.theme.GreenEmerald
import com.example.ui.theme.LocalAppLocale
import com.example.ui.theme.LocalThemeHeroGradient
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.PurpleAccent
import com.example.ui.theme.RedCrimson
import com.example.ui.theme.TealAccent
import com.example.ui.theme.t
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

private enum class HolidayFilterTab {
    ALL, CONFIRMED, EXPECTED, SHIFTED, COMPANY
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun OfficialHolidaysScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val isAr = LocalAppLocale.current.isArabic
    val isEmployeeMode by viewModel.isEmployeeMode.collectAsStateWithLifecycle()
    val holidays by viewModel.allHolidays.collectAsStateWithLifecycle()
    val auditLogs by viewModel.allHolidayAuditLogs.collectAsStateWithLifecycle()
    val autoSyncEnabled by viewModel.holidayAutoSyncEnabled.collectAsStateWithLifecycle()
    val lastSyncMs by viewModel.lastHolidaySyncMs.collectAsStateWithLifecycle()
    val lastSyncSource by viewModel.lastHolidaySyncSource.collectAsStateWithLifecycle()
    val lastSyncError by viewModel.lastHolidaySyncError.collectAsStateWithLifecycle()
    val syncBusy by viewModel.holidaySyncBusy.collectAsStateWithLifecycle()
    val isOnline by viewModel.isNetworkOnline.collectAsStateWithLifecycle()
    val retroactivePrompt by viewModel.pendingRetroactiveHolidayPrompt.collectAsStateWithLifecycle()

    var activeFilter by remember { mutableStateOf(HolidayFilterTab.ALL) }
    var showAddEditDialog by remember { mutableStateOf(false) }
    var editingHoliday by remember { mutableStateOf<Holiday?>(null) }
    var defaultCompanyException by remember { mutableStateOf(false) }
    var shiftingHoliday by remember { mutableStateOf<Holiday?>(null) }
    var deletingHoliday by remember { mutableStateOf<Holiday?>(null) }
    var showAuditLogDialog by remember { mutableStateOf(false) }

    val confirmedCount = remember(holidays) { holidays.count { it.isConfirmed() } }
    val expectedCount = remember(holidays) { holidays.count { it.isExpected() } }
    val shiftedCount = remember(holidays) { holidays.count { it.isShifted() } }
    val companyCount = remember(holidays) { holidays.count { it.isCompanyException } }

    val filteredHolidays = remember(holidays, activeFilter) {
        val list = when (activeFilter) {
            HolidayFilterTab.ALL -> holidays
            HolidayFilterTab.CONFIRMED -> holidays.filter { it.isConfirmed() }
            HolidayFilterTab.EXPECTED -> holidays.filter { it.isExpected() }
            HolidayFilterTab.SHIFTED -> holidays.filter { it.isShifted() }
            HolidayFilterTab.COMPANY -> holidays.filter { it.isCompanyException }
        }
        list.sortedBy { it.date }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.navigationBars,
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0, 0, 0, 0),
                title = {
                    Text(
                        text = t("إدارة العطلات الرسمية", "Official Holidays", isAr),
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Black
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.size(48.dp).testTag("official_holidays_back_btn")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = t("رجوع", "Back", isAr)
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = { showAuditLogDialog = true },
                        modifier = Modifier.size(48.dp).testTag("holiday_audit_log_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.History,
                            contentDescription = t("سجل التعديلات", "Audit Log", isAr)
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .testTag("official_holidays_list"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Smart Egypt Auto-Sync Banner Card
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(Brush.linearGradient(LocalThemeHeroGradient.current))
                        .padding(16.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = if (isOnline) Icons.Default.CloudDone else Icons.Default.CloudOff,
                                    contentDescription = null,
                                    tint = if (isOnline) Color(0xFF6EE7B7) else Color(0xFFFDE68A),
                                    modifier = Modifier.size(22.dp)
                                )
                                Column {
                                    Text(
                                        text = t("العطلات الرسمية — جمهورية مصر العربية", "Egypt Official Holidays Engine", isAr),
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Black,
                                        color = Color.White
                                    )
                                    Text(
                                        text = if (isOnline) {
                                            t(
                                                "متصل • مزامنة مع مجلس الوزراء والمصادر الرسمية (يعمل دون إنترنت)",
                                                "Online • Synced with official Egypt sources (offline ready)",
                                                isAr
                                            )
                                        } else {
                                            t(
                                                "وضع عدم الاتصال • يعمل من آخر نسخة محفوظة محلياً",
                                                "Offline mode • Using last cached local database",
                                                isAr
                                            )
                                        },
                                        fontSize = 11.sp,
                                        color = Color.White.copy(alpha = 0.88f)
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            HolidaySummaryChip(t("الإجمالي", "Total", isAr), "${holidays.size}", Color.White, Modifier.weight(1f))
                            HolidaySummaryChip(t("مؤكدة", "Confirmed", isAr), "$confirmedCount", Color(0xFF6EE7B7), Modifier.weight(1f))
                            HolidaySummaryChip(t("متوقعة", "Expected", isAr), "$expectedCount", Color(0xFFFDE68A), Modifier.weight(1f))
                            HolidaySummaryChip(t("مرحّلة", "Shifted", isAr), "$shiftedCount", Color(0xFF93C5FD), Modifier.weight(1f))
                        }

                        HorizontalDivider(color = Color.White.copy(alpha = 0.2f))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = t("التحديث التلقائي عند التشغيل والدورية", "Auto-Sync on Startup & Periodic", isAr),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                                val syncTimeText = if (lastSyncMs > 0L) formatTimestamp(lastSyncMs) else t("لم تتم المزامنة بعد", "Never", isAr)
                                Text(
                                    text = t("آخر تحديث: $syncTimeText", "Last sync: $syncTimeText", isAr) +
                                        if (lastSyncSource.isNotBlank()) " • $lastSyncSource" else "",
                                    fontSize = 10.sp,
                                    color = Color.White.copy(alpha = 0.8f)
                                )
                                if (lastSyncError.isNotBlank()) {
                                    Text(
                                        text = lastSyncError,
                                        fontSize = 10.sp,
                                        color = Color(0xFFFDE68A),
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                            Switch(
                                checked = autoSyncEnabled,
                                onCheckedChange = { viewModel.setHolidayAutoSyncEnabled(it) },
                                enabled = !isEmployeeMode,
                                modifier = Modifier.testTag("holiday_autosync_switch")
                            )
                        }

                        if (!isEmployeeMode) {
                            Button(
                                onClick = {
                                    viewModel.syncEgyptOfficialHolidaysNow { res ->
                                        res.fold(
                                            onSuccess = { syncResult ->
                                                val sourceLabel = syncResult.sourcesSucceeded.firstOrNull()
                                                    ?: t("المصادر الرسمية", "Official sources", isAr)
                                                val msg = t(
                                                    "تم التحديث ($sourceLabel): +${syncResult.outcome.addedCount} جديدة، ${syncResult.outcome.updatedCount} محدّثة",
                                                    "Synced ($sourceLabel): +${syncResult.outcome.addedCount} added, ${syncResult.outcome.updatedCount} updated",
                                                    isAr
                                                )
                                                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                            },
                                            onFailure = { err ->
                                                Toast.makeText(
                                                    context,
                                                    err.localizedMessage ?: t("تم الإبقاء على النسخة المحلية", "Kept offline cache", isAr),
                                                    Toast.LENGTH_LONG
                                                ).show()
                                            }
                                        )
                                    }
                                },
                                enabled = !syncBusy,
                                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = NavyPrimary),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("holiday_sync_now_btn")
                            ) {
                                if (syncBusy) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = NavyPrimary)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(t("جاري التحديث من المصادر الرسمية...", "Syncing from official sources...", isAr), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                } else {
                                    Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(17.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(t("تحديث من المصادر الرسمية الآن", "Sync Official Holidays Now", isAr), fontSize = 12.sp, fontWeight = FontWeight.Black)
                                }
                            }
                        }
                    }
                }
            }

            // Admin Quick Add Actions
            if (!isEmployeeMode) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                editingHoliday = null
                                defaultCompanyException = false
                                showAddEditDialog = true
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = TealAccent, contentColor = Color.White),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("add_official_holiday_btn")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(t("+ عطلة رسمية", "+ Official Holiday", isAr), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = {
                                editingHoliday = null
                                defaultCompanyException = true
                                showAddEditDialog = true
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("add_company_holiday_btn")
                        ) {
                            Icon(Icons.Default.Business, contentDescription = null, modifier = Modifier.size(16.dp), tint = PurpleAccent)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(t("+ عطلة شركة", "+ Company Day", isAr), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = PurpleAccent)
                        }
                    }
                }
            }

            // Filter Chips
            item {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        HolidayFilterTab.ALL to t("الكل (${holidays.size})", "All (${holidays.size})", isAr),
                        HolidayFilterTab.CONFIRMED to t("مؤكدة ($confirmedCount)", "Confirmed ($confirmedCount)", isAr),
                        HolidayFilterTab.EXPECTED to t("متوقعة - غير مؤكدة ($expectedCount)", "Expected ($expectedCount)", isAr),
                        HolidayFilterTab.SHIFTED to t("مرحّلة ($shiftedCount)", "Shifted ($shiftedCount)", isAr),
                        HolidayFilterTab.COMPANY to t("خاصة بالشركة ($companyCount)", "Company ($companyCount)", isAr)
                    ).forEach { (tab, label) ->
                        FilterChip(
                            selected = activeFilter == tab,
                            onClick = { activeFilter = tab },
                            label = { Text(label, fontSize = 11.sp, fontWeight = FontWeight.SemiBold) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = NavyPrimary,
                                selectedLabelColor = Color.White
                            ),
                            modifier = Modifier.testTag("holiday_filter_${tab.name}")
                        )
                    }
                }
            }

            // Important Policy Note
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = TealAccent.copy(alpha = 0.08f))
                ) {
                    Text(
                        text = t(
                            "ملاحظة: العطلات (المؤكدة) فقط تُستثنى تلقائياً من خصم رصيد الإجازات السنوية ومن خصم الإجازات المرضية وتُطبق على الحضور والمرتبات. العطلات (المتوقعة) تبقى للعلم حتى تأكيدها يدوياً أو بصدور القرار الرسمي.",
                            "Only CONFIRMED holidays are automatically excluded from annual leave quota & sick leave deductions across attendance, payroll, and reports.",
                            isAr
                        ),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TealAccent,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            if (filteredHolidays.isEmpty()) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = CardDefaults.outlinedCardBorder()
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.Event, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(34.dp))
                            Text(
                                text = t("لا توجد عطلات في هذا التصنيف حالياً.", "No holidays in this category.", isAr),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(filteredHolidays, key = { "${it.id}_${it.normalizedUidKey()}" }) { h ->
                    HolidayDashboardCard(
                        holiday = h,
                        isAdmin = !isEmployeeMode,
                        isAr = isAr,
                        onToggleConfirm = {
                            viewModel.confirmOrUnconfirmHoliday(h, confirm = !h.isConfirmed()) { res ->
                                res.fold(
                                    onSuccess = {
                                        Toast.makeText(
                                            context,
                                            if (!h.isConfirmed()) t("تم اعتماد العطلة رسمياً", "Holiday confirmed", isAr)
                                            else t("تمت إعادتها إلى متوقعة", "Reverted to expected", isAr),
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    },
                                    onFailure = { Toast.makeText(context, it.localizedMessage ?: "Error", Toast.LENGTH_LONG).show() }
                                )
                            }
                        },
                        onShift = { shiftingHoliday = h },
                        onEdit = {
                            editingHoliday = h
                            defaultCompanyException = h.isCompanyException
                            showAddEditDialog = true
                        },
                        onDelete = { deletingHoliday = h }
                    )
                }
            }
        }
    }

    if (showAddEditDialog) {
        AddEditOfficialHolidayDialog(
            existing = editingHoliday,
            defaultCompanyException = defaultCompanyException,
            isAr = isAr,
            onDismiss = { showAddEditDialog = false },
            onSave = { name, nameEn, startDate, endDate, type, status, sourceName, isCompanyExc, notes ->
                viewModel.addOrUpdateOfficialHoliday(
                    existing = editingHoliday,
                    name = name,
                    nameEn = nameEn,
                    startDate = startDate,
                    endDate = endDate,
                    holidayType = type,
                    status = status,
                    sourceName = sourceName,
                    isCompanyException = isCompanyExc,
                    notes = notes
                ) { res ->
                    res.fold(
                        onSuccess = {
                            showAddEditDialog = false
                            Toast.makeText(context, t("تم حفظ العطلة الرسمية", "Holiday saved", isAr), Toast.LENGTH_SHORT).show()
                        },
                        onFailure = { err ->
                            Toast.makeText(context, err.localizedMessage ?: "Error", Toast.LENGTH_LONG).show()
                        }
                    )
                }
            }
        )
    }

    shiftingHoliday?.let { target ->
        ShiftHolidayDialog(
            holiday = target,
            isAr = isAr,
            onDismiss = { shiftingHoliday = null },
            onConfirmShift = { newStart, newEnd, notes ->
                viewModel.shiftPostponedHoliday(
                    holiday = target,
                    newStartDate = newStart,
                    newEndDate = newEnd,
                    notes = notes
                ) { res ->
                    res.fold(
                        onSuccess = {
                            shiftingHoliday = null
                            Toast.makeText(context, t("تم ترحيل موعد العطلة وتحديث التقويم", "Holiday date shifted", isAr), Toast.LENGTH_SHORT).show()
                        },
                        onFailure = { err ->
                            Toast.makeText(context, err.localizedMessage ?: "Error", Toast.LENGTH_LONG).show()
                        }
                    )
                }
            }
        )
    }

    deletingHoliday?.let { target ->
        ConfirmDeleteDialog(
            title = t("حذف العطلة الرسمية", "Delete Official Holiday", isAr),
            message = t(
                "هل تريد حذف (${target.name}) بتاريخ ${target.date}؟ لن تتم إضافتها مجدداً عند المزامنة التلقائية.",
                "Delete ${target.name} (${target.date})? Auto-sync will remember this deletion.",
                isAr
            ),
            onConfirm = {
                viewModel.deleteOfficialHoliday(target) { res ->
                    res.fold(
                        onSuccess = {
                            deletingHoliday = null
                            Toast.makeText(context, t("تم حذف العطلة", "Holiday deleted", isAr), Toast.LENGTH_SHORT).show()
                        },
                        onFailure = { Toast.makeText(context, it.localizedMessage ?: "Error", Toast.LENGTH_LONG).show() }
                    )
                }
            },
            onDismiss = { deletingHoliday = null }
        )
    }

    if (showAuditLogDialog) {
        HolidayAuditLogDialog(
            logs = auditLogs,
            isAr = isAr,
            onDismiss = { showAuditLogDialog = false }
        )
    }

    retroactivePrompt?.let { prompt ->
        AlertDialog(
            onDismissRequest = { viewModel.dismissRetroactiveHolidayPrompt() },
            title = {
                Text(
                    text = t("إجازات متداخلة مع العطلة المعتمدة", "Overlapping Leaves Detected", isAr),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Black
                )
            },
            text = {
                Text(
                    text = t(
                        "توجد ${prompt.affectedOpenLeavesCount} إجازة مسجلة في السنة الحالية (${prompt.affectedYear}) تتقاطع مع عطلة (${prompt.holiday.name}). هل تريد إعادة احتساب خصم الأيام لهذه الإجازات الآن؟ لن تتأثر السنوات السابقة أبداً.",
                        "Found ${prompt.affectedOpenLeavesCount} leave record(s) in ${prompt.affectedYear} overlapping with (${prompt.holiday.name}). Recalculate working-day deductions for the current year now? Prior years remain locked.",
                        isAr
                    ),
                    fontSize = 12.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.applyRetroactiveHolidayRecalculation(prompt) { res ->
                            res.fold(
                                onSuccess = { updated ->
                                    Toast.makeText(
                                        context,
                                        t("تمت إعادة احتساب $updated إجازة في ${prompt.affectedYear}", "Recalculated $updated leave(s)", isAr),
                                        Toast.LENGTH_LONG
                                    ).show()
                                },
                                onFailure = { Toast.makeText(context, it.localizedMessage ?: "Error", Toast.LENGTH_LONG).show() }
                            )
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = GreenEmerald, contentColor = Color.White),
                    modifier = Modifier.testTag("confirm_retroactive_recalc_btn")
                ) {
                    Text(t("نعم، إعادة الاحتساب الآن", "Yes, Recalculate", isAr))
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissRetroactiveHolidayPrompt() }) {
                    Text(t("إبقاء السجلات كما هي", "Keep Existing", isAr))
                }
            }
        )
    }
}

@Composable
private fun HolidaySummaryChip(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(Color.White.copy(alpha = 0.14f))
            .padding(vertical = 6.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(value, fontSize = 14.sp, fontWeight = FontWeight.Black, color = accent)
        Text(label, fontSize = 10.sp, color = Color.White.copy(alpha = 0.9f))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HolidayDashboardCard(
    holiday: Holiday,
    isAdmin: Boolean,
    isAr: Boolean,
    onToggleConfirm: () -> Unit,
    onShift: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val isConfirmed = holiday.isConfirmed()
    val statusColor = if (isConfirmed) GreenEmerald else AmberWarning
    val typeLabel = when {
        holiday.isCompanyException || holiday.holidayType == Holiday.TYPE_COMPANY_EXCEPTIONAL ->
            t("عطلة شركة استثنائية", "Company Exceptional", isAr)
        holiday.holidayType == Holiday.TYPE_SHIFTED ->
            t("عطلة مرحّلة", "Shifted Holiday", isAr)
        holiday.holidayType == Holiday.TYPE_RELIGIOUS ->
            t("عطلة دينية", "Religious Holiday", isAr)
        else ->
            t("عطلة وطنية رسمية", "National Holiday", isAr)
    }
    val typeColor = when {
        holiday.isCompanyException || holiday.holidayType == Holiday.TYPE_COMPANY_EXCEPTIONAL -> PurpleAccent
        holiday.holidayType == Holiday.TYPE_SHIFTED -> BlueInfo
        holiday.holidayType == Holiday.TYPE_RELIGIOUS -> AmberWarning
        else -> TealAccent
    }
    val dateRangeText = if (holiday.isMultiDay()) {
        "${holiday.date}  →  ${holiday.effectiveEndDate()}"
    } else {
        holiday.date
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("holiday_card_${holiday.normalizedUidKey()}"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = CardDefaults.outlinedCardBorder()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = if (!isAr && holiday.nameEn.isNotBlank()) holiday.nameEn else holiday.name,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Black,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (holiday.nameEn.isNotBlank() && isAr) {
                        Text(
                            text = holiday.nameEn,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(Icons.Default.CalendarToday, contentDescription = null, tint = TealAccent, modifier = Modifier.size(13.dp))
                        Text(
                            text = dateRangeText,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = TealAccent
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(statusColor.copy(alpha = 0.14f))
                        .border(1.dp, statusColor.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = if (isConfirmed) t("مؤكدة ✓", "Confirmed ✓", isAr) else t("متوقعة (غير مؤكدة)", "Expected", isAr),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Black,
                        color = statusColor
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(typeColor.copy(alpha = 0.12f))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(typeLabel, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = typeColor)
                }
                if (holiday.isManuallyModified) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(NavyPrimary.copy(alpha = 0.12f))
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(t("معدّلة يدوياً (محمية)", "Manual Protected", isAr), fontSize = 10.sp, fontWeight = FontWeight.Bold, color = NavyPrimary)
                    }
                }
            }

            if (holiday.originalDate.isNotBlank() && holiday.originalDate != holiday.date) {
                Text(
                    text = t("التاريخ الأصلي قبل الترحيل: ${holiday.originalDate}", "Original date: ${holiday.originalDate}", isAr),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = BlueInfo
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                if (holiday.sourceName.isNotBlank()) {
                    Text(
                        text = t("المصدر: ${holiday.sourceName}", "Source: ${holiday.sourceName}", isAr),
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (holiday.confirmedByAdminName.isNotBlank()) {
                    Text(
                        text = t("اعتمدت بواسطة: ${holiday.confirmedByAdminName}", "Confirmed by: ${holiday.confirmedByAdminName}", isAr),
                        fontSize = 10.sp,
                        color = GreenEmerald,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                if (holiday.lastUpdatedAt > 0L) {
                    Text(
                        text = t("آخر تحديث: ${formatTimestamp(holiday.lastUpdatedAt)}", "Updated: ${formatTimestamp(holiday.lastUpdatedAt)}", isAr),
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (holiday.notes.isNotBlank()) {
                    Text(
                        text = holiday.notes,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            if (isAdmin) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedButton(
                        onClick = onToggleConfirm,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.heightIn(min = 48.dp).testTag("toggle_confirm_holiday_${holiday.id}")
                    ) {
                        Icon(
                            imageVector = if (isConfirmed) Icons.Default.Schedule else Icons.Default.Verified,
                            contentDescription = null,
                            tint = if (isConfirmed) AmberWarning else GreenEmerald,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (isConfirmed) t("إلغاء التأكيد", "Unconfirm", isAr) else t("تأكيد رسمي", "Confirm", isAr),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isConfirmed) AmberWarning else GreenEmerald
                        )
                    }

                    OutlinedButton(
                        onClick = onShift,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.heightIn(min = 48.dp).testTag("shift_holiday_${holiday.id}")
                    ) {
                        Icon(Icons.Default.Update, contentDescription = null, tint = BlueInfo, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(t("ترحيل", "Shift", isAr), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = BlueInfo)
                    }

                    OutlinedButton(
                        onClick = onEdit,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.heightIn(min = 48.dp).testTag("edit_holiday_${holiday.id}")
                    ) {
                        Icon(Icons.Default.Edit, contentDescription = null, tint = NavyPrimary, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(t("تعديل", "Edit", isAr), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = NavyPrimary)
                    }

                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.size(48.dp).testTag("delete_holiday_${holiday.id}")
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = t("حذف العطلة", "Delete Holiday", isAr), tint = RedCrimson)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun AddEditOfficialHolidayDialog(
    existing: Holiday?,
    defaultCompanyException: Boolean,
    isAr: Boolean,
    onDismiss: () -> Unit,
    onSave: (
        name: String,
        nameEn: String,
        startDate: String,
        endDate: String,
        type: String,
        status: String,
        sourceName: String,
        isCompanyExc: Boolean,
        notes: String
    ) -> Unit
) {
    var name by remember(existing) { mutableStateOf(existing?.name.orEmpty()) }
    var nameEn by remember(existing) { mutableStateOf(existing?.nameEn.orEmpty()) }
    var startDate by remember(existing) {
        mutableStateOf(
            existing?.date ?: SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        )
    }
    var endDate by remember(existing) { mutableStateOf(existing?.endDate.orEmpty()) }
    var isCompanyExc by remember(existing, defaultCompanyException) {
        mutableStateOf(existing?.isCompanyException ?: defaultCompanyException)
    }
    var holidayType by remember(existing, defaultCompanyException) {
        mutableStateOf(
            existing?.holidayType ?: if (defaultCompanyException) Holiday.TYPE_COMPANY_EXCEPTIONAL else Holiday.TYPE_NATIONAL
        )
    }
    var status by remember(existing) { mutableStateOf(existing?.status ?: Holiday.STATUS_CONFIRMED) }
    var sourceName by remember(existing, defaultCompanyException) {
        mutableStateOf(
            existing?.sourceName ?: if (defaultCompanyException) "قرار إدارة الشركة" else "مجلس الوزراء المصري"
        )
    }
    var notes by remember(existing) { mutableStateOf(existing?.notes.orEmpty()) }
    var pickingFor by remember { mutableStateOf<String?>(null) }

    val dateFormatter = remember {
        SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
    }

    if (pickingFor != null) {
        val seed = if (pickingFor == "START") startDate else endDate.ifBlank { startDate }
        val initMs = runCatching { dateFormatter.parse(seed)?.time }.getOrNull() ?: System.currentTimeMillis()
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = initMs)
        DatePickerDialog(
            onDismissRequest = { pickingFor = null },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { ms ->
                        val picked = dateFormatter.format(Date(ms))
                        if (pickingFor == "START") {
                            startDate = picked
                            if (endDate.isNotBlank() && endDate < picked) endDate = picked
                        } else {
                            endDate = if (picked < startDate) startDate else picked
                        }
                    }
                    pickingFor = null
                }) { Text(t("تأكيد", "OK", isAr)) }
            },
            dismissButton = { TextButton(onClick = { pickingFor = null }) { Text(t("إلغاء", "Cancel", isAr)) } }
        ) { DatePicker(state = pickerState) }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (existing == null) t("إضافة عطلة رسمية / شركة", "Add Official / Company Holiday", isAr)
                else t("تعديل بيانات العطلة", "Edit Holiday", isAr),
                fontSize = 15.sp,
                fontWeight = FontWeight.Black
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(t("اسم العطلة (عربي)", "Holiday Name (AR)", isAr), fontSize = 11.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("holiday_name_input")
                )
                OutlinedTextField(
                    value = nameEn,
                    onValueChange = { nameEn = it },
                    label = { Text(t("اسم العطلة (إنجليزي اختياري)", "Holiday Name (EN optional)", isAr), fontSize = 11.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { pickingFor = "START" },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) {
                        Column {
                            Text(t("تاريخ البداية", "Start Date", isAr), fontSize = 9.sp)
                            Text(startDate, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    OutlinedButton(
                        onClick = { pickingFor = "END" },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) {
                        Column {
                            Text(t("النهاية (اختياري)", "End (Optional)", isAr), fontSize = 9.sp)
                            Text(endDate.ifBlank { t("يوم واحد", "Single day", isAr) }, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                if (endDate.isNotBlank()) {
                    TextButton(onClick = { endDate = "" }, modifier = Modifier.align(Alignment.End)) {
                        Text(t("جعلها يوماً واحداً فقط", "Make single day", isAr), fontSize = 11.sp, color = RedCrimson)
                    }
                }

                Text(t("نوع العطلة:", "Holiday Type:", isAr), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        Holiday.TYPE_NATIONAL to t("وطنية", "National", isAr),
                        Holiday.TYPE_RELIGIOUS to t("دينية", "Religious", isAr),
                        Holiday.TYPE_COMPANY_EXCEPTIONAL to t("خاصة بالشركة", "Company", isAr)
                    ).forEach { (key, label) ->
                        FilterChip(
                            selected = holidayType == key,
                            onClick = {
                                holidayType = key
                                isCompanyExc = (key == Holiday.TYPE_COMPANY_EXCEPTIONAL)
                            },
                            label = { Text(label, fontSize = 11.sp) }
                        )
                    }
                }

                Text(t("حالة الاعتماد:", "Confirmation Status:", isAr), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = status == Holiday.STATUS_CONFIRMED,
                        onClick = { status = Holiday.STATUS_CONFIRMED },
                        label = { Text(t("مؤكدة رسمياً", "Confirmed", isAr), fontSize = 11.sp) },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = GreenEmerald, selectedLabelColor = Color.White)
                    )
                    FilterChip(
                        selected = status == Holiday.STATUS_EXPECTED,
                        onClick = { status = Holiday.STATUS_EXPECTED },
                        label = { Text(t("متوقعة (غير مؤكدة)", "Expected", isAr), fontSize = 11.sp) },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = AmberWarning, selectedLabelColor = Color.White)
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = isCompanyExc,
                        onCheckedChange = {
                            isCompanyExc = it
                            if (it) holidayType = Holiday.TYPE_COMPANY_EXCEPTIONAL
                        }
                    )
                    Text(t("عطلة استثنائية خاصة بالشركة فقط", "Company-specific exceptional holiday", isAr), fontSize = 11.sp)
                }

                OutlinedTextField(
                    value = sourceName,
                    onValueChange = { sourceName = it },
                    label = { Text(t("مصدر الإعلان", "Announcement Source", isAr), fontSize = 11.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text(t("ملاحظات (اختياري)", "Notes (optional)", isAr), fontSize = 11.sp) },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(name, nameEn, startDate, endDate, holidayType, status, sourceName, isCompanyExc, notes)
                },
                colors = ButtonDefaults.buttonColors(containerColor = TealAccent, contentColor = Color.White),
                modifier = Modifier.testTag("save_official_holiday_btn")
            ) {
                Text(t("حفظ", "Save", isAr))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(t("إلغاء", "Cancel", isAr)) }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ShiftHolidayDialog(
    holiday: Holiday,
    isAr: Boolean,
    onDismiss: () -> Unit,
    onConfirmShift: (newStartDate: String, newEndDate: String, notes: String) -> Unit
) {
    var newStart by remember(holiday) { mutableStateOf(holiday.date) }
    var newEnd by remember(holiday) { mutableStateOf(holiday.endDate) }
    var notes by remember(holiday) { mutableStateOf("") }
    var pickingFor by remember { mutableStateOf<String?>(null) }

    val dateFormatter = remember {
        SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
    }

    if (pickingFor != null) {
        val seed = if (pickingFor == "START") newStart else newEnd.ifBlank { newStart }
        val initMs = runCatching { dateFormatter.parse(seed)?.time }.getOrNull() ?: System.currentTimeMillis()
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = initMs)
        DatePickerDialog(
            onDismissRequest = { pickingFor = null },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { ms ->
                        val picked = dateFormatter.format(Date(ms))
                        if (pickingFor == "START") {
                            newStart = picked
                            if (newEnd.isNotBlank() && newEnd < picked) newEnd = picked
                        } else {
                            newEnd = if (picked < newStart) newStart else picked
                        }
                    }
                    pickingFor = null
                }) { Text(t("تأكيد", "OK", isAr)) }
            },
            dismissButton = { TextButton(onClick = { pickingFor = null }) { Text(t("إلغاء", "Cancel", isAr)) } }
        ) { DatePicker(state = pickerState) }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(t("ترحيل موعد العطلة", "Shift / Postpone Holiday", isAr), fontSize = 15.sp, fontWeight = FontWeight.Black)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = t("العطلة: ${holiday.name} (الحالي: ${holiday.date})", "Holiday: ${holiday.name} (${holiday.date})", isAr),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = NavyPrimary
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { pickingFor = "START" },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) {
                        Column {
                            Text(t("الموعد الجديد", "New Start", isAr), fontSize = 9.sp)
                            Text(newStart, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    OutlinedButton(
                        onClick = { pickingFor = "END" },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) {
                        Column {
                            Text(t("النهاية (اختياري)", "New End", isAr), fontSize = 9.sp)
                            Text(newEnd.ifBlank { t("يوم واحد", "Single", isAr) }, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text(t("سبب أو رقم قرار الترحيل (اختياري)", "Postponement decree / notes", isAr), fontSize = 11.sp) },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirmShift(newStart, newEnd, notes) },
                colors = ButtonDefaults.buttonColors(containerColor = BlueInfo, contentColor = Color.White),
                modifier = Modifier.testTag("confirm_shift_holiday_btn")
            ) {
                Text(t("اعتماد الترحيل", "Confirm Shift", isAr))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(t("إلغاء", "Cancel", isAr)) }
        }
    )
}

@Composable
private fun HolidayAuditLogDialog(
    logs: List<HolidayAuditLogEntity>,
    isAr: Boolean,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.History, contentDescription = null, tint = NavyPrimary)
                Text(t("سجل تعديلات العطلات (${logs.size})", "Holiday Audit Log (${logs.size})", isAr), fontSize = 15.sp, fontWeight = FontWeight.Black)
            }
        },
        text = {
            if (logs.isEmpty()) {
                Text(t("لا توجد تعديلات مسجلة بعد.", "No audit logs recorded yet.", isAr), fontSize = 12.sp)
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 380.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(logs, key = { it.id }) { log ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(log.holidayName, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = NavyPrimary)
                                Text(log.action, fontSize = 10.sp, fontWeight = FontWeight.Black, color = TealAccent)
                            }
                            Text(log.details, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface)
                            Text(
                                text = "${log.adminName} • ${formatTimestamp(log.timestamp)}",
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(t("إغلاق", "Close", isAr)) }
        }
    )
}

private fun formatTimestamp(ms: Long): String {
    if (ms <= 0L) return ""
    return runCatching {
        SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(ms))
    }.getOrDefault("")
}
