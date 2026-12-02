package com.example.data.notifications

import com.example.data.cloud.CloudAuthCrypto
import com.example.data.cloud.CloudCompanyPolicy
import com.example.data.cloud.CloudDayComment
import com.example.data.cloud.CloudEmployeeAccount
import com.example.data.cloud.CloudEmployeeMonth
import com.example.data.cloud.CloudLeaveAdjustment
import com.example.data.cloud.CloudLeaveBalance
import com.example.data.cloud.CloudLeaveRequest
import com.example.data.cloud.CloudSalaryItem
import com.example.data.cloud.CloudSalaryProfile
import com.example.data.cloud.CloudSalarySnapshot
import com.example.data.leaves.LeaveCalculator
import com.example.data.model.AttendanceSymbolItem
import org.json.JSONArray
import org.json.JSONObject

data class AppNotificationItem(
    val id: String,
    val titleAr: String,
    val titleEn: String,
    val bodyAr: String,
    val bodyEn: String,
    val category: String, // LEAVE | COMMENT | ATTENDANCE | SALARY | POLICY | BALANCE | PROFILE
    val targetTab: String, // leaves | calendar | dashboard | salary_settings | salary_history
    val targetEmployeeCode: String = "",
    val targetDate: String = "",
    val createdAtMs: Long = System.currentTimeMillis(),
    val isRead: Boolean = false,
    val forRole: String = CloudAuthCrypto.ROLE_EMPLOYEE
) {
    fun title(isAr: Boolean): String = if (isAr) titleAr else titleEn
    fun body(isAr: Boolean): String = if (isAr) bodyAr else bodyEn

    fun toJsonObject(): JSONObject = JSONObject().apply {
        put("id", id)
        put("titleAr", titleAr)
        put("titleEn", titleEn)
        put("bodyAr", bodyAr)
        put("bodyEn", bodyEn)
        put("category", category)
        put("targetTab", targetTab)
        put("targetEmployeeCode", targetEmployeeCode)
        put("targetDate", targetDate)
        put("createdAtMs", createdAtMs)
        put("isRead", isRead)
        put("forRole", forRole)
    }

    companion object {
        fun fromJsonObject(obj: JSONObject): AppNotificationItem? {
            val id = obj.optString("id", "").trim()
            if (id.isEmpty()) return null
            return AppNotificationItem(
                id = id,
                titleAr = obj.optString("titleAr", ""),
                titleEn = obj.optString("titleEn", ""),
                bodyAr = obj.optString("bodyAr", ""),
                bodyEn = obj.optString("bodyEn", ""),
                category = obj.optString("category", "POLICY"),
                targetTab = obj.optString("targetTab", "dashboard"),
                targetEmployeeCode = obj.optString("targetEmployeeCode", ""),
                targetDate = obj.optString("targetDate", ""),
                createdAtMs = obj.optLong("createdAtMs", 0L),
                isRead = obj.optBoolean("isRead", false),
                forRole = obj.optString("forRole", CloudAuthCrypto.ROLE_EMPLOYEE)
            )
        }
    }
}

data class NotificationFeedState(
    val scopeKey: String = "",
    val baselineInitialized: Boolean = false,
    val seenSignatures: Map<String, String> = emptyMap(),
    val notifications: List<AppNotificationItem> = emptyList()
) {
    val unreadCount: Int
        get() = notifications.count { !it.isRead }

    fun toJson(): String {
        val root = JSONObject()
        root.put("scopeKey", scopeKey)
        root.put("baselineInitialized", baselineInitialized)
        val sigObj = JSONObject()
        seenSignatures.forEach { (k, v) -> sigObj.put(k, v) }
        root.put("seenSignatures", sigObj)
        val arr = JSONArray()
        notifications.take(MAX_NOTIFICATIONS).forEach { arr.put(it.toJsonObject()) }
        root.put("notifications", arr)
        return root.toString()
    }

    companion object {
        const val MAX_NOTIFICATIONS = 60

        fun fromJson(raw: String): NotificationFeedState {
            if (raw.isBlank()) return NotificationFeedState()
            return try {
                val root = JSONObject(raw)
                val scopeKey = root.optString("scopeKey", "")
                val baselineInitialized = root.optBoolean("baselineInitialized", false)
                val sigMap = mutableMapOf<String, String>()
                val sigObj = root.optJSONObject("seenSignatures")
                if (sigObj != null) {
                    val keys = sigObj.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        sigMap[k] = sigObj.optString(k, "")
                    }
                }
                val list = mutableListOf<AppNotificationItem>()
                val arr = root.optJSONArray("notifications")
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        AppNotificationItem.fromJsonObject(obj)?.let { list.add(it) }
                    }
                }
                NotificationFeedState(
                    scopeKey = scopeKey,
                    baselineInitialized = baselineInitialized,
                    seenSignatures = sigMap,
                    notifications = list.sortedByDescending { it.createdAtMs }.take(MAX_NOTIFICATIONS)
                )
            } catch (_: Exception) {
                NotificationFeedState()
            }
        }
    }
}

data class NotificationDiffOutcome(
    val nextState: NotificationFeedState,
    val newlyTriggered: List<AppNotificationItem>,
    val autoResolvedIds: Set<String>
)

object NotificationDiffEngine {

    private const val RECENT_WINDOW_MS = 24L * 60L * 60L * 1000L

    fun evaluateAdminNotifications(
        previousState: NotificationFeedState,
        scopeKey: String,
        leaveRequests: List<CloudLeaveRequest>,
        dayComments: List<CloudDayComment>,
        nowMs: Long = System.currentTimeMillis()
    ): NotificationDiffOutcome {
        val base = if (previousState.scopeKey == scopeKey) previousState else NotificationFeedState(scopeKey = scopeKey)
        val nextSignatures = base.seenSignatures.toMutableMap()
        val notifById = base.notifications.associateBy { it.id }.toMutableMap()
        val newlyTriggered = mutableListOf<AppNotificationItem>()
        val autoResolvedIds = mutableSetOf<String>()

        val pendingLeaves = leaveRequests.filter { it.status == LeaveCalculator.STATUS_PENDING }
        val activePendingLeaveIds = pendingLeaves.mapTo(mutableSetOf()) { "admin_leave_${it.id}" }

        // Mark previously pending leave notifications as read once resolved/deleted
        notifById.values.filter { it.category == "LEAVE" && it.id.startsWith("admin_leave_") && !it.isRead }
            .forEach { existing ->
                if (existing.id !in activePendingLeaveIds) {
                    notifById[existing.id] = existing.copy(isRead = true)
                    autoResolvedIds.add(existing.id)
                }
            }

        pendingLeaves.forEach { req ->
            val key = "admin_leave_${req.id}"
            val days = req.daysCount.takeIf { it > 0 } ?: LeaveCalculator.countDaysInclusive(req.startDate, req.endDate.ifBlank { req.startDate })
            val updatedMs = req.updatedAt?.toDate()?.time ?: req.createdAt?.toDate()?.time ?: 0L
            val sig = "PENDING|${req.employeeCode}|${req.startDate}|${req.endDate}|${req.reason.hashCode()}|$updatedMs"
            if (nextSignatures[key] != sig) {
                nextSignatures[key] = sig
                val empLabel = req.employeeName.ifBlank { req.employeeCode }
                val dateText = if (req.endDate.isBlank() || req.endDate == req.startDate) req.startDate else "${req.startDate} → ${req.endDate}"
                val reasonSuffixAr = if (req.reason.isNotBlank()) "\nملاحظات: ${req.reason}" else ""
                val reasonSuffixEn = if (req.reason.isNotBlank()) "\nNotes: ${req.reason}" else ""
                val item = AppNotificationItem(
                    id = key,
                    titleAr = "طلب إجازة جديد من $empLabel",
                    titleEn = "New Leave Request from $empLabel",
                    bodyAr = "الفترة: $dateText ($days يوم) • كود: ${req.employeeCode}$reasonSuffixAr",
                    bodyEn = "Period: $dateText ($days d) • Code: ${req.employeeCode}$reasonSuffixEn",
                    category = "LEAVE",
                    targetTab = "leaves",
                    targetEmployeeCode = req.employeeCode,
                    targetDate = req.startDate,
                    createdAtMs = if (updatedMs > 0L) updatedMs else nowMs,
                    isRead = false,
                    forRole = CloudAuthCrypto.ROLE_ADMIN
                )
                notifById[key] = item
                newlyTriggered.add(item)
            }
        }

        val pendingComments = dayComments.filter { it.status == "PENDING" }
        val activePendingCommentIds = pendingComments.mapTo(mutableSetOf()) { "admin_comment_${it.id}" }

        notifById.values.filter { it.category == "COMMENT" && it.id.startsWith("admin_comment_") && !it.isRead }
            .forEach { existing ->
                if (existing.id !in activePendingCommentIds) {
                    notifById[existing.id] = existing.copy(isRead = true)
                    autoResolvedIds.add(existing.id)
                }
            }

        pendingComments.forEach { c ->
            val key = "admin_comment_${c.id}"
            val updatedMs = c.updatedAt?.toDate()?.time ?: c.createdAt?.toDate()?.time ?: 0L
            val sig = "PENDING|${c.employeeCode}|${c.date}|${c.commentText.hashCode()}|$updatedMs"
            if (nextSignatures[key] != sig) {
                nextSignatures[key] = sig
                val empLabel = c.employeeName.ifBlank { c.employeeCode }
                val item = AppNotificationItem(
                    id = key,
                    titleAr = "استفسار جديد من $empLabel (${c.date})",
                    titleEn = "New Day Inquiry from $empLabel (${c.date})",
                    bodyAr = c.commentText,
                    bodyEn = c.commentText,
                    category = "COMMENT",
                    targetTab = "calendar",
                    targetEmployeeCode = c.employeeCode,
                    targetDate = c.date,
                    createdAtMs = if (updatedMs > 0L) updatedMs else nowMs,
                    isRead = false,
                    forRole = CloudAuthCrypto.ROLE_ADMIN
                )
                notifById[key] = item
                newlyTriggered.add(item)
            }
        }

        val sortedNotifs = notifById.values
            .sortedByDescending { it.createdAtMs }
            .take(NotificationFeedState.MAX_NOTIFICATIONS)

        return NotificationDiffOutcome(
            nextState = NotificationFeedState(
                scopeKey = scopeKey,
                baselineInitialized = true,
                seenSignatures = nextSignatures,
                notifications = sortedNotifs
            ),
            newlyTriggered = newlyTriggered.sortedBy { it.createdAtMs },
            autoResolvedIds = autoResolvedIds
        )
    }

    fun evaluateEmployeeNotifications(
        previousState: NotificationFeedState,
        scopeKey: String,
        currentUid: String,
        symbols: List<AttendanceSymbolItem>,
        account: CloudEmployeeAccount?,
        months: List<CloudEmployeeMonth>,
        policy: CloudCompanyPolicy?,
        leaveRequests: List<CloudLeaveRequest>,
        leaveBalances: List<CloudLeaveBalance>,
        leaveAdjustments: List<CloudLeaveAdjustment>,
        dayComments: List<CloudDayComment>,
        salaryProfile: CloudSalaryProfile?,
        salaryItems: List<CloudSalaryItem>,
        salarySnapshots: List<CloudSalarySnapshot>,
        nowMs: Long = System.currentTimeMillis()
    ): NotificationDiffOutcome {
        val sameScope = previousState.scopeKey == scopeKey
        val isBaselineReady = sameScope && previousState.baselineInitialized
        val base = if (sameScope) previousState else NotificationFeedState(scopeKey = scopeKey)
        val nextSignatures = base.seenSignatures.toMutableMap()
        val notifById = base.notifications.associateBy { it.id }.toMutableMap()
        val newlyTriggered = mutableListOf<AppNotificationItem>()
        val coveredLeaveDates = mutableSetOf<String>()

        fun recordEvent(item: AppNotificationItem, isRecentOnColdStart: Boolean) {
            if (isBaselineReady || isRecentOnColdStart) {
                notifById[item.id] = item
                newlyTriggered.add(item)
            }
        }

        // 1. Admin responses/edits/direct leaves in leave_requests
        leaveRequests
            .filter { it.status != LeaveCalculator.STATUS_PENDING || it.createdByRole == "ADMIN" }
            .forEach { req ->
                val key = "emp_leave_${req.id}"
                val sig = "${req.status}|${req.leaveType}|${req.startDate}|${req.endDate}|${req.adminReply}|${req.reviewedAtMs}|${req.lastEditedAtMs}"
                if (nextSignatures[key] != sig) {
                    nextSignatures[key] = sig
                    val resolvedSym = LeaveCalculator.resolveAttendanceStatusForLeaveType(req.leaveType, symbols)
                        ?: if (req.leaveType == LeaveCalculator.TYPE_OTHER) "أخرى" else ""
                    val symTextAr = if (resolvedSym.isNotBlank()) " ($resolvedSym)" else ""
                    val symTextEn = if (resolvedSym.isNotBlank()) " ($resolvedSym)" else ""
                    val dateText = if (req.endDate.isBlank() || req.endDate == req.startDate) req.startDate else "${req.startDate} → ${req.endDate}"
                    val (titleAr, titleEn) = when {
                        req.status == LeaveCalculator.STATUS_APPROVED && req.lastEditedAtMs > 0L ->
                            "تعديل إجازتك المعتمدة$symTextAr" to "Approved Leave Updated$symTextEn"
                        req.status == LeaveCalculator.STATUS_APPROVED && req.createdByRole == "ADMIN" ->
                            "تم تسجيل إجازة معتمدة لك$symTextAr" to "Direct Leave Recorded$symTextEn"
                        req.status == LeaveCalculator.STATUS_APPROVED ->
                            "تمت الموافقة على إجازتك$symTextAr" to "Leave Request Approved$symTextEn"
                        req.status == LeaveCalculator.STATUS_REJECTED ->
                            "تم رفض طلب الإجازة" to "Leave Request Rejected"
                        req.status == LeaveCalculator.STATUS_CANCELLED ->
                            "تم إلغاء الإجازة واسترجاع الرصيد" to "Leave Cancelled & Restored"
                        else ->
                            "تحديث على طلب الإجازة" to "Leave Request Updated"
                    }
                    val partsAr = mutableListOf("الفترة: $dateText")
                    val partsEn = mutableListOf("Period: $dateText")
                    if (req.adminReply.isNotBlank()) {
                        partsAr.add("رد الإدارة: ${req.adminReply}")
                        partsEn.add("Admin Reply: ${req.adminReply}")
                    }
                    if (req.reviewedByName.isNotBlank()) {
                        partsAr.add("بواسطة: ${req.reviewedByName}")
                        partsEn.add("By: ${req.reviewedByName}")
                    }
                    val eventTs = maxOf(
                        req.lastEditedAtMs,
                        req.reviewedAtMs,
                        req.updatedAt?.toDate()?.time ?: 0L
                    )
                    val isRecent = eventTs > 0L && (nowMs - eventTs) <= RECENT_WINDOW_MS
                    if (req.status == LeaveCalculator.STATUS_APPROVED) {
                        coveredLeaveDates.addAll(LeaveCalculator.expandDateRange(req.startDate, req.endDate.ifBlank { req.startDate }))
                    }
                    val notifId = "${key}_${req.status}_${req.reviewedAtMs}_${req.lastEditedAtMs}"
                    recordEvent(
                        AppNotificationItem(
                            id = notifId,
                            titleAr = titleAr,
                            titleEn = titleEn,
                            bodyAr = partsAr.joinToString(" • "),
                            bodyEn = partsEn.joinToString(" • "),
                            category = "LEAVE",
                            targetTab = "leaves",
                            targetEmployeeCode = req.employeeCode,
                            targetDate = req.startDate,
                            createdAtMs = if (eventTs > 0L) eventTs else nowMs,
                            isRead = false,
                            forRole = CloudAuthCrypto.ROLE_EMPLOYEE
                        ),
                        isRecentOnColdStart = isRecent
                    )
                }
            }

        // 2. Admin reply to day comments
        dayComments
            .filter { it.adminReply.isNotBlank() || it.status != "PENDING" }
            .forEach { c ->
                val key = "emp_comment_${c.id}"
                val sig = "${c.status}|${c.adminReply}"
                if (nextSignatures[key] != sig) {
                    nextSignatures[key] = sig
                    val eventTs = c.updatedAt?.toDate()?.time ?: 0L
                    val isRecent = eventTs > 0L && (nowMs - eventTs) <= RECENT_WINDOW_MS
                    recordEvent(
                        AppNotificationItem(
                            id = "${key}_${c.status}_${c.adminReply.hashCode()}",
                            titleAr = "رد الإدارة على تعليق يوم ${c.date}",
                            titleEn = "Admin Reply on ${c.date}",
                            bodyAr = c.adminReply.ifBlank { "تمت مراجعة استفسارك بنجاح" },
                            bodyEn = c.adminReply.ifBlank { "Your day inquiry was reviewed" },
                            category = "COMMENT",
                            targetTab = "calendar",
                            targetEmployeeCode = c.employeeCode,
                            targetDate = c.date,
                            createdAtMs = if (eventTs > 0L) eventTs else nowMs,
                            isRead = false,
                            forRole = CloudAuthCrypto.ROLE_EMPLOYEE
                        ),
                        isRecentOnColdStart = isRecent
                    )
                }
            }

        // 3. Leave Balances & Adjustments updated by Admin
        leaveBalances.forEach { bal ->
            val key = "emp_bal_${bal.year}"
            val sig = "${bal.annualQuota}|${bal.casualQuota}|${bal.updatedByAdminName}"
            if (nextSignatures[key] != sig) {
                nextSignatures[key] = sig
                val eventTs = bal.updatedAt?.toDate()?.time ?: 0L
                val isRecent = eventTs > 0L && (nowMs - eventTs) <= RECENT_WINDOW_MS
                recordEvent(
                    AppNotificationItem(
                        id = "${key}_${sig.hashCode()}",
                        titleAr = "تحديث رصيد إجازات ${bal.year}",
                        titleEn = "${bal.year} Leave Quota Updated",
                        bodyAr = "الرصيد السنوي: ${bal.annualQuota} يوم • العارض: ${bal.casualQuota} يوم",
                        bodyEn = "Annual: ${bal.annualQuota} d • Casual: ${bal.casualQuota} d",
                        category = "BALANCE",
                        targetTab = "leaves",
                        targetEmployeeCode = bal.employeeCode,
                        createdAtMs = if (eventTs > 0L) eventTs else nowMs,
                        isRead = false,
                        forRole = CloudAuthCrypto.ROLE_EMPLOYEE
                    ),
                    isRecentOnColdStart = isRecent
                )
            }
        }

        leaveAdjustments.forEach { adj ->
            val key = "emp_adj_${adj.id}"
            val sig = "${adj.leaveType}|${adj.deltaDays}|${adj.reason}|${adj.adjustmentDate}"
            if (nextSignatures[key] != sig) {
                nextSignatures[key] = sig
                val eventTs = adj.updatedAt?.toDate()?.time ?: adj.createdAt?.toDate()?.time ?: 0L
                val isRecent = eventTs > 0L && (nowMs - eventTs) <= RECENT_WINDOW_MS
                val typeAr = if (adj.leaveType == "C") "العارض" else "السنوي"
                val typeEn = if (adj.leaveType == "C") "Casual" else "Annual"
                val signPrefix = if (adj.deltaDays > 0) "+" else ""
                recordEvent(
                    AppNotificationItem(
                        id = key,
                        titleAr = "تسوية يدوية لرصيد $typeAr",
                        titleEn = "$typeEn Balance Adjustment",
                        bodyAr = "$signPrefix${adj.deltaDays} يوم (${adj.reason}) • ${adj.adjustmentDate}",
                        bodyEn = "$signPrefix${adj.deltaDays} d (${adj.reason}) • ${adj.adjustmentDate}",
                        category = "BALANCE",
                        targetTab = "leaves",
                        targetEmployeeCode = adj.employeeCode,
                        createdAtMs = if (eventTs > 0L) eventTs else nowMs,
                        isRead = false,
                        forRole = CloudAuthCrypto.ROLE_EMPLOYEE
                    ),
                    isRecentOnColdStart = isRecent
                )
            }
        }

        // 4. Attendance Month updates by Admin
        months.forEach { monthBundle ->
            val dateDigestMap = monthBundle.records
                .sortedBy { it.date }
                .associate { rec ->
                    val safeNote = rec.note.replace('\n', ' ').replace('\t', ' ')
                    rec.date to "${rec.status}|${rec.overtimeHours}|${rec.hasNightShift}|${rec.overnightWork}|${rec.saturdayWork}|${rec.fridayWork}|${rec.officialHolidayWork}|${rec.delayMinutes}|$safeNote"
                }
            val wholeSig = dateDigestMap.entries.joinToString(";") { "${it.key}=${it.value}" }.hashCode().toString()
            val monthKey = "emp_month_${monthBundle.month}"
            val prevDatesSigKey = "emp_month_dates_${monthBundle.month}"
            val serializedDateMap = dateDigestMap.entries.joinToString("\n") { (d, v) -> "$d\t$v" }

            if (nextSignatures[monthKey] != wholeSig) {
                val prevDateRaw = nextSignatures[prevDatesSigKey].orEmpty()
                val prevDateMap = mutableMapOf<String, String>()
                if (prevDateRaw.isNotBlank()) {
                    prevDateRaw.lineSequence().forEach { line ->
                        val tabIdx = line.indexOf('\t')
                        if (tabIdx > 0) {
                            prevDateMap[line.substring(0, tabIdx)] = line.substring(tabIdx + 1)
                        }
                    }
                }
                nextSignatures[monthKey] = wholeSig
                nextSignatures[prevDatesSigKey] = serializedDateMap

                val changedDates = mutableListOf<String>()
                dateDigestMap.forEach { (d, v) ->
                    if (prevDateMap[d] != v) changedDates.add(d)
                }
                prevDateMap.keys.forEach { oldD ->
                    if (oldD !in dateDigestMap) changedDates.add(oldD)
                }

                // Skip duplicate notification if ALL changed dates were already explained by a newly surfaced approved leave in this same tick
                val nonLeaveChangedDates = changedDates.filter { it !in coveredLeaveDates }
                if (isBaselineReady && nonLeaveChangedDates.isNotEmpty()) {
                    val sampleDates = nonLeaveChangedDates.sorted().take(3).joinToString("، ")
                    val extraSuffix = if (nonLeaveChangedDates.size > 3) " (+${nonLeaveChangedDates.size - 3})" else ""
                    val eventTs = monthBundle.updatedAt?.toDate()?.time ?: nowMs
                    val firstDate = nonLeaveChangedDates.minOrNull() ?: "${monthBundle.month}-01"
                    recordEvent(
                        AppNotificationItem(
                            id = "${monthKey}_${wholeSig}",
                            titleAr = "تحديث سجل الحضور (${monthBundle.month})",
                            titleEn = "Attendance Updated (${monthBundle.month})",
                            bodyAr = "تم تعديل أيام: $sampleDates$extraSuffix بواسطة الإدارة",
                            bodyEn = "Updated days: $sampleDates$extraSuffix by Admin",
                            category = "ATTENDANCE",
                            targetTab = "calendar",
                            targetEmployeeCode = monthBundle.employeeCode,
                            targetDate = firstDate,
                            createdAtMs = if (eventTs > 0L) eventTs else nowMs,
                            isRead = false,
                            forRole = CloudAuthCrypto.ROLE_EMPLOYEE
                        ),
                        isRecentOnColdStart = false
                    )
                } else if (!isBaselineReady) {
                    val eventTs = monthBundle.updatedAt?.toDate()?.time ?: 0L
                    val isRecent = eventTs > 0L && (nowMs - eventTs) <= RECENT_WINDOW_MS && monthBundle.records.isNotEmpty()
                    if (isRecent && nonLeaveChangedDates.isNotEmpty()) {
                        val sampleDates = nonLeaveChangedDates.sorted().take(3).joinToString("، ")
                        recordEvent(
                            AppNotificationItem(
                                id = "${monthKey}_${wholeSig}",
                                titleAr = "تحديث سجل الحضور (${monthBundle.month})",
                                titleEn = "Attendance Updated (${monthBundle.month})",
                                bodyAr = "تحديثات حضور شهر ${monthBundle.month} ($sampleDates)",
                                bodyEn = "Attendance updates for ${monthBundle.month} ($sampleDates)",
                                category = "ATTENDANCE",
                                targetTab = "calendar",
                                targetEmployeeCode = monthBundle.employeeCode,
                                targetDate = "${monthBundle.month}-01",
                                createdAtMs = eventTs,
                                isRead = false,
                                forRole = CloudAuthCrypto.ROLE_EMPLOYEE
                            ),
                            isRecentOnColdStart = true
                        )
                    }
                }
            }
        }

        // 5. Salary Profile, Custom Items & Monthly Snapshots updated by Admin
        if (salaryProfile != null && (salaryProfile.updatedByUid.isBlank() || salaryProfile.updatedByUid != currentUid)) {
            val key = "emp_sal_prof"
            val sig = "${salaryProfile.basicSalary}|${salaryProfile.socialInsurance}|${salaryProfile.fixedAllowances}|${salaryProfile.workAllowance}|${salaryProfile.mealAllowance}|${salaryProfile.specialAllowance}|${salaryProfile.attendanceBonus}|${salaryProfile.otherFixedEarnings}|${salaryProfile.otherDeductions}|${salaryProfile.monthlyWorkingHours}|${salaryProfile.settingsLocked}|${salaryProfile.clientUpdatedAt}"
            if (nextSignatures[key] != sig) {
                nextSignatures[key] = sig
                val eventTs = salaryProfile.updatedAt?.toDate()?.time ?: salaryProfile.clientUpdatedAt
                val isRecent = eventTs > 0L && (nowMs - eventTs) <= RECENT_WINDOW_MS
                recordEvent(
                    AppNotificationItem(
                        id = "${key}_${sig.hashCode()}",
                        titleAr = "تحديث بيانات وإعدادات الراتب",
                        titleEn = "Salary Settings Updated",
                        bodyAr = "الأساسي: ${salaryProfile.basicSalary.toInt()} ج.م${if (salaryProfile.settingsLocked) " • الإعدادات مقفلة من الإدارة" else ""}",
                        bodyEn = "Basic: ${salaryProfile.basicSalary.toInt()} EGP${if (salaryProfile.settingsLocked) " • Locked by Admin" else ""}",
                        category = "SALARY",
                        targetTab = "salary_settings",
                        targetEmployeeCode = salaryProfile.employeeCode,
                        createdAtMs = if (eventTs > 0L) eventTs else nowMs,
                        isRead = false,
                        forRole = CloudAuthCrypto.ROLE_EMPLOYEE
                    ),
                    isRecentOnColdStart = isRecent
                )
            }
        }

        val adminSalaryItems = salaryItems.filter { it.updatedByUid.isBlank() || it.updatedByUid != currentUid }
        if (adminSalaryItems.isNotEmpty() || nextSignatures.containsKey("emp_sal_items")) {
            val sig = adminSalaryItems.sortedBy { it.id }
                .joinToString(";") { "${it.id}|${it.name}|${it.amount}|${it.category}|${it.enabled}|${it.monthScope}" }
                .hashCode().toString()
            if (nextSignatures["emp_sal_items"] != sig) {
                nextSignatures["emp_sal_items"] = sig
                val maxTs = adminSalaryItems.maxOfOrNull { it.updatedAt?.toDate()?.time ?: it.clientUpdatedAt } ?: 0L
                val isRecent = maxTs > 0L && (nowMs - maxTs) <= RECENT_WINDOW_MS && adminSalaryItems.isNotEmpty()
                if (isBaselineReady || isRecent) {
                    recordEvent(
                        AppNotificationItem(
                            id = "emp_sal_items_$sig",
                            titleAr = "تحديث بنود المرتب والبدلات والخصومات",
                            titleEn = "Salary Items Updated",
                            bodyAr = "قامت الإدارة بتحديث البدلات أو المكافآت أو الخصومات (${adminSalaryItems.size} بند)",
                            bodyEn = "Admin updated allowances, bonuses, or deductions (${adminSalaryItems.size} items)",
                            category = "SALARY",
                            targetTab = "salary_settings",
                            targetEmployeeCode = account?.employeeCode.orEmpty(),
                            createdAtMs = if (maxTs > 0L) maxTs else nowMs,
                            isRead = false,
                            forRole = CloudAuthCrypto.ROLE_EMPLOYEE
                        ),
                        isRecentOnColdStart = isRecent
                    )
                }
            }
        }

        salarySnapshots
            .filter { it.updatedByUid.isBlank() || it.updatedByUid != currentUid }
            .forEach { snap ->
                val key = "emp_sal_snap_${snap.month}"
                val sig = "${snap.finalized}|${snap.actualNetSalary}|${snap.actualGrossSalary}|${snap.actualNote}|${snap.basicSalary}|${snap.clientUpdatedAt}"
                if (nextSignatures[key] != sig) {
                    nextSignatures[key] = sig
                    val eventTs = snap.updatedAt?.toDate()?.time ?: snap.clientUpdatedAt
                    val isRecent = eventTs > 0L && (nowMs - eventTs) <= RECENT_WINDOW_MS
                    val (tAr, tEn) = if (snap.finalized) {
                        "اعتماد كشف مرتب شهر ${snap.month}" to "Payslip Finalized (${snap.month})"
                    } else {
                        "تحديث كشف مرتب شهر ${snap.month}" to "Payslip Updated (${snap.month})"
                    }
                    val netStr = snap.actualNetSalary?.let { " • الصافي الفعلي: ${it.toInt()} ج.م" }.orEmpty()
                    val noteStr = if (snap.actualNote.isNotBlank()) " • ${snap.actualNote}" else ""
                    recordEvent(
                        AppNotificationItem(
                            id = "${key}_${sig.hashCode()}",
                            titleAr = tAr,
                            titleEn = tEn,
                            bodyAr = "تم تحديث مفردات راتب شهر ${snap.month}$netStr$noteStr",
                            bodyEn = "Salary record updated for ${snap.month}$noteStr",
                            category = "SALARY",
                            targetTab = if (snap.finalized) "salary_history" else "salary_settings",
                            targetEmployeeCode = snap.employeeCode,
                            createdAtMs = if (eventTs > 0L) eventTs else nowMs,
                            isRead = false,
                            forRole = CloudAuthCrypto.ROLE_EMPLOYEE
                        ),
                        isRecentOnColdStart = isRecent
                    )
                }
            }

        // 6. Company Policy, Official Holidays, Work Schedule & Admin Announcements
        if (policy != null) {
            val policyTs = policy.updatedAt?.toDate()?.time ?: 0L
            val isPolicyRecent = policyTs > 0L && (nowMs - policyTs) <= RECENT_WINDOW_MS

            val annText = policy.adminAnnouncement.trim()
            val prevAnn = nextSignatures["emp_announcement"]
            if (prevAnn != annText) {
                nextSignatures["emp_announcement"] = annText
                if (annText.isNotBlank()) {
                    recordEvent(
                        AppNotificationItem(
                            id = "emp_ann_${annText.hashCode()}",
                            titleAr = "تعميم جديد من الإدارة",
                            titleEn = "New Admin Announcement",
                            bodyAr = annText,
                            bodyEn = annText,
                            category = "POLICY",
                            targetTab = "dashboard",
                            targetEmployeeCode = account?.employeeCode.orEmpty(),
                            createdAtMs = if (policyTs > 0L) policyTs else nowMs,
                            isRead = false,
                            forRole = CloudAuthCrypto.ROLE_EMPLOYEE
                        ),
                        isRecentOnColdStart = isPolicyRecent
                    )
                }
            }

            val policySig = "${policy.companyName}|${policy.standardCheckInTime}|${policy.standardCheckOutTime}|${policy.weeklyRestDays.sorted()}|${policy.holidays.sortedBy { it.date }.joinToString(",") { "${it.date}:${it.name}" }}|${policy.symbols.sortedBy { it.code }.joinToString(",") { "${it.code}:${it.titleAr}:${it.category}" }}".hashCode().toString()
            if (nextSignatures["emp_policy"] != policySig) {
                nextSignatures["emp_policy"] = policySig
                recordEvent(
                    AppNotificationItem(
                        id = "emp_policy_$policySig",
                        titleAr = "تحديث سياسة العمل والرموز والعطلات",
                        titleEn = "Work Policy & Schedule Updated",
                        bodyAr = "مواعيد العمل (${policy.standardCheckInTime} - ${policy.standardCheckOutTime}) • ${policy.holidays.size} عطلة رسمية",
                        bodyEn = "Hours (${policy.standardCheckInTime} - ${policy.standardCheckOutTime}) • ${policy.holidays.size} holidays",
                        category = "POLICY",
                        targetTab = "dashboard",
                        targetEmployeeCode = account?.employeeCode.orEmpty(),
                        createdAtMs = if (policyTs > 0L) policyTs else nowMs,
                        isRead = false,
                        forRole = CloudAuthCrypto.ROLE_EMPLOYEE
                    ),
                    isRecentOnColdStart = isPolicyRecent
                )
            }
        }

        // 7. Employee Profile / Permissions Updated by Admin
        if (account != null) {
            val accSig = "${account.employeeName}|${account.department}|${account.jobTitle}|${account.section}|${account.canEditSalary}"
            val prevAccSig = nextSignatures["emp_profile"]
            if (prevAccSig != accSig) {
                nextSignatures["emp_profile"] = accSig
                val accTs = account.updatedAt?.toDate()?.time ?: 0L
                val isRecent = accTs > 0L && (nowMs - accTs) <= RECENT_WINDOW_MS
                val permNoteAr = if (account.canEditSalary) "تعديل الراتب متاح لك" else "تم تحديث بياناتك الوظيفية"
                val permNoteEn = if (account.canEditSalary) "Salary editing enabled" else "Job profile updated"
                recordEvent(
                    AppNotificationItem(
                        id = "emp_profile_${accSig.hashCode()}",
                        titleAr = "تحديث بياناتك من الإدارة",
                        titleEn = "Profile Updated by Admin",
                        bodyAr = "${account.employeeName} (${account.department.ifBlank { account.jobTitle }}) • $permNoteAr",
                        bodyEn = "${account.employeeName} (${account.department.ifBlank { account.jobTitle }}) • $permNoteEn",
                        category = "PROFILE",
                        targetTab = "dashboard",
                        targetEmployeeCode = account.employeeCode,
                        createdAtMs = if (accTs > 0L) accTs else nowMs,
                        isRead = false,
                        forRole = CloudAuthCrypto.ROLE_EMPLOYEE
                    ),
                    isRecentOnColdStart = isRecent && prevAccSig != null
                )
            }
        }

        val sortedNotifs = notifById.values
            .sortedByDescending { it.createdAtMs }
            .take(NotificationFeedState.MAX_NOTIFICATIONS)

        return NotificationDiffOutcome(
            nextState = NotificationFeedState(
                scopeKey = scopeKey,
                baselineInitialized = true,
                seenSignatures = nextSignatures,
                notifications = sortedNotifs
            ),
            newlyTriggered = newlyTriggered.sortedBy { it.createdAtMs },
            autoResolvedIds = emptySet()
        )
    }
}
