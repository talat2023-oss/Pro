package com.example.ui.leaves

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Warning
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.cloud.CloudLeaveRequest
import com.example.data.leaves.LeaveCalculator
import com.example.data.model.AttendanceSymbolItem
import com.example.data.model.Employee
import com.example.data.model.EmployeeYearLeaveBalance
import com.example.data.model.Holiday
import com.example.data.model.LeaveReportSummary
import com.example.ui.components.EmployeeAvatar
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.BlueInfo
import com.example.ui.theme.GreenEmerald
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.PurpleAccent
import com.example.ui.theme.RedCrimson
import com.example.ui.theme.TealAccent
import com.example.ui.theme.formatEgp
import com.example.ui.theme.t
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class AdminLeaveTypeOption(
    val code: String,
    val labelAr: String,
    val labelEn: String,
    val hintAr: String,
    val hintEn: String,
    val color: Color
)

fun buildAdminLeaveTypeOptions(
    symbols: List<AttendanceSymbolItem>,
    includeOther: Boolean = true
): List<AdminLeaveTypeOption> {
    val configuredLeaveOptions = symbols
        .filter { it.resolveCategory() in LeaveCalculator.LEAVE_CATEGORIES && it.code.isNotBlank() }
        .distinctBy { it.code.uppercase(Locale.US) }
        .sortedWith(compareBy<AttendanceSymbolItem> { it.sortOrder }.thenBy { it.code })
        .map { sym ->
            val cat = sym.resolveCategory()
            val (defaultHintAr, defaultHintEn) = when (cat) {
                AttendanceSymbolItem.CAT_LEAVE_ANNUAL ->
                    "تخصم من الرصيد السنوي" to "Deducted from Annual quota"
                AttendanceSymbolItem.CAT_LEAVE_CASUAL ->
                    "تخصم من الرصيد العارض" to "Deducted from Casual quota"
                AttendanceSymbolItem.CAT_LEAVE_SICK ->
                    "لا تخصم رصيداً • خصم 75% من أجر اليوم الأساسي" to "No quota deduction • 75% daily basic salary deducted"
                AttendanceSymbolItem.CAT_LEAVE_FACTORY ->
                    "تخصم من الرصيد السنوي وتسجل مستقلة" to "Deducted from Annual & tracked separately"
                else -> "رمز إجازة مخصص" to "Configured leave symbol"
            }
            AdminLeaveTypeOption(
                code = sym.code,
                labelAr = sym.titleAr.ifBlank { sym.code },
                labelEn = sym.titleEn.ifBlank { sym.titleAr.ifBlank { sym.code } },
                hintAr = sym.descriptionAr.ifBlank { defaultHintAr },
                hintEn = defaultHintEn,
                color = sym.parseColor()
            )
        }
    return if (includeOther) {
        configuredLeaveOptions + AdminLeaveTypeOption(
            code = LeaveCalculator.TYPE_OTHER,
            labelAr = "إجازة أخرى",
            labelEn = "Other Leave",
            hintAr = "تسجل تحت خانة (أخرى) بالنموذج الرسمي دون خصم سنوي أو عارضة",
            hintEn = "Checked as 'Other' on official form with no quota deduction",
            color = NavyPrimary
        )
    } else {
        configuredLeaveOptions
    }
}

fun leaveTypeDisplayLabel(
    code: String,
    isAr: Boolean,
    symbols: List<AttendanceSymbolItem> = AttendanceSymbolItem.DEFAULT_SYMBOLS
): String {
    val clean = code.trim()
    if (clean.equals(LeaveCalculator.TYPE_OTHER, ignoreCase = true)) {
        return t("إجازة أخرى (Other)", "Other Leave", isAr)
    }
    if (clean.equals(LeaveCalculator.TYPE_UNASSIGNED, ignoreCase = true) || clean.isEmpty()) {
        return t("لم يُحدد النوع بعد", "Type Pending Admin", isAr)
    }
    val exactMatch = symbols.firstOrNull { it.code.equals(clean, ignoreCase = true) }
    if (exactMatch != null) {
        val title = exactMatch.displayTitle(isAr).ifBlank { exactMatch.code }
        return "$title (${exactMatch.code})"
    }
    val bucket = LeaveCalculator.resolveCanonicalLeaveBucket(clean, symbols)
    val cat = LeaveCalculator.resolveLeaveCategory(clean, symbols)
    val catSym = cat?.let { targetCat ->
        symbols.filter { it.resolveCategory() == targetCat && it.code.isNotBlank() }
            .minByOrNull { it.sortOrder }
    }
    if (catSym != null) {
        val title = catSym.displayTitle(isAr).ifBlank { catSym.code }
        return "$title ($clean)"
    }
    return when (bucket) {
        LeaveCalculator.TYPE_ANNUAL -> t("إجازة سنوية ($clean)", "Annual Leave ($clean)", isAr)
        LeaveCalculator.TYPE_CASUAL -> t("إجازة عارضة ($clean)", "Casual Leave ($clean)", isAr)
        LeaveCalculator.TYPE_SICK -> t("إجازة مرضية ($clean)", "Sick Leave ($clean)", isAr)
        LeaveCalculator.TYPE_FACTORY -> t("إجازة مصنع ($clean)", "Factory Leave ($clean)", isAr)
        else -> clean
    }
}

fun formatReviewTimestamp(ms: Long): String {
    if (ms <= 0L) return ""
    return try {
        SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(ms))
    } catch (_: Exception) {
        ""
    }
}

@Composable
fun HeroMetricChip(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Color.White.copy(alpha = 0.14f))
            .padding(horizontal = 8.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(text = value, fontSize = 16.sp, fontWeight = FontWeight.Black, color = accent)
        Text(text = label, fontSize = 10.sp, color = Color.White.copy(alpha = 0.88f))
    }
}

@Composable
fun LeaveBalanceTableCard(
    balance: EmployeeYearLeaveBalance,
    isAdmin: Boolean,
    isAr: Boolean,
    onYearChange: ((Int) -> Unit)? = null,
    onEditQuotaClick: (() -> Unit)? = null,
    onAddAdjustmentClick: (() -> Unit)? = null,
    onAddDirectLeaveClick: (() -> Unit)? = null,
    onViewHistoryClick: (() -> Unit)? = null,
    onDeleteAdjustment: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("leave_balance_card_${balance.employeeCode}"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = CardDefaults.outlinedCardBorder()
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
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = t(
                            "أرصدة الإجازات — ${balance.employeeName.ifBlank { balance.employeeCode }}",
                            "Leave Balances — ${balance.employeeName.ifBlank { balance.employeeCode }}",
                            isAr
                        ),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Black,
                        color = MaterialTheme.colorScheme.primary
                    )
                    val exclTotal = balance.excludedWeekendDays + balance.excludedOfficialHolidayDays
                    Text(
                        text = t(
                            "كود: ${balance.employeeCode} • إجمالي: ${balance.totalLeaveDays} يوم • مخصوم من الرصيد: ${balance.totalDeductedDays} عمل" +
                                if (exclTotal > 0) " (مستبعد $exclTotal راحة/عطلة)" else "",
                            "Code: ${balance.employeeCode} • Total: ${balance.totalLeaveDays}d • Deducted: ${balance.totalDeductedDays} work d" +
                                if (exclTotal > 0) " ($exclTotal rest/hol excl.)" else "",
                            isAr
                        ),
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (onYearChange != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { onYearChange(balance.year - 1) },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Default.ChevronRight, contentDescription = t("السنة السابقة", "Prev year", isAr))
                        }
                        Text(
                            text = "${balance.year}",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Black,
                            color = MaterialTheme.colorScheme.primary
                        )
                        IconButton(
                            onClick = { onYearChange(balance.year + 1) },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Default.ChevronLeft, contentDescription = t("السنة التالية", "Next year", isAr))
                        }
                    }
                }
            }

            // 4-Column Balance Table (Exact Specification)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f), RoundedCornerShape(12.dp))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(NavyPrimary)
                        .padding(horizontal = 10.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = t("نوع الإجازة", "Type", isAr),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        modifier = Modifier.weight(1.1f)
                    )
                    Text(
                        text = t("الرصيد الأصلي", "Original", isAr),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = t("المستخدم", "Used", isAr),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = t("المتبقي", "Remaining", isAr),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        textAlign = TextAlign.End,
                        modifier = Modifier.weight(1.1f)
                    )
                }

                balance.tableRows.forEachIndexed { idx, row ->
                    val isNegative = (row.typeCode == LeaveCalculator.TYPE_ANNUAL && balance.annualRemaining < 0) ||
                        (row.typeCode == LeaveCalculator.TYPE_CASUAL && balance.casualRemaining < 0)
                    val rowBg = if (idx % 2 == 0) {
                        MaterialTheme.colorScheme.surface
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(rowBg)
                            .padding(horizontal = 10.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1.1f)) {
                            Text(
                                text = t(row.labelAr, row.labelEn, isAr),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            val note = if (isAr) row.noteAr else row.noteEn
                            if (note.isNotBlank()) {
                                Text(
                                    text = note,
                                    fontSize = 9.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Text(
                            text = row.originalQuotaText,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = row.usedText,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = row.remainingText,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Black,
                            textAlign = TextAlign.End,
                            color = when {
                                isNegative -> RedCrimson
                                row.typeCode == LeaveCalculator.TYPE_ANNUAL || row.typeCode == LeaveCalculator.TYPE_CASUAL -> GreenEmerald
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.weight(1.1f)
                        )
                    }
                    if (idx < balance.tableRows.lastIndex) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.16f))
                    }
                }
            }

            if (isAdmin && (onEditQuotaClick != null || onAddAdjustmentClick != null || onAddDirectLeaveClick != null)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (onEditQuotaClick != null) {
                        OutlinedButton(
                            onClick = onEditQuotaClick,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("edit_quota_btn_${balance.employeeCode}")
                        ) {
                            Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(t("تعديل الأرصدة", "Quotas", isAr), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    if (onAddAdjustmentClick != null) {
                        OutlinedButton(
                            onClick = onAddAdjustmentClick,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("adjust_balance_btn_${balance.employeeCode}")
                        ) {
                            Icon(Icons.Default.AddCircle, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(t("تسوية يدوية", "Adjust +/-", isAr), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    if (onAddDirectLeaveClick != null) {
                        Button(
                            onClick = onAddDirectLeaveClick,
                            colors = ButtonDefaults.buttonColors(containerColor = TealAccent, contentColor = Color.White),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("direct_leave_btn_${balance.employeeCode}")
                        ) {
                            Text(t("+ إجازة", "+ Leave", isAr), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            if (isAdmin && onViewHistoryClick != null) {
                OutlinedButton(
                    onClick = onViewHistoryClick,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("balance_view_history_btn_${balance.employeeCode}")
                ) {
                    Icon(Icons.Default.EventAvailable, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = t("عرض وحذف سجل إجازات الموظف", "View & Delete Employee Leave History", isAr),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            if (balance.adjustments.isNotEmpty()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                Text(
                    text = t("سجل التسويات اليدوية (${balance.adjustments.size}):", "Manual Adjustments (${balance.adjustments.size}):", isAr),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                balance.adjustments.forEach { adj ->
                    val signColor = if (adj.deltaDays >= 0) GreenEmerald else RedCrimson
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${if (adj.deltaDays >= 0) "+" else ""}${LeaveCalculator.formatDaysText(adj.deltaDays)} ${t("يوم", "d", isAr)} • ${if (adj.leaveType == "C") t("عارضة", "Casual", isAr) else t("سنوية", "Annual", isAr)}",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = signColor
                            )
                            Text(
                                text = "${adj.reason} • ${adj.adjustmentDate} (${adj.adminName})",
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (isAdmin && onDeleteAdjustment != null) {
                            IconButton(
                                onClick = { onDeleteAdjustment(adj.id) },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    Icons.Default.Delete,
                                    contentDescription = t("حذف التسوية", "Delete adjustment", isAr),
                                    tint = RedCrimson,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun LeaveRequestItemCard(
    request: CloudLeaveRequest,
    employeePhotoBase64: String = "",
    isAdmin: Boolean,
    isAr: Boolean,
    onOpenApproveOrEdit: () -> Unit,
    onReject: () -> Unit,
    onCancelApproved: () -> Unit,
    onDelete: () -> Unit,
    onOpenShinshinForm: (() -> Unit)? = null,
    symbols: List<AttendanceSymbolItem> = AttendanceSymbolItem.DEFAULT_SYMBOLS,
    weeklyRestDays: Set<Int> = LeaveCalculator.DEFAULT_WEEKLY_REST_DAYS,
    holidays: List<Holiday> = emptyList(),
    sickLeaveDeductionRate: Double = LeaveCalculator.SICK_SALARY_DEDUCTION_RATE
) {
    val breakdown = remember(request.startDate, request.endDate, weeklyRestDays, holidays) {
        LeaveCalculator.computeLeaveDayBreakdown(
            request.startDate,
            request.endDate.ifBlank { request.startDate },
            weeklyRestDays,
            holidays
        )
    }
    val daysCount = remember(request.startDate, request.endDate, request.daysCount, breakdown) {
        if (breakdown.totalDays > 0) breakdown.totalDays
        else if (request.daysCount > 0) request.daysCount
        else LeaveCalculator.countDaysInclusive(request.startDate, request.endDate.ifBlank { request.startDate }).coerceAtLeast(1)
    }
    val deductedCount = remember(request.deductedDays, breakdown) {
        if (breakdown.totalDays > 0) breakdown.workingDeductibleDays else request.deductedDays
    }
    val statusColor = when (request.status) {
        LeaveCalculator.STATUS_APPROVED -> GreenEmerald
        LeaveCalculator.STATUS_REJECTED -> RedCrimson
        LeaveCalculator.STATUS_CANCELLED -> MaterialTheme.colorScheme.onSurfaceVariant
        else -> AmberWarning
    }
    val statusLabel = when (request.status) {
        LeaveCalculator.STATUS_APPROVED -> t("مقبول ✓", "Approved ✓", isAr)
        LeaveCalculator.STATUS_REJECTED -> t("مرفوض ✕", "Rejected ✕", isAr)
        LeaveCalculator.STATUS_CANCELLED -> t("ملغى", "Cancelled", isAr)
        else -> t("قيد المراجعة", "Pending Review", isAr)
    }
    val typeColor = when (request.leaveType) {
        LeaveCalculator.TYPE_ANNUAL -> TealAccent
        LeaveCalculator.TYPE_CASUAL -> BlueInfo
        LeaveCalculator.TYPE_SICK -> AmberWarning
        LeaveCalculator.TYPE_FACTORY -> PurpleAccent
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val dateDisplay = if (request.endDate.isBlank() || request.endDate == request.startDate) {
        request.startDate
    } else {
        "${request.startDate}  →  ${request.endDate}"
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("leave_request_card_${request.id}"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = CardDefaults.outlinedCardBorder()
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
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    EmployeeAvatar(
                        name = request.employeeName.ifBlank { request.employeeCode },
                        code = request.employeeCode,
                        photoBase64 = employeePhotoBase64,
                        size = 40.dp,
                        enablePhotoZoom = true
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isAdmin) {
                                "${request.employeeName.ifBlank { request.employeeCode }} (${request.employeeCode})"
                            } else {
                                dateDisplay
                            },
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        val exclCount = (daysCount - deductedCount).coerceAtLeast(0)
                        val countSummary = if (exclCount > 0) {
                            t("إجمالي $daysCount ي • مخصوم $deductedCount عمل", "Total ${daysCount}d • Deducted ${deductedCount}w", isAr)
                        } else {
                            t("المدة: $daysCount يوم ($deductedCount عمل)", "Duration: ${daysCount}d ($deductedCount work)", isAr)
                        }
                        Text(
                            text = if (isAdmin) "$dateDisplay  •  $countSummary" else countSummary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = TealAccent
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(statusColor.copy(alpha = 0.14f))
                            .border(1.dp, statusColor.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = when (request.status) {
                                    LeaveCalculator.STATUS_APPROVED -> Icons.Default.CheckCircle
                                    LeaveCalculator.STATUS_REJECTED, LeaveCalculator.STATUS_CANCELLED -> Icons.Default.Close
                                    else -> Icons.Default.HourglassTop
                                },
                                contentDescription = null,
                                tint = statusColor,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(text = statusLabel, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = statusColor)
                        }
                    }

                    if ((!isAdmin && request.status == LeaveCalculator.STATUS_PENDING) || isAdmin) {
                        IconButton(
                            onClick = onDelete,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("delete_leave_btn_${request.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = t("حذف الطلب", "Delete Request", isAr),
                                tint = RedCrimson.copy(alpha = 0.85f),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            // Assigned Leave Type Pill & Override Tag
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(typeColor.copy(alpha = 0.12f))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = leaveTypeDisplayLabel(request.leaveType, isAr, symbols),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = typeColor
                    )
                }
                if (request.exceptionOverride) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(AmberWarning.copy(alpha = 0.14f))
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = t("موافقة استثنائية (رصيد سالب)", "Exceptional Override", isAr),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = AmberWarning
                        )
                    }
                }
            }

            if (request.reason.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                        .padding(10.dp)
                ) {
                    Text(
                        text = "${t("ملاحظات:", "Notes:", isAr)} ${request.reason}",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            if (request.attachmentImageBase64.isNotBlank()) {
                LeaveAttachmentPreviewStrip(
                    base64 = request.attachmentImageBase64,
                    isAr = isAr
                )
            }

            val resolvedBucket = LeaveCalculator.resolveCanonicalLeaveBucket(request.leaveType, symbols)
            if (request.status == LeaveCalculator.STATUS_APPROVED && resolvedBucket == LeaveCalculator.TYPE_SICK) {
                val sickPct = (sickLeaveDeductionRate.coerceIn(0.0, 1.0) * 100.0).toInt()
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(AmberWarning.copy(alpha = 0.12f))
                        .padding(horizontal = 10.dp, vertical = 7.dp)
                ) {
                    Text(
                        text = t(
                            "خصم الإجازة المرضية: $deductedCount يوم عمل × $sickPct% من الأجر اليومي الأساسي (مستبعد ${breakdown.weekendDays + breakdown.officialHolidayDays} راحة/عطلة رسمية) بدون خصم رصيد.",
                            "Sick leave deduction: $deductedCount work day(s) × $sickPct% daily basic (${breakdown.weekendDays + breakdown.officialHolidayDays} rest/holiday excluded), no quota deducted.",
                            isAr
                        ),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = AmberWarning
                    )
                }
            }

            // Reviewer Info & Decision Box
            val reviewDate = formatReviewTimestamp(request.reviewedAtMs)
            if (request.status != LeaveCalculator.STATUS_PENDING || request.adminReply.isNotBlank() || request.reviewedByName.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(statusColor.copy(alpha = 0.09f))
                        .border(1.dp, statusColor.copy(alpha = 0.3f), RoundedCornerShape(10.dp))
                        .padding(10.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        if (request.reviewedByName.isNotBlank()) {
                            Text(
                                text = t(
                                    "المسؤول: ${request.reviewedByName}${if (reviewDate.isNotBlank()) " • $reviewDate" else ""}",
                                    "Reviewed by: ${request.reviewedByName}${if (reviewDate.isNotBlank()) " • $reviewDate" else ""}",
                                    isAr
                                ),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = statusColor
                            )
                        }
                        if (request.adminReply.isNotBlank()) {
                            Text(
                                text = request.adminReply,
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        if (request.editHistory.isNotBlank()) {
                            Text(
                                text = "${t("سجل التعديلات:", "Edit Log:", isAr)} ${request.editHistory}",
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            if (isAdmin) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    when (request.status) {
                        LeaveCalculator.STATUS_PENDING -> {
                            Button(
                                onClick = onOpenApproveOrEdit,
                                colors = ButtonDefaults.buttonColors(containerColor = GreenEmerald, contentColor = Color.White),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1.3f)
                                    .heightIn(min = 48.dp)
                                    .testTag("approve_leave_btn_${request.id}")
                            ) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(t("اعتماد وتحديد النوع", "Approve & Assign Type", isAr), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = onReject,
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = RedCrimson),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(0.9f)
                                    .heightIn(min = 48.dp)
                                    .testTag("reject_leave_btn_${request.id}")
                            ) {
                                Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(t("رفض", "Reject", isAr), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        LeaveCalculator.STATUS_APPROVED -> {
                            OutlinedButton(
                                onClick = onOpenApproveOrEdit,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("edit_leave_btn_${request.id}")
                            ) {
                                Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(t("تعديل الإجازة", "Edit Leave", isAr), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = onCancelApproved,
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = RedCrimson),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("cancel_leave_btn_${request.id}")
                            ) {
                                Icon(Icons.Default.Warning, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(t("إلغاء واسترجاع الرصيد", "Cancel & Restore", isAr), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        else -> {
                            Button(
                                onClick = onOpenApproveOrEdit,
                                colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary, contentColor = Color.White),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("review_leave_btn_${request.id}")
                            ) {
                                Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(t("إعادة المراجعة والاعتماد", "Re-review & Approve", isAr), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            if (onOpenShinshinForm != null && (request.status == LeaveCalculator.STATUS_APPROVED || isAdmin)) {
                OutlinedButton(
                    onClick = onOpenShinshinForm,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("open_shinshin_form_btn_${request.id}")
                ) {
                    Icon(Icons.Default.Description, contentDescription = null, modifier = Modifier.size(16.dp), tint = NavyPrimary)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = t("معاينة وطباعة نموذج SHINSHIN الرسمي", "SHINSHIN Official Form Preview & Print", isAr),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = NavyPrimary
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LeaveReportsSection(
    summary: LeaveReportSummary,
    isAnnualMode: Boolean,
    onToggleAnnualMode: (Boolean) -> Unit,
    onPrevPeriod: () -> Unit,
    onNextPeriod: () -> Unit,
    selectedEmployeeFilter: String?,
    employeeOptions: List<Pair<String, String>>, // code to name
    employeePhotosByCode: Map<String, String> = emptyMap(),
    employees: List<Employee> = emptyList(),
    onSelectEmployeeFilter: (String?) -> Unit,
    onExportPdf: () -> Unit,
    onExportCsv: () -> Unit,
    isAr: Boolean,
    symbols: List<AttendanceSymbolItem> = AttendanceSymbolItem.DEFAULT_SYMBOLS
) {
    val annualSym = remember(symbols) {
        symbols.filter { it.resolveCategory() == AttendanceSymbolItem.CAT_LEAVE_ANNUAL && it.code.isNotBlank() }
            .minByOrNull { it.sortOrder }
    }
    val casualSym = remember(symbols) {
        symbols.filter { it.resolveCategory() == AttendanceSymbolItem.CAT_LEAVE_CASUAL && it.code.isNotBlank() }
            .minByOrNull { it.sortOrder }
    }
    val sickSym = remember(symbols) {
        symbols.filter { it.resolveCategory() == AttendanceSymbolItem.CAT_LEAVE_SICK && it.code.isNotBlank() }
            .minByOrNull { it.sortOrder }
    }
    val factorySym = remember(symbols) {
        symbols.filter { it.resolveCategory() == AttendanceSymbolItem.CAT_LEAVE_FACTORY && it.code.isNotBlank() }
            .minByOrNull { it.sortOrder }
    }
    val showAnnual = annualSym != null || summary.totalAnnualDays > 0
    val showCasual = casualSym != null || summary.totalCasualDays > 0
    val showSick = sickSym != null || summary.totalSickDays > 0
    val showFactory = factorySym != null || summary.totalFactoryDays > 0
    val annualLabel = annualSym?.displayTitle(isAr)?.ifBlank { t("سنوية", "Annual", isAr) } ?: t("سنوية", "Annual", isAr)
    val casualLabel = casualSym?.displayTitle(isAr)?.ifBlank { t("عارضة", "Casual", isAr) } ?: t("عارضة", "Casual", isAr)
    val sickLabel = sickSym?.displayTitle(isAr)?.ifBlank { t("مرضية", "Sick", isAr) } ?: t("مرضية", "Sick", isAr)
    val factoryLabel = factorySym?.displayTitle(isAr)?.ifBlank { t("مصنع", "Factory", isAr) } ?: t("مصنع", "Factory", isAr)
    val reportEmployees = remember(employees, employeeOptions, employeePhotosByCode) {
        if (employees.isNotEmpty()) employees
        else employeeOptions.mapIndexed { idx, (code, name) ->
            Employee(
                id = -(idx + 1L),
                code = code,
                name = name,
                department = "",
                section = "",
                jobTitle = "",
                baseSalary = 0.0,
                photoBase64 = employeePhotosByCode[code] ?: ""
            )
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Controls Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = CardDefaults.outlinedCardBorder()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = !isAnnualMode,
                        onClick = { onToggleAnnualMode(false) },
                        label = { Text(t("تقرير شهري", "Monthly Report", isAr), fontSize = 12.sp, fontWeight = FontWeight.Bold) },
                        modifier = Modifier.weight(1f).testTag("leave_report_monthly_chip")
                    )
                    FilterChip(
                        selected = isAnnualMode,
                        onClick = { onToggleAnnualMode(true) },
                        label = { Text(t("تقرير سنوي كامل", "Full Annual Report", isAr), fontSize = 12.sp, fontWeight = FontWeight.Bold) },
                        modifier = Modifier.weight(1f).testTag("leave_report_annual_chip")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onPrevPeriod, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Default.ChevronRight, contentDescription = t("السابق", "Previous", isAr))
                    }
                    Text(
                        text = if (isAnnualMode) {
                            t("السنة: ${summary.periodLabel}", "Year: ${summary.periodLabel}", isAr)
                        } else {
                            t("الشهر: ${summary.periodLabel}", "Month: ${summary.periodLabel}", isAr)
                        },
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Black,
                        color = MaterialTheme.colorScheme.primary
                    )
                    IconButton(onClick = onNextPeriod, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Default.ChevronLeft, contentDescription = t("التالي", "Next", isAr))
                    }
                }

                if (reportEmployees.isNotEmpty()) {
                    val selectedReportEmp = remember(reportEmployees, selectedEmployeeFilter) {
                        val norm = selectedEmployeeFilter?.let { LeaveCalculator.normalizeCode(it) }
                        if (norm.isNullOrBlank()) null
                        else reportEmployees.find { LeaveCalculator.normalizeCode(it.code) == norm }
                    }
                    BalanceEmployeePickerCard(
                        employees = reportEmployees,
                        selectedEmployee = selectedReportEmp,
                        onSelectEmployee = { emp -> onSelectEmployeeFilter(LeaveCalculator.normalizeCode(emp.code)) },
                        allowAllOption = true,
                        onSelectAll = { onSelectEmployeeFilter(null) },
                        isAr = isAr,
                        testTag = "leave_report_emp_picker_btn"
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onExportPdf,
                        colors = ButtonDefaults.buttonColors(containerColor = RedCrimson),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("export_leave_report_pdf_btn")
                    ) {
                        Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(t("تصدير PDF", "Export PDF", isAr), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    Button(
                        onClick = onExportCsv,
                        colors = ButtonDefaults.buttonColors(containerColor = GreenEmerald),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("export_leave_report_csv_btn")
                    ) {
                        Icon(Icons.Default.TableChart, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(t("تصدير Excel", "Export CSV", isAr), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Grand Totals Card (All 8 Required Metrics)
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = NavyPrimary)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = t("إجماليات تقرير الإجازات (${summary.periodLabel})", "Leave Report Totals (${summary.periodLabel})", isAr),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Black,
                    color = Color.White
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (showAnnual) {
                        HeroMetricChip(annualLabel, "${summary.totalAnnualDays}", Color(0xFF5EEAD4), Modifier.weight(1f))
                    }
                    if (showCasual) {
                        HeroMetricChip(casualLabel, "${summary.totalCasualDays}", Color(0xFF93C5FD), Modifier.weight(1f))
                    }
                    if (showSick) {
                        HeroMetricChip(sickLabel, "${summary.totalSickDays}", Color(0xFFFCD34D), Modifier.weight(1f))
                    }
                    if (showFactory) {
                        HeroMetricChip(factoryLabel, "${summary.totalFactoryDays}", Color(0xFFC4B5FD), Modifier.weight(1f))
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    HeroMetricChip(t("إجمالي الأيام", "Total Days", isAr), "${summary.totalAllLeaveDays}", Color.White, Modifier.weight(1f))
                    HeroMetricChip(t("المخصوم عمل", "Deducted Work", isAr), "${summary.totalAllDeductedDays}", Color(0xFF93C5FD), Modifier.weight(1f))
                    if (showAnnual) {
                        HeroMetricChip(t("متبقي سنوي", "Rem. Annual", isAr), LeaveCalculator.formatDaysText(summary.totalAnnualRemaining), Color(0xFF6EE7B7), Modifier.weight(1f))
                    }
                    if (showCasual) {
                        HeroMetricChip(t("متبقي عارض", "Rem. Casual", isAr), LeaveCalculator.formatDaysText(summary.totalCasualRemaining), Color(0xFF6EE7B7), Modifier.weight(1f))
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(RedCrimson.copy(alpha = 0.25f))
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = t(
                                "خصم الإجازات المرضية (${summary.totalSickBillableDays} يوم عمل):",
                                "Sick Leave Deductions (${summary.totalSickBillableDays} work d):",
                                isAr
                            ),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Text(
                            text = formatEgp(summary.totalSickSalaryDeduction, isAr),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Black,
                            color = Color(0xFFFCA5A5)
                        )
                    }
                }
            }
        }

        // Per-Employee Breakdown Cards
        summary.rows.forEach { r ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = CardDefaults.outlinedCardBorder()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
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
                            val photo = employeePhotosByCode[LeaveCalculator.normalizeCode(r.employeeCode)] ?: ""
                            EmployeeAvatar(
                                name = r.employeeName,
                                code = r.employeeCode,
                                photoBase64 = photo,
                                size = 34.dp,
                                enablePhotoZoom = true
                            )
                            Text(
                                text = "${r.employeeName} (${r.employeeCode})",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = t(
                                "إجمالي: ${r.totalLeaveDays} ي • مخصوم: ${r.totalDeductedDays} عمل",
                                "Total: ${r.totalLeaveDays}d • Ded: ${r.totalDeductedDays}w",
                                isAr
                            ),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Black,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        if (showAnnual) {
                            Text("$annualLabel: ${r.annualDeductedDays}/${r.annualDays}", fontSize = 11.sp, color = annualSym?.parseColor() ?: TealAccent, fontWeight = FontWeight.SemiBold)
                        }
                        if (showCasual) {
                            Text("$casualLabel: ${r.casualDeductedDays}/${r.casualDays}", fontSize = 11.sp, color = casualSym?.parseColor() ?: BlueInfo, fontWeight = FontWeight.SemiBold)
                        }
                        if (showSick) {
                            Text("$sickLabel: ${r.sickBillableDays}/${r.sickDays}", fontSize = 11.sp, color = sickSym?.parseColor() ?: AmberWarning, fontWeight = FontWeight.SemiBold)
                        }
                        if (showFactory) {
                            Text("$factoryLabel: ${r.factoryDeductedDays}/${r.factoryDays}", fontSize = 11.sp, color = factorySym?.parseColor() ?: PurpleAccent, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        val remParts = buildList {
                            if (showAnnual) add(t("سنوي ${LeaveCalculator.formatDaysText(r.annualRemaining)}", "Ann ${LeaveCalculator.formatDaysText(r.annualRemaining)}", isAr))
                            if (showCasual) add(t("عارض ${LeaveCalculator.formatDaysText(r.casualRemaining)}", "Cas ${LeaveCalculator.formatDaysText(r.casualRemaining)}", isAr))
                        }
                        Text(
                            text = t(
                                "المتبقي (${r.yearForBalance}): ${remParts.joinToString(" • ")}",
                                "Rem (${r.yearForBalance}): ${remParts.joinToString(" • ")}",
                                isAr
                            ),
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (r.sickSalaryDeduction > 0.0) {
                            Text(
                                text = t("خصم مرضي: -${formatEgp(r.sickSalaryDeduction, isAr)}", "Sick Ded: -${formatEgp(r.sickSalaryDeduction, isAr)}", isAr),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = RedCrimson
                            )
                        }
                    }
                }
            }
        }
    }
}
