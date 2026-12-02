package com.example.data.export

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import com.example.data.cloud.CloudAuthCrypto
import com.example.data.local.AppDatabase
import com.example.data.repository.AttendanceRepository
import com.example.data.repository.PreferencesRepository
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * مجدول النسخ الاحتياطي التلقائي المحلي والسحابي (Google Drive) باستخدام JobScheduler
 */
object AutoBackupScheduler {

    private const val JOB_ID = 4102
    private const val DRIVE_JOB_ID = 4103
    private const val ONE_DAY_MS = 24L * 60L * 60L * 1000L
    private const val ONE_WEEK_MS = 7L * ONE_DAY_MS

    private val driveBackupMutex = Mutex()

    fun syncSchedule(context: Context, enabled: Boolean, frequency: String) {
        runCatching {
            val scheduler = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return
            if (!enabled) {
                scheduler.cancel(JOB_ID)
                return
            }
            val intervalMillis = when (frequency) {
                "WEEKLY" -> ONE_WEEK_MS
                else -> ONE_DAY_MS // "DAILY" and background fallback for "ON_CHANGE"
            }
            val componentName = ComponentName(context, AutoBackupJobService::class.java)
            val jobInfo = JobInfo.Builder(JOB_ID, componentName)
                .setPeriodic(intervalMillis)
                .setRequiresBatteryNotLow(false)
                .setPersisted(false)
                .build()
            scheduler.schedule(jobInfo)
        }
    }

    fun syncDriveSchedule(context: Context, enabled: Boolean) {
        runCatching {
            val scheduler = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return
            if (!enabled) {
                scheduler.cancel(DRIVE_JOB_ID)
                return
            }
            val componentName = ComponentName(context, DriveAutoBackupJobService::class.java)
            val jobInfo = JobInfo.Builder(DRIVE_JOB_ID, componentName)
                .setPeriodic(ONE_DAY_MS)
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setRequiresBatteryNotLow(false)
                .setPersisted(false)
                .build()
            scheduler.schedule(jobInfo)
        }
    }

    fun isDueForPeriodicBackup(lastBackupTime: Long, frequency: String, now: Long = System.currentTimeMillis()): Boolean {
        if (lastBackupTime <= 0L) return true
        val elapsed = now - lastBackupTime
        return when (frequency) {
            "ON_CHANGE" -> elapsed >= 60_000L // throttle to max once per minute on change
            "DAILY" -> elapsed >= ONE_DAY_MS
            "WEEKLY" -> elapsed >= ONE_WEEK_MS
            else -> elapsed >= ONE_DAY_MS
        }
    }

    suspend fun performDailyDriveBackupIfDue(
        context: Context,
        repository: AttendanceRepository,
        prefs: PreferencesRepository,
        force: Boolean = false
    ): Result<DriveBackupItem?> = driveBackupMutex.withLock {
        val role = prefs.cloudRole.first()
        if (role == CloudAuthCrypto.ROLE_EMPLOYEE) {
            return@withLock Result.success(null)
        }
        val driveEnabled = prefs.driveAutoBackupEnabled.first()
        val driveLinked = prefs.driveLinked.first()
        if (!force && (!driveEnabled || !driveLinked)) {
            return@withLock Result.success(null)
        }
        val lastDriveTime = prefs.lastDriveBackupTime.first()
        if (!force && !isDueForPeriodicBackup(lastDriveTime, "DAILY")) {
            return@withLock Result.success(null)
        }
        val hasAnyData = repository.getAllEmployeesList().isNotEmpty() ||
            repository.getAllAttendanceList().isNotEmpty()
        if (!hasAnyData) {
            return@withLock Result.success(null)
        }

        val savedEmail = prefs.driveAccountEmail.first()
        val firebaseEmail = runCatching { FirebaseAuth.getInstance().currentUser?.email }.getOrNull().orEmpty()
        val targetEmail = savedEmail.ifBlank { firebaseEmail }

        val tokenResult = GoogleDriveBackupHelper.acquireSilentAccessToken(context, targetEmail)
        val (token, resolvedEmail) = when (tokenResult) {
            is DriveSilentTokenResult.Success -> tokenResult.token to tokenResult.email
            is DriveSilentTokenResult.NeedsConsentIntent -> {
                val msg = "مطلوب تأكيد صلاحية Google Drive من الإعدادات"
                prefs.setLastDriveBackupResult(0L, msg)
                return@withLock Result.failure(IllegalStateException(msg))
            }
            is DriveSilentTokenResult.Failure -> {
                prefs.setLastDriveBackupResult(0L, tokenResult.message)
                return@withLock Result.failure(IllegalStateException(tokenResult.message, tokenResult.cause))
            }
        }

        val maxKeep = prefs.autoBackupMaxKeep.first()
        val file = BackupRestoreHelper.createBackup(
            context = context,
            repository = repository,
            isAuto = true,
            maxAutoKeep = maxKeep
        ) ?: return@withLock Result.failure(IllegalStateException("تعذر إنشاء ملف النسخة الاحتياطية"))

        val json = runCatching { file.readText(Charsets.UTF_8) }.getOrNull()
        if (json.isNullOrBlank()) {
            return@withLock Result.failure(IllegalStateException("تعذر قراءة ملف النسخة الاحتياطية"))
        }

        val stamp = SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.US).format(Date())
        val driveName = "AttendancePro_Auto_$stamp.json"
        val uploadRes = GoogleDriveBackupHelper.uploadJsonBackupWithRefresh(
            context = context,
            accountEmail = resolvedEmail,
            initialToken = token,
            fileName = driveName,
            jsonContent = json
        )

        return@withLock uploadRes.fold(
            onSuccess = { (item, freshToken) ->
                val now = System.currentTimeMillis()
                prefs.setDriveLinked(resolvedEmail, linked = true)
                prefs.setLastDriveBackupResult(now, "OK")
                GoogleDriveBackupHelper.pruneOldDriveAutoBackups(freshToken, maxKeep = 14)
                Result.success(item)
            },
            onFailure = { err ->
                val formatted = GoogleDriveBackupHelper.formatDriveError(err)
                prefs.setLastDriveBackupResult(0L, formatted)
                Result.failure(IllegalStateException(formatted, err))
            }
        )
    }
}

class AutoBackupJobService : JobService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onStartJob(params: JobParameters?): Boolean {
        serviceScope.launch {
            try {
                val prefs = PreferencesRepository(applicationContext)
                val enabled = prefs.autoBackupEnabled.first()
                val db = AppDatabase.getInstance(applicationContext)
                val repo = AttendanceRepository(
                    db.employeeDao(),
                    db.attendanceDao(),
                    db.holidayDao(),
                    db.symbolDao(),
                    db.salaryDao()
                )
                if (enabled) {
                    val maxKeep = prefs.autoBackupMaxKeep.first()
                    val file = BackupRestoreHelper.createBackup(
                        context = applicationContext,
                        repository = repo,
                        isAuto = true,
                        maxAutoKeep = maxKeep
                    )
                    if (file != null) {
                        prefs.setLastAutoBackupTime(System.currentTimeMillis())
                    }
                }
                // Also run automatic daily Google Drive backup if linked & due
                AutoBackupScheduler.performDailyDriveBackupIfDue(
                    context = applicationContext,
                    repository = repo,
                    prefs = prefs
                )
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

class DriveAutoBackupJobService : JobService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onStartJob(params: JobParameters?): Boolean {
        serviceScope.launch {
            try {
                val prefs = PreferencesRepository(applicationContext)
                val db = AppDatabase.getInstance(applicationContext)
                val repo = AttendanceRepository(
                    db.employeeDao(),
                    db.attendanceDao(),
                    db.holidayDao(),
                    db.symbolDao(),
                    db.salaryDao()
                )
                AutoBackupScheduler.performDailyDriveBackupIfDue(
                    context = applicationContext,
                    repository = repo,
                    prefs = prefs
                )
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
