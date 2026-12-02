package com.example.data.export

import android.content.Context
import android.net.Uri
import com.example.data.model.AttendanceRecord
import com.example.data.model.AttendanceSymbolItem
import com.example.data.model.Employee
import com.example.data.model.Holiday
import com.example.data.model.HolidayAuditLogEntity
import com.example.data.model.LeaveAdjustmentEntity
import com.example.data.model.LeaveBalanceEntity
import com.example.data.model.LeaveFormArchiveEntity
import com.example.data.model.LocalLeaveRecordEntity
import com.example.data.model.MonthlySalarySnapshot
import com.example.data.model.SalaryItemEntity
import com.example.data.model.SalaryProfile
import com.example.data.repository.AttendanceRepository
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.InputStreamReader
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@JsonClass(generateAdapter = true)
data class BackupData(
    val version: Int = 4,
    val appName: String = "Attendance Pro",
    val backupDate: String,
    val employeesCount: Int,
    val recordsCount: Int,
    val employees: List<Employee>,
    val records: List<AttendanceRecord>,
    val salaryProfile: SalaryProfile? = null,
    val salaryProfiles: List<SalaryProfile> = emptyList(),
    val salaryItems: List<SalaryItemEntity> = emptyList(),
    val monthlySnapshots: List<MonthlySalarySnapshot> = emptyList(),
    val holidays: List<Holiday> = emptyList(),
    val symbols: List<AttendanceSymbolItem> = emptyList(),
    val leaveBalances: List<LeaveBalanceEntity> = emptyList(),
    val leaveAdjustments: List<LeaveAdjustmentEntity> = emptyList(),
    val leaveRecords: List<LocalLeaveRecordEntity> = emptyList(),
    val leaveFormArchives: List<LeaveFormArchiveEntity> = emptyList(),
    val holidayAuditLogs: List<HolidayAuditLogEntity> = emptyList()
)

data class AutoBackupEntry(
    val file: File,
    val fileName: String,
    val timestamp: Long,
    val sizeBytes: Long,
    val isAuto: Boolean
)

object BackupRestoreHelper {

    private val moshi: Moshi = Moshi.Builder()
        .add(KotlinJsonAdapterFactory())
        .build()

    private val adapter = moshi.adapter(BackupData::class.java)

    private fun backupDir(context: Context): File =
        File(context.filesDir, "backups").apply { mkdirs() }

    suspend fun createBackup(
        context: Context,
        repository: AttendanceRepository,
        isAuto: Boolean = false,
        maxAutoKeep: Int = 7
    ): File? = withContext(Dispatchers.IO) {
        try {
            val employees = repository.getAllEmployeesList()
            val records = repository.getAllAttendanceList()
            val salaryProfiles = repository.getAllSalaryProfilesList()
            val templateProfile = salaryProfiles.find { it.employeeId == 0L } ?: repository.getSalaryProfileDirect(0L)
            val salaryItems = repository.getAllSalaryItemsList()
            val snapshots = repository.getAllSnapshotsList()
            val holidays = repository.getAllHolidaysList()
            val symbols = repository.getAllSymbolsList()
            val leaveBalances = repository.getAllLeaveBalancesList()
            val leaveAdjustments = repository.getAllLeaveAdjustmentsList()
            val leaveRecords = repository.getAllLocalLeaveRecordsList()
            val leaveFormArchives = repository.getAllLeaveFormArchivesList()
            val holidayAuditLogs = repository.getAllHolidayAuditLogsList()
            val dateStr = SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.US).format(Date())

            val backup = BackupData(
                version = 5,
                backupDate = dateStr,
                employeesCount = employees.size,
                recordsCount = records.size,
                employees = employees,
                records = records,
                salaryProfile = templateProfile,
                salaryProfiles = salaryProfiles,
                salaryItems = salaryItems,
                monthlySnapshots = snapshots,
                holidays = holidays,
                symbols = symbols,
                leaveBalances = leaveBalances,
                leaveAdjustments = leaveAdjustments,
                leaveRecords = leaveRecords,
                leaveFormArchives = leaveFormArchives,
                holidayAuditLogs = holidayAuditLogs
            )

            val json = adapter.indent("  ").toJson(backup)
            val dir = backupDir(context)
            val prefix = if (isAuto) "auto_backup_" else "attendance_backup_"
            val file = File(dir, "$prefix$dateStr.json")

            FileOutputStream(file).use { fos ->
                fos.write(json.toByteArray(Charsets.UTF_8))
            }

            if (isAuto) {
                pruneOldAutoBackups(dir, maxAutoKeep)
            }
            file
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    private fun pruneOldAutoBackups(dir: File, maxKeep: Int) {
        val autoFiles = dir.listFiles { file ->
            file.isFile && file.name.startsWith("auto_backup_") && file.name.endsWith(".json")
        }?.sortedByDescending { it.lastModified() } ?: return

        if (autoFiles.size > maxKeep) {
            autoFiles.drop(maxKeep).forEach { old ->
                runCatching { old.delete() }
            }
        }
    }

    suspend fun listBackups(context: Context): List<AutoBackupEntry> = withContext(Dispatchers.IO) {
        val dir = backupDir(context)
        dir.listFiles { file -> file.isFile && file.name.endsWith(".json") }
            ?.sortedByDescending { it.lastModified() }
            ?.map { file ->
                AutoBackupEntry(
                    file = file,
                    fileName = file.name,
                    timestamp = file.lastModified(),
                    sizeBytes = file.length(),
                    isAuto = file.name.startsWith("auto_backup_")
                )
            } ?: emptyList()
    }

    suspend fun deleteBackupFile(file: File): Boolean = withContext(Dispatchers.IO) {
        runCatching { file.delete() }.getOrDefault(false)
    }

    suspend fun restoreFromFile(
        context: Context,
        file: File,
        repository: AttendanceRepository
    ): Result<Int> = withContext(Dispatchers.IO) {
        try {
            val jsonString = file.readText(Charsets.UTF_8)
            restoreFromJson(jsonString, repository)
        } catch (e: Exception) {
            e.printStackTrace()
            Result.failure(e)
        }
    }

    suspend fun restoreBackup(
        context: Context,
        uri: Uri,
        repository: AttendanceRepository
    ): Result<Int> = withContext(Dispatchers.IO) {
        try {
            val contentResolver = context.contentResolver
            val inputStream = contentResolver.openInputStream(uri)
                ?: return@withContext Result.failure(Exception("تعذر فتح ملف النسخة الاحتياطية"))

            val jsonString = InputStreamReader(inputStream, Charsets.UTF_8).use { it.readText() }
            restoreFromJson(jsonString, repository)
        } catch (e: Exception) {
            e.printStackTrace()
            Result.failure(e)
        }
    }

    suspend fun restoreFromJson(
        jsonString: String,
        repository: AttendanceRepository
    ): Result<Int> {
        val backup = adapter.fromJson(jsonString)
            ?: return Result.failure(Exception("تنسيق النسخة الاحتياطية غير صالح"))

        if (
            backup.employees.isEmpty() &&
            backup.records.isEmpty() &&
            backup.salaryProfile == null &&
            backup.salaryProfiles.isEmpty() &&
            backup.monthlySnapshots.isEmpty() &&
            backup.holidays.isEmpty() &&
            backup.symbols.isEmpty() &&
            backup.leaveRecords.isEmpty()
        ) {
            return Result.failure(Exception("ملف النسخة الاحتياطية فارغ"))
        }

        repository.restoreDatabase(
            employees = backup.employees,
            records = backup.records,
            salaryProfile = backup.salaryProfile,
            salaryProfiles = backup.salaryProfiles,
            salaryItems = backup.salaryItems,
            monthlySnapshots = backup.monthlySnapshots,
            holidays = backup.holidays,
            symbols = backup.symbols,
            leaveBalances = backup.leaveBalances,
            leaveAdjustments = backup.leaveAdjustments,
            leaveRecords = backup.leaveRecords,
            leaveFormArchives = backup.leaveFormArchives,
            holidayAuditLogs = backup.holidayAuditLogs
        )
        return Result.success(backup.employees.size)
    }
}
