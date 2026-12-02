package com.example.data.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.cloud.CloudAuthCrypto

/**
 * Handles Android system notifications (Android 8+ channels with launcher icon badges)
 * and keeps the app icon badge count accurately synchronized with unread notifications.
 */
object AppSystemNotifier {

    const val CHANNEL_ADMIN_ALERTS = "attendance_admin_alerts"
    const val CHANNEL_EMPLOYEE_UPDATES = "attendance_employee_updates"
    private const val GROUP_KEY_ALERTS = "attendance_pro_alerts_group"
    private const val SUMMARY_OVERFLOW_NOTIF_ID = 99001

    const val EXTRA_NOTIF_ID = "extra_notif_id"
    const val EXTRA_NOTIF_TAB = "extra_notif_tab"
    const val EXTRA_NOTIF_EMP_CODE = "extra_notif_emp_code"
    const val EXTRA_NOTIF_DATE = "extra_notif_date"

    fun ensureChannels(context: Context, isAr: Boolean) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

        val adminChannel = NotificationChannel(
            CHANNEL_ADMIN_ALERTS,
            if (isAr) "إشعارات الإدارة والطلبات" else "Admin Alerts & Requests",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = if (isAr) {
                "تنبيهات طلبات الإجازة الجديدة واستفسارات الموظفين"
            } else {
                "Alerts for new employee leave requests and inquiries"
            }
            setShowBadge(true)
            enableVibration(true)
        }

        val employeeChannel = NotificationChannel(
            CHANNEL_EMPLOYEE_UPDATES,
            if (isAr) "تحديثات وردود الإدارة للموظفين" else "Employee Updates & Admin Replies",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = if (isAr) {
                "إشعارات ردود الإدارة على الإجازات وتحديثات الحضور والرواتب والسياسات"
            } else {
                "Notifications for admin leave decisions, attendance, salary, and policy updates"
            }
            setShowBadge(true)
            enableVibration(true)
        }

        manager.createNotificationChannel(adminChannel)
        manager.createNotificationChannel(employeeChannel)
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            NotificationManagerCompat.from(context).areNotificationsEnabled()
        }
    }

    fun notificationIdForItem(itemId: String): Int {
        val h = itemId.hashCode()
        val positive = if (h == Int.MIN_VALUE) 1 else kotlin.math.abs(h)
        // Reserve 99000..99999 for summary/system use
        val mapped = 1000 + (positive % 90000)
        return mapped
    }

    fun postNotificationsAndSyncBadge(
        context: Context,
        newItems: List<AppNotificationItem>,
        allUnreadItems: List<AppNotificationItem>,
        autoResolvedIds: Set<String> = emptySet(),
        isAr: Boolean = true
    ) {
        ensureChannels(context, isAr)
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

        autoResolvedIds.forEach { resolvedId ->
            runCatching { manager.cancel(notificationIdForItem(resolvedId)) }
        }

        if (allUnreadItems.isEmpty()) {
            runCatching { manager.cancelAll() }
            return
        }

        if (!hasNotificationPermission(context)) return

        // Post new items with heads-up alert sound & badge number = 1 per active item
        // (up to 4 individual items directly in tray, plus 1 remainder item if >4 unread so launcher sum equals exact unread count).
        val visibleLimit = 4
        val topUnread = allUnreadItems.sortedByDescending { it.createdAtMs }
        val directItems = topUnread.take(visibleLimit)
        val newItemIds = newItems.mapTo(mutableSetOf()) { it.id }

        // Post newly triggered alerts (if within top visible slots, post directly; else post temporarily or count in overflow)
        newItems.forEach { item ->
            if (directItems.none { it.id == item.id }) {
                // Still show heads-up alert for fresh arrival? Wait: if we keep badge math exact,
                // overflow handles total count while newest is always in directItems because directItems is sorted by createdAtMs descending!
            }
        }

        val activeIds = mutableSetOf<Int>()
        directItems.forEach { item ->
            val notifId = notificationIdForItem(item.id)
            activeIds.add(notifId)
            val isFreshAlert = item.id in newItemIds
            val channelId = if (item.forRole == CloudAuthCrypto.ROLE_ADMIN) CHANNEL_ADMIN_ALERTS else CHANNEL_EMPLOYEE_UPDATES
            val builder = NotificationCompat.Builder(context, channelId)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(item.title(isAr))
                .setContentText(item.body(isAr))
                .setStyle(NotificationCompat.BigTextStyle().bigText(item.body(isAr)))
                .setContentIntent(buildOpenAppIntent(context, item))
                .setAutoCancel(true)
                .setNumber(1)
                .setBadgeIconType(NotificationCompat.BADGE_ICON_SMALL)
                .setWhen(item.createdAtMs)
                .setShowWhen(true)
                .setPriority(if (isFreshAlert) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT)
                .setOnlyAlertOnce(!isFreshAlert)

            runCatching { manager.notify(notifId, builder.build()) }
        }

        val remainingCount = topUnread.size - directItems.size
        if (remainingCount > 0) {
            val firstOverflow = topUnread[visibleLimit]
            val channelId = if (firstOverflow.forRole == CloudAuthCrypto.ROLE_ADMIN) CHANNEL_ADMIN_ALERTS else CHANNEL_EMPLOYEE_UPDATES
            val summaryTitle = if (isAr) {
                "إشعارات أخرى غير مقروءة ($remainingCount)"
            } else {
                "More Unread Notifications ($remainingCount)"
            }
            val summaryBody = if (isAr) {
                "لديك إجمالي ${topUnread.size} إشعار غير مقروء في التطبيق"
            } else {
                "You have ${topUnread.size} unread notifications in Attendance Pro"
            }
            val overflowBuilder = NotificationCompat.Builder(context, channelId)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(summaryTitle)
                .setContentText(summaryBody)
                .setContentIntent(buildOpenAppIntent(context, firstOverflow))
                .setAutoCancel(true)
                .setNumber(remainingCount)
                .setBadgeIconType(NotificationCompat.BADGE_ICON_SMALL)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setOnlyAlertOnce(true)
            activeIds.add(SUMMARY_OVERFLOW_NOTIF_ID)
            runCatching { manager.notify(SUMMARY_OVERFLOW_NOTIF_ID, overflowBuilder.build()) }
        } else {
            runCatching { manager.cancel(SUMMARY_OVERFLOW_NOTIF_ID) }
        }

        // Cancel any stale active notifications from older read items so launcher icon badge matches exact unread count
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            runCatching {
                manager.activeNotifications?.forEach { sbn ->
                    if (sbn.id !in activeIds) {
                        manager.cancel(sbn.id)
                    }
                }
            }
        }
    }

    fun clearAllSystemNotifications(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        runCatching { manager.cancelAll() }
    }

    private fun buildOpenAppIntent(context: Context, item: AppNotificationItem): PendingIntent {
        val deepUri = Uri.Builder()
            .scheme("attendancepro")
            .authority("open")
            .appendQueryParameter("tab", item.targetTab)
            .apply {
                if (item.targetEmployeeCode.isNotBlank()) {
                    appendQueryParameter("code", item.targetEmployeeCode)
                }
            }
            .build()

        val intent = Intent(context, MainActivity::class.java).apply {
            action = Intent.ACTION_VIEW
            data = deepUri
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_NOTIF_ID, item.id)
            putExtra(EXTRA_NOTIF_TAB, item.targetTab)
            putExtra(EXTRA_NOTIF_EMP_CODE, item.targetEmployeeCode)
            putExtra(EXTRA_NOTIF_DATE, item.targetDate)
        }
        val requestCode = notificationIdForItem(item.id)
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        return PendingIntent.getActivity(context, requestCode, intent, flags)
    }
}
