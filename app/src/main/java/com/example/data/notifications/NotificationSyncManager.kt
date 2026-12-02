package com.example.data.notifications

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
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
import com.example.data.cloud.CloudSyncRepository
import com.example.data.local.AppDatabase
import com.example.data.model.AttendanceSymbolItem
import com.example.data.repository.PreferencesRepository
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Coordinates in-app notification inbox persistence, diffing against Firestore state,
 * and synchronization with Android system notifications & launcher icon badges.
 */
object NotificationSyncManager {

    private val syncMutex = Mutex()
    private val _feedState = MutableStateFlow(NotificationFeedState())
    val feedState: StateFlow<NotificationFeedState> = _feedState.asStateFlow()

    @Volatile
    private var loadedFromPrefs: Boolean = false

    private suspend fun loadLocked(prefs: PreferencesRepository): NotificationFeedState {
        if (!loadedFromPrefs || _feedState.value.scopeKey.isBlank()) {
            val raw = prefs.notificationStateJson.first()
            val parsed = NotificationFeedState.fromJson(raw)
            _feedState.value = parsed
            loadedFromPrefs = true
        }
        return _feedState.value
    }

    suspend fun ensureLoaded(context: Context, prefs: PreferencesRepository, syncTrayOnLoad: Boolean = false) {
        syncMutex.withLock {
            val state = loadLocked(prefs)
            if (syncTrayOnLoad && state.scopeKey.isNotBlank()) {
                val isAr = prefs.appLanguage.first() != "en"
                val unread = state.notifications.filter { !it.isRead }
                if (unread.isNotEmpty()) {
                    AppSystemNotifier.postNotificationsAndSyncBadge(
                        context = context,
                        newItems = emptyList(),
                        allUnreadItems = unread,
                        isAr = isAr
                    )
                }
            }
        }
    }

    suspend fun onAdminSnapshot(
        context: Context,
        prefs: PreferencesRepository,
        leaveRequests: List<CloudLeaveRequest>,
        dayComments: List<CloudDayComment>
    ) {
        syncMutex.withLock {
            val current = loadLocked(prefs)
            val scopeKey = "${CloudAuthCrypto.ROLE_ADMIN}:${CloudAuthCrypto.ADMIN_CODE}"
            val outcome = NotificationDiffEngine.evaluateAdminNotifications(
                previousState = current,
                scopeKey = scopeKey,
                leaveRequests = leaveRequests,
                dayComments = dayComments
            )
            val stateChanged = outcome.nextState != current
            _feedState.value = outcome.nextState
            if (stateChanged) {
                prefs.setNotificationStateJson(outcome.nextState.toJson())
            }

            if (outcome.newlyTriggered.isNotEmpty() || outcome.autoResolvedIds.isNotEmpty() || current.scopeKey != scopeKey) {
                val isAr = prefs.appLanguage.first() != "en"
                val unread = outcome.nextState.notifications.filter { !it.isRead }
                AppSystemNotifier.postNotificationsAndSyncBadge(
                    context = context,
                    newItems = outcome.newlyTriggered,
                    allUnreadItems = unread,
                    autoResolvedIds = outcome.autoResolvedIds,
                    isAr = isAr
                )
            }
        }
    }

    suspend fun onEmployeeSnapshot(
        context: Context,
        prefs: PreferencesRepository,
        uid: String,
        employeeCode: String,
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
        salarySnapshots: List<CloudSalarySnapshot>
    ) {
        val normCode = CloudAuthCrypto.normalizeEmployeeCode(employeeCode)
        if (normCode.isBlank()) return
        syncMutex.withLock {
            val current = loadLocked(prefs)
            val scopeKey = "${CloudAuthCrypto.ROLE_EMPLOYEE}:$normCode"
            val outcome = NotificationDiffEngine.evaluateEmployeeNotifications(
                previousState = current,
                scopeKey = scopeKey,
                currentUid = uid,
                symbols = symbols,
                account = account,
                months = months,
                policy = policy,
                leaveRequests = leaveRequests,
                leaveBalances = leaveBalances,
                leaveAdjustments = leaveAdjustments,
                dayComments = dayComments,
                salaryProfile = salaryProfile,
                salaryItems = salaryItems,
                salarySnapshots = salarySnapshots
            )
            val stateChanged = outcome.nextState != current
            _feedState.value = outcome.nextState
            if (stateChanged) {
                prefs.setNotificationStateJson(outcome.nextState.toJson())
            }

            if (outcome.newlyTriggered.isNotEmpty() || outcome.autoResolvedIds.isNotEmpty() || current.scopeKey != scopeKey) {
                val isAr = prefs.appLanguage.first() != "en"
                val unread = outcome.nextState.notifications.filter { !it.isRead }
                AppSystemNotifier.postNotificationsAndSyncBadge(
                    context = context,
                    newItems = outcome.newlyTriggered,
                    allUnreadItems = unread,
                    autoResolvedIds = outcome.autoResolvedIds,
                    isAr = isAr
                )
            }
        }
    }

    suspend fun markAsRead(context: Context, prefs: PreferencesRepository, notifId: String) {
        if (notifId.isBlank()) return
        syncMutex.withLock {
            val current = loadLocked(prefs)
            var changed = false
            val updated = current.notifications.map { item ->
                if (item.id == notifId && !item.isRead) {
                    changed = true
                    item.copy(isRead = true)
                } else {
                    item
                }
            }
            if (changed) {
                val next = current.copy(notifications = updated)
                _feedState.value = next
                prefs.setNotificationStateJson(next.toJson())
                val isAr = prefs.appLanguage.first() != "en"
                val unread = updated.filter { !it.isRead }
                AppSystemNotifier.postNotificationsAndSyncBadge(
                    context = context,
                    newItems = emptyList(),
                    allUnreadItems = unread,
                    autoResolvedIds = setOf(notifId),
                    isAr = isAr
                )
            }
        }
    }

    suspend fun markAllAsRead(context: Context, prefs: PreferencesRepository) {
        syncMutex.withLock {
            val current = loadLocked(prefs)
            if (current.notifications.any { !it.isRead }) {
                val next = current.copy(
                    notifications = current.notifications.map { it.copy(isRead = true) }
                )
                _feedState.value = next
                prefs.setNotificationStateJson(next.toJson())
            }
            AppSystemNotifier.clearAllSystemNotifications(context)
        }
    }

    suspend fun clearAll(context: Context, prefs: PreferencesRepository) {
        syncMutex.withLock {
            val current = loadLocked(prefs)
            val next = current.copy(notifications = emptyList())
            _feedState.value = next
            prefs.setNotificationStateJson(next.toJson())
            AppSystemNotifier.clearAllSystemNotifications(context)
        }
    }

    suspend fun onSignedOut(context: Context, prefs: PreferencesRepository) {
        syncMutex.withLock {
            _feedState.value = NotificationFeedState()
            loadedFromPrefs = true
            prefs.setNotificationStateJson("")
            AppSystemNotifier.clearAllSystemNotifications(context)
        }
    }

    suspend fun syncTrayNow(context: Context, prefs: PreferencesRepository) {
        syncMutex.withLock {
            val current = loadLocked(prefs)
            if (current.scopeKey.isBlank()) return
            val isAr = prefs.appLanguage.first() != "en"
            val unread = current.notifications.filter { !it.isRead }
            AppSystemNotifier.postNotificationsAndSyncBadge(
                context = context,
                newItems = emptyList(),
                allUnreadItems = unread,
                isAr = isAr
            )
        }
    }
}

object NotificationSyncScheduler {
    private const val JOB_ID = 4104
    private const val PERIODIC_INTERVAL_MS = 15L * 60L * 1000L

    fun syncSchedule(context: Context, enabled: Boolean) {
        runCatching {
            val scheduler = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return
            if (!enabled) {
                scheduler.cancel(JOB_ID)
                return
            }
            val component = ComponentName(context, NotificationSyncJobService::class.java)
            val info = JobInfo.Builder(JOB_ID, component)
                .setPeriodic(PERIODIC_INTERVAL_MS)
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setRequiresBatteryNotLow(false)
                .setPersisted(false)
                .build()
            scheduler.schedule(info)
        }
    }
}

class NotificationSyncJobService : JobService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onStartJob(params: JobParameters?): Boolean {
        serviceScope.launch {
            try {
                val appInitialized = runCatching {
                    FirebaseApp.getApps(applicationContext).isNotEmpty() ||
                        FirebaseApp.initializeApp(applicationContext) != null
                }.getOrDefault(false)
                if (!appInitialized) return@launch

                val user = runCatching { FirebaseAuth.getInstance().currentUser }.getOrNull() ?: return@launch
                val prefs = PreferencesRepository(applicationContext)
                val role = prefs.cloudRole.first()
                val boundCode = prefs.cloudBoundCode.first()
                val cloudRepo = CloudSyncRepository(applicationContext)

                when {
                    role == CloudAuthCrypto.ROLE_ADMIN -> {
                        val snap = cloudRepo.fetchAdminNotificationSnapshotOneShot() ?: return@launch
                        NotificationSyncManager.onAdminSnapshot(
                            context = applicationContext,
                            prefs = prefs,
                            leaveRequests = snap.leaveRequests,
                            dayComments = snap.dayComments
                        )
                    }
                    role == CloudAuthCrypto.ROLE_EMPLOYEE && boundCode.isNotBlank() -> {
                        val snap = cloudRepo.fetchEmployeeNotificationSnapshotOneShot(
                            uid = user.uid,
                            employeeCode = boundCode
                        ) ?: return@launch
                        val localSymbols = runCatching {
                            AppDatabase.getInstance(applicationContext).symbolDao().getAllSymbolsList()
                        }.getOrDefault(AttendanceSymbolItem.DEFAULT_SYMBOLS)
                        val resolvedSymbols = snap.policy?.symbols?.takeIf { it.isNotEmpty() }
                            ?.map { it.toSymbolItem() }
                            ?: localSymbols.ifEmpty { AttendanceSymbolItem.DEFAULT_SYMBOLS }

                        NotificationSyncManager.onEmployeeSnapshot(
                            context = applicationContext,
                            prefs = prefs,
                            uid = user.uid,
                            employeeCode = boundCode,
                            symbols = resolvedSymbols,
                            account = snap.account,
                            months = snap.months,
                            policy = snap.policy,
                            leaveRequests = snap.leaveRequests,
                            leaveBalances = snap.leaveBalances,
                            leaveAdjustments = snap.leaveAdjustments,
                            dayComments = snap.dayComments,
                            salaryProfile = snap.salaryProfile,
                            salaryItems = snap.salaryItems,
                            salarySnapshots = snap.salarySnapshots
                        )
                    }
                }
            } catch (_: Exception) {
            } finally {
                jobFinished(params, false)
            }
        }
        return true
    }

    override fun onStopJob(params: JobParameters?): Boolean {
        serviceScope.cancel()
        return false
    }
}
