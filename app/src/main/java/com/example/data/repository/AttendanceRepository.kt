package com.example.data.repository

import com.example.data.cloud.CloudAuthCrypto
import com.example.data.cloud.CloudCompanyPolicy
import com.example.data.cloud.CloudEmployeeAccount
import com.example.data.cloud.CloudEmployeeMonth
import com.example.data.cloud.CloudLeaveAdjustment
import com.example.data.cloud.CloudLeaveBalance
import com.example.data.cloud.CloudLeaveRequest
import com.example.data.cloud.CloudSalaryItem
import com.example.data.cloud.CloudSalaryProfile
import com.example.data.cloud.CloudSalarySnapshot
import com.example.data.leaves.LeaveCalculator
import com.example.data.leaves.LeaveCalculator.toLocalLeaveRecord
import com.example.data.local.AttendanceDao
import com.example.data.local.EmployeeDao
import com.example.data.local.HolidayDao
import com.example.data.local.LeaveDao
import com.example.data.local.SalaryDao
import com.example.data.local.SymbolDao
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
import com.example.data.model.MonthlySummary
import com.example.data.model.SalaryItemEntity
import com.example.data.model.SalaryProfile
import com.example.data.payroll.PayrollCalculator
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

class AttendanceRepository(
    private val employeeDao: EmployeeDao,
    private val attendanceDao: AttendanceDao,
    private val holidayDao: HolidayDao,
    private val symbolDao: SymbolDao,
    private val salaryDao: SalaryDao,
    private val leaveDao: LeaveDao? = null
) {
    private val cloudSyncMutex = Mutex()
    private val recentSalaryPushAtByScope = java.util.concurrent.ConcurrentHashMap<String, Long>()
    private val lastSeenCloudProfileSigByScope = java.util.concurrent.ConcurrentHashMap<String, String>()
    private val prePushCloudProfileSigByScope = java.util.concurrent.ConcurrentHashMap<String, String>()

    fun markLocalSalaryPush(scopeCode: String) {
        val clean = CloudAuthCrypto.salaryScopeCodeForEmployee(scopeCode)
        recentSalaryPushAtByScope[clean] = System.currentTimeMillis()
        lastSeenCloudProfileSigByScope[clean]?.let { prePushCloudProfileSigByScope[clean] = it }
    }

    private fun cloudProfileSignature(prof: CloudSalaryProfile): String {
        val serverMs = prof.updatedAt?.toDate()?.time ?: 0L
        return "${prof.updatedByUid}|${prof.clientUpdatedAt}|$serverMs|${prof.basicSalary}|${prof.socialInsurance}|${prof.fixedAllowances}|${prof.workAllowance}|${prof.mealAllowance}|${prof.specialAllowance}|${prof.attendanceBonus}|${prof.otherFixedEarnings}|${prof.otherDeductions}|${prof.monthlyWorkingHours}|${prof.nightShiftHours}|${prof.nightShiftMultipliers}|${prof.overtimeMealAmount}|${prof.saturdayHours}|${prof.saturdayNightHours}|${prof.overnightHours}|${prof.fridayCalcMode}|${prof.fridayHours}|${prof.fridayMultiplier}|${prof.fridayIncludeMeal}|${prof.officialHolidayCalcMode}|${prof.officialHolidayHours}|${prof.officialHolidayMultiplier}|${prof.officialHolidayIncludeMeal}|${prof.taxYear}|${prof.personalExemptionAnnual}|${prof.customTaxBracketsJson}|${prof.mealAllowanceTaxExempt}|${prof.specialAllowanceTaxExempt}|${prof.sickLeaveDeductionRate}|${prof.settingsLocked}"
    }

    val allEmployees: Flow<List<Employee>> = employeeDao.getAllEmployees()
    val activeEmployees: Flow<List<Employee>> = employeeDao.getActiveEmployees()
    val allAttendanceRecords: Flow<List<AttendanceRecord>> = attendanceDao.getAllRecords()
    val allDepartments: Flow<List<String>> = employeeDao.getAllDepartments()
    val allHolidays: Flow<List<Holiday>> = holidayDao.getAllHolidays()
    val allHolidayAuditLogs: Flow<List<HolidayAuditLogEntity>> = holidayDao.getAllHolidayAuditLogs()
    val allSymbols: Flow<List<AttendanceSymbolItem>> = symbolDao.getAllSymbols()

    // Leave Flows
    val allLeaveBalances: Flow<List<LeaveBalanceEntity>> =
        leaveDao?.getAllLeaveBalances() ?: flowOf(emptyList())
    val allLeaveAdjustments: Flow<List<LeaveAdjustmentEntity>> =
        leaveDao?.getAllLeaveAdjustments() ?: flowOf(emptyList())
    val allLocalLeaveRecords: Flow<List<LocalLeaveRecordEntity>> =
        leaveDao?.getAllLocalLeaveRecords() ?: flowOf(emptyList())
    val allLeaveFormArchives: Flow<List<LeaveFormArchiveEntity>> =
        leaveDao?.getAllLeaveFormArchives() ?: flowOf(emptyList())

    // Per-employee & Template Salary Flows
    val allSalaryProfiles: Flow<List<SalaryProfile>> = salaryDao.getAllSalaryProfiles()
    val salaryProfile: Flow<SalaryProfile> = salaryDao.getSalaryProfileForEmployee(0L).map { it ?: SalaryProfile(employeeId = 0L) }
    val allSalaryItems: Flow<List<SalaryItemEntity>> = salaryDao.getAllSalaryItems()
    val allMonthlySnapshots: Flow<List<MonthlySalarySnapshot>> = salaryDao.getAllSnapshots()

    fun getSnapshotForEmployeeAndMonth(employeeId: Long, month: String): Flow<MonthlySalarySnapshot?> =
        salaryDao.getSnapshotForEmployeeAndMonth(employeeId, month)

    fun searchEmployees(query: String): Flow<List<Employee>> {
        return if (query.isBlank()) {
            employeeDao.getAllEmployees()
        } else {
            employeeDao.searchEmployees(query.trim())
        }
    }

    suspend fun getEmployeeById(id: Long): Employee? = employeeDao.getEmployeeByIdDirect(id)

    suspend fun insertEmployee(employee: Employee): Long {
        val now = System.currentTimeMillis()
        val newId = employeeDao.insertEmployee(employee)
        val template = salaryDao.getSalaryProfileDirect(0L) ?: SalaryProfile(employeeId = 0L)
        val existingProfile = salaryDao.getSalaryProfileDirect(newId)
        if (existingProfile == null && employee.baseSalary > 0.0) {
            salaryDao.upsertSalaryProfile(
                template.copy(
                    employeeId = newId,
                    basicSalary = employee.baseSalary,
                    updatedAt = now
                )
            )
        }
        return newId
    }

    suspend fun updateEmployee(employee: Employee) {
        val now = System.currentTimeMillis()
        employeeDao.updateEmployee(employee)
        val existingProfile = salaryDao.getSalaryProfileDirect(employee.id)
        if (existingProfile != null) {
            if (existingProfile.basicSalary != employee.baseSalary) {
                val updatedProf = existingProfile.copy(
                    basicSalary = employee.baseSalary,
                    updatedAt = now
                )
                salaryDao.upsertSalaryProfile(updatedProf)
                refreshNonFinalizedSnapshotsForProfile(updatedProf)
            }
        } else if (employee.baseSalary > 0.0) {
            val template = salaryDao.getSalaryProfileDirect(0L) ?: SalaryProfile(employeeId = 0L)
            val createdProf = template.copy(
                employeeId = employee.id,
                basicSalary = employee.baseSalary,
                updatedAt = now
            )
            salaryDao.upsertSalaryProfile(createdProf)
            refreshNonFinalizedSnapshotsForProfile(createdProf)
        }
    }

    suspend fun updateSalaryProfileBasicFromEmployee(
        employee: Employee,
        currentMonth: String,
        timestamp: Long = System.currentTimeMillis()
    ): SalaryProfile {
        val existingProfile = salaryDao.getSalaryProfileDirect(employee.id)
        val template = salaryDao.getSalaryProfileDirect(0L) ?: SalaryProfile(employeeId = 0L)
        val targetProfile = (existingProfile ?: template).copy(
            employeeId = employee.id,
            basicSalary = employee.baseSalary,
            updatedAt = timestamp
        )
        salaryDao.upsertSalaryProfile(targetProfile)
        refreshNonFinalizedSnapshotsForProfile(targetProfile, ensureMonth = currentMonth)
        return targetProfile
    }

    suspend fun deleteEmployee(employee: Employee) {
        attendanceDao.deleteRecordsForEmployee(employee.id)
        salaryDao.deleteSalaryProfileForEmployee(employee.id)
        salaryDao.deleteSalaryItemsForEmployee(employee.id)
        salaryDao.deleteSnapshotsForEmployee(employee.id)
        employeeDao.deleteEmployee(employee)
    }

    suspend fun deleteEmployeeById(id: Long) {
        attendanceDao.deleteRecordsForEmployee(id)
        salaryDao.deleteSalaryProfileForEmployee(id)
        salaryDao.deleteSalaryItemsForEmployee(id)
        salaryDao.deleteSnapshotsForEmployee(id)
        employeeDao.deleteEmployeeById(id)
    }

    // Attendance Records
    fun getRecordsForEmployeeAndMonth(employeeId: Long, monthPrefix: String): Flow<List<AttendanceRecord>> {
        return attendanceDao.getRecordsForEmployeeAndMonth(employeeId, monthPrefix)
    }

    fun getRecordsForMonth(monthPrefix: String): Flow<List<AttendanceRecord>> {
        return attendanceDao.getRecordsForMonth(monthPrefix)
    }

    fun getRecordsForYear(yearPrefix: String): Flow<List<AttendanceRecord>> {
        return attendanceDao.getRecordsForYear(yearPrefix)
    }

    fun getRecordsForDate(date: String): Flow<List<AttendanceRecord>> {
        return attendanceDao.getRecordsForDate(date)
    }

    fun getOvertimeAndNightShiftRecords(monthPrefix: String): Flow<List<AttendanceRecord>> {
        return attendanceDao.getOvertimeAndNightShiftRecords(monthPrefix)
    }

    suspend fun getAttendanceRecord(employeeId: Long, date: String): AttendanceRecord? {
        return attendanceDao.getRecord(employeeId, date)
    }

    /**
     * حفظ السجل مع تطبيق نظام الحساب التلقائي للإضافي (OT) والسهر (O) والسبت والبيات
     */
    suspend fun saveAttendanceRecordWithAutoCalculation(
        record: AttendanceRecord,
        weeklyRestDays: Set<Int>,
        holidays: List<Holiday>,
        standardCheckOutTime: String,
        symbols: List<AttendanceSymbolItem> = AttendanceSymbolItem.DEFAULT_SYMBOLS
    ): Long {
        val calculated = applyAutoOvertimeAndNightShift(
            record = record,
            weeklyRestDays = weeklyRestDays,
            holidays = holidays,
            standardCheckOutTime = standardCheckOutTime,
            symbols = symbols
        )
        return attendanceDao.insertOrUpdate(calculated)
    }

    suspend fun saveAttendanceRecord(record: AttendanceRecord): Long {
        return attendanceDao.insertOrUpdate(record)
    }

    suspend fun saveBulkAttendanceRecords(records: List<AttendanceRecord>) {
        attendanceDao.insertOrUpdateAll(records)
    }

    suspend fun deleteAttendanceRecord(id: Long) {
        attendanceDao.deleteRecord(id)
    }

    suspend fun deleteAttendanceByEmployeeAndDate(employeeId: Long, date: String) {
        attendanceDao.deleteRecordByEmployeeAndDate(employeeId, date)
    }

    suspend fun deleteRecordsForEmployeeAndMonth(employeeId: Long, monthPrefix: String) {
        attendanceDao.deleteRecordsForEmployeeAndMonth(employeeId, monthPrefix)
    }

    suspend fun deleteRecordsForEmployeeAllTime(employeeId: Long) {
        attendanceDao.deleteRecordsForEmployee(employeeId)
    }

    suspend fun deleteRecordsForAllEmployeesMonth(monthPrefix: String) {
        attendanceDao.deleteRecordsForMonth(monthPrefix)
    }

    suspend fun deleteRecordsForAllEmployeesAllTime() {
        attendanceDao.clearAllAttendance()
    }

    suspend fun deleteRecordsForDateAllEmployees(date: String) {
        attendanceDao.deleteRecordsForDate(date)
    }

    suspend fun getDistinctMonthsForEmployee(employeeId: Long): List<String> =
        attendanceDao.getDistinctMonthsForEmployee(employeeId)

    suspend fun getAllDistinctMonths(): List<String> =
        attendanceDao.getAllDistinctMonths()

    suspend fun getAllEmployeesList(): List<Employee> = employeeDao.getAllEmployeesList()
    suspend fun getAllAttendanceList(): List<AttendanceRecord> = attendanceDao.getAllRecordsList()
    suspend fun getRecordsForEmployeeAndMonthList(employeeId: Long, monthPrefix: String): List<AttendanceRecord> =
        attendanceDao.getRecordsForEmployeeAndMonthList(employeeId, monthPrefix)
    suspend fun getAllHolidaysList(): List<Holiday> = holidayDao.getAllHolidaysList()
    suspend fun getAllSymbolsList(): List<AttendanceSymbolItem> = symbolDao.getAllSymbolsList()

    // Salary Settings & Snapshots CRUD (Per-Employee + Default Template)
    suspend fun getSalaryProfileDirect(employeeId: Long = 0L): SalaryProfile {
        val direct = salaryDao.getSalaryProfileDirect(employeeId)
        if (direct != null) return direct
        if (employeeId > 0L) {
            val template = salaryDao.getSalaryProfileDirect(0L) ?: SalaryProfile(employeeId = 0L)
            val emp = employeeDao.getEmployeeByIdDirect(employeeId)
            return template.copy(
                employeeId = employeeId,
                basicSalary = if (emp != null && emp.baseSalary > 0.0) emp.baseSalary else template.basicSalary
            )
        }
        return SalaryProfile(employeeId = 0L)
    }

    suspend fun getAllSalaryProfilesList(): List<SalaryProfile> = salaryDao.getAllSalaryProfilesList()

    private suspend fun refreshNonFinalizedSnapshotsForProfile(
        profile: SalaryProfile,
        ensureMonth: String? = null
    ) {
        val empSnaps = salaryDao.getAllSnapshotsList().filter { it.employeeId == profile.employeeId }
        val updatedMonths = mutableSetOf<String>()
        empSnaps.forEach { snap ->
            if (!snap.isFinalized) {
                salaryDao.upsertSnapshot(
                    MonthlySalarySnapshot.fromProfile(
                        month = snap.month,
                        profile = profile,
                        existing = snap,
                        employeeId = profile.employeeId
                    ).copy(updatedAt = profile.updatedAt)
                )
                updatedMonths.add(snap.month)
            }
        }
        if (!ensureMonth.isNullOrBlank() && ensureMonth !in updatedMonths) {
            val existingSnap = salaryDao.getSnapshotForEmployeeAndMonthDirect(profile.employeeId, ensureMonth)
            if (existingSnap == null || !existingSnap.isFinalized) {
                salaryDao.upsertSnapshot(
                    MonthlySalarySnapshot.fromProfile(
                        month = ensureMonth,
                        profile = profile,
                        existing = existingSnap,
                        employeeId = profile.employeeId
                    ).copy(updatedAt = profile.updatedAt)
                )
            }
        }
    }

    suspend fun saveSalaryProfile(profile: SalaryProfile, currentMonth: String) {
        val effectiveTimestamp = if (profile.updatedAt > 0L) profile.updatedAt else System.currentTimeMillis()
        val updated = profile.copy(updatedAt = effectiveTimestamp)
        salaryDao.upsertSalaryProfile(updated)

        // Sync Employee.baseSalary when saving an individual employee's salary settings
        if (updated.employeeId > 0L) {
            val emp = employeeDao.getEmployeeByIdDirect(updated.employeeId)
            if (emp != null && emp.baseSalary != updated.basicSalary) {
                employeeDao.updateEmployee(emp.copy(baseSalary = updated.basicSalary))
            }
        }

        // Refresh current month snapshot & all non-finalized local snapshots for this profile
        refreshNonFinalizedSnapshotsForProfile(updated, ensureMonth = currentMonth)
    }

    suspend fun upsertSalaryItem(item: SalaryItemEntity): Long = salaryDao.insertSalaryItem(item)

    suspend fun upsertSalaryItemWithCloudId(item: SalaryItemEntity, scopeCode: String): SalaryItemEntity {
        val insertedId = salaryDao.insertSalaryItem(item)
        val actualId = if (item.id > 0L) item.id else insertedId
        val cleanScope = scopeCode.trim().replace(Regex("[^a-zA-Z0-9_\\-]"), "_").ifBlank { "ALL" }
        val finalCloudId = item.cloudId.ifBlank { "${cleanScope}_${item.createdAt}_${actualId}" }
        val finalItem = item.copy(id = actualId, cloudId = finalCloudId)
        if (item.cloudId.isBlank() || item.id == 0L) {
            salaryDao.insertSalaryItem(finalItem)
        }
        return finalItem
    }

    suspend fun deleteSalaryItem(item: SalaryItemEntity) = salaryDao.deleteSalaryItem(item)

    suspend fun saveMonthlySnapshot(snapshot: MonthlySalarySnapshot) {
        salaryDao.upsertSnapshot(snapshot)
    }

    suspend fun getSnapshotForEmployeeAndMonthDirect(employeeId: Long, month: String): MonthlySalarySnapshot? =
        salaryDao.getSnapshotForEmployeeAndMonthDirect(employeeId, month)

    suspend fun getAllSalaryItemsList(): List<SalaryItemEntity> = salaryDao.getAllSalaryItemsList()

    suspend fun getAllSnapshotsList(): List<MonthlySalarySnapshot> = salaryDao.getAllSnapshotsList()

    // Symbols Management
    suspend fun insertSymbol(symbol: AttendanceSymbolItem) {
        symbolDao.insertSymbol(symbol)
    }

    suspend fun saveOrRenameSymbol(oldCode: String?, symbol: AttendanceSymbolItem) {
        if (!oldCode.isNullOrBlank() && !oldCode.equals(symbol.code, ignoreCase = false)) {
            symbolDao.deleteSymbolByCode(oldCode)
            attendanceDao.renameStatusCode(oldCode, symbol.code)
            leaveDao?.renameLeaveType(oldCode, symbol.code)
            leaveDao?.renameAdjustmentLeaveType(oldCode, symbol.code)
            leaveDao?.renameArchiveLeaveType(oldCode, symbol.code)
        }
        symbolDao.insertSymbol(symbol)
    }

    suspend fun updateSymbol(symbol: AttendanceSymbolItem) {
        symbolDao.updateSymbol(symbol)
    }

    suspend fun deleteSymbol(code: String) {
        symbolDao.deleteSymbolByCode(code)
    }

    suspend fun resetDefaultSymbols() {
        symbolDao.clearAllSymbols()
        symbolDao.insertAll(AttendanceSymbolItem.DEFAULT_SYMBOLS)
    }

    private fun withRequiredDefaultSymbols(symbols: List<AttendanceSymbolItem>): List<AttendanceSymbolItem> {
        if (symbols.isEmpty()) return AttendanceSymbolItem.DEFAULT_SYMBOLS
        val hasHalfDay = symbols.any {
            it.resolveCategory() == AttendanceSymbolItem.CAT_HALF_DAY || it.code.equals("HD", ignoreCase = true)
        }
        return if (hasHalfDay) {
            symbols
        } else {
            val defaultHd = AttendanceSymbolItem.DEFAULT_SYMBOLS.first { it.code == "HD" }
            val result = symbols.toMutableList()
            val offIdx = result.indexOfFirst { it.code.equals("OFF", ignoreCase = true) }
            if (offIdx >= 0) result.add(offIdx, defaultHd) else result.add(defaultHd)
            result.mapIndexed { idx, item -> item.copy(sortOrder = idx + 1) }
        }
    }

    suspend fun replaceAllSymbolsFromCloud(symbols: List<AttendanceSymbolItem>) {
        if (symbols.isEmpty()) return
        symbolDao.clearAllSymbols()
        symbolDao.insertAll(withRequiredDefaultSymbols(symbols))
    }

    // Holidays & Audit Logs Management
    suspend fun insertHoliday(holiday: Holiday): Long = holidayDao.insertHoliday(holiday)

    suspend fun updateHoliday(holiday: Holiday) = holidayDao.updateHoliday(holiday)

    suspend fun deleteHoliday(holiday: Holiday) = holidayDao.deleteHoliday(holiday)

    suspend fun deleteHolidayById(id: Long) = holidayDao.deleteHolidayById(id)

    suspend fun insertHolidayAuditLog(log: HolidayAuditLogEntity) = holidayDao.insertAuditLog(log)

    suspend fun insertHolidayAuditLogs(logs: List<HolidayAuditLogEntity>) {
        if (logs.isNotEmpty()) holidayDao.insertAuditLogs(logs)
    }

    suspend fun getAllHolidayAuditLogsList(): List<HolidayAuditLogEntity> = holidayDao.getAllHolidayAuditLogsList()

    suspend fun mergeAutoSyncedHolidays(
        mergedHolidays: List<Holiday>,
        auditLogs: List<HolidayAuditLogEntity>
    ) = cloudSyncMutex.withLock {
        holidayDao.clearAllHolidays()
        if (mergedHolidays.isNotEmpty()) {
            holidayDao.insertAll(mergedHolidays.map { it.copy(id = 0L) })
        }
        if (auditLogs.isNotEmpty()) {
            holidayDao.insertAuditLogs(auditLogs)
        }
    }

    suspend fun mergeHolidaysFromCloudPolicy(cloudHolidays: List<Holiday>) = cloudSyncMutex.withLock {
        if (cloudHolidays.isEmpty()) return@withLock
        val existing = holidayDao.getAllHolidaysList()
        val preservedManual = existing.filter { it.isManuallyModified || it.isCompanyException }
        val result = mutableListOf<Holiday>()
        result.addAll(preservedManual)
        cloudHolidays.forEach { ch ->
            val alreadyCovered = result.any {
                (ch.uidKey.isNotBlank() && it.uidKey.equals(ch.uidKey, ignoreCase = true)) ||
                    (it.date == ch.date && it.name.trim() == ch.name.trim())
            }
            if (!alreadyCovered) {
                result.add(ch.copy(id = 0L))
            }
        }
        holidayDao.clearAllHolidays()
        if (result.isNotEmpty()) {
            holidayDao.insertAll(result.sortedBy { it.date })
        }
    }

    suspend fun replaceAllHolidaysFromCloud(holidays: List<Holiday>) {
        holidayDao.clearAllHolidays()
        if (holidays.isNotEmpty()) {
            holidayDao.insertAll(holidays.map { it.copy(id = 0L) })
        }
    }

    suspend fun recalculateCurrentYearLeavesForHolidays(
        targetYear: Int,
        weeklyRestDays: Set<Int>,
        holidays: List<Holiday>
    ): Int {
        val dao = leaveDao ?: return 0
        val yearPrefix = "$targetYear-"
        val all = dao.getAllLocalLeaveRecordsList()
        var updatedCount = 0
        val toUpdate = mutableListOf<LocalLeaveRecordEntity>()
        all.forEach { rec ->
            if (rec.startDate.startsWith(yearPrefix) || rec.endDate.startsWith(yearPrefix)) {
                val breakdown = LeaveCalculator.computeLeaveDayBreakdown(
                    startDate = rec.startDate,
                    endDate = rec.endDate.ifBlank { rec.startDate },
                    weeklyRestDays = weeklyRestDays,
                    holidays = holidays
                )
                if (rec.deductedDays != breakdown.workingDeductibleDays ||
                    rec.weekendDaysCount != breakdown.weekendDays ||
                    rec.officialHolidayDaysCount != breakdown.officialHolidayDays
                ) {
                    toUpdate.add(
                        rec.copy(
                            daysCount = breakdown.totalDays.coerceAtLeast(1),
                            deductedDays = breakdown.workingDeductibleDays,
                            weekendDaysCount = breakdown.weekendDays,
                            officialHolidayDaysCount = breakdown.officialHolidayDays,
                            updatedAtMs = System.currentTimeMillis()
                        )
                    )
                    updatedCount++
                }
            }
        }
        if (toUpdate.isNotEmpty()) {
            dao.upsertLocalLeaveRecords(toUpdate)
        }
        return updatedCount
    }

    // Clear user data (Keep settings/symbols intact if clearing employees/records)
    suspend fun clearAllUserData() {
        attendanceDao.clearAllAttendance()
        employeeDao.clearAllEmployees()
    }

    suspend fun getAllLeaveBalancesList(): List<LeaveBalanceEntity> =
        leaveDao?.getAllLeaveBalancesList() ?: emptyList()

    suspend fun getAllLeaveAdjustmentsList(): List<LeaveAdjustmentEntity> =
        leaveDao?.getAllLeaveAdjustmentsList() ?: emptyList()

    suspend fun getAllLocalLeaveRecordsList(): List<LocalLeaveRecordEntity> =
        leaveDao?.getAllLocalLeaveRecordsList() ?: emptyList()

    suspend fun saveLeaveBalance(balance: LeaveBalanceEntity) {
        leaveDao?.upsertLeaveBalance(balance)
    }

    suspend fun addLeaveAdjustment(adjustment: LeaveAdjustmentEntity) {
        leaveDao?.upsertLeaveAdjustment(adjustment)
    }

    suspend fun deleteLeaveAdjustment(id: String) {
        leaveDao?.deleteLeaveAdjustmentById(id)
    }

    suspend fun upsertLocalLeaveRecord(record: LocalLeaveRecordEntity) {
        leaveDao?.upsertLocalLeaveRecord(record)
    }

    suspend fun deleteLocalLeaveRecord(id: String) {
        leaveDao?.deleteLocalLeaveRecordById(id)
    }

    suspend fun getLocalLeaveRecordById(id: String): LocalLeaveRecordEntity? =
        leaveDao?.getLocalLeaveRecordById(id)

    suspend fun getAllLeaveFormArchivesList(): List<LeaveFormArchiveEntity> =
        leaveDao?.getAllLeaveFormArchivesList() ?: emptyList()

    suspend fun saveLeaveFormArchive(archive: LeaveFormArchiveEntity) {
        leaveDao?.upsertLeaveFormArchive(archive)
    }

    suspend fun deleteLeaveFormArchive(id: String) {
        leaveDao?.deleteLeaveFormArchiveById(id)
    }

    suspend fun mergeCloudLeaveBalances(cloudBalances: List<CloudLeaveBalance>) {
        val dao = leaveDao ?: return
        cloudBalances.forEach { cb ->
            val entity = cb.toEntity()
            val local = dao.getLeaveBalanceDirect(entity.employeeCode, entity.year)
            if (local == null || entity.updatedAt >= local.updatedAt) {
                dao.upsertLeaveBalance(entity)
            }
        }
    }

    suspend fun mergeCloudLeaveAdjustments(cloudAdjustments: List<CloudLeaveAdjustment>, pruneRemoved: Boolean = true) {
        val dao = leaveDao ?: return
        if (cloudAdjustments.isNotEmpty()) {
            dao.upsertLeaveAdjustments(cloudAdjustments.map { it.toEntity() })
        }
        if (pruneRemoved) {
            val cloudIds = cloudAdjustments.map { it.id }.filter { it.isNotBlank() }.toSet()
            dao.getAllLeaveAdjustmentsList().forEach { local ->
                if (local.id.isNotBlank() && local.id !in cloudIds) {
                    dao.deleteLeaveAdjustmentById(local.id)
                }
            }
        }
    }

    suspend fun mergeCloudLeaveRequests(
        cloudRequests: List<CloudLeaveRequest>,
        pruneRemoved: Boolean = true,
        scopeEmployeeCode: String? = null
    ) {
        val dao = leaveDao ?: return
        if (cloudRequests.isNotEmpty()) {
            dao.upsertLocalLeaveRecords(cloudRequests.map { it.toLocalLeaveRecord() })
        }
        if (pruneRemoved) {
            val cloudIds = cloudRequests.map { it.id }.filter { it.isNotBlank() }.toSet()
            val normScope = scopeEmployeeCode?.takeIf { it.isNotBlank() }?.let { LeaveCalculator.normalizeCode(it) }
            dao.getAllLocalLeaveRecordsList().forEach { local ->
                val matchesScope = normScope == null || LeaveCalculator.normalizeCode(local.employeeCode) == normScope
                if (matchesScope && local.id.isNotBlank() && local.id !in cloudIds) {
                    dao.deleteLocalLeaveRecordById(local.id)
                }
            }
        }
    }

    /**
     * Syncs an approved leave range into AttendanceRecord entries, returning the affected "YYYY-MM" months.
     */
    suspend fun syncApprovedLeaveToAttendance(
        employeeCode: String,
        startDate: String,
        endDate: String,
        leaveType: String,
        note: String = ""
    ): Set<String> {
        val code = LeaveCalculator.normalizeCode(employeeCode)
        val emp = employeeDao.getEmployeeByCodeDirect(code)
            ?: employeeDao.getAllEmployeesList().find { LeaveCalculator.normalizeCode(it.code) == code }
            ?: return emptySet()
        val symbols = withRequiredDefaultSymbols(symbolDao.getAllSymbolsList())
        val cleanType = leaveType.trim()
        if (cleanType.equals("OTHER", ignoreCase = true) || cleanType.equals("UNASSIGNED", ignoreCase = true) || cleanType.isBlank()) {
            // Leave type OTHER ("أخرى") is tracked via LeaveRequest & SHINSHIN archive without overriding attendance payroll status
            return emptySet()
        }
        val targetStatus = LeaveCalculator.resolveAttendanceStatusForLeaveType(cleanType, symbols)
            ?: return emptySet()
        val dates = LeaveCalculator.expandDateRange(startDate, endDate)
        val touchedMonths = mutableSetOf<String>()
        val now = System.currentTimeMillis()
        dates.forEach { dateStr ->
            touchedMonths.add(dateStr.take(7))
            val existing = attendanceDao.getRecord(emp.id, dateStr)
            val recordNote = note.trim().ifBlank { existing?.note.orEmpty() }
            if (existing != null) {
                attendanceDao.insertOrUpdate(
                    existing.copy(
                        status = targetStatus,
                        checkInTime = "",
                        checkOutTime = "",
                        hasOvertime = false,
                        overtimeHours = 0.0,
                        overtimeDaysCount = 0,
                        hasNightShift = false,
                        nightShiftHours = 0.0,
                        nightShiftDaysCount = 0,
                        isOvernightWork = false,
                        isSaturdayWork = false,
                        isFridayWork = false,
                        isOfficialHolidayWork = false,
                        delayMinutes = 0,
                        note = recordNote,
                        updatedAt = now
                    )
                )
            } else {
                attendanceDao.insertOrUpdate(
                    AttendanceRecord(
                        employeeId = emp.id,
                        date = dateStr,
                        status = targetStatus,
                        note = recordNote,
                        updatedAt = now
                    )
                )
            }
        }
        return touchedMonths
    }

    /**
     * Removes attendance leave entries for dates previously associated with a cancelled/edited leave
     * if their status is a leave category symbol or one of V/C/S/FH (restoring balance and removing sick deduction automatically).
     */
    suspend fun removeSyncedLeaveDatesFromAttendance(
        employeeCode: String,
        startDate: String,
        endDate: String
    ): Set<String> {
        val code = LeaveCalculator.normalizeCode(employeeCode)
        val emp = employeeDao.getEmployeeByCodeDirect(code)
            ?: employeeDao.getAllEmployeesList().find { LeaveCalculator.normalizeCode(it.code) == code }
            ?: return emptySet()
        val symbols = withRequiredDefaultSymbols(symbolDao.getAllSymbolsList())
        val dates = LeaveCalculator.expandDateRange(startDate, endDate)
        val touchedMonths = mutableSetOf<String>()
        dates.forEach { dateStr ->
            val existing = attendanceDao.getRecord(emp.id, dateStr)
            val isLeaveStatus = existing != null && (
                existing.status in setOf("V", "C", "S", "FH") ||
                    LeaveCalculator.resolveAttendanceLeaveType(existing.status, symbols) != null
                )
            if (isLeaveStatus) {
                attendanceDao.deleteRecordByEmployeeAndDate(emp.id, dateStr)
                touchedMonths.add(dateStr.take(7))
            }
        }
        return touchedMonths
    }

    suspend fun restoreDatabase(
        employees: List<Employee>,
        records: List<AttendanceRecord>,
        salaryProfile: SalaryProfile? = null,
        salaryProfiles: List<SalaryProfile> = emptyList(),
        salaryItems: List<SalaryItemEntity> = emptyList(),
        monthlySnapshots: List<MonthlySalarySnapshot> = emptyList(),
        holidays: List<Holiday> = emptyList(),
        symbols: List<AttendanceSymbolItem> = emptyList(),
        leaveBalances: List<LeaveBalanceEntity> = emptyList(),
        leaveAdjustments: List<LeaveAdjustmentEntity> = emptyList(),
        leaveRecords: List<LocalLeaveRecordEntity> = emptyList(),
        leaveFormArchives: List<LeaveFormArchiveEntity> = emptyList(),
        holidayAuditLogs: List<HolidayAuditLogEntity> = emptyList()
    ) {
        employeeDao.clearAllEmployees()
        attendanceDao.clearAllAttendance()
        salaryDao.clearAllSalaryProfiles()
        salaryDao.clearAllSalaryItems()
        salaryDao.clearAllSnapshots()
        holidayDao.clearAllHolidays()
        holidayDao.clearAllAuditLogs()
        leaveDao?.clearAllLeaveBalances()
        leaveDao?.clearAllLeaveAdjustments()
        leaveDao?.clearAllLocalLeaveRecords()
        leaveDao?.clearAllLeaveFormArchives()
        if (symbols.isNotEmpty()) {
            symbolDao.clearAllSymbols()
        }

        employeeDao.insertEmployeesList(employees)
        attendanceDao.insertOrUpdateAll(records)
        if (salaryProfiles.isNotEmpty()) {
            salaryDao.upsertSalaryProfiles(salaryProfiles)
            if (salaryProfiles.none { it.employeeId == 0L }) {
                salaryDao.upsertSalaryProfile(salaryProfile?.copy(employeeId = 0L) ?: SalaryProfile(employeeId = 0L))
            }
        } else if (salaryProfile != null) {
            salaryDao.upsertSalaryProfile(salaryProfile.copy(employeeId = 0L))
        } else {
            salaryDao.upsertSalaryProfile(SalaryProfile(employeeId = 0L))
        }
        if (salaryItems.isNotEmpty()) {
            salaryDao.insertSalaryItemsList(salaryItems)
        }
        if (monthlySnapshots.isNotEmpty()) {
            val normalizedSnapshots = monthlySnapshots.map { snap ->
                val expectedKey = MonthlySalarySnapshot.keyFor(snap.employeeId, snap.month)
                if (snap.snapshotKey == expectedKey) snap else snap.copy(snapshotKey = expectedKey)
            }
            salaryDao.insertSnapshotsList(normalizedSnapshots)
        }
        if (holidays.isNotEmpty()) {
            holidays.forEach { holidayDao.insertHoliday(it) }
        }
        if (holidayAuditLogs.isNotEmpty()) {
            holidayDao.insertAuditLogs(holidayAuditLogs)
        }
        if (symbols.isNotEmpty()) {
            symbolDao.insertAll(withRequiredDefaultSymbols(symbols))
        }
        if (leaveBalances.isNotEmpty()) {
            leaveDao?.upsertLeaveBalances(leaveBalances)
        }
        if (leaveAdjustments.isNotEmpty()) {
            leaveDao?.upsertLeaveAdjustments(leaveAdjustments)
        }
        if (leaveRecords.isNotEmpty()) {
            leaveDao?.upsertLocalLeaveRecords(leaveRecords)
        }
        if (leaveFormArchives.isNotEmpty()) {
            leaveDao?.upsertLeaveFormArchives(leaveFormArchives)
        }
    }

    suspend fun resetSalariesToEmptyForEmployee(employeeId: Long) {
        salaryDao.clearAllSalaryProfiles()
        salaryDao.clearAllSalaryItems()
        salaryDao.clearAllSnapshots()
        salaryDao.upsertSalaryProfile(SalaryProfile(employeeId = 0L, updatedAt = 0L))
        if (employeeId > 0L) {
            salaryDao.upsertSalaryProfile(SalaryProfile(employeeId = employeeId, updatedAt = 0L))
        }
    }

    suspend fun syncEmployeeScopeFromCloud(
        account: CloudEmployeeAccount,
        months: List<CloudEmployeeMonth>,
        policy: CloudCompanyPolicy?,
        shouldInitializeEmptySalary: Boolean,
        cloudSalaryProfile: CloudSalaryProfile? = null,
        cloudSalaryItems: List<CloudSalaryItem> = emptyList(),
        cloudSnapshots: List<CloudSalarySnapshot> = emptyList(),
        currentUid: String = ""
    ): Employee = cloudSyncMutex.withLock {
        val code = account.employeeCode
        // 1. Strict isolation: keep ONLY this employee in local Room on employee devices
        employeeDao.deleteEmployeesExceptCode(code)

        val existingEmp = employeeDao.getEmployeeByCodeDirect(code)
        var targetEmp = if (existingEmp == null) {
            val insertedId = employeeDao.insertEmployee(
                Employee(
                    code = code,
                    name = account.employeeName.ifBlank { code },
                    department = account.department.ifBlank { "عام" },
                    jobTitle = account.jobTitle.ifBlank { "موظف" },
                    baseSalary = cloudSalaryProfile?.basicSalary ?: 0.0,
                    isActive = account.active,
                    photoBase64 = account.photoBase64,
                    section = account.section
                )
            )
            employeeDao.getEmployeeByIdDirect(insertedId) ?: Employee(
                id = insertedId,
                code = code,
                name = account.employeeName.ifBlank { code },
                department = account.department.ifBlank { "عام" },
                jobTitle = account.jobTitle.ifBlank { "موظف" },
                baseSalary = cloudSalaryProfile?.basicSalary ?: 0.0,
                isActive = account.active,
                photoBase64 = account.photoBase64,
                section = account.section
            )
        } else {
            val updated = existingEmp.copy(
                code = code,
                name = account.employeeName.ifBlank { existingEmp.name },
                department = account.department.ifBlank { existingEmp.department },
                jobTitle = account.jobTitle.ifBlank { existingEmp.jobTitle },
                baseSalary = cloudSalaryProfile?.basicSalary
                    ?: if (shouldInitializeEmptySalary) 0.0 else existingEmp.baseSalary,
                isActive = account.active,
                photoBase64 = account.photoBase64,
                section = account.section.ifBlank { existingEmp.section }
            )
            employeeDao.updateEmployee(updated)
            updated
        }

        if (shouldInitializeEmptySalary && cloudSalaryProfile == null) {
            resetSalariesToEmptyForEmployee(targetEmp.id)
        } else if (shouldInitializeEmptySalary) {
            salaryDao.clearAllSalaryProfiles()
            salaryDao.clearAllSalaryItems()
            salaryDao.clearAllSnapshots()
            salaryDao.upsertSalaryProfile(SalaryProfile(employeeId = 0L, updatedAt = 0L))
        }

        // Hydrate / merge cloud salary profile, items, and snapshots when present.
        // Authoritative override when Admin locked salary edit (!account.canEditSalary) or updated by another UID (Admin/Web)
        // ensures device clock skew never blocks Admin salary changes from reaching the employee!
        if (cloudSalaryProfile != null) {
            val localProf = salaryDao.getSalaryProfileDirect(targetEmp.id)
            val updatedByOther = cloudSalaryProfile.updatedByUid.isNotBlank() &&
                cloudSalaryProfile.updatedByUid != currentUid
            val cloudServerMs = cloudSalaryProfile.updatedAt?.toDate()?.time ?: 0L
            val cloudEffectiveTs = maxOf(cloudSalaryProfile.clientUpdatedAt, cloudServerMs)
            val empScopeCode = CloudAuthCrypto.salaryScopeCodeForEmployee(account.employeeCode)
            val remoteSig = cloudProfileSignature(cloudSalaryProfile)
            lastSeenCloudProfileSigByScope[empScopeCode] = remoteSig
            val isJustPushedLocally = (System.currentTimeMillis() - (recentSalaryPushAtByScope[empScopeCode] ?: 0L)) < 4000L
            val isStalePrePushEcho = isJustPushedLocally && prePushCloudProfileSigByScope[empScopeCode] == remoteSig
            val shouldApplyProfile = when {
                localProf == null -> true
                isStalePrePushEcho -> false
                updatedByOther -> true
                isJustPushedLocally -> false
                !account.canEditSalary -> true
                cloudEffectiveTs >= localProf.updatedAt -> true
                else -> false
            }
            if (shouldApplyProfile) {
                val syncedProf = cloudSalaryProfile.toSalaryProfile(targetEmp.id)
                val profileChanged = localProf == null || localProf.copy(updatedAt = syncedProf.updatedAt) != syncedProf
                if (profileChanged) {
                    salaryDao.upsertSalaryProfile(syncedProf)
                    refreshNonFinalizedSnapshotsForProfile(syncedProf)
                }
                if (targetEmp.baseSalary != syncedProf.basicSalary) {
                    targetEmp = targetEmp.copy(baseSalary = syncedProf.basicSalary)
                    employeeDao.updateEmployee(targetEmp)
                }
            }
        }
        // Always prune deleted cloud salary items even if cloudSalaryItems is now empty
        mergeCloudSalaryItemsInternal(
            cloudItems = cloudSalaryItems,
            employees = listOf(targetEmp),
            pruneSyncedRemoved = true
        )
        if (cloudSnapshots.isNotEmpty()) {
            mergeCloudSalarySnapshotsInternal(
                cloudSnapshots = cloudSnapshots,
                employees = listOf(targetEmp),
                authoritativeOverride = !account.canEditSalary,
                currentUid = currentUid
            )
        }

        // 2. Replace attendance records cleanly from cloud months (and purge any orphaned records from other employees)
        attendanceDao.clearAllAttendance()
        val cloudRecords = months.flatMap { bundle ->
            bundle.records.map { day -> day.toAttendanceRecord(targetEmp.id) }
        }
        if (cloudRecords.isNotEmpty()) {
            attendanceDao.insertOrUpdateAll(cloudRecords)
        }

        // 3. Apply shared company policy (holidays & symbols)
        if (policy != null) {
            holidayDao.clearAllHolidays()
            if (policy.holidays.isNotEmpty()) {
                holidayDao.insertAll(policy.holidays.map { it.toHoliday() })
            }
            if (policy.symbols.isNotEmpty()) {
                symbolDao.clearAllSymbols()
                symbolDao.insertAll(withRequiredDefaultSymbols(policy.symbols.map { it.toSymbolItem() }))
            }
        }

        targetEmp
    }

    suspend fun mergeAdminCloudEmployeesAndMonths(
        accounts: List<CloudEmployeeAccount>,
        months: List<CloudEmployeeMonth>
    ) {
        val currentEmployees = employeeDao.getAllEmployeesList().toMutableList()
        val empByCode = currentEmployees.associateBy { CloudAuthCrypto.normalizeEmployeeCode(it.code) }.toMutableMap()

        accounts.forEach { acc ->
            val code = CloudAuthCrypto.normalizeEmployeeCode(acc.employeeCode)
            if (!CloudAuthCrypto.isValidEmployeeCodeFormat(code)) return@forEach
            val existing = empByCode[code]
            if (existing == null) {
                val newEmp = Employee(
                    code = code,
                    name = acc.employeeName.ifBlank { code },
                    department = acc.department.ifBlank { "عام" },
                    jobTitle = acc.jobTitle.ifBlank { "موظف" },
                    baseSalary = 0.0,
                    isActive = acc.active,
                    photoBase64 = acc.photoBase64,
                    section = acc.section
                )
                val insertedId = employeeDao.insertEmployee(newEmp)
                val saved = newEmp.copy(id = insertedId)
                empByCode[code] = saved
                currentEmployees.add(saved)
            } else if (existing.name != acc.employeeName ||
                existing.department != acc.department ||
                existing.jobTitle != acc.jobTitle ||
                existing.isActive != acc.active ||
                existing.photoBase64 != acc.photoBase64 ||
                (acc.section.isNotBlank() && existing.section != acc.section)
            ) {
                val updated = existing.copy(
                    name = acc.employeeName.ifBlank { existing.name },
                    department = acc.department.ifBlank { existing.department },
                    jobTitle = acc.jobTitle.ifBlank { existing.jobTitle },
                    isActive = acc.active,
                    photoBase64 = acc.photoBase64,
                    section = acc.section.ifBlank { existing.section }
                )
                employeeDao.updateEmployee(updated)
                empByCode[code] = updated
            }
        }

        // Merge attendance months cleanly per record using updatedAt timestamp
        months.forEach { bundle ->
            val code = CloudAuthCrypto.normalizeEmployeeCode(bundle.employeeCode)
            val emp = empByCode[code] ?: return@forEach
            if (!bundle.month.matches(Regex("^[0-9]{4}-[0-9]{2}$"))) return@forEach

            val localMonthRecs = attendanceDao.getRecordsForEmployeeAndMonthList(emp.id, bundle.month)
            val localByDate = localMonthRecs.associateBy { it.date }
            val cloudByDate = bundle.records.associateBy { it.date }

            val toUpsert = mutableListOf<AttendanceRecord>()
            bundle.records.forEach { cloudDay ->
                val localRec = localByDate[cloudDay.date]
                if (localRec == null) {
                    toUpsert.add(cloudDay.toAttendanceRecord(emp.id))
                } else if (cloudDay.updatedAt > localRec.updatedAt) {
                    toUpsert.add(cloudDay.toAttendanceRecord(emp.id).copy(id = localRec.id))
                }
            }
            if (toUpsert.isNotEmpty()) {
                attendanceDao.insertOrUpdateAll(toUpsert)
            }
            // If Web explicitly removed records in an existing bundle whose cloud records map is newer/empty,
            // only remove local records that weren't just edited locally
            if (bundle.updatedAt != null && localMonthRecs.isNotEmpty()) {
                val cloudUpdatedMs = bundle.updatedAt.toDate().time
                localMonthRecs.forEach { localRec ->
                    if (!cloudByDate.containsKey(localRec.date) && cloudUpdatedMs > localRec.updatedAt + 3000L) {
                        attendanceDao.deleteRecordByEmployeeAndDate(emp.id, localRec.date)
                    }
                }
            }
        }
    }

    suspend fun mergeCloudSalaryProfiles(
        cloudProfiles: List<CloudSalaryProfile>,
        employees: List<Employee>,
        currentUid: String = ""
    ) = cloudSyncMutex.withLock {
        val empByCode = employees.associateBy { CloudAuthCrypto.normalizeEmployeeCode(it.code) }
        val sortedProfiles = cloudProfiles.sortedBy {
            maxOf(it.clientUpdatedAt, it.updatedAt?.toDate()?.time ?: 0L)
        }
        val nowMs = System.currentTimeMillis()
        sortedProfiles.forEach { cloudProf ->
            val code = CloudAuthCrypto.salaryScopeCodeForEmployee(cloudProf.employeeCode)
            val targetEmpId = if (code == CloudAuthCrypto.ADMIN_CODE) {
                0L
            } else {
                empByCode[code]?.id ?: return@forEach
            }
            val localProf = salaryDao.getSalaryProfileDirect(targetEmpId)
            val mergedProf = cloudProf.toSalaryProfile(targetEmpId)
            val cloudServerMs = cloudProf.updatedAt?.toDate()?.time ?: 0L
            val cloudEffectiveTs = maxOf(cloudProf.clientUpdatedAt, cloudServerMs)
            val updatedByOther = currentUid.isNotBlank() &&
                cloudProf.updatedByUid.isNotBlank() &&
                cloudProf.updatedByUid != currentUid
            val lastPushMs = recentSalaryPushAtByScope[code] ?: 0L
            val remoteSig = cloudProfileSignature(cloudProf)
            lastSeenCloudProfileSigByScope[code] = remoteSig
            val isJustPushedLocally = (nowMs - lastPushMs) < 4000L
            val isStalePrePushEcho = isJustPushedLocally && prePushCloudProfileSigByScope[code] == remoteSig

            val shouldApply = when {
                localProf == null -> true
                isStalePrePushEcho -> false
                updatedByOther -> true
                isJustPushedLocally -> false
                cloudEffectiveTs >= localProf.updatedAt -> true
                else -> false
            }

            if (shouldApply) {
                val profileChanged = localProf == null || localProf.copy(updatedAt = mergedProf.updatedAt) != mergedProf
                if (profileChanged) {
                    salaryDao.upsertSalaryProfile(mergedProf)
                    refreshNonFinalizedSnapshotsForProfile(mergedProf)
                }
                if (targetEmpId > 0L) {
                    val emp = empByCode[code]
                    if (emp != null && emp.baseSalary != cloudProf.basicSalary) {
                        employeeDao.updateEmployee(emp.copy(baseSalary = cloudProf.basicSalary))
                    }
                }
            }
        }
    }

    suspend fun mergeCloudSalaryItems(
        cloudItems: List<CloudSalaryItem>,
        employees: List<Employee>,
        pruneSyncedRemoved: Boolean = true
    ) = cloudSyncMutex.withLock {
        mergeCloudSalaryItemsInternal(cloudItems, employees, pruneSyncedRemoved)
    }

    private suspend fun mergeCloudSalaryItemsInternal(
        cloudItems: List<CloudSalaryItem>,
        employees: List<Employee>,
        pruneSyncedRemoved: Boolean
    ) {
        val empByCode = employees.associateBy { CloudAuthCrypto.normalizeEmployeeCode(it.code) }
        val activeCloudIds = mutableSetOf<String>()

        cloudItems.forEach { cItem ->
            if (cItem.id.isBlank()) return@forEach
            activeCloudIds.add(cItem.id)
            val scopeCode = CloudAuthCrypto.normalizeEmployeeCode(cItem.employeeCode)
            val targetEmpId = when {
                scopeCode == CloudAuthCrypto.ALL_SCOPE_CODE || scopeCode == CloudAuthCrypto.ADMIN_CODE -> 0L
                else -> empByCode[scopeCode]?.id ?: return@forEach
            }
            val existingByCloud = salaryDao.getSalaryItemByCloudId(cItem.id)
            if (existingByCloud != null) {
                val updated = cItem.toSalaryItemEntity(existingByCloud.id, targetEmpId)
                if (updated != existingByCloud) {
                    salaryDao.insertSalaryItem(updated)
                }
            } else {
                salaryDao.insertSalaryItem(cItem.toSalaryItemEntity(0L, targetEmpId))
            }
        }

        if (pruneSyncedRemoved) {
            val allLocal = salaryDao.getAllSalaryItemsList()
            allLocal.forEach { localItem ->
                if (localItem.cloudId.isNotBlank() && localItem.cloudId !in activeCloudIds) {
                    salaryDao.deleteSalaryItem(localItem)
                }
            }
        }
    }

    suspend fun mergeCloudSalarySnapshots(
        cloudSnapshots: List<CloudSalarySnapshot>,
        employees: List<Employee>,
        authoritativeOverride: Boolean = false,
        currentUid: String = ""
    ) = cloudSyncMutex.withLock {
        mergeCloudSalarySnapshotsInternal(cloudSnapshots, employees, authoritativeOverride, currentUid)
    }

    private suspend fun mergeCloudSalarySnapshotsInternal(
        cloudSnapshots: List<CloudSalarySnapshot>,
        employees: List<Employee>,
        authoritativeOverride: Boolean,
        currentUid: String
    ) {
        val empByCode = employees.associateBy { CloudAuthCrypto.normalizeEmployeeCode(it.code) }
        val sortedSnapshots = cloudSnapshots.sortedBy {
            maxOf(it.clientUpdatedAt, it.updatedAt?.toDate()?.time ?: 0L)
        }
        sortedSnapshots.forEach { cSnap ->
            val code = CloudAuthCrypto.salaryScopeCodeForEmployee(cSnap.employeeCode)
            val targetEmpId = if (code == CloudAuthCrypto.ADMIN_CODE) {
                0L
            } else {
                empByCode[code]?.id ?: return@forEach
            }
            if (!cSnap.month.matches(Regex("^[0-9]{4}-[0-9]{2}$"))) return@forEach
            val localSnap = salaryDao.getSnapshotForEmployeeAndMonthDirect(targetEmpId, cSnap.month)
            val updatedByOther = currentUid.isNotBlank() && cSnap.updatedByUid.isNotBlank() && cSnap.updatedByUid != currentUid
            val cloudEffectiveTs = maxOf(cSnap.clientUpdatedAt, cSnap.updatedAt?.toDate()?.time ?: 0L)
            val shouldApply = localSnap == null ||
                authoritativeOverride ||
                updatedByOther ||
                cloudEffectiveTs >= localSnap.updatedAt
            if (shouldApply) {
                val mappedSnap = cSnap.toMonthlySalarySnapshot(targetEmpId)
                if (localSnap == null || localSnap.copy(updatedAt = mappedSnap.updatedAt) != mappedSnap) {
                    salaryDao.upsertSnapshot(mappedSnap)
                }
            }
        }
    }

    // Monthly Calculation Engine (Per-Employee Salary Profile Resolution)
    fun getMonthlySummaries(
        monthPrefix: String,
        weeklyRestDays: Set<Int>,
        holidays: List<Holiday>,
        standardCheckOutTime: String,
        standardCheckInTime: String = "08:00"
    ): Flow<List<MonthlySummary>> {
        return combine(
            employeeDao.getAllEmployees(),
            attendanceDao.getRecordsForMonth(monthPrefix),
            allSalaryProfiles,
            allSymbols
        ) { employees, allRecords, profiles, symbols ->
            val recordsByEmpId = allRecords.groupBy { it.employeeId }
            employees.map { employee ->
                val empRecords = recordsByEmpId[employee.id].orEmpty()
                val empProfile = resolveProfileForEmployee(employee, profiles)
                calculateEmployeeMonthlySummary(
                    employee = employee,
                    month = monthPrefix,
                    records = empRecords,
                    weeklyRestDays = weeklyRestDays,
                    holidays = holidays,
                    standardCheckOutTime = standardCheckOutTime,
                    salaryProfile = empProfile,
                    symbols = symbols,
                    standardCheckInTime = standardCheckInTime
                )
            }
        }
    }

    companion object {
        /**
         * استخراج ملف المرتب الفعلي لموظف محدد، مع الرجوع للقالب الافتراضي وراتب الموظف الأساسي إن لم يُخصص بعد
         */
        fun resolveProfileForEmployee(
            employee: Employee?,
            profiles: List<SalaryProfile>
        ): SalaryProfile {
            val template = profiles.find { it.employeeId == 0L } ?: SalaryProfile(employeeId = 0L)
            if (employee == null) return template
            val specific = profiles.find { it.employeeId == employee.id }
            if (specific != null) return specific
            return template.copy(
                employeeId = employee.id,
                basicSalary = if (employee.baseSalary > 0.0) employee.baseSalary else template.basicSalary
            )
        }

        fun isHolidayOrRestDay(
            dateStr: String,
            weeklyRestDays: Set<Int>,
            holidays: List<Holiday>
        ): Boolean {
            if (holidays.any { it.isConfirmed() && it.coversDate(dateStr) }) {
                return true
            }
            return try {
                val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
                val date = sdf.parse(dateStr) ?: return false
                val cal = Calendar.getInstance().apply { time = date }
                val dayOfWeek = cal.get(Calendar.DAY_OF_WEEK)
                weeklyRestDays.contains(dayOfWeek)
            } catch (_: Exception) {
                false
            }
        }

        fun getDayOfWeek(dateStr: String): Int? {
            return try {
                val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
                val date = sdf.parse(dateStr) ?: return null
                val cal = Calendar.getInstance().apply { time = date }
                cal.get(Calendar.DAY_OF_WEEK)
            } catch (_: Exception) {
                null
            }
        }

        fun parseTimeMinutes(timeStr: String): Int? {
            val parts = timeStr.trim().split(":")
            if (parts.size != 2) return null
            val h = parts[0].toIntOrNull() ?: return null
            val m = parts[1].toIntOrNull() ?: return null
            if (h !in 0..23 || m !in 0..59) return null
            return h * 60 + m
        }

        fun formatMinutesAsTime(totalMinutes: Int): String {
            val normalized = ((totalMinutes % 1440) + 1440) % 1440
            val h = normalized / 60
            val m = normalized % 60
            return String.format(Locale.US, "%02d:%02d", h, m)
        }

        fun standardDailyWorkingMinutes(monthlyWorkingHours: Double = 240.0): Int {
            val effectiveMonthly = if (monthlyWorkingHours > 0.0) monthlyWorkingHours else 240.0
            return kotlin.math.round((effectiveMonthly / 30.0) * 60.0).toInt().coerceAtLeast(60)
        }

        fun computeWorkedMinutes(checkInTime: String, checkOutTime: String): Int? {
            val inMins = parseTimeMinutes(checkInTime) ?: return null
            val outMins = parseTimeMinutes(checkOutTime) ?: return null
            return if (outMins >= inMins) (outMins - inMins) else ((outMins + 1440) - inMins)
        }

        fun calculateHalfDayMissedMinutes(
            checkInTime: String,
            checkOutTime: String,
            monthlyWorkingHours: Double = 240.0,
            explicitDelayMinutes: Int = 0
        ): Int {
            val dailyTargetMins = standardDailyWorkingMinutes(monthlyWorkingHours)
            val worked = computeWorkedMinutes(checkInTime, checkOutTime)
            if (worked != null) {
                return maxOf(0, dailyTargetMins - worked)
            }
            if (explicitDelayMinutes > 0) return explicitDelayMinutes
            return dailyTargetMins / 2
        }

        fun calculateLateMissedMinutes(
            checkInTime: String,
            checkOutTime: String,
            standardCheckInTime: String = "08:00",
            standardCheckOutTime: String = "17:00"
        ): Int {
            val stdIn = parseTimeMinutes(standardCheckInTime)
            val stdOut = parseTimeMinutes(standardCheckOutTime)
            val inMins = parseTimeMinutes(checkInTime)
            val outMins = parseTimeMinutes(checkOutTime)
            var total = 0
            if (inMins != null && stdIn != null && inMins > stdIn) {
                total += (inMins - stdIn)
            }
            if (outMins != null && stdOut != null && outMins < stdOut) {
                total += (stdOut - outMins)
            }
            return maxOf(0, total)
        }

        fun applyAutoOvertimeAndNightShift(
            record: AttendanceRecord,
            weeklyRestDays: Set<Int>,
            holidays: List<Holiday>,
            standardCheckOutTime: String,
            symbols: List<AttendanceSymbolItem> = AttendanceSymbolItem.DEFAULT_SYMBOLS
        ): AttendanceRecord {
            val isRestOrHoliday = isHolidayOrRestDay(record.date, weeklyRestDays, holidays)
            val dow = getDayOfWeek(record.date)
            val isSaturdayCalendar = (dow == Calendar.SATURDAY)
            val isFridayCalendar = (dow == Calendar.FRIDAY)
            val isOfficialHolidayCalendar = holidays.any { it.isConfirmed() && it.coversDate(record.date) }

            val symCat = AttendanceSymbolItem.resolveCategoryForCode(record.status, symbols)
            val hasExplicitSymbolDef = symbols.any { it.code.equals(record.status.trim(), ignoreCase = true) }
            val isHalfDay = symCat == AttendanceSymbolItem.CAT_HALF_DAY || (!hasExplicitSymbolDef && record.status.equals("HD", ignoreCase = true))
            val isAbsentOrLeave = symCat in AttendanceSymbolItem.ABSENT_OR_LEAVE_CATEGORIES ||
                (!hasExplicitSymbolDef && record.status in setOf("0", "OFF", "S", "V", "C", "FH"))
            val isAttended = !isAbsentOrLeave && record.status.isNotBlank()

            val isOvernight = !isAbsentOrLeave && !isHalfDay && (symCat == AttendanceSymbolItem.CAT_OVERNIGHT || record.status.equals("Ns", ignoreCase = true) || record.status == "ON" || record.isOvernightWork)
            val isSaturday = !isAbsentOrLeave && !isHalfDay && !isOvernight && (record.status == "SAT" || record.isSaturdayWork || (isSaturdayCalendar && isAttended && record.status != "FRI" && record.status != "OH"))
            val isOfficialHoliday = !isAbsentOrLeave && !isHalfDay && !isOvernight && !isSaturday && (record.status == "OH" || record.isOfficialHolidayWork || (isOfficialHolidayCalendar && isAttended && record.status != "FRI"))
            val isFriday = !isAbsentOrLeave && !isHalfDay && !isOvernight && !isSaturday && !isOfficialHoliday && (record.status == "FRI" || record.isFridayWork || (isFridayCalendar && isAttended))

            val outMins = parseTimeMinutes(record.checkOutTime)
            val stdOutMins = parseTimeMinutes(standardCheckOutTime)
            val isAfterCheckOut = isAttended && !isHalfDay && outMins != null && stdOutMins != null && outMins > stdOutMins
            val autoNightShift = !isOvernight && !isAbsentOrLeave && !isHalfDay && (isAfterCheckOut || record.hasNightShift || record.nightShiftHours > 0 || symCat == AttendanceSymbolItem.CAT_NIGHT_SHIFT || record.status == "O")
            val nightDaysCount = if (autoNightShift) 1 else 0

            val autoOvertime = when {
                isAbsentOrLeave -> false
                isHalfDay -> record.hasOvertime || record.overtimeHours > 0
                isOvernight || isSaturday || isFriday || isOfficialHoliday -> true
                isRestOrHoliday && isAttended -> true
                else -> record.hasOvertime || record.overtimeHours > 0 || record.status == "OT"
            }

            val otDaysCount = if (autoOvertime) 1 else 0

            return record.copy(
                isHoliday = isRestOrHoliday,
                hasOvertime = autoOvertime,
                overtimeDaysCount = otDaysCount,
                hasNightShift = autoNightShift,
                nightShiftDaysCount = nightDaysCount,
                isOvernightWork = isOvernight,
                isSaturdayWork = isSaturday,
                isFridayWork = isFriday,
                isOfficialHolidayWork = isOfficialHoliday
            )
        }

        fun calculateEmployeeMonthlySummary(
            employee: Employee,
            month: String,
            records: List<AttendanceRecord>,
            weeklyRestDays: Set<Int> = setOf(Calendar.FRIDAY, Calendar.SATURDAY),
            holidays: List<Holiday> = emptyList(),
            standardCheckOutTime: String = "17:00",
            salaryProfile: SalaryProfile? = null,
            symbols: List<AttendanceSymbolItem> = AttendanceSymbolItem.DEFAULT_SYMBOLS,
            standardCheckInTime: String = "08:00"
        ): MonthlySummary {
            var presentDays = 0
            var absentDays = 0
            var sickDays = 0
            var vacationDays = 0
            var casualLeaveDays = 0
            var factoryHolidayDays = 0
            var lateDays = 0
            var lateMinutesTotal = 0
            var halfDays = 0
            var halfDayMissedMinutesTotal = 0
            var nightShiftDaysCount = 0
            var nightShiftHoursTotal = 0.0
            var overtimeDaysCount = 0
            var overtimeHoursTotal = 0.0
            var actualWorkingDays = 0

            var overnightDays = 0
            var saturdayDays = 0
            var saturdayWithNightDays = 0
            var fridayWorkDays = 0
            var officialHolidayWorkDays = 0

            val monthlyWorkingHours = salaryProfile?.monthlyWorkingHours?.takeIf { it > 0.0 } ?: 240.0

            val payroll = if (salaryProfile != null && salaryProfile.basicSalary > 0.0) {
                PayrollCalculator.calculateMonthlyPayroll(
                    month = month,
                    profile = salaryProfile,
                    records = records,
                    holidays = holidays,
                    weeklyRestDays = weeklyRestDays,
                    standardCheckOutTime = standardCheckOutTime,
                    symbols = symbols,
                    standardCheckInTime = standardCheckInTime
                )
            } else null

            for (rawRecord in records) {
                val record = applyAutoOvertimeAndNightShift(
                    record = rawRecord,
                    weeklyRestDays = weeklyRestDays,
                    holidays = holidays,
                    standardCheckOutTime = standardCheckOutTime,
                    symbols = symbols
                )

                val symCat = AttendanceSymbolItem.resolveCategoryForCode(record.status, symbols)
                val hasExplicitSymbolDef = symbols.any { it.code.equals(record.status.trim(), ignoreCase = true) }
                val isAbsentOrLeave = symCat in AttendanceSymbolItem.ABSENT_OR_LEAVE_CATEGORIES ||
                    (!hasExplicitSymbolDef && record.status in setOf("0", "OFF", "S", "V", "C", "FH"))

                when (symCat) {
                    AttendanceSymbolItem.CAT_PRESENT -> {
                        presentDays++
                        actualWorkingDays++
                    }
                    AttendanceSymbolItem.CAT_ABSENT -> absentDays++
                    AttendanceSymbolItem.CAT_LEAVE_SICK -> sickDays++
                    AttendanceSymbolItem.CAT_LEAVE_ANNUAL -> vacationDays++
                    AttendanceSymbolItem.CAT_LEAVE_CASUAL -> casualLeaveDays++
                    AttendanceSymbolItem.CAT_LEAVE_FACTORY -> factoryHolidayDays++
                    AttendanceSymbolItem.CAT_LATE -> {
                        lateDays++
                        val effLateMins = if (record.delayMinutes > 0) {
                            record.delayMinutes
                        } else {
                            calculateLateMissedMinutes(
                                checkInTime = record.checkInTime,
                                checkOutTime = record.checkOutTime,
                                standardCheckInTime = standardCheckInTime,
                                standardCheckOutTime = standardCheckOutTime
                            )
                        }
                        lateMinutesTotal += effLateMins
                        actualWorkingDays++
                    }
                    AttendanceSymbolItem.CAT_HALF_DAY -> {
                        halfDays++
                        halfDayMissedMinutesTotal += calculateHalfDayMissedMinutes(
                            checkInTime = record.checkInTime,
                            checkOutTime = record.checkOutTime,
                            monthlyWorkingHours = monthlyWorkingHours,
                            explicitDelayMinutes = record.delayMinutes
                        )
                        actualWorkingDays++
                    }
                    AttendanceSymbolItem.CAT_REST -> Unit
                    else -> {
                        if (!isAbsentOrLeave) actualWorkingDays++
                    }
                }

                when {
                    record.isOvernightWork -> {
                        overnightDays++
                        overtimeDaysCount++
                        overtimeHoursTotal += (salaryProfile?.overnightHours ?: 25.5)
                    }
                    record.isSaturdayWork -> {
                        overtimeDaysCount++
                        if (record.hasNightShift) {
                            saturdayWithNightDays++
                            overtimeHoursTotal += (salaryProfile?.saturdayNightHours ?: 22.0)
                        } else {
                            saturdayDays++
                            overtimeHoursTotal += (salaryProfile?.saturdayHours ?: 16.0)
                        }
                    }
                    record.isFridayWork -> {
                        fridayWorkDays++
                        overtimeDaysCount++
                        overtimeHoursTotal += (salaryProfile?.fridayHours ?: 0.0)
                        if (record.hasNightShift) {
                            nightShiftDaysCount++
                            nightShiftHoursTotal += (salaryProfile?.nightShiftHours?.toDouble() ?: 3.0)
                        }
                    }
                    record.isOfficialHolidayWork -> {
                        officialHolidayWorkDays++
                        overtimeDaysCount++
                        overtimeHoursTotal += (salaryProfile?.officialHolidayHours ?: 0.0)
                        if (record.hasNightShift) {
                            nightShiftDaysCount++
                            nightShiftHoursTotal += (salaryProfile?.nightShiftHours?.toDouble() ?: 3.0)
                        }
                    }
                    else -> {
                        if (record.hasOvertime || record.overtimeDaysCount > 0 || record.status == "OT") {
                            overtimeDaysCount++
                            overtimeHoursTotal += if (record.overtimeHours > 0) record.overtimeHours else 0.0
                        }
                        if (record.hasNightShift || record.nightShiftDaysCount > 0 || record.status == "O") {
                            nightShiftDaysCount++
                            nightShiftHoursTotal += if (record.nightShiftHours > 0) record.nightShiftHours else 3.0
                        }
                    }
                }
            }

            val estOvertimePay = payroll?.let {
                it.totalOvertimePayExcludingMeals - it.nightShiftPay
            } ?: if (overtimeHoursTotal > 0 && employee.hourlyOvertimeRate > 0) {
                overtimeHoursTotal * employee.hourlyOvertimeRate
            } else {
                overtimeDaysCount * (if (employee.baseSalary > 0) employee.baseSalary / 30.0 else employee.hourlyOvertimeRate * 8.0)
            }

            val estNightShiftPay = payroll?.nightShiftPay ?: if (nightShiftHoursTotal > 0 && employee.hourlyNightShiftRate > 0) {
                nightShiftHoursTotal * employee.hourlyNightShiftRate
            } else {
                nightShiftDaysCount * (employee.hourlyNightShiftRate.takeIf { it > 0 } ?: 50.0)
            }

            return MonthlySummary(
                employee = employee,
                month = month,
                presentDays = presentDays,
                absentDays = absentDays,
                sickDays = sickDays,
                vacationDays = vacationDays,
                lateDays = lateDays,
                lateMinutesTotal = lateMinutesTotal,
                nightShiftDays = payroll?.nightShiftCount ?: nightShiftDaysCount,
                nightShiftHoursTotal = payroll?.nightShiftHours ?: nightShiftHoursTotal,
                overtimeDays = overtimeDaysCount,
                overtimeHoursTotal = payroll?.totalOvertimeHours ?: overtimeHoursTotal,
                actualWorkingDays = actualWorkingDays,
                totalRecordedDays = records.size,
                estimatedOvertimePay = estOvertimePay,
                estimatedNightShiftPay = estNightShiftPay,
                casualLeaveDays = casualLeaveDays,
                factoryHolidayDays = factoryHolidayDays,
                overnightDays = overnightDays,
                saturdayDays = saturdayDays,
                saturdayWithNightDays = saturdayWithNightDays,
                fridayWorkDays = fridayWorkDays,
                officialHolidayWorkDays = officialHolidayWorkDays,
                totalMealsAmount = payroll?.overtimeMealsAmount ?: 0.0,
                halfDays = payroll?.halfDays ?: halfDays,
                halfDayMissedMinutesTotal = payroll?.halfDayMissedMinutesTotal ?: halfDayMissedMinutesTotal
            )
        }
    }
}
