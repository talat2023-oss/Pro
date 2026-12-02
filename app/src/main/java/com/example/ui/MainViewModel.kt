package com.example.ui

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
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
import com.example.data.holidays.EgyptHolidaySyncEngine
import com.example.data.holidays.HolidaySyncResult
import com.example.data.notifications.AppNotificationItem
import com.example.data.notifications.NotificationSyncManager
import com.example.data.notifications.NotificationSyncScheduler
import com.example.data.export.AutoBackupEntry
import com.example.data.export.AutoBackupScheduler
import com.example.data.export.BackupRestoreHelper
import com.example.data.export.DriveBackupItem
import com.example.data.export.ExcelExportHelper
import com.example.data.export.GoogleDriveBackupHelper
import com.example.data.export.PdfExportHelper
import com.example.data.leaves.LeaveCalculator
import com.example.data.leaves.LeaveCalculator.toLocalLeaveRecord
import com.example.data.leaves.ShinshinFormHelper
import com.example.data.leaves.ShinshinFormRenderer
import com.example.data.local.AppDatabase
import com.example.data.model.AttendanceRecord
import com.example.data.model.AttendanceSymbolItem
import com.example.data.model.Employee
import com.example.data.model.Holiday
import com.example.data.model.HolidayAuditLogEntity
import com.example.data.model.LeaveAdjustmentEntity
import com.example.data.model.LeaveBalanceEntity
import com.example.data.model.LeaveFormArchiveEntity
import com.example.data.model.LeaveReportSummary
import com.example.data.model.LocalLeaveRecordEntity
import com.example.data.model.MonthlyPayrollBreakdown
import com.example.data.model.MonthlySalarySnapshot
import com.example.data.model.MonthlySummary
import com.example.data.model.SalaryItemEntity
import com.example.data.model.SalaryProfile
import com.example.data.model.ShinshinFormCalibration
import com.example.data.model.ShinshinFormSnapshot
import com.example.data.payroll.PayrollCalculator
import com.example.data.repository.AttendanceRepository
import com.example.data.repository.PreferencesRepository
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val database = AppDatabase.getInstance(application)
    val repository = AttendanceRepository(
        database.employeeDao(),
        database.attendanceDao(),
        database.holidayDao(),
        database.symbolDao(),
        database.salaryDao(),
        database.leaveDao()
    )
    val preferencesRepository = PreferencesRepository(application)
    val cloudSyncRepository = CloudSyncRepository(application)

    val currentFirebaseUser: StateFlow<FirebaseUser?> = cloudSyncRepository.authUserFlow()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), cloudSyncRepository.currentFirebaseUser())

    val cloudRole: StateFlow<String> = preferencesRepository.cloudRole
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "")
    val cloudBoundCode: StateFlow<String> = preferencesRepository.cloudBoundCode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "")
    val isAdminMode: StateFlow<Boolean> = cloudRole.map { it == CloudAuthCrypto.ROLE_ADMIN }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)
    val isEmployeeMode: StateFlow<Boolean> = cloudRole.map { it == CloudAuthCrypto.ROLE_EMPLOYEE }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)
    val employeeCanEditSalary: StateFlow<Boolean> = preferencesRepository.employeeCanEditSalary
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)
    val lastCloudSyncTime: StateFlow<Long> = preferencesRepository.lastCloudSyncTime
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0L)

    private val _cloudSyncBusy = MutableStateFlow(false)
    val cloudSyncBusy: StateFlow<Boolean> = _cloudSyncBusy.asStateFlow()

    private val _sessionNoticeMessage = MutableStateFlow<String?>(null)
    val sessionNoticeMessage: StateFlow<String?> = _sessionNoticeMessage.asStateFlow()

    private val _cloudAccountsByCode = MutableStateFlow<Map<String, CloudEmployeeAccount>>(emptyMap())
    val cloudAccountsByCode: StateFlow<Map<String, CloudEmployeeAccount>> = _cloudAccountsByCode.asStateFlow()

    private val _dayComments = MutableStateFlow<List<CloudDayComment>>(emptyList())
    val dayComments: StateFlow<List<CloudDayComment>> = _dayComments.asStateFlow()

    private val _leaveRequests = MutableStateFlow<List<CloudLeaveRequest>>(emptyList())
    val leaveRequests: StateFlow<List<CloudLeaveRequest>> = _leaveRequests.asStateFlow()

    val allLeaveBalances: StateFlow<List<LeaveBalanceEntity>> = repository.allLeaveBalances
        .flowOn(Dispatchers.IO)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allLeaveAdjustments: StateFlow<List<LeaveAdjustmentEntity>> = repository.allLeaveAdjustments
        .flowOn(Dispatchers.IO)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allAttendanceRecords: StateFlow<List<AttendanceRecord>> = repository.allAttendanceRecords
        .flowOn(Dispatchers.IO)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allLocalLeaveRecords: StateFlow<List<LocalLeaveRecordEntity>> = repository.allLocalLeaveRecords
        .flowOn(Dispatchers.IO)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allLeaveFormArchives: StateFlow<List<LeaveFormArchiveEntity>> = repository.allLeaveFormArchives
        .flowOn(Dispatchers.IO)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val shinshinCalibration: StateFlow<ShinshinFormCalibration> = preferencesRepository.shinshinCalibrationJson
        .map { ShinshinFormCalibration.fromJson(it) }
        .flowOn(Dispatchers.IO)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ShinshinFormCalibration.default())

    private val _deepLinkEmployeeCode = MutableStateFlow("")
    val deepLinkEmployeeCode: StateFlow<String> = _deepLinkEmployeeCode.asStateFlow()

    private val _pendingDeepLinkTab = MutableStateFlow<String?>(null)
    val pendingDeepLinkTab: StateFlow<String?> = _pendingDeepLinkTab.asStateFlow()

    private val _pendingOpenCommentDate = MutableStateFlow<String?>(null)
    val pendingOpenCommentDate: StateFlow<String?> = _pendingOpenCommentDate.asStateFlow()

    val pendingCommentsCount: StateFlow<Int> = _dayComments.map { list ->
        list.count { it.status == "PENDING" }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val pendingLeaveRequestsCount: StateFlow<Int> = _leaveRequests.map { list ->
        list.count { it.status == "PENDING" }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val inAppNotifications: StateFlow<List<AppNotificationItem>> = NotificationSyncManager.feedState
        .map { state ->
            val currentRole = cloudRole.value
            val currentCode = CloudAuthCrypto.normalizeEmployeeCode(cloudBoundCode.value)
            val expectedScope = if (currentRole == CloudAuthCrypto.ROLE_ADMIN) {
                "${CloudAuthCrypto.ROLE_ADMIN}:${CloudAuthCrypto.ADMIN_CODE}"
            } else if (currentRole == CloudAuthCrypto.ROLE_EMPLOYEE && currentCode.isNotBlank()) {
                "${CloudAuthCrypto.ROLE_EMPLOYEE}:$currentCode"
            } else ""
            if (expectedScope.isBlank() || state.scopeKey == expectedScope) state.notifications else emptyList()
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val unreadNotificationsCount: StateFlow<Int> = inAppNotifications.map { list ->
        list.count { !it.isRead }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val unreadNotificationsByTab: StateFlow<Map<String, Int>> = inAppNotifications.map { list ->
        list.filter { !it.isRead }.groupingBy { it.targetTab }.eachCount()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    private var cloudObserverJob: Job? = null
    private var cloudCommentsObserverJob: Job? = null
    private var cloudLeaveRequestsObserverJob: Job? = null
    private var cloudLeaveBalancesObserverJob: Job? = null
    private var cloudPayrollObserverJob: Job? = null
    private var cloudAdminPolicyObserverJob: Job? = null
    private var cloudHolidayAuditObserverJob: Job? = null
    @Volatile
    private var lastLocalPolicyPushMs: Long = 0L
    private val holidaySyncMutex = Mutex()
    private var holidayPeriodicJob: Job? = null
    private var networkCallbackRegistered: ConnectivityManager.NetworkCallback? = null

    private val notifSnapshotMutex = Mutex()
    @Volatile
    private var adminCommentsLoaded = false
    @Volatile
    private var adminLeavesLoaded = false
    private var empSnapBase: Pair<
        Triple<CloudEmployeeAccount?, List<CloudEmployeeMonth>, CloudCompanyPolicy?>,
        Triple<CloudSalaryProfile?, List<CloudSalaryItem>, List<CloudSalarySnapshot>>
    >? = null
    private var empSnapComments: List<CloudDayComment>? = null
    private var empSnapLeaves: List<CloudLeaveRequest>? = null
    private var empSnapBalances: Pair<List<CloudLeaveBalance>, List<CloudLeaveAdjustment>>? = null

    private val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    private val monthFormat = SimpleDateFormat("yyyy-MM", Locale.US)

    // Current date and month
    val todayDate: String = dateFormat.format(Date())
    private val _selectedMonth = MutableStateFlow(monthFormat.format(Date()))
    val selectedMonth: StateFlow<String> = _selectedMonth.asStateFlow()

    private val _selectedDate = MutableStateFlow(todayDate)
    val selectedDate: StateFlow<String> = _selectedDate.asStateFlow()

    // Language, Theme & Dynamic Color
    val appLanguage: StateFlow<String> = preferencesRepository.appLanguage
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "ar")
    val themeMode: StateFlow<String> = preferencesRepository.themeMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "system")
    val useDynamicColor: StateFlow<Boolean> = preferencesRepository.useDynamicColor
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)
    val themePreset: StateFlow<String> = preferencesRepository.themePreset
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "ROYAL_NAVY")
    val appIconPreset: StateFlow<String> = preferencesRepository.appIconPreset
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "DEFAULT")
    val autoLockSeconds: StateFlow<Int> = preferencesRepository.autoLockSeconds
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)
    val isScreenshotBlocked: StateFlow<Boolean> = preferencesRepository.isScreenshotBlocked
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)
    val pinLockoutUntil: StateFlow<Long> = preferencesRepository.pinLockoutUntil
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0L)
    val adminAnnouncement: StateFlow<String> = preferencesRepository.adminAnnouncement
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "")

    // Automatic Backup Preferences & History
    val autoBackupEnabled: StateFlow<Boolean> = preferencesRepository.autoBackupEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)
    val autoBackupFrequency: StateFlow<String> = preferencesRepository.autoBackupFrequency
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "DAILY")
    val lastAutoBackupTime: StateFlow<Long> = preferencesRepository.lastAutoBackupTime
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0L)
    val autoBackupMaxKeep: StateFlow<Int> = preferencesRepository.autoBackupMaxKeep
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 7)

    // Google Drive Link & Daily Auto Backup Preferences
    val driveLinked: StateFlow<Boolean> = preferencesRepository.driveLinked
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)
    val driveAccountEmail: StateFlow<String> = preferencesRepository.driveAccountEmail
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "")
    val driveAutoBackupEnabled: StateFlow<Boolean> = preferencesRepository.driveAutoBackupEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)
    val lastDriveBackupTime: StateFlow<Long> = preferencesRepository.lastDriveBackupTime
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0L)
    val lastDriveBackupStatus: StateFlow<String> = preferencesRepository.lastDriveBackupStatus
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "")

    private val _savedBackups = MutableStateFlow<List<AutoBackupEntry>>(emptyList())
    val savedBackups: StateFlow<List<AutoBackupEntry>> = _savedBackups.asStateFlow()

    private var autoBackupDebounceJob: Job? = null

    // Employee filters
    val searchQuery = MutableStateFlow("")
    val selectedDepartment = MutableStateFlow("الكل")

    val allDepartments: StateFlow<List<String>> = repository.allDepartments
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val filteredEmployees: StateFlow<List<Employee>> = combine(
        searchQuery,
        selectedDepartment,
        repository.allEmployees
    ) { query, dept, employees ->
        employees.filter { emp ->
            val matchesQuery = query.isBlank() ||
                emp.name.contains(query, ignoreCase = true) ||
                emp.code.contains(query, ignoreCase = true) ||
                emp.phone.contains(query, ignoreCase = true) ||
                emp.jobTitle.contains(query, ignoreCase = true)

            val matchesDept = dept == "الكل" || emp.department == dept
            matchesQuery && matchesDept
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allEmployees: StateFlow<List<Employee>> = repository.allEmployees
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val activeEmployees: StateFlow<List<Employee>> = repository.activeEmployees
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Selected Employee for Calendar & Per-Employee Payroll
    private val _selectedEmployee = MutableStateFlow<Employee?>(null)
    val selectedEmployee: StateFlow<Employee?> = _selectedEmployee.asStateFlow()

    // Explicit target employee ID in Salary Settings (null = follow selectedEmployee, 0L = Admin own salary)
    private val _salarySettingsTargetId = MutableStateFlow<Long?>(null)
    val salarySettingsTargetId: StateFlow<Long> = combine(
        _salarySettingsTargetId,
        _selectedEmployee
    ) { explicitTarget, selEmp ->
        explicitTarget ?: (selEmp?.id ?: 0L)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0L)

    // Dashboard Payroll Target (defaults to 0L = Admin's personal salary in Admin mode; can flip to any employee)
    private val _dashboardPayrollTargetId = MutableStateFlow(0L)
    val dashboardPayrollTargetId: StateFlow<Long> = combine(
        _dashboardPayrollTargetId,
        isEmployeeMode,
        _selectedEmployee
    ) { targetId, empMode, selEmp ->
        if (empMode) (selEmp?.id ?: 0L) else targetId
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0L)

    // Dynamic Attendance Symbols
    val allSymbols: StateFlow<List<AttendanceSymbolItem>> = repository.allSymbols
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AttendanceSymbolItem.DEFAULT_SYMBOLS)

    // Holidays, Audit Logs & Auto-Sync State
    val allHolidays: StateFlow<List<Holiday>> = repository.allHolidays
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allHolidayAuditLogs: StateFlow<List<HolidayAuditLogEntity>> = repository.allHolidayAuditLogs
        .flowOn(Dispatchers.IO)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val holidayAutoSyncEnabled: StateFlow<Boolean> = preferencesRepository.holidayAutoSyncEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    val lastHolidaySyncMs: StateFlow<Long> = preferencesRepository.lastHolidaySyncMs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0L)

    val lastHolidaySyncSource: StateFlow<String> = preferencesRepository.lastHolidaySyncSource
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "")

    val lastHolidaySyncError: StateFlow<String> = preferencesRepository.lastHolidaySyncError
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "")

    private val _holidaySyncBusy = MutableStateFlow(false)
    val holidaySyncBusy: StateFlow<Boolean> = _holidaySyncBusy.asStateFlow()

    private val _isNetworkOnline = MutableStateFlow(EgyptHolidaySyncEngine.isNetworkAvailable(application))
    val isNetworkOnline: StateFlow<Boolean> = _isNetworkOnline.asStateFlow()

    data class RetroactiveHolidayPrompt(
        val holiday: Holiday,
        val affectedYear: Int,
        val affectedOpenLeavesCount: Int
    )

    private val _pendingRetroactiveHolidayPrompt = MutableStateFlow<RetroactiveHolidayPrompt?>(null)
    val pendingRetroactiveHolidayPrompt: StateFlow<RetroactiveHolidayPrompt?> = _pendingRetroactiveHolidayPrompt.asStateFlow()

    val weeklyRestDays: StateFlow<Set<Int>> = preferencesRepository.weeklyRestDays
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), setOf(Calendar.FRIDAY, Calendar.SATURDAY))

    val standardCheckOutTime: StateFlow<String> = preferencesRepository.standardCheckOutTime
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "17:00")

    val standardCheckInTime: StateFlow<String> = preferencesRepository.standardCheckInTime
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "08:00")

    // Today Attendance Records
    val todayRecords: StateFlow<List<AttendanceRecord>> = repository.getRecordsForDate(todayDate)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Month records for the selected month
    val currentMonthRecords: StateFlow<List<AttendanceRecord>> = _selectedMonth.flatMapLatest { month ->
        repository.getRecordsForMonth(month)
    }.flowOn(Dispatchers.IO).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Year records for the selected year
    val selectedYear: StateFlow<String> = _selectedMonth.map { it.take(4) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), todayDate.take(4))

    val currentYearRecords: StateFlow<List<AttendanceRecord>> = selectedYear.flatMapLatest { yr ->
        repository.getRecordsForYear(yr)
    }.flowOn(Dispatchers.IO).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Monthly Summaries combining Auto-Calculations & Per-Employee Salaries
    val monthlySummaries: StateFlow<List<MonthlySummary>> = combine(
        _selectedMonth,
        weeklyRestDays,
        allHolidays,
        standardCheckOutTime,
        standardCheckInTime
    ) { month, restDays, holidays, checkOut, checkIn ->
        repository.getMonthlySummaries(month, restDays, holidays, checkOut, checkIn)
    }.flatMapLatest { it }
        .flowOn(Dispatchers.IO)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Overtime and Night Shift records
    val overtimeAndNightRecords: StateFlow<List<AttendanceRecord>> = _selectedMonth.flatMapLatest { month ->
        repository.getOvertimeAndNightShiftRecords(month)
    }.flowOn(Dispatchers.IO).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // All Per-Employee Salary Profiles
    val allSalaryProfiles: StateFlow<List<SalaryProfile>> = repository.allSalaryProfiles
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Active Salary Profile for the currently selected employee (falls back to 0L template if none)
    val salaryProfile: StateFlow<SalaryProfile> = combine(
        _selectedEmployee,
        allSalaryProfiles
    ) { selEmp, profiles ->
        AttendanceRepository.resolveProfileForEmployee(selEmp, profiles)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SalaryProfile(employeeId = 0L))

    // Profile being edited in Salary Settings screen (supports both individual employees and 0L default template)
    val salarySettingsProfile: StateFlow<SalaryProfile> = combine(
        salarySettingsTargetId,
        allEmployees,
        allSalaryProfiles
    ) { targetId, employees, profiles ->
        if (targetId <= 0L) {
            profiles.find { it.employeeId == 0L } ?: SalaryProfile(employeeId = 0L)
        } else {
            val emp = employees.find { it.id == targetId }
            if (emp != null) {
                AttendanceRepository.resolveProfileForEmployee(emp, profiles)
            } else {
                profiles.find { it.employeeId == targetId }
                    ?: (profiles.find { it.employeeId == 0L } ?: SalaryProfile()).copy(employeeId = targetId)
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SalaryProfile(employeeId = 0L))

    val allSalaryItems: StateFlow<List<SalaryItemEntity>> = repository.allSalaryItems
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allMonthlySnapshots: StateFlow<List<MonthlySalarySnapshot>> = repository.allMonthlySnapshots
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val currentMonthSnapshot: StateFlow<MonthlySalarySnapshot?> = combine(
        _selectedMonth,
        salarySettingsTargetId,
        allMonthlySnapshots
    ) { m, empId, snaps ->
        snaps.find { it.employeeId == empId && it.month == m }
            ?: snaps.find { it.employeeId == 0L && it.month == m }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    // Yearly Salary History for Selected Target (Admin 0L or Employee > 0L)
    val yearlyPayrollHistory: StateFlow<List<MonthlyPayrollBreakdown>> = combine(
        selectedYear,
        _selectedMonth,
        salarySettingsTargetId,
        salarySettingsProfile,
        allSalaryItems,
        allMonthlySnapshots,
        currentYearRecords,
        allHolidays,
        weeklyRestDays,
        standardCheckOutTime,
        allSymbols,
        standardCheckInTime
    ) { args ->
        val year = args[0] as String
        val activeMonth = args[1] as String
        val empId = args[2] as Long
        val profile = args[3] as SalaryProfile
        @Suppress("UNCHECKED_CAST")
        val items = args[4] as List<SalaryItemEntity>
        @Suppress("UNCHECKED_CAST")
        val snapshots = args[5] as List<MonthlySalarySnapshot>
        @Suppress("UNCHECKED_CAST")
        val yearRecs = args[6] as List<AttendanceRecord>
        @Suppress("UNCHECKED_CAST")
        val holidays = args[7] as List<Holiday>
        @Suppress("UNCHECKED_CAST")
        val restDays = args[8] as Set<Int>
        val checkOut = args[9] as String
        @Suppress("UNCHECKED_CAST")
        val symbols = args[10] as List<AttendanceSymbolItem>
        val checkIn = args[11] as String

        val empFilteredRecs = if (empId > 0L) {
            yearRecs.filter { it.employeeId == empId }
        } else {
            emptyList()
        }
        val filteredItems = if (empId <= 0L) {
            items.filter { it.employeeId == 0L }
        } else {
            items.filter { it.employeeId == 0L || it.employeeId == empId }
        }

        val empSnapshots = snapshots.filter { it.employeeId == empId }
        val snapMap = empSnapshots.associateBy { it.month }

        val monthsSet = sortedSetOf<String>()
        empFilteredRecs.forEach { if (it.date.length >= 7) monthsSet.add(it.date.take(7)) }
        empSnapshots.forEach { if (it.month.startsWith(year)) monthsSet.add(it.month) }
        if (activeMonth.startsWith(year)) monthsSet.add(activeMonth)

        val breakdowns = mutableListOf<MonthlyPayrollBreakdown>()
        val priorNetTaxableIncomes = mutableListOf<Double>()
        var priorTaxesPaid = 0.0

        for (m in monthsSet) {
            val monthRecs = empFilteredRecs.filter { it.date.startsWith(m) }
            val snap = snapMap[m]
            val effectiveSnap = if (snap != null && snap.isFinalized) snap else null

            val bd = PayrollCalculator.calculateMonthlyPayroll(
                month = m,
                profile = profile,
                records = monthRecs,
                customItems = filteredItems,
                holidays = holidays,
                weeklyRestDays = restDays,
                standardCheckOutTime = checkOut,
                snapshot = effectiveSnap,
                priorMonthsIncomeAfterInsurance = priorNetTaxableIncomes.toList(),
                priorMonthsTaxPaid = priorTaxesPaid,
                symbols = symbols,
                standardCheckInTime = checkIn
            )
            val enriched = if (snap != null) {
                bd.copy(
                    isSnapshotFinalized = snap.isFinalized,
                    actualGrossSalary = snap.actualGrossSalary,
                    actualSocialInsurance = snap.actualSocialInsurance,
                    actualTax = snap.actualTax,
                    actualNetSalary = snap.actualNetSalary
                )
            } else bd

            breakdowns.add(enriched)
            priorNetTaxableIncomes.add(enriched.taxDetail.monthlyIncomeAfterInsurance)
            priorTaxesPaid += enriched.monthlyTax
        }
        breakdowns
    }.flowOn(Dispatchers.IO)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Current Selected Month Payroll Breakdown (Live per Selected Target)
    val currentPayrollBreakdown: StateFlow<MonthlyPayrollBreakdown> = combine(
        _selectedMonth,
        salarySettingsTargetId,
        yearlyPayrollHistory,
        salarySettingsProfile,
        allSalaryItems,
        allHolidays,
        weeklyRestDays,
        standardCheckOutTime,
        allSymbols,
        standardCheckInTime
    ) { args ->
        val month = args[0] as String
        val empId = args[1] as Long
        @Suppress("UNCHECKED_CAST")
        val history = args[2] as List<MonthlyPayrollBreakdown>
        val profile = args[3] as SalaryProfile
        @Suppress("UNCHECKED_CAST")
        val items = args[4] as List<SalaryItemEntity>
        @Suppress("UNCHECKED_CAST")
        val holidays = args[5] as List<Holiday>
        @Suppress("UNCHECKED_CAST")
        val restDays = args[6] as Set<Int>
        val checkOut = args[7] as String
        @Suppress("UNCHECKED_CAST")
        val symbols = args[8] as List<AttendanceSymbolItem>
        val checkIn = args[9] as String

        val filteredItems = if (empId <= 0L) {
            items.filter { it.employeeId == 0L }
        } else {
            items.filter { it.employeeId == 0L || it.employeeId == empId }
        }

        history.find { it.month == month } ?: PayrollCalculator.calculateMonthlyPayroll(
            month = month,
            profile = profile,
            records = emptyList(),
            customItems = filteredItems,
            holidays = holidays,
            weeklyRestDays = restDays,
            standardCheckOutTime = checkOut,
            symbols = symbols,
            standardCheckInTime = checkIn
        )
    }.flowOn(Dispatchers.IO)
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5000),
            PayrollCalculator.calculateMonthlyPayroll(
                month = monthFormat.format(Date()),
                profile = SalaryProfile(),
                records = emptyList()
            )
        )

    // Live Monthly Payroll Breakdown Map for every employee on Admin Main Screen
    val dashboardAllEmployeePayrolls: StateFlow<Map<Long, MonthlyPayrollBreakdown>> = combine(
        _selectedMonth,
        allEmployees,
        allSalaryProfiles,
        allSalaryItems,
        allMonthlySnapshots,
        currentMonthRecords,
        allHolidays,
        weeklyRestDays,
        standardCheckOutTime,
        allSymbols,
        standardCheckInTime
    ) { args ->
        val month = args[0] as String
        @Suppress("UNCHECKED_CAST")
        val employees = args[1] as List<Employee>
        @Suppress("UNCHECKED_CAST")
        val profiles = args[2] as List<SalaryProfile>
        @Suppress("UNCHECKED_CAST")
        val items = args[3] as List<SalaryItemEntity>
        @Suppress("UNCHECKED_CAST")
        val snapshots = args[4] as List<MonthlySalarySnapshot>
        @Suppress("UNCHECKED_CAST")
        val monthRecs = args[5] as List<AttendanceRecord>
        @Suppress("UNCHECKED_CAST")
        val holidays = args[6] as List<Holiday>
        @Suppress("UNCHECKED_CAST")
        val restDays = args[7] as Set<Int>
        val checkOut = args[8] as String
        @Suppress("UNCHECKED_CAST")
        val symbols = args[9] as List<AttendanceSymbolItem>
        val checkIn = args[10] as String

        val recsByEmpId = monthRecs.groupBy { it.employeeId }
        val snapsByEmpId = snapshots.filter { it.month == month }.associateBy { it.employeeId }

        employees.associate { emp ->
            val resolvedProfile = AttendanceRepository.resolveProfileForEmployee(emp, profiles)
            val filteredRecs = recsByEmpId[emp.id].orEmpty()
            val filteredItems = items.filter { it.employeeId == 0L || it.employeeId == emp.id }
            val snap = snapsByEmpId[emp.id]
            val effectiveSnap = if (snap != null && snap.isFinalized) snap else null

            val bd = PayrollCalculator.calculateMonthlyPayroll(
                month = month,
                profile = resolvedProfile,
                records = filteredRecs,
                customItems = filteredItems,
                holidays = holidays,
                weeklyRestDays = restDays,
                standardCheckOutTime = checkOut,
                snapshot = effectiveSnap,
                symbols = symbols,
                standardCheckInTime = checkIn
            )
            val finalBd = if (snap != null) {
                bd.copy(
                    isSnapshotFinalized = snap.isFinalized,
                    actualGrossSalary = snap.actualGrossSalary,
                    actualSocialInsurance = snap.actualSocialInsurance,
                    actualTax = snap.actualTax,
                    actualNetSalary = snap.actualNetSalary
                )
            } else bd
            emp.id to finalBd
        }
    }.flowOn(Dispatchers.IO)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    // Dashboard Payroll Breakdown: shows Admin's own salary (0L) by default, or any employee Admin flips to
    val dashboardPayrollBreakdown: StateFlow<MonthlyPayrollBreakdown> = combine(
        dashboardPayrollTargetId,
        _selectedMonth,
        allEmployees,
        allSalaryProfiles,
        allSalaryItems,
        allMonthlySnapshots,
        currentMonthRecords,
        allHolidays,
        weeklyRestDays,
        standardCheckOutTime,
        allSymbols,
        standardCheckInTime
    ) { args ->
        val targetId = args[0] as Long
        val month = args[1] as String
        @Suppress("UNCHECKED_CAST")
        val employees = args[2] as List<Employee>
        @Suppress("UNCHECKED_CAST")
        val profiles = args[3] as List<SalaryProfile>
        @Suppress("UNCHECKED_CAST")
        val items = args[4] as List<SalaryItemEntity>
        @Suppress("UNCHECKED_CAST")
        val snapshots = args[5] as List<MonthlySalarySnapshot>
        @Suppress("UNCHECKED_CAST")
        val monthRecs = args[6] as List<AttendanceRecord>
        @Suppress("UNCHECKED_CAST")
        val holidays = args[7] as List<Holiday>
        @Suppress("UNCHECKED_CAST")
        val restDays = args[8] as Set<Int>
        val checkOut = args[9] as String
        @Suppress("UNCHECKED_CAST")
        val symbols = args[10] as List<AttendanceSymbolItem>
        val checkIn = args[11] as String

        val resolvedProfile = if (targetId <= 0L) {
            profiles.find { it.employeeId == 0L } ?: SalaryProfile(employeeId = 0L)
        } else {
            val emp = employees.find { it.id == targetId }
            if (emp != null) {
                AttendanceRepository.resolveProfileForEmployee(emp, profiles)
            } else {
                profiles.find { it.employeeId == targetId }
                    ?: profiles.find { it.employeeId == 0L }
                    ?: SalaryProfile(employeeId = targetId)
            }
        }
        val filteredRecs = if (targetId <= 0L) emptyList() else monthRecs.filter { it.employeeId == targetId }
        val filteredItems = if (targetId <= 0L) {
            items.filter { it.employeeId == 0L }
        } else {
            items.filter { it.employeeId == 0L || it.employeeId == targetId }
        }
        val snap = snapshots.find { it.employeeId == targetId && it.month == month }
        val effectiveSnap = if (snap != null && snap.isFinalized) snap else null

        val bd = PayrollCalculator.calculateMonthlyPayroll(
            month = month,
            profile = resolvedProfile,
            records = filteredRecs,
            customItems = filteredItems,
            holidays = holidays,
            weeklyRestDays = restDays,
            standardCheckOutTime = checkOut,
            snapshot = effectiveSnap,
            symbols = symbols,
            standardCheckInTime = checkIn
        )
        if (snap != null) {
            bd.copy(
                isSnapshotFinalized = snap.isFinalized,
                actualGrossSalary = snap.actualGrossSalary,
                actualSocialInsurance = snap.actualSocialInsurance,
                actualTax = snap.actualTax,
                actualNetSalary = snap.actualNetSalary
            )
        } else bd
    }.flowOn(Dispatchers.IO)
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5000),
            PayrollCalculator.calculateMonthlyPayroll(
                month = monthFormat.format(Date()),
                profile = SalaryProfile(),
                records = emptyList()
            )
        )

    // App Preferences
    val companyName: StateFlow<String> = preferencesRepository.companyName
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "")
    val companyPhone: StateFlow<String> = preferencesRepository.companyPhone
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "")
    val companyAddress: StateFlow<String> = preferencesRepository.companyAddress
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "")
    val dailyWorkHours: StateFlow<Double> = preferencesRepository.dailyWorkHours
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 8.0)

    val isPinEnabled: StateFlow<Boolean> = preferencesRepository.isPinEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)
    val pinCode: StateFlow<String> = preferencesRepository.pinCode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "1234")
    val isBiometricEnabled: StateFlow<Boolean> = preferencesRepository.isBiometricEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    // App Lock State
    private val _isAppLocked = MutableStateFlow(false)
    val isAppLocked: StateFlow<Boolean> = _isAppLocked.asStateFlow()

    init {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                AppDatabase.seedDefaultSymbols(database)
                AppDatabase.ensureDefaultSalaryProfile(database)
                refreshSavedBackups()
                val enabled = preferencesRepository.autoBackupEnabled.first()
                val freq = preferencesRepository.autoBackupFrequency.first()
                AutoBackupScheduler.syncSchedule(getApplication(), enabled, freq)
                checkAndRunDueAutoBackup()

                val driveEnabled = preferencesRepository.driveAutoBackupEnabled.first()
                val driveIsLinked = preferencesRepository.driveLinked.first()
                AutoBackupScheduler.syncDriveSchedule(getApplication(), driveEnabled && driveIsLinked)
                checkAndRunDueDriveAutoBackup()
                maybeAutoSyncEgyptHolidays(force = false)
            } catch (_: Exception) {
            }
        }

        // Register live network callback so Egypt holidays auto-sync automatically when internet returns
        runCatching {
            val cm = getApplication<Application>().getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            if (cm != null) {
                val cb = object : ConnectivityManager.NetworkCallback() {
                    override fun onAvailable(network: Network) {
                        _isNetworkOnline.value = true
                        viewModelScope.launch(Dispatchers.IO) {
                            maybeAutoSyncEgyptHolidays(force = false)
                        }
                    }

                    override fun onLost(network: Network) {
                        _isNetworkOnline.value = EgyptHolidaySyncEngine.isNetworkAvailable(getApplication())
                    }

                    override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
                        _isNetworkOnline.value =
                            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                                capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
                    }
                }
                cm.registerDefaultNetworkCallback(cb)
                networkCallbackRegistered = cb
            }
        }

        // Periodic online holiday check (every 12 hours while active)
        holidayPeriodicJob = viewModelScope.launch(Dispatchers.IO) {
            while (true) {
                delay(12L * 60L * 60L * 1000L)
                runCatching { maybeAutoSyncEgyptHolidays(force = false) }
            }
        }

        viewModelScope.launch {
            repository.activeEmployees.collect { list ->
                val current = _selectedEmployee.value
                if (current == null && list.isNotEmpty()) {
                    _selectedEmployee.value = list.first()
                } else if (current != null) {
                    val refreshed = list.find { it.id == current.id }
                    if (refreshed != null && refreshed != current) {
                        _selectedEmployee.value = refreshed
                    } else if (refreshed == null && list.isNotEmpty()) {
                        _selectedEmployee.value = list.first()
                    }
                }
            }
        }

        viewModelScope.launch {
            currentFirebaseUser.collectLatest { user ->
                cloudObserverJob?.cancel()
                cloudCommentsObserverJob?.cancel()
                cloudLeaveRequestsObserverJob?.cancel()
                cloudLeaveBalancesObserverJob?.cancel()
                cloudPayrollObserverJob?.cancel()
                cloudAdminPolicyObserverJob?.cancel()
                cloudHolidayAuditObserverJob?.cancel()
                if (user == null) {
                    _cloudAccountsByCode.value = emptyMap()
                    _dayComments.value = emptyList()
                    _leaveRequests.value = emptyList()
                    NotificationSyncScheduler.syncSchedule(getApplication(), false)
                    NotificationSyncManager.onSignedOut(getApplication(), preferencesRepository)
                    val existingRole = preferencesRepository.cloudRole.first()
                    if (existingRole.isNotEmpty()) {
                        preferencesRepository.clearCloudSession()
                    }
                    return@collectLatest
                }

                // Resolve cached or cloud UserLink role cleanly
                val cachedRole = preferencesRepository.cloudRole.first()
                val cachedCode = preferencesRepository.cloudBoundCode.first()
                val isBootstrappedAdminEmail =
                    user.email.orEmpty().trim().equals(CloudAuthCrypto.BOOTSTRAPPED_ADMIN_EMAIL, ignoreCase = true)

                when {
                    cachedRole == CloudAuthCrypto.ROLE_ADMIN || (isBootstrappedAdminEmail && cachedCode == "441") -> {
                        if (cachedRole != CloudAuthCrypto.ROLE_ADMIN || cachedCode != CloudAuthCrypto.ADMIN_CODE) {
                            preferencesRepository.setCloudSession(
                                CloudAuthCrypto.ROLE_ADMIN,
                                CloudAuthCrypto.ADMIN_CODE,
                                0L
                            )
                            withContext(Dispatchers.IO) {
                                try {
                                    cloudSyncRepository.ensureAdmin1001AndUnbind441()
                                } catch (_: Exception) {
                                }
                            }
                            viewModelScope.launch(Dispatchers.IO) {
                                syncAllAdminDataToCloudInternal()
                            }
                        }
                        startAdminCloudObservers()
                    }
                    cachedRole == CloudAuthCrypto.ROLE_EMPLOYEE && cachedCode.isNotBlank() -> {
                        val validAccount = withContext(Dispatchers.IO) {
                            cloudSyncRepository.verifyActiveEmployeeBinding(cachedCode, user.uid)
                        }
                        if (validAccount != null) {
                            startEmployeeCloudObservers(user.uid, validAccount.employeeCode)
                        } else {
                            preferencesRepository.clearCloudSession()
                            _sessionNoticeMessage.value = "قام الأدمن بإعادة ضبط كلمة المرور أو تحديث الحساب. أدخل الكود وكلمة المرور الجديدة للدخول."
                        }
                    }
                    else -> {
                        val cloudLink = withContext(Dispatchers.IO) {
                            cloudSyncRepository.fetchUserLink(user.uid)
                        }
                        if (cloudLink != null && (cloudLink.role == CloudAuthCrypto.ROLE_ADMIN || (isBootstrappedAdminEmail && cloudLink.employeeCode == "441"))) {
                            if (cloudLink.role != CloudAuthCrypto.ROLE_ADMIN || cloudLink.employeeCode != CloudAuthCrypto.ADMIN_CODE) {
                                withContext(Dispatchers.IO) {
                                    try {
                                        cloudSyncRepository.ensureAdmin1001AndUnbind441()
                                    } catch (_: Exception) {
                                    }
                                }
                            }
                            preferencesRepository.setCloudSession(CloudAuthCrypto.ROLE_ADMIN, CloudAuthCrypto.ADMIN_CODE, 0L)
                            startAdminCloudObservers()
                        } else if (cloudLink != null && cloudLink.role == CloudAuthCrypto.ROLE_EMPLOYEE) {
                            val validAccount = withContext(Dispatchers.IO) {
                                cloudSyncRepository.verifyActiveEmployeeBinding(cloudLink.employeeCode, user.uid)
                            }
                            if (validAccount != null) {
                                preferencesRepository.setCloudSession(
                                    CloudAuthCrypto.ROLE_EMPLOYEE,
                                    validAccount.employeeCode,
                                    validAccount.resetVersion
                                )
                                startEmployeeCloudObservers(user.uid, validAccount.employeeCode)
                            }
                        }
                    }
                }
            }
        }
    }

    private fun startAdminCloudObservers() {
        cloudObserverJob?.cancel()
        cloudCommentsObserverJob?.cancel()
        cloudLeaveRequestsObserverJob?.cancel()
        cloudLeaveBalancesObserverJob?.cancel()
        cloudPayrollObserverJob?.cancel()
        cloudAdminPolicyObserverJob?.cancel()
        cloudHolidayAuditObserverJob?.cancel()

        adminCommentsLoaded = false
        adminLeavesLoaded = false
        NotificationSyncScheduler.syncSchedule(getApplication(), true)

        viewModelScope.launch(Dispatchers.IO) {
            try {
                NotificationSyncManager.ensureLoaded(getApplication(), preferencesRepository, syncTrayOnLoad = true)
                val driveEnabled = preferencesRepository.driveAutoBackupEnabled.first()
                val driveIsLinked = preferencesRepository.driveLinked.first()
                AutoBackupScheduler.syncDriveSchedule(getApplication(), driveEnabled && driveIsLinked)
                checkAndRunDueDriveAutoBackup()
            } catch (_: Exception) {
            }
        }

        cloudObserverJob = viewModelScope.launch(Dispatchers.IO) {
            combine(
                cloudSyncRepository.observeAllEmployeeAccounts(),
                cloudSyncRepository.observeAllEmployeeMonths()
            ) { accounts, months ->
                accounts to months
            }.catch { }
                .collect { (accounts, months) ->
                    _cloudAccountsByCode.value = accounts.associateBy { it.employeeCode }
                    try {
                        repository.mergeAdminCloudEmployeesAndMonths(accounts, months)
                    } catch (_: Exception) {
                    }
                }
        }
        cloudCommentsObserverJob = viewModelScope.launch(Dispatchers.IO) {
            cloudSyncRepository.observeAllComments()
                .catch { }
                .collect { comments ->
                    _dayComments.value = comments
                    adminCommentsLoaded = true
                    if (adminLeavesLoaded) {
                        runCatching {
                            NotificationSyncManager.onAdminSnapshot(
                                context = getApplication(),
                                prefs = preferencesRepository,
                                leaveRequests = _leaveRequests.value,
                                dayComments = comments
                            )
                        }
                    }
                }
        }
        cloudLeaveRequestsObserverJob = viewModelScope.launch(Dispatchers.IO) {
            cloudSyncRepository.observeAllLeaveRequests()
                .catch { }
                .collect { requests ->
                    _leaveRequests.value = requests
                    adminLeavesLoaded = true
                    try {
                        repository.mergeCloudLeaveRequests(requests, pruneRemoved = true)
                    } catch (_: Exception) {
                    }
                    if (adminCommentsLoaded) {
                        runCatching {
                            NotificationSyncManager.onAdminSnapshot(
                                context = getApplication(),
                                prefs = preferencesRepository,
                                leaveRequests = requests,
                                dayComments = _dayComments.value
                            )
                        }
                    }
                }
        }
        cloudLeaveBalancesObserverJob = viewModelScope.launch(Dispatchers.IO) {
            combine(
                cloudSyncRepository.observeAllLeaveBalances(),
                cloudSyncRepository.observeAllLeaveAdjustments()
            ) { balances, adjustments ->
                balances to adjustments
            }.catch { }
                .collect { (balances, adjustments) ->
                    try {
                        repository.mergeCloudLeaveBalances(balances)
                        repository.mergeCloudLeaveAdjustments(adjustments, pruneRemoved = true)
                    } catch (_: Exception) {
                    }
                }
        }
        cloudPayrollObserverJob = viewModelScope.launch(Dispatchers.IO) {
            combine(
                cloudSyncRepository.observeAllSalaryProfiles(),
                cloudSyncRepository.observeAllSalaryItems(),
                cloudSyncRepository.observeAllSalarySnapshots(),
                repository.allEmployees.distinctUntilChanged { old, new ->
                    old.map { it.id to CloudAuthCrypto.normalizeEmployeeCode(it.code) } ==
                        new.map { it.id to CloudAuthCrypto.normalizeEmployeeCode(it.code) }
                }
            ) { profiles, items, snapshots, employees ->
                arrayOf(profiles, items, snapshots, employees)
            }.catch { }
                .collect { args ->
                    @Suppress("UNCHECKED_CAST")
                    val profiles = args[0] as List<CloudSalaryProfile>
                    @Suppress("UNCHECKED_CAST")
                    val items = args[1] as List<CloudSalaryItem>
                    @Suppress("UNCHECKED_CAST")
                    val snapshots = args[2] as List<CloudSalarySnapshot>
                    @Suppress("UNCHECKED_CAST")
                    val employees = args[3] as List<Employee>
                    try {
                        val uid = cloudSyncRepository.currentFirebaseUser()?.uid.orEmpty()
                        repository.mergeCloudSalaryProfiles(profiles, employees, currentUid = uid)
                        repository.mergeCloudSalaryItems(items, employees, pruneSyncedRemoved = true)
                        repository.mergeCloudSalarySnapshots(snapshots, employees, currentUid = uid)
                    } catch (_: Exception) {
                    }
                }
        }
        cloudAdminPolicyObserverJob = viewModelScope.launch(Dispatchers.IO) {
            cloudSyncRepository.observeCompanyPolicy()
                .catch { }
                .collect { policy ->
                if (policy == null) return@collect
                if (System.currentTimeMillis() - lastLocalPolicyPushMs < 3500L) return@collect
                val remoteMs = policy.updatedAt?.toDate()?.time ?: 0L
                val lastSync = preferencesRepository.lastCloudSyncTime.first()
                if (remoteMs > 0L && remoteMs > lastSync) {
                    try {
                        if (policy.companyName.isNotBlank()) {
                            preferencesRepository.updateCompanyInfo(
                                name = policy.companyName,
                                phone = preferencesRepository.companyPhone.first(),
                                address = preferencesRepository.companyAddress.first(),
                                dailyHours = preferencesRepository.dailyWorkHours.first()
                            )
                        }
                        preferencesRepository.setStandardTimes(
                            policy.standardCheckInTime.ifBlank { "08:00" },
                            policy.standardCheckOutTime.ifBlank { "17:00" }
                        )
                        if (policy.weeklyRestDays.isNotEmpty()) {
                            preferencesRepository.setWeeklyRestDays(policy.weeklyRestDays.toSet())
                        }
                        preferencesRepository.setAdminAnnouncement(policy.adminAnnouncement)
                        if (policy.dismissedHolidayKeys.isNotEmpty()) {
                            val currentDismissed = preferencesRepository.dismissedHolidayKeys.first()
                            preferencesRepository.setDismissedHolidayKeys(currentDismissed + policy.dismissedHolidayKeys)
                        }
                        if (policy.holidays.isNotEmpty()) {
                            repository.mergeHolidaysFromCloudPolicy(policy.holidays.map { it.toHoliday() })
                        }
                        if (policy.symbols.isNotEmpty()) {
                            val localSymbols = repository.getAllSymbolsList()
                            val incomingSymbols = policy.symbols.map { it.toSymbolItem() }
                            if (localSymbols != incomingSymbols) {
                                repository.replaceAllSymbolsFromCloud(incomingSymbols)
                            }
                        }
                    } catch (_: Exception) {
                    }
                }
            }
        }
        cloudHolidayAuditObserverJob = viewModelScope.launch(Dispatchers.IO) {
            cloudSyncRepository.observeHolidayAuditLogs()
                .catch { }
                .collect { cloudLogs ->
                    if (cloudLogs.isNotEmpty()) {
                        runCatching {
                            repository.insertHolidayAuditLogs(cloudLogs.map { it.toEntity() })
                        }
                    }
                }
        }
    }

    private suspend fun maybeEvaluateEmployeeNotifications(uid: String, employeeCode: String) {
        val snapshot = notifSnapshotMutex.withLock {
            val base = empSnapBase ?: return@withLock null
            val comments = empSnapComments ?: return@withLock null
            val leaves = empSnapLeaves ?: return@withLock null
            val balances = empSnapBalances ?: return@withLock null
            if (base.first.first == null) return@withLock null
            Triple(base, comments to leaves, balances)
        } ?: return

        val (base, commentsAndLeaves, balancesPair) = snapshot
        val (account, months, policy) = base.first
        val (salProf, salItems, salSnaps) = base.second
        val (comments, leaves) = commentsAndLeaves
        val (balances, adjustments) = balancesPair

        val resolvedSymbols = policy?.symbols?.takeIf { it.isNotEmpty() }?.map { it.toSymbolItem() }
            ?: runCatching { repository.getAllSymbolsList() }.getOrDefault(AttendanceSymbolItem.DEFAULT_SYMBOLS)
                .ifEmpty { AttendanceSymbolItem.DEFAULT_SYMBOLS }

        NotificationSyncManager.onEmployeeSnapshot(
            context = getApplication(),
            prefs = preferencesRepository,
            uid = uid,
            employeeCode = employeeCode,
            symbols = resolvedSymbols,
            account = account,
            months = months,
            policy = policy,
            leaveRequests = leaves,
            leaveBalances = balances,
            leaveAdjustments = adjustments,
            dayComments = comments,
            salaryProfile = salProf,
            salaryItems = salItems,
            salarySnapshots = salSnaps
        )
    }

    private fun startEmployeeCloudObservers(uid: String, employeeCode: String) {
        cloudObserverJob?.cancel()
        cloudCommentsObserverJob?.cancel()
        cloudLeaveRequestsObserverJob?.cancel()
        cloudLeaveBalancesObserverJob?.cancel()
        cloudPayrollObserverJob?.cancel()
        cloudAdminPolicyObserverJob?.cancel()
        cloudHolidayAuditObserverJob?.cancel()

        empSnapBase = null
        empSnapComments = null
        empSnapLeaves = null
        empSnapBalances = null
        NotificationSyncScheduler.syncSchedule(getApplication(), true)
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                NotificationSyncManager.ensureLoaded(getApplication(), preferencesRepository, syncTrayOnLoad = true)
            }
        }

        cloudObserverJob = viewModelScope.launch(Dispatchers.IO) {
            combine(
                combine(
                    cloudSyncRepository.observeMyEmployeeAccount(employeeCode),
                    cloudSyncRepository.observeMyAllMonths(employeeCode),
                    cloudSyncRepository.observeCompanyPolicy()
                ) { account, months, policy ->
                    Triple(account, months, policy)
                },
                combine(
                    cloudSyncRepository.observeMySalaryProfile(employeeCode),
                    cloudSyncRepository.observeMySalaryItems(employeeCode),
                    cloudSyncRepository.observeMySalarySnapshots(employeeCode)
                ) { salaryProfile, salaryItems, salarySnapshots ->
                    Triple(salaryProfile, salaryItems, salarySnapshots)
                }
            ) { baseTriple, payrollTriple ->
                baseTriple to payrollTriple
            }.catch { }
                .collect { (baseTriple, payrollTriple) ->
                    val (account, months, policy) = baseTriple
                    val (cloudProfile, cloudItems, cloudSnapshots) = payrollTriple
                    if (account != null) {
                        if (!account.active || account.claimedUid != uid) {
                            preferencesRepository.clearCloudSession()
                            NotificationSyncScheduler.syncSchedule(getApplication(), false)
                            NotificationSyncManager.onSignedOut(getApplication(), preferencesRepository)
                            _sessionNoticeMessage.value = "تمت إعادة ضبط كلمة المرور أو إيقاف الحساب من الأدمن. يرجى إعادة تسجيل الدخول بالكود."
                            return@collect
                        }

                        preferencesRepository.setEmployeeCanEditSalary(account.canEditSalary)

                        if (policy != null) {
                            preferencesRepository.updateCompanyInfo(
                                name = policy.companyName,
                                phone = preferencesRepository.companyPhone.first(),
                                address = preferencesRepository.companyAddress.first(),
                                dailyHours = preferencesRepository.dailyWorkHours.first()
                            )
                            preferencesRepository.setStandardTimes(
                                policy.standardCheckInTime.ifBlank { "08:00" },
                                policy.standardCheckOutTime.ifBlank { "17:00" }
                            )
                            if (policy.weeklyRestDays.isNotEmpty()) {
                                preferencesRepository.setWeeklyRestDays(policy.weeklyRestDays.toSet())
                            }
                            preferencesRepository.setAdminAnnouncement(policy.adminAnnouncement)
                        }

                        val initCode = preferencesRepository.employeeSalaryInitCode.first()
                        val shouldInitEmptySalary = (initCode != account.employeeCode)
                        val syncedEmp = repository.syncEmployeeScopeFromCloud(
                            account = account,
                            months = months,
                            policy = policy,
                            shouldInitializeEmptySalary = shouldInitEmptySalary,
                            cloudSalaryProfile = cloudProfile,
                            cloudSalaryItems = cloudItems,
                            cloudSnapshots = cloudSnapshots,
                            currentUid = uid
                        )
                        if (shouldInitEmptySalary) {
                            preferencesRepository.setEmployeeSalaryInitCode(account.employeeCode)
                        }
                        _selectedEmployee.value = syncedEmp
                        _salarySettingsTargetId.value = syncedEmp.id
                        preferencesRepository.setLastCloudSyncTime(System.currentTimeMillis())

                        notifSnapshotMutex.withLock {
                            empSnapBase = baseTriple to payrollTriple
                        }
                        runCatching { maybeEvaluateEmployeeNotifications(uid, employeeCode) }
                    }
                }
        }
        cloudCommentsObserverJob = viewModelScope.launch(Dispatchers.IO) {
            cloudSyncRepository.observeMyComments(uid)
                .catch { }
                .collect { comments ->
                    _dayComments.value = comments
                    notifSnapshotMutex.withLock { empSnapComments = comments }
                    runCatching { maybeEvaluateEmployeeNotifications(uid, employeeCode) }
                }
        }
        cloudLeaveRequestsObserverJob = viewModelScope.launch(Dispatchers.IO) {
            cloudSyncRepository.observeMyLeaveRequests(employeeCode)
                .catch { }
                .collect { requests ->
                    _leaveRequests.value = requests
                    try {
                        repository.mergeCloudLeaveRequests(requests, pruneRemoved = true, scopeEmployeeCode = employeeCode)
                    } catch (_: Exception) {
                    }
                    notifSnapshotMutex.withLock { empSnapLeaves = requests }
                    runCatching { maybeEvaluateEmployeeNotifications(uid, employeeCode) }
                }
        }
        cloudLeaveBalancesObserverJob = viewModelScope.launch(Dispatchers.IO) {
            combine(
                cloudSyncRepository.observeMyLeaveBalances(employeeCode),
                cloudSyncRepository.observeMyLeaveAdjustments(employeeCode)
            ) { balances, adjustments ->
                balances to adjustments
            }.catch { }
                .collect { (balances, adjustments) ->
                    try {
                        repository.mergeCloudLeaveBalances(balances)
                        repository.mergeCloudLeaveAdjustments(adjustments, pruneRemoved = true)
                    } catch (_: Exception) {
                    }
                    notifSnapshotMutex.withLock { empSnapBalances = balances to adjustments }
                    runCatching { maybeEvaluateEmployeeNotifications(uid, employeeCode) }
                }
        }
    }

    fun dismissSessionNotice() {
        _sessionNoticeMessage.value = null
    }

    private fun routeForTabKey(rawTab: String?): String? = when (rawTab?.trim()?.lowercase(Locale.US)) {
        "dashboard", "home" -> com.example.ui.navigation.Screen.Dashboard.route
        "employees" -> com.example.ui.navigation.Screen.Employees.route
        "calendar", "attendance" -> com.example.ui.navigation.Screen.Calendar.route
        "leaves", "leave" -> com.example.ui.navigation.Screen.Leaves.route
        "overtime" -> com.example.ui.navigation.Screen.Overtime.route
        "reports" -> com.example.ui.navigation.Screen.Reports.route
        "settings" -> com.example.ui.navigation.Screen.Settings.route
        "holidays", "official_holidays" -> com.example.ui.navigation.Screen.OfficialHolidays.route
        "salary", "salary_settings" -> com.example.ui.navigation.Screen.SalarySettings.route
        "calculator", "salary_calculator", "payroll" -> com.example.ui.navigation.Screen.SalaryCalculator.route
        "history", "salary_history" -> com.example.ui.navigation.Screen.SalaryHistory.route
        else -> null
    }

    fun handleDeepLinkUri(uri: Uri?) {
        if (uri == null) return
        val rawCode = uri.getQueryParameter("code")?.trim().orEmpty()
        if (rawCode.isNotEmpty()) {
            _deepLinkEmployeeCode.value = if (rawCode == CloudAuthCrypto.ADMIN_CODE) {
                CloudAuthCrypto.ADMIN_CODE
            } else {
                CloudAuthCrypto.normalizeEmployeeCode(rawCode)
            }
        }
        val rawTab = uri.getQueryParameter("tab")
            ?: uri.host?.takeIf { uri.scheme == "attendancepro" && it != "open" }
            ?: uri.pathSegments.lastOrNull()?.takeIf { it != "open" }
        routeForTabKey(rawTab)?.let { _pendingDeepLinkTab.value = it }
    }

    fun handleNotificationLaunchExtras(
        uri: Uri?,
        notifId: String?,
        tab: String?,
        empCode: String?,
        date: String?
    ) {
        if (uri != null) {
            handleDeepLinkUri(uri)
        }
        if (!notifId.isNullOrBlank()) {
            markNotificationRead(notifId)
        }
        if (!empCode.isNullOrBlank() || !date.isNullOrBlank()) {
            focusEmployeeAndDate(empCode.orEmpty(), date.orEmpty(), openDialog = !date.isNullOrBlank() && tab == "calendar")
        }
        routeForTabKey(tab)?.let { _pendingDeepLinkTab.value = it }
    }

    fun openNotification(item: AppNotificationItem) {
        markNotificationRead(item.id)
        if (item.targetEmployeeCode.isNotBlank() || item.targetDate.isNotBlank()) {
            focusEmployeeAndDate(
                employeeCode = item.targetEmployeeCode,
                date = item.targetDate,
                openDialog = item.targetTab == "calendar" && item.targetDate.isNotBlank()
            )
        }
        routeForTabKey(item.targetTab)?.let { _pendingDeepLinkTab.value = it }
    }

    fun markNotificationRead(notifId: String) {
        if (notifId.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            NotificationSyncManager.markAsRead(getApplication(), preferencesRepository, notifId)
        }
    }

    fun markAllNotificationsRead() {
        viewModelScope.launch(Dispatchers.IO) {
            NotificationSyncManager.markAllAsRead(getApplication(), preferencesRepository)
        }
    }

    fun clearAllNotifications() {
        viewModelScope.launch(Dispatchers.IO) {
            NotificationSyncManager.clearAll(getApplication(), preferencesRepository)
        }
    }

    fun syncNotificationTrayAfterPermissionGrant() {
        viewModelScope.launch(Dispatchers.IO) {
            NotificationSyncManager.syncTrayNow(getApplication(), preferencesRepository)
        }
    }

    fun consumeDeepLinkEmployeeCode() {
        _deepLinkEmployeeCode.value = ""
    }

    fun consumePendingDeepLinkTab() {
        _pendingDeepLinkTab.value = null
    }

    fun loginWithCodeAndPassword(rawCode: String, password: String, onResult: (Result<Unit>) -> Unit) {
        val cleanCode = LeaveCalculator.normalizeAsciiDigits(rawCode.trim())
        if (cleanCode == CloudAuthCrypto.ADMIN_CODE) {
            loginAsAdmin(cleanCode, LeaveCalculator.normalizeAsciiDigits(password.trim()), onResult)
        } else {
            loginAsEmployee(cleanCode, password, onResult)
        }
    }

    fun loginAsAdmin(adminCode: String, password: String = "", onResult: (Result<Unit>) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            _cloudSyncBusy.value = true
            val res = cloudSyncRepository.registerAdminSession(adminCode, password)
            res.fold(
                onSuccess = { session ->
                    preferencesRepository.setCloudSession(
                        role = session.role,
                        boundCode = session.employeeCode,
                        resetVersion = session.resetVersion
                    )
                    _isAppLocked.value = false
                    startAdminCloudObservers()
                    syncAllAdminDataToCloudInternal()
                    _cloudSyncBusy.value = false
                    withContext(Dispatchers.Main) { onResult(Result.success(Unit)) }
                },
                onFailure = { err ->
                    _cloudSyncBusy.value = false
                    withContext(Dispatchers.Main) { onResult(Result.failure(err)) }
                }
            )
        }
    }

    fun loginAsEmployee(employeeCode: String, password: String, onResult: (Result<Unit>) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            _cloudSyncBusy.value = true
            val res = cloudSyncRepository.loginOrClaimEmployee(employeeCode, password)
            res.fold(
                onSuccess = { session ->
                    preferencesRepository.setCloudSession(
                        role = session.role,
                        boundCode = session.employeeCode,
                        resetVersion = session.resetVersion
                    )
                    _isAppLocked.value = false
                    val uid = cloudSyncRepository.currentFirebaseUser()?.uid.orEmpty()
                    if (uid.isNotBlank()) {
                        startEmployeeCloudObservers(uid, session.employeeCode)
                    }
                    _cloudSyncBusy.value = false
                    withContext(Dispatchers.Main) { onResult(Result.success(Unit)) }
                },
                onFailure = { err ->
                    _cloudSyncBusy.value = false
                    withContext(Dispatchers.Main) { onResult(Result.failure(err)) }
                }
            )
        }
    }

    fun logoutCloudSession(onComplete: () -> Unit = {}) {
        viewModelScope.launch {
            withContext(NonCancellable) {
                cloudObserverJob?.cancel()
                cloudCommentsObserverJob?.cancel()
                cloudLeaveRequestsObserverJob?.cancel()
                cloudLeaveBalancesObserverJob?.cancel()
                cloudPayrollObserverJob?.cancel()
                cloudAdminPolicyObserverJob?.cancel()
                cloudHolidayAuditObserverJob?.cancel()
                _cloudAccountsByCode.value = emptyMap()
                _dayComments.value = emptyList()
                _leaveRequests.value = emptyList()
                NotificationSyncScheduler.syncSchedule(getApplication(), false)
                NotificationSyncManager.onSignedOut(getApplication(), preferencesRepository)
                preferencesRepository.clearCloudSession()
                cloudSyncRepository.signOutFirebase()
                _isAppLocked.value = false
            }
            onComplete()
        }
    }

    fun syncAllAdminDataToCloud(onResult: (Result<Int>) -> Unit = {}) {
        if (cloudRole.value != CloudAuthCrypto.ROLE_ADMIN) {
            onResult(Result.failure(IllegalStateException("متاح للأدمن فقط")))
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            _cloudSyncBusy.value = true
            val res = syncAllAdminDataToCloudInternal()
            _cloudSyncBusy.value = false
            withContext(Dispatchers.Main) { onResult(res) }
        }
    }

    private suspend fun syncAllAdminDataToCloudInternal(): Result<Int> {
        return try {
            if (cloudSyncRepository.currentFirebaseUser() == null) {
                return Result.failure(IllegalStateException("غير مسجل الدخول للسحابة"))
            }
            val employees = repository.getAllEmployeesList()
            val allRecs = repository.getAllAttendanceList()
            val holidays = repository.getAllHolidaysList()
            val symbols = repository.getAllSymbolsList()

            lastLocalPolicyPushMs = System.currentTimeMillis()
            cloudSyncRepository.pushCompanyPolicy(
                companyName = preferencesRepository.companyName.first(),
                standardCheckInTime = preferencesRepository.standardCheckInTime.first(),
                standardCheckOutTime = preferencesRepository.standardCheckOutTime.first(),
                weeklyRestDays = preferencesRepository.weeklyRestDays.first(),
                holidays = holidays,
                symbols = symbols,
                adminAnnouncement = preferencesRepository.adminAnnouncement.first(),
                dismissedHolidayKeys = preferencesRepository.dismissedHolidayKeys.first().toList(),
                lastHolidaySyncMs = preferencesRepository.lastHolidaySyncMs.first()
            )
            repository.getAllHolidayAuditLogsList().take(50).forEach { log ->
                cloudSyncRepository.pushHolidayAuditLog(log)
            }

            var pushedCount = 0
            val empById = employees.associateBy { it.id }
            employees.forEach { emp ->
                if (CloudAuthCrypto.isValidEmployeeCodeFormat(emp.code)) {
                    val pushEmp = cloudSyncRepository.pushEmployeeToCloud(emp)
                    if (pushEmp.isSuccess) pushedCount++
                }
            }

            // Push all employee-month bundles
            val groupedByEmpMonth = allRecs.groupBy { rec ->
                val m = if (rec.date.length >= 7) rec.date.take(7) else _selectedMonth.value
                rec.employeeId to m
            }
            groupedByEmpMonth.forEach { (key, recs) ->
                val emp = empById[key.first] ?: return@forEach
                cloudSyncRepository.pushEmployeeMonthToCloud(emp, key.second, recs)
            }

            // Push all Salary Profiles, Custom Items & Monthly Snapshots
            val allProfiles = repository.getAllSalaryProfilesList()
            val explicitProfileByEmpId = allProfiles.associateBy { it.employeeId }
            explicitProfileByEmpId[0L]?.let { adminProf ->
                cloudSyncRepository.pushSalaryProfile(CloudAuthCrypto.ADMIN_CODE, adminProf)
            }
            employees.forEach { emp ->
                if (CloudAuthCrypto.isValidEmployeeCodeFormat(emp.code)) {
                    val profToPush = explicitProfileByEmpId[emp.id]
                        ?: if (emp.baseSalary > 0.0) AttendanceRepository.resolveProfileForEmployee(emp, allProfiles) else null
                    if (profToPush != null) {
                        cloudSyncRepository.pushSalaryProfile(emp.code, profToPush)
                    }
                }
            }
            repository.getAllSalaryItemsList().forEach { item ->
                val scopeCode = if (item.employeeId == 0L) {
                    CloudAuthCrypto.ALL_SCOPE_CODE
                } else {
                    empById[item.employeeId]?.code?.let { CloudAuthCrypto.normalizeEmployeeCode(it) }
                }
                if (!scopeCode.isNullOrBlank()) {
                    val syncedItem = repository.upsertSalaryItemWithCloudId(item, scopeCode)
                    cloudSyncRepository.pushSalaryItem(scopeCode, syncedItem, syncedItem.cloudId)
                }
            }
            repository.getAllSnapshotsList().forEach { snap ->
                val code = if (snap.employeeId == 0L) CloudAuthCrypto.ADMIN_CODE else empById[snap.employeeId]?.code
                if (!code.isNullOrBlank()) {
                    cloudSyncRepository.pushSalarySnapshot(code, snap)
                }
            }
            val adminName = currentAdminDisplayName()
            repository.getAllLeaveBalancesList().forEach { bal ->
                cloudSyncRepository.pushLeaveBalance(bal, adminName)
            }
            repository.getAllLeaveAdjustmentsList().forEach { adj ->
                cloudSyncRepository.pushLeaveAdjustment(adj)
            }

            preferencesRepository.setLastCloudSyncTime(System.currentTimeMillis())
            Result.success(pushedCount)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun pushSingleEmployeeMonthInBackground(employeeId: Long, month: String) {
        if (cloudRole.value != CloudAuthCrypto.ROLE_ADMIN) return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val emp = repository.getEmployeeById(employeeId) ?: return@launch
                val monthRecs = repository.getRecordsForEmployeeAndMonthList(employeeId, month)
                cloudSyncRepository.pushEmployeeMonthToCloud(emp, month, monthRecs)
                preferencesRepository.setLastCloudSyncTime(System.currentTimeMillis())
            } catch (_: Exception) {
            }
        }
    }

    private fun pushCompanyPolicyInBackground() {
        if (cloudRole.value != CloudAuthCrypto.ROLE_ADMIN) return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                lastLocalPolicyPushMs = System.currentTimeMillis()
                cloudSyncRepository.pushCompanyPolicy(
                    companyName = preferencesRepository.companyName.first(),
                    standardCheckInTime = preferencesRepository.standardCheckInTime.first(),
                    standardCheckOutTime = preferencesRepository.standardCheckOutTime.first(),
                    weeklyRestDays = preferencesRepository.weeklyRestDays.first(),
                    holidays = repository.getAllHolidaysList(),
                    symbols = repository.getAllSymbolsList(),
                    adminAnnouncement = preferencesRepository.adminAnnouncement.first(),
                    dismissedHolidayKeys = preferencesRepository.dismissedHolidayKeys.first().toList(),
                    lastHolidaySyncMs = preferencesRepository.lastHolidaySyncMs.first()
                )
            } catch (_: Exception) {
            }
        }
    }

    fun resetEmployeeCloudPassword(
        employeeCode: String,
        newTempPassword: String?,
        onResult: (Result<Unit>) -> Unit
    ) {
        if (cloudRole.value != CloudAuthCrypto.ROLE_ADMIN) {
            onResult(Result.failure(IllegalStateException("متاح للأدمن فقط")))
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            // Ensure employee exists on cloud first
            repository.getAllEmployeesList()
                .find { CloudAuthCrypto.normalizeEmployeeCode(it.code) == CloudAuthCrypto.normalizeEmployeeCode(employeeCode) }
                ?.let { cloudSyncRepository.pushEmployeeToCloud(it) }
            val res = cloudSyncRepository.resetEmployeePassword(employeeCode, newTempPassword)
            withContext(Dispatchers.Main) { onResult(res) }
        }
    }

    fun unbindEmployeeCloudDevice(
        employeeCode: String,
        onResult: (Result<Unit>) -> Unit = {}
    ) {
        if (cloudRole.value != CloudAuthCrypto.ROLE_ADMIN) {
            onResult(Result.failure(IllegalStateException("متاح للأدمن فقط")))
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val res = cloudSyncRepository.unbindEmployeeDevice(employeeCode)
            withContext(Dispatchers.Main) { onResult(res) }
        }
    }

    fun toggleEmployeeActiveStatus(
        employee: Employee,
        active: Boolean,
        onResult: (Result<Unit>) -> Unit = {}
    ) {
        if (cloudRole.value != CloudAuthCrypto.ROLE_ADMIN) {
            onResult(Result.failure(IllegalStateException("متاح للأدمن فقط")))
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val updated = employee.copy(isActive = active)
            repository.updateEmployee(updated)
            val res = cloudSyncRepository.pushEmployeeToCloud(updated)
            scheduleAutoBackupOnChange()
            withContext(Dispatchers.Main) { onResult(res) }
        }
    }

    private suspend fun unlockEmployeeSalaryProfileIfLocked(employee: Employee) {
        val currentProfile = repository.getAllSalaryProfilesList().find { it.employeeId == employee.id }
        if (currentProfile != null && currentProfile.settingsLocked) {
            val code = CloudAuthCrypto.salaryScopeCodeForEmployee(employee.code)
            val unlocked = currentProfile.copy(
                settingsLocked = false,
                updatedAt = System.currentTimeMillis()
            )
            repository.saveSalaryProfile(unlocked, _selectedMonth.value)
            if (cloudSyncRepository.currentFirebaseUser() != null) {
                repository.markLocalSalaryPush(code)
                cloudSyncRepository.pushSalaryProfile(code, unlocked)
            }
        }
    }

    fun setEmployeeSalaryEditPermission(
        employee: Employee,
        allowed: Boolean,
        onResult: (Result<Unit>) -> Unit = {}
    ) {
        if (cloudRole.value != CloudAuthCrypto.ROLE_ADMIN) {
            onResult(Result.failure(IllegalStateException("متاح للأدمن فقط")))
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val res = cloudSyncRepository.setEmployeeSalaryEditAllowed(employee, allowed)
            if (res.isSuccess && allowed) {
                runCatching { unlockEmployeeSalaryProfileIfLocked(employee) }
            }
            withContext(Dispatchers.Main) { onResult(res) }
        }
    }

    fun setAllEmployeesSalaryEditPermission(
        allowed: Boolean,
        onResult: (Result<Int>) -> Unit = {}
    ) {
        if (cloudRole.value != CloudAuthCrypto.ROLE_ADMIN) {
            onResult(Result.failure(IllegalStateException("متاح للأدمن فقط")))
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                var updated = 0
                repository.getAllEmployeesList().forEach { emp ->
                    if (CloudAuthCrypto.isValidEmployeeCodeFormat(emp.code)) {
                        val r = cloudSyncRepository.setEmployeeSalaryEditAllowed(emp, allowed)
                        if (r.isSuccess) {
                            updated++
                            if (allowed) {
                                runCatching { unlockEmployeeSalaryProfileIfLocked(emp) }
                            }
                        }
                    }
                }
                withContext(Dispatchers.Main) { onResult(Result.success(updated)) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                withContext(Dispatchers.Main) { onResult(Result.failure(e)) }
            }
        }
    }

    fun publishAdminAnnouncement(
        announcement: String,
        onResult: (Result<Unit>) -> Unit = {}
    ) {
        if (cloudRole.value != CloudAuthCrypto.ROLE_ADMIN) {
            onResult(Result.failure(IllegalStateException("متاح للأدمن فقط")))
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val clean = announcement.trim().take(500)
            preferencesRepository.setAdminAnnouncement(clean)
            val res = cloudSyncRepository.pushCompanyPolicy(
                companyName = preferencesRepository.companyName.first(),
                standardCheckInTime = preferencesRepository.standardCheckInTime.first(),
                standardCheckOutTime = preferencesRepository.standardCheckOutTime.first(),
                weeklyRestDays = preferencesRepository.weeklyRestDays.first(),
                holidays = repository.getAllHolidaysList(),
                symbols = repository.getAllSymbolsList(),
                adminAnnouncement = clean,
                dismissedHolidayKeys = preferencesRepository.dismissedHolidayKeys.first().toList(),
                lastHolidaySyncMs = preferencesRepository.lastHolidaySyncMs.first()
            )
            withContext(Dispatchers.Main) { onResult(res) }
        }
    }

    fun submitDayCommentToAdmin(date: String, commentText: String, onResult: (Result<Unit>) -> Unit) {
        val emp = _selectedEmployee.value
        val code = emp?.code ?: cloudBoundCode.value
        val name = emp?.name ?: code
        viewModelScope.launch(Dispatchers.IO) {
            val res = cloudSyncRepository.submitDayComment(
                employeeCode = code,
                employeeName = name,
                date = date,
                commentText = commentText
            )
            withContext(Dispatchers.Main) { onResult(res) }
        }
    }

    fun deletePendingComment(commentId: String, onResult: (Result<Unit>) -> Unit = {}) {
        viewModelScope.launch(Dispatchers.IO) {
            val res = cloudSyncRepository.deletePendingComment(commentId)
            withContext(Dispatchers.Main) { onResult(res) }
        }
    }

    fun replyToEmployeeComment(
        commentId: String,
        replyText: String,
        status: String = "RESOLVED",
        onResult: (Result<Unit>) -> Unit = {}
    ) {
        if (cloudRole.value != CloudAuthCrypto.ROLE_ADMIN) {
            onResult(Result.failure(IllegalStateException("متاح للأدمن فقط")))
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val res = cloudSyncRepository.replyToComment(commentId, replyText, status)
            withContext(Dispatchers.Main) { onResult(res) }
        }
    }

    fun deleteEmployeeCommentAsAdmin(
        commentId: String,
        onResult: (Result<Unit>) -> Unit = {}
    ) {
        if (cloudRole.value != CloudAuthCrypto.ROLE_ADMIN) {
            onResult(Result.failure(IllegalStateException("متاح للأدمن فقط")))
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val res = cloudSyncRepository.deleteCommentAsAdmin(commentId)
            withContext(Dispatchers.Main) { onResult(res) }
        }
    }

    // ==================== LEAVE MANAGEMENT SYSTEM ====================

    private fun currentAdminDisplayName(): String {
        val user = cloudSyncRepository.currentFirebaseUser()
        val raw = user?.displayName?.takeIf { it.isNotBlank() }
            ?: user?.email?.substringBefore("@")?.takeIf { it.isNotBlank() }
            ?: "المسؤول (${CloudAuthCrypto.ADMIN_CODE})"
        return raw.take(100)
    }

    private fun combinedLocalLeavesSnapshot(): List<LocalLeaveRecordEntity> {
        val restDays = weeklyRestDays.value
        val holidays = allHolidays.value
        val cloudMap = _leaveRequests.value.associate { it.id to it.toLocalLeaveRecord(restDays, holidays) }
        val localMap = allLocalLeaveRecords.value.associateBy { it.id }
        return (localMap + cloudMap).values.toList()
    }

    /**
     * Employee submits a leave request WITHOUT selecting leaveType (type stays UNASSIGNED until Admin reviews).
     */
    fun submitEmployeeLeaveRequest(
        startDate: String,
        endDate: String,
        notes: String = "",
        attachmentImageBase64: String = "",
        onResult: (Result<Unit>) -> Unit
    ) {
        val emp = _selectedEmployee.value
        val code = LeaveCalculator.normalizeCode(emp?.code ?: cloudBoundCode.value)
        val name = emp?.name ?: code
        val safeEnd = endDate.ifBlank { startDate }

        viewModelScope.launch(Dispatchers.IO) {
            val restDays = weeklyRestDays.value
            val holidays = allHolidays.value
            val validation = LeaveCalculator.validateLeaveAction(
                employeeCode = code,
                employeeName = name,
                startDate = startDate,
                endDate = safeEnd,
                assignedLeaveType = LeaveCalculator.TYPE_UNASSIGNED,
                existingLeaves = combinedLocalLeavesSnapshot(),
                balances = repository.getAllLeaveBalancesList(),
                adjustments = repository.getAllLeaveAdjustmentsList(),
                attendanceRecords = repository.getAllAttendanceList().filter { emp != null && it.employeeId == emp.id },
                symbols = allSymbols.value,
                weeklyRestDays = restDays,
                holidays = holidays
            )
            if (!validation.valid) {
                val msg = if (appLanguage.value == "en") validation.errorMessageEn else validation.errorMessageAr
                withContext(Dispatchers.Main) { onResult(Result.failure(IllegalArgumentException(msg))) }
                return@launch
            }

            val res = cloudSyncRepository.submitLeaveRequest(
                employeeCode = code,
                employeeName = name,
                startDate = startDate,
                endDate = safeEnd,
                notes = notes,
                attachmentImageBase64 = attachmentImageBase64,
                weeklyRestDays = restDays,
                holidays = holidays
            )
            res.fold(
                onSuccess = { docId ->
                    repository.upsertLocalLeaveRecord(
                        LocalLeaveRecordEntity(
                            id = docId,
                            employeeCode = code,
                            employeeName = name,
                            employeeUid = cloudSyncRepository.currentFirebaseUser()?.uid.orEmpty(),
                            leaveType = LeaveCalculator.TYPE_UNASSIGNED,
                            startDate = startDate,
                            endDate = safeEnd,
                            daysCount = validation.daysCount,
                            deductedDays = validation.deductibleDaysCount,
                            weekendDaysCount = validation.weekendDaysCount,
                            officialHolidayDaysCount = validation.officialHolidayDaysCount,
                            reason = notes.trim().take(500),
                            attachmentImageBase64 = attachmentImageBase64.trim().take(400_000),
                            status = LeaveCalculator.STATUS_PENDING,
                            createdByRole = "EMPLOYEE",
                            createdAtMs = System.currentTimeMillis(),
                            updatedAtMs = System.currentTimeMillis()
                        )
                    )
                    withContext(Dispatchers.Main) { onResult(Result.success(Unit)) }
                },
                onFailure = { err ->
                    withContext(Dispatchers.Main) { onResult(Result.failure(err)) }
                }
            )
        }
    }

    /**
     * Submits one or more leave requests grouped by contiguous dates selected on the Employee monthly calendar.
     */
    fun submitEmployeeSelectedDatesLeaveRequests(
        selectedDates: Set<String>,
        notes: String = "",
        attachmentImageBase64: String = "",
        onResult: (Result<Int>) -> Unit
    ) {
        val ranges = LeaveCalculator.groupConsecutiveDates(selectedDates)
        if (ranges.isEmpty()) {
            val msg = if (appLanguage.value == "en") "Please select at least one day from the calendar." else "يرجى تحديد يوم واحد على الأقل من التقويم."
            onResult(Result.failure(IllegalArgumentException(msg)))
            return
        }
        val emp = _selectedEmployee.value
        val code = LeaveCalculator.normalizeCode(emp?.code ?: cloudBoundCode.value)
        val name = emp?.name ?: code

        viewModelScope.launch(Dispatchers.IO) {
            val existingLeaves = combinedLocalLeavesSnapshot()
            val balances = repository.getAllLeaveBalancesList()
            val adjustments = repository.getAllLeaveAdjustmentsList()
            val empAtt = repository.getAllAttendanceList().filter { emp != null && it.employeeId == emp.id }
            val restDays = weeklyRestDays.value
            val holidays = allHolidays.value

            // Validate all ranges first before writing any
            for ((sDate, eDate) in ranges) {
                val validation = LeaveCalculator.validateLeaveAction(
                    employeeCode = code,
                    employeeName = name,
                    startDate = sDate,
                    endDate = eDate,
                    assignedLeaveType = LeaveCalculator.TYPE_UNASSIGNED,
                    existingLeaves = existingLeaves,
                    balances = balances,
                    adjustments = adjustments,
                    attendanceRecords = empAtt,
                    symbols = allSymbols.value,
                    weeklyRestDays = restDays,
                    holidays = holidays
                )
                if (!validation.valid) {
                    val msg = if (appLanguage.value == "en") validation.errorMessageEn else validation.errorMessageAr
                    withContext(Dispatchers.Main) { onResult(Result.failure(IllegalArgumentException(msg))) }
                    return@launch
                }
            }

            var submittedCount = 0
            for ((sDate, eDate) in ranges) {
                val breakdown = LeaveCalculator.computeLeaveDayBreakdown(sDate, eDate, restDays, holidays)
                val days = breakdown.totalDays.coerceAtLeast(1)
                val res = cloudSyncRepository.submitLeaveRequest(
                    employeeCode = code,
                    employeeName = name,
                    startDate = sDate,
                    endDate = eDate,
                    notes = notes,
                    attachmentImageBase64 = attachmentImageBase64,
                    weeklyRestDays = restDays,
                    holidays = holidays
                )
                val err = res.exceptionOrNull()
                if (err != null) {
                    withContext(Dispatchers.Main) { onResult(Result.failure(err)) }
                    return@launch
                }
                val docId = res.getOrNull().orEmpty()
                if (docId.isNotBlank()) {
                    repository.upsertLocalLeaveRecord(
                        LocalLeaveRecordEntity(
                            id = docId,
                            employeeCode = code,
                            employeeName = name,
                            employeeUid = cloudSyncRepository.currentFirebaseUser()?.uid.orEmpty(),
                            leaveType = LeaveCalculator.TYPE_UNASSIGNED,
                            startDate = sDate,
                            endDate = eDate,
                            daysCount = days,
                            deductedDays = breakdown.workingDeductibleDays,
                            weekendDaysCount = breakdown.weekendDays,
                            officialHolidayDaysCount = breakdown.officialHolidayDays,
                            reason = notes.trim().take(500),
                            attachmentImageBase64 = attachmentImageBase64.trim().take(400_000),
                            status = LeaveCalculator.STATUS_PENDING,
                            createdByRole = "EMPLOYEE",
                            createdAtMs = System.currentTimeMillis(),
                            updatedAtMs = System.currentTimeMillis()
                        )
                    )
                    submittedCount++
                }
            }
            withContext(Dispatchers.Main) { onResult(Result.success(submittedCount)) }
        }
    }

    /**
     * Backward-compatible overload for callers expecting (leaveType, startDate, endDate, reason).
     */
    fun submitLeaveRequest(
        @Suppress("UNUSED_PARAMETER") leaveType: String,
        startDate: String,
        endDate: String,
        reason: String,
        onResult: (Result<Unit>) -> Unit
    ) {
        submitEmployeeLeaveRequest(
            startDate = startDate,
            endDate = endDate,
            notes = reason,
            onResult = onResult
        )
    }

    /**
     * Admin approves a pending request (assigning V/C/S/FH/OTHER) OR edits an already-approved leave (updating type/dates).
     * Automatically freezes and archives an immutable SHINSHIN PDF & snapshot upon approval.
     */
    fun approveOrEditLeaveRequest(
        request: CloudLeaveRequest,
        assignedLeaveType: String,
        startDate: String = request.startDate,
        endDate: String = request.endDate,
        notes: String = request.reason,
        adminReply: String = request.adminReply,
        allowNegativeOverride: Boolean = false,
        replacingEmployeeName: String = request.replacingEmployeeName,
        directManagerName: String = request.directManagerName,
        directSupervisorName: String = request.directSupervisorName,
        returnToWorkDate: String = request.returnToWorkDate,
        autoArchiveForm: Boolean = true,
        onResult: (Result<Unit>) -> Unit = {}
    ) {
        val cleanAssigned = assignedLeaveType.trim()
        val safeType = if (cleanAssigned.isNotBlank() &&
            !cleanAssigned.equals(LeaveCalculator.TYPE_UNASSIGNED, ignoreCase = true) &&
            cleanAssigned.length <= 16
        ) {
            cleanAssigned
        } else {
            LeaveCalculator.resolveDefaultLeaveTypeCode(allSymbols.value)
        }
        val code = LeaveCalculator.normalizeCode(request.employeeCode)
        val cleanStart = LeaveCalculator.normalizeAsciiDigits(startDate.trim())
        val safeEnd = LeaveCalculator.normalizeAsciiDigits(endDate.trim().ifBlank { cleanStart })
        val cleanReturnInput = LeaveCalculator.normalizeAsciiDigits(returnToWorkDate.trim())
        val resolvedReturnDate = cleanReturnInput.takeIf { LeaveCalculator.isValidDate(it) }
            ?: ShinshinFormHelper.calculateReturnToWorkFromEndDate(safeEnd)

        viewModelScope.launch(Dispatchers.IO) {
            val activeRole = cloudRole.value.ifEmpty { preferencesRepository.cloudRole.first() }
            if (activeRole != CloudAuthCrypto.ROLE_ADMIN) {
                withContext(Dispatchers.Main) {
                    onResult(Result.failure(IllegalStateException("متاح للأدمن فقط")))
                }
                return@launch
            }
            val allEmployeesList = repository.getAllEmployeesList()
            val emp = allEmployeesList.find { LeaveCalculator.normalizeCode(it.code) == code }
            val empAttendance = if (emp != null) {
                repository.getAllAttendanceList().filter { it.employeeId == emp.id }
            } else emptyList()

            val restDays = weeklyRestDays.value
            val holidays = allHolidays.value

            val validation = LeaveCalculator.validateLeaveAction(
                employeeCode = code,
                employeeName = request.employeeName,
                startDate = cleanStart,
                endDate = safeEnd,
                assignedLeaveType = safeType,
                existingLeaves = combinedLocalLeavesSnapshot(),
                balances = repository.getAllLeaveBalancesList(),
                adjustments = repository.getAllLeaveAdjustmentsList(),
                attendanceRecords = empAttendance,
                symbols = allSymbols.value,
                excludeRequestId = request.id,
                allowExceptionOverride = allowNegativeOverride,
                weeklyRestDays = restDays,
                holidays = holidays
            )
            if (!validation.valid) {
                val msg = if (appLanguage.value == "en") validation.errorMessageEn else validation.errorMessageAr
                withContext(Dispatchers.Main) { onResult(Result.failure(IllegalArgumentException(msg))) }
                return@launch
            }

            val adminName = currentAdminDisplayName()
            val wasApproved = request.status == LeaveCalculator.STATUS_APPROVED
            val editEntry = if (wasApproved) {
                val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date())
                val prev = request.editHistory.takeIf { it.isNotBlank() }?.let { "$it | " }.orEmpty()
                "${prev}تعديل ($stamp - $adminName): ${request.leaveType} [${request.startDate}..${request.endDate}] -> $safeType [$cleanStart..$safeEnd]"
            } else null

            val res = cloudSyncRepository.respondToLeaveRequest(
                requestId = request.id,
                status = LeaveCalculator.STATUS_APPROVED,
                adminReply = adminReply,
                assignedLeaveType = safeType,
                reviewedByName = adminName,
                exceptionOverride = allowNegativeOverride,
                startDate = cleanStart,
                endDate = safeEnd,
                reason = notes,
                editHistoryAppend = editEntry,
                replacingEmployeeName = replacingEmployeeName,
                directManagerName = directManagerName,
                directSupervisorName = directSupervisorName,
                returnToWorkDate = resolvedReturnDate,
                weeklyRestDays = restDays,
                holidays = holidays
            )

            res.fold(
                onSuccess = {
                    val localSyncResult = runCatching {
                        val touchedMonths = mutableSetOf<String>()
                        // 1. If editing an already-approved leave, roll back previous attendance entries first
                        if (wasApproved && emp != null) {
                            touchedMonths.addAll(
                                repository.removeSyncedLeaveDatesFromAttendance(code, request.startDate, request.endDate)
                            )
                        }
                        // 2. Sync newly approved leave dates into attendance
                        val noteText = buildString {
                            append("إجازة معتمدة")
                            if (notes.isNotBlank()) append(": ${notes.trim()}")
                        }.take(240)
                        if (emp != null) {
                            touchedMonths.addAll(
                                repository.syncApprovedLeaveToAttendance(
                                    employeeCode = code,
                                    startDate = cleanStart,
                                    endDate = safeEnd,
                                    leaveType = safeType,
                                    note = noteText
                                )
                            )
                            touchedMonths.forEach { m -> pushSingleEmployeeMonthInBackground(emp.id, m) }
                        }
                        val updatedLocal = LocalLeaveRecordEntity(
                            id = request.id,
                            employeeCode = code,
                            employeeName = request.employeeName,
                            employeeUid = request.employeeUid,
                            leaveType = safeType,
                            startDate = cleanStart,
                            endDate = safeEnd,
                            daysCount = validation.daysCount,
                            deductedDays = validation.deductibleDaysCount,
                            weekendDaysCount = validation.weekendDaysCount,
                            officialHolidayDaysCount = validation.officialHolidayDaysCount,
                            reason = notes.trim().take(500),
                            attachmentImageBase64 = request.attachmentImageBase64,
                            status = LeaveCalculator.STATUS_APPROVED,
                            adminReply = adminReply.trim().take(500),
                            reviewedByUid = cloudSyncRepository.currentFirebaseUser()?.uid.orEmpty(),
                            reviewedByName = adminName,
                            reviewedAtMs = System.currentTimeMillis(),
                            exceptionOverride = allowNegativeOverride,
                            lastEditedByName = if (wasApproved) adminName else request.lastEditedByName,
                            lastEditedAtMs = if (wasApproved) System.currentTimeMillis() else request.lastEditedAtMs,
                            editHistory = editEntry ?: request.editHistory,
                            createdByRole = request.createdByRole.ifBlank { "EMPLOYEE" },
                            replacingEmployeeName = replacingEmployeeName.trim().take(100),
                            directManagerName = directManagerName.trim().take(100),
                            directSupervisorName = directSupervisorName.trim().take(100),
                            returnToWorkDate = resolvedReturnDate,
                            createdAtMs = request.createdAt?.toDate()?.time ?: System.currentTimeMillis(),
                            updatedAtMs = System.currentTimeMillis()
                        )
                        repository.upsertLocalLeaveRecord(updatedLocal)

                        if (autoArchiveForm) {
                            runCatching {
                                val reqCreatedMs = request.createdAt?.toDate()?.time ?: System.currentTimeMillis()
                                val reqDateStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(reqCreatedMs))
                                val freshLeaves = combinedLocalLeavesSnapshot()
                                    .filter { it.id != updatedLocal.id } + updatedLocal
                                val freshAtt = if (emp != null) repository.getAllAttendanceList().filter { it.employeeId == emp.id } else emptyList()
                                val snap = ShinshinFormHelper.buildSnapshot(
                                    employee = emp,
                                    employeeCodeFallback = code,
                                    employeeNameFallback = request.employeeName,
                                    leaveType = safeType,
                                    startDate = cleanStart,
                                    endDate = safeEnd,
                                    requestDate = reqDateStr,
                                    replacingEmployeeName = replacingEmployeeName,
                                    directManagerName = directManagerName,
                                    directSupervisorName = directSupervisorName,
                                    returnToWorkDateOverride = resolvedReturnDate,
                                    existingRequestId = request.id,
                                    isExistingApprovedRequest = true,
                                    allLeaves = freshLeaves,
                                    balances = repository.getAllLeaveBalancesList(),
                                    adjustments = repository.getAllLeaveAdjustmentsList(),
                                    attendanceRecords = freshAtt,
                                    symbols = allSymbols.value,
                                    createdByAdminName = adminName,
                                    weeklyRestDays = restDays,
                                    holidays = holidays
                                )
                                createAndSaveImmutableArchiveInternal(snap, request.id)
                            }
                        }

                        scheduleAutoBackupOnChange()
                    }
                    withContext(Dispatchers.Main) {
                        localSyncResult.fold(
                            onSuccess = { onResult(Result.success(Unit)) },
                            onFailure = { err -> onResult(Result.failure(err)) }
                        )
                    }
                },
                onFailure = { err ->
                    withContext(Dispatchers.Main) { onResult(Result.failure(err)) }
                }
            )
        }
    }

    /**
     * Admin cancels an already-approved leave (automatically restores balance & removes attendance leave + sick payroll deduction).
     */
    fun cancelApprovedLeaveRequest(
        request: CloudLeaveRequest,
        cancelReply: String = "تم إلغاء الإجازة المعتمدة",
        onResult: (Result<Unit>) -> Unit = {}
    ) {
        if (cloudRole.value != CloudAuthCrypto.ROLE_ADMIN) {
            onResult(Result.failure(IllegalStateException("متاح للأدمن فقط")))
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val code = LeaveCalculator.normalizeCode(request.employeeCode)
            val emp = repository.getAllEmployeesList().find { LeaveCalculator.normalizeCode(it.code) == code }
            val adminName = currentAdminDisplayName()
            val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date())
            val prevHistory = request.editHistory.takeIf { it.isNotBlank() }?.let { "$it | " }.orEmpty()
            val editAppend = "${prevHistory}إلغاء الاعتماد ($stamp - $adminName)"

            val res = cloudSyncRepository.respondToLeaveRequest(
                requestId = request.id,
                status = LeaveCalculator.STATUS_CANCELLED,
                adminReply = cancelReply.trim().ifBlank { "تم إلغاء الإجازة" },
                assignedLeaveType = request.leaveType,
                reviewedByName = adminName,
                exceptionOverride = false,
                editHistoryAppend = editAppend
            )
            res.fold(
                onSuccess = {
                    if (emp != null && request.status == LeaveCalculator.STATUS_APPROVED) {
                        val touchedMonths = repository.removeSyncedLeaveDatesFromAttendance(code, request.startDate, request.endDate)
                        touchedMonths.forEach { m -> pushSingleEmployeeMonthInBackground(emp.id, m) }
                    }
                    repository.upsertLocalLeaveRecord(
                        request.toLocalLeaveRecord().copy(
                            status = LeaveCalculator.STATUS_CANCELLED,
                            adminReply = cancelReply.trim().ifBlank { "تم إلغاء الإجازة" },
                            reviewedByName = adminName,
                            reviewedAtMs = System.currentTimeMillis(),
                            lastEditedByName = adminName,
                            lastEditedAtMs = System.currentTimeMillis(),
                            editHistory = editAppend,
                            updatedAtMs = System.currentTimeMillis()
                        )
                    )
                    scheduleAutoBackupOnChange()
                    withContext(Dispatchers.Main) { onResult(Result.success(Unit)) }
                },
                onFailure = { err ->
                    withContext(Dispatchers.Main) { onResult(Result.failure(err)) }
                }
            )
        }
    }

    /**
     * Backward-compatible approve/reject helper.
     */
    fun respondToLeaveRequest(
        request: CloudLeaveRequest,
        approve: Boolean,
        adminReply: String = "",
        assignedLeaveType: String = request.leaveType.takeIf {
            it.isNotBlank() && !it.equals(LeaveCalculator.TYPE_UNASSIGNED, ignoreCase = true)
        } ?: LeaveCalculator.resolveDefaultLeaveTypeCode(allSymbols.value),
        allowNegativeOverride: Boolean = false,
        onResult: (Result<Unit>) -> Unit = {}
    ) {
        if (approve) {
            approveOrEditLeaveRequest(
                request = request,
                assignedLeaveType = assignedLeaveType,
                adminReply = adminReply,
                allowNegativeOverride = allowNegativeOverride,
                onResult = onResult
            )
        } else {
            if (cloudRole.value != CloudAuthCrypto.ROLE_ADMIN) {
                onResult(Result.failure(IllegalStateException("متاح للأدمن فقط")))
                return
            }
            viewModelScope.launch(Dispatchers.IO) {
                val adminName = currentAdminDisplayName()
                val res = cloudSyncRepository.respondToLeaveRequest(
                    requestId = request.id,
                    status = LeaveCalculator.STATUS_REJECTED,
                    adminReply = adminReply,
                    assignedLeaveType = request.leaveType,
                    reviewedByName = adminName
                )
                if (res.isSuccess) {
                    repository.upsertLocalLeaveRecord(
                        request.toLocalLeaveRecord().copy(
                            status = LeaveCalculator.STATUS_REJECTED,
                            adminReply = adminReply,
                            reviewedByName = adminName,
                            reviewedAtMs = System.currentTimeMillis(),
                            updatedAtMs = System.currentTimeMillis()
                        )
                    )
                }
                withContext(Dispatchers.Main) { onResult(res) }
            }
        }
    }

    /**
     * Admin adds an approved leave directly for any employee.
     * Automatically freezes and archives an immutable SHINSHIN PDF & snapshot.
     */
    fun createDirectAdminLeave(
        employee: Employee,
        leaveType: String,
        startDate: String,
        endDate: String,
        notes: String = "",
        allowNegativeOverride: Boolean = false,
        replacingEmployeeName: String = "",
        directManagerName: String = "",
        directSupervisorName: String = "",
        returnToWorkDate: String = "",
        autoArchiveForm: Boolean = true,
        onResult: (Result<Unit>) -> Unit = {}
    ) {
        val code = LeaveCalculator.normalizeCode(employee.code)
        val cleanLeaveType = leaveType.trim()
        val safeType = if (cleanLeaveType.isNotBlank() &&
            !cleanLeaveType.equals(LeaveCalculator.TYPE_UNASSIGNED, ignoreCase = true) &&
            cleanLeaveType.length <= 16
        ) {
            cleanLeaveType
        } else {
            LeaveCalculator.resolveDefaultLeaveTypeCode(allSymbols.value)
        }
        val cleanStart = LeaveCalculator.normalizeAsciiDigits(startDate.trim())
        val safeEnd = LeaveCalculator.normalizeAsciiDigits(endDate.trim().ifBlank { cleanStart })
        val cleanReturnInput = LeaveCalculator.normalizeAsciiDigits(returnToWorkDate.trim())
        val resolvedReturnDate = cleanReturnInput.takeIf { LeaveCalculator.isValidDate(it) }
            ?: ShinshinFormHelper.calculateReturnToWorkFromEndDate(safeEnd)

        viewModelScope.launch(Dispatchers.IO) {
            val activeRole = cloudRole.value.ifEmpty { preferencesRepository.cloudRole.first() }
            if (activeRole != CloudAuthCrypto.ROLE_ADMIN) {
                withContext(Dispatchers.Main) {
                    onResult(Result.failure(IllegalStateException("متاح للأدمن فقط")))
                }
                return@launch
            }
            val restDays = weeklyRestDays.value
            val holidays = allHolidays.value
            val empAttendance = repository.getAllAttendanceList().filter { it.employeeId == employee.id }
            val validation = LeaveCalculator.validateLeaveAction(
                employeeCode = code,
                employeeName = employee.name,
                startDate = cleanStart,
                endDate = safeEnd,
                assignedLeaveType = safeType,
                existingLeaves = combinedLocalLeavesSnapshot(),
                balances = repository.getAllLeaveBalancesList(),
                adjustments = repository.getAllLeaveAdjustmentsList(),
                attendanceRecords = empAttendance,
                symbols = allSymbols.value,
                allowExceptionOverride = allowNegativeOverride,
                weeklyRestDays = restDays,
                holidays = holidays
            )
            if (!validation.valid) {
                val msg = if (appLanguage.value == "en") validation.errorMessageEn else validation.errorMessageAr
                withContext(Dispatchers.Main) { onResult(Result.failure(IllegalArgumentException(msg))) }
                return@launch
            }

            val adminName = currentAdminDisplayName()
            val res = cloudSyncRepository.createDirectAdminLeave(
                employeeCode = code,
                employeeName = employee.name,
                leaveType = safeType,
                startDate = cleanStart,
                endDate = safeEnd,
                notes = notes,
                adminName = adminName,
                exceptionOverride = allowNegativeOverride,
                replacingEmployeeName = replacingEmployeeName,
                directManagerName = directManagerName,
                directSupervisorName = directSupervisorName,
                returnToWorkDate = resolvedReturnDate,
                weeklyRestDays = restDays,
                holidays = holidays
            )
            res.fold(
                onSuccess = { docId ->
                    val localSyncResult = runCatching {
                        val noteText = buildString {
                            append("إجازة معتمدة")
                            if (notes.isNotBlank()) append(": ${notes.trim()}")
                        }.take(240)
                        val touchedMonths = repository.syncApprovedLeaveToAttendance(
                            employeeCode = code,
                            startDate = cleanStart,
                            endDate = safeEnd,
                            leaveType = safeType,
                            note = noteText
                        )
                        touchedMonths.forEach { m -> pushSingleEmployeeMonthInBackground(employee.id, m) }
                        val localRec = LocalLeaveRecordEntity(
                            id = docId,
                            employeeCode = code,
                            employeeName = employee.name,
                            leaveType = safeType,
                            startDate = cleanStart,
                            endDate = safeEnd,
                            daysCount = validation.daysCount,
                            deductedDays = validation.deductibleDaysCount,
                            weekendDaysCount = validation.weekendDaysCount,
                            officialHolidayDaysCount = validation.officialHolidayDaysCount,
                            reason = notes.trim().take(500),
                            status = LeaveCalculator.STATUS_APPROVED,
                            adminReply = "إضافة مباشرة بواسطة المسؤول",
                            reviewedByUid = cloudSyncRepository.currentFirebaseUser()?.uid.orEmpty(),
                            reviewedByName = adminName,
                            reviewedAtMs = System.currentTimeMillis(),
                            exceptionOverride = allowNegativeOverride,
                            createdByRole = "ADMIN",
                            replacingEmployeeName = replacingEmployeeName.trim().take(100),
                            directManagerName = directManagerName.trim().take(100),
                            directSupervisorName = directSupervisorName.trim().take(100),
                            returnToWorkDate = resolvedReturnDate,
                            createdAtMs = System.currentTimeMillis(),
                            updatedAtMs = System.currentTimeMillis()
                        )
                        repository.upsertLocalLeaveRecord(localRec)

                        if (autoArchiveForm) {
                            runCatching {
                                val freshLeaves = combinedLocalLeavesSnapshot()
                                    .filter { it.id != localRec.id } + localRec
                                val freshAtt = repository.getAllAttendanceList().filter { it.employeeId == employee.id }
                                val snap = ShinshinFormHelper.buildSnapshot(
                                    employee = employee,
                                    employeeCodeFallback = code,
                                    employeeNameFallback = employee.name,
                                    leaveType = safeType,
                                    startDate = cleanStart,
                                    endDate = safeEnd,
                                    requestDate = todayDate,
                                    replacingEmployeeName = replacingEmployeeName,
                                    directManagerName = directManagerName,
                                    directSupervisorName = directSupervisorName,
                                    returnToWorkDateOverride = resolvedReturnDate,
                                    existingRequestId = docId,
                                    isExistingApprovedRequest = true,
                                    allLeaves = freshLeaves,
                                    balances = repository.getAllLeaveBalancesList(),
                                    adjustments = repository.getAllLeaveAdjustmentsList(),
                                    attendanceRecords = freshAtt,
                                    symbols = allSymbols.value,
                                    createdByAdminName = adminName,
                                    weeklyRestDays = restDays,
                                    holidays = holidays
                                )
                                createAndSaveImmutableArchiveInternal(snap, docId)
                            }
                        }

                        scheduleAutoBackupOnChange()
                    }
                    withContext(Dispatchers.Main) {
                        localSyncResult.fold(
                            onSuccess = { onResult(Result.success(Unit)) },
                            onFailure = { err -> onResult(Result.failure(err)) }
                        )
                    }
                },
                onFailure = { err ->
                    withContext(Dispatchers.Main) { onResult(Result.failure(err)) }
                }
            )
        }
    }

    // ==================== SHINSHIN FORM PREVIEW, ARCHIVE & CALIBRATION ====================

    fun buildShinshinSnapshotForRequest(
        request: CloudLeaveRequest,
        overrideLeaveType: String? = null,
        overrideStartDate: String? = null,
        overrideEndDate: String? = null,
        overrideReplacingName: String? = null,
        overrideDirectManagerName: String? = null,
        overrideDirectSupervisorName: String? = null,
        overrideReturnDate: String? = null
    ): ShinshinFormSnapshot {
        val code = LeaveCalculator.normalizeCode(request.employeeCode)
        val emp = allEmployees.value.find { LeaveCalculator.normalizeCode(it.code) == code }
        return ShinshinFormHelper.buildSnapshotFromRequest(
            request = request,
            employee = emp,
            overrideLeaveType = overrideLeaveType,
            overrideStartDate = overrideStartDate,
            overrideEndDate = overrideEndDate,
            overrideReplacingName = overrideReplacingName,
            overrideDirectManagerName = overrideDirectManagerName,
            overrideDirectSupervisorName = overrideDirectSupervisorName,
            overrideReturnDate = overrideReturnDate,
            fallbackTodayDate = todayDate,
            allLeaves = combinedLocalLeavesSnapshot(),
            balances = allLeaveBalances.value,
            adjustments = allLeaveAdjustments.value,
            attendanceRecords = allAttendanceRecords.value,
            symbols = allSymbols.value,
            createdByAdminName = currentAdminDisplayName(),
            weeklyRestDays = weeklyRestDays.value,
            holidays = allHolidays.value
        )
    }

    fun buildShinshinSnapshotDirect(
        employee: Employee?,
        employeeCodeFallback: String,
        employeeNameFallback: String,
        leaveType: String,
        startDate: String,
        endDate: String,
        replacingEmployeeName: String = "",
        directManagerName: String = "",
        directSupervisorName: String = "",
        returnToWorkDateOverride: String = ""
    ): ShinshinFormSnapshot {
        return ShinshinFormHelper.buildSnapshot(
            employee = employee,
            employeeCodeFallback = employeeCodeFallback,
            employeeNameFallback = employeeNameFallback,
            leaveType = leaveType,
            startDate = startDate,
            endDate = endDate,
            requestDate = todayDate,
            replacingEmployeeName = replacingEmployeeName,
            directManagerName = directManagerName,
            directSupervisorName = directSupervisorName,
            returnToWorkDateOverride = returnToWorkDateOverride,
            existingRequestId = null,
            isExistingApprovedRequest = false,
            allLeaves = combinedLocalLeavesSnapshot(),
            balances = allLeaveBalances.value,
            adjustments = allLeaveAdjustments.value,
            attendanceRecords = allAttendanceRecords.value,
            symbols = allSymbols.value,
            createdByAdminName = currentAdminDisplayName(),
            weeklyRestDays = weeklyRestDays.value,
            holidays = allHolidays.value
        )
    }

    private suspend fun createAndSaveImmutableArchiveInternal(
        snapshot: ShinshinFormSnapshot,
        leaveRequestId: String = ""
    ): LeaveFormArchiveEntity {
        val archiveId = "arch_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        val safeCode = snapshot.employeeCode.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        val archiveDir = File(getApplication<Application>().filesDir, "leave_forms").apply { mkdirs() }
        val pdfFile = File(archiveDir, "shinshin_${safeCode}_${snapshot.startDate}_${archiveId.takeLast(6)}.pdf")
        val calibration = shinshinCalibration.value
        val pdfResult = ShinshinFormRenderer.generatePdfFile(
            context = getApplication(),
            snapshot = snapshot,
            calibration = calibration,
            outputFile = pdfFile,
            symbols = allSymbols.value
        )
        val savedPath = pdfResult.getOrNull()?.absolutePath.orEmpty()
        val entity = LeaveFormArchiveEntity(
            id = archiveId,
            leaveRequestId = leaveRequestId.ifBlank { snapshot.requestId },
            employeeCode = snapshot.employeeCode,
            employeeName = snapshot.employeeName,
            leaveType = snapshot.leaveType,
            startDate = snapshot.startDate,
            endDate = snapshot.endDate,
            daysCount = snapshot.daysCount,
            returnToWorkDate = snapshot.returnToWorkDate,
            snapshotJson = snapshot.toJson(),
            pdfFilePath = savedPath,
            createdByName = snapshot.createdByAdminName.ifBlank { currentAdminDisplayName() },
            createdAtMs = System.currentTimeMillis()
        )
        repository.saveLeaveFormArchive(entity)
        return entity
    }

    fun archiveShinshinForm(
        snapshot: ShinshinFormSnapshot,
        leaveRequestId: String = "",
        onResult: (Result<LeaveFormArchiveEntity>) -> Unit = {}
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val res = runCatching {
                val entity = createAndSaveImmutableArchiveInternal(snapshot, leaveRequestId)
                scheduleAutoBackupOnChange()
                entity
            }
            withContext(Dispatchers.Main) { onResult(res) }
        }
    }

    fun deleteLeaveFormArchive(
        archive: LeaveFormArchiveEntity,
        onResult: (Result<Unit>) -> Unit = {}
    ) {
        if (cloudRole.value != CloudAuthCrypto.ROLE_ADMIN) {
            onResult(Result.failure(IllegalStateException("متاح للأدمن فقط")))
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val res = runCatching {
                if (archive.pdfFilePath.isNotBlank()) {
                    runCatching { File(archive.pdfFilePath).delete() }
                }
                repository.deleteLeaveFormArchive(archive.id)
                scheduleAutoBackupOnChange()
            }
            withContext(Dispatchers.Main) { onResult(res) }
        }
    }

    fun saveShinshinCalibration(
        calibration: ShinshinFormCalibration,
        onResult: (Result<Unit>) -> Unit = {}
    ) {
        if (cloudRole.value != CloudAuthCrypto.ROLE_ADMIN) {
            onResult(Result.failure(IllegalStateException("متاح للأدمن فقط")))
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val res = runCatching {
                preferencesRepository.setShinshinCalibrationJson(calibration.toJson())
            }
            withContext(Dispatchers.Main) { onResult(res) }
        }
    }

    fun resetShinshinCalibration(onResult: (Result<Unit>) -> Unit = {}) {
        if (cloudRole.value != CloudAuthCrypto.ROLE_ADMIN) {
            onResult(Result.failure(IllegalStateException("متاح للأدمن فقط")))
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val res = runCatching {
                preferencesRepository.setShinshinCalibrationJson("")
            }
            withContext(Dispatchers.Main) { onResult(res) }
        }
    }

    fun deleteLeaveRequest(requestId: String, onResult: (Result<Unit>) -> Unit = {}) {
        viewModelScope.launch(Dispatchers.IO) {
            val existingLocal = _leaveRequests.value.find { it.id == requestId }?.toLocalLeaveRecord()
                ?: repository.getLocalLeaveRecordById(requestId)
            val res = cloudSyncRepository.deleteLeaveRequest(requestId)
            if (res.isSuccess) {
                repository.deleteLocalLeaveRecord(requestId)
                if (existingLocal != null && existingLocal.status == LeaveCalculator.STATUS_APPROVED && cloudRole.value == CloudAuthCrypto.ROLE_ADMIN) {
                    val code = LeaveCalculator.normalizeCode(existingLocal.employeeCode)
                    val emp = repository.getAllEmployeesList().find { LeaveCalculator.normalizeCode(it.code) == code }
                    if (emp != null) {
                        val touched = repository.removeSyncedLeaveDatesFromAttendance(code, existingLocal.startDate, existingLocal.endDate)
                        touched.forEach { m -> pushSingleEmployeeMonthInBackground(emp.id, m) }
                    }
                }
                scheduleAutoBackupOnChange()
            }
            withContext(Dispatchers.Main) { onResult(res) }
        }
    }

    fun saveEmployeeLeaveQuotas(
        employeeCode: String,
        year: Int,
        annualQuota: Double,
        casualQuota: Double,
        onResult: (Result<Unit>) -> Unit = {}
    ) {
        if (cloudRole.value != CloudAuthCrypto.ROLE_ADMIN) {
            onResult(Result.failure(IllegalStateException("متاح للأدمن فقط")))
            return
        }
        val code = LeaveCalculator.normalizeCode(employeeCode)
        val adminName = currentAdminDisplayName()
        val entity = LeaveBalanceEntity(
            balanceKey = LeaveBalanceEntity.keyFor(code, year),
            employeeCode = code,
            year = year,
            annualQuota = annualQuota.coerceIn(0.0, 365.0),
            casualQuota = casualQuota.coerceIn(0.0, 365.0),
            updatedByName = adminName,
            updatedAt = System.currentTimeMillis()
        )
        viewModelScope.launch(Dispatchers.IO) {
            repository.saveLeaveBalance(entity)
            val res = cloudSyncRepository.pushLeaveBalance(entity, adminName)
            scheduleAutoBackupOnChange()
            withContext(Dispatchers.Main) { onResult(res) }
        }
    }

    fun addManualLeaveAdjustment(
        employeeCode: String,
        year: Int,
        leaveType: String, // "V" or "C"
        deltaDays: Double,
        reason: String,
        adjustmentDate: String = todayDate,
        onResult: (Result<Unit>) -> Unit = {}
    ) {
        if (cloudRole.value != CloudAuthCrypto.ROLE_ADMIN) {
            onResult(Result.failure(IllegalStateException("متاح للأدمن فقط")))
            return
        }
        val code = LeaveCalculator.normalizeCode(employeeCode)
        if (deltaDays == 0.0) {
            onResult(Result.failure(IllegalArgumentException("يرجى إدخال عدد أيام صحيح غير صفري")))
            return
        }
        val cleanReason = reason.trim()
        if (cleanReason.isEmpty()) {
            onResult(Result.failure(IllegalArgumentException("يرجى كتابة سبب التعديل أو التسوية")))
            return
        }
        val safeDate = if (LeaveCalculator.isValidDate(adjustmentDate)) adjustmentDate else todayDate
        val adminName = currentAdminDisplayName()
        val adjId = "${code}_${year}_${UUID.randomUUID().toString().take(8)}"
        val cleanAdjType = leaveType.trim().takeIf { it.isNotBlank() && it.length <= 16 }
            ?: LeaveCalculator.resolveDefaultLeaveTypeCode(allSymbols.value)
        val entity = LeaveAdjustmentEntity(
            id = adjId,
            employeeCode = code,
            year = year,
            leaveType = cleanAdjType,
            deltaDays = deltaDays,
            reason = cleanReason.take(300),
            adjustmentDate = safeDate,
            adminName = adminName,
            createdAt = System.currentTimeMillis()
        )
        viewModelScope.launch(Dispatchers.IO) {
            repository.addLeaveAdjustment(entity)
            val res = cloudSyncRepository.pushLeaveAdjustment(entity)
            scheduleAutoBackupOnChange()
            withContext(Dispatchers.Main) { onResult(res) }
        }
    }

    fun deleteLeaveAdjustment(adjustmentId: String, onResult: (Result<Unit>) -> Unit = {}) {
        if (cloudRole.value != CloudAuthCrypto.ROLE_ADMIN) {
            onResult(Result.failure(IllegalStateException("متاح للأدمن فقط")))
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            repository.deleteLeaveAdjustment(adjustmentId)
            val res = cloudSyncRepository.deleteLeaveAdjustmentFromCloud(adjustmentId)
            scheduleAutoBackupOnChange()
            withContext(Dispatchers.Main) { onResult(res) }
        }
    }

    fun exportLeaveReportCsv(summary: LeaveReportSummary, onResult: (File?) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            val file = ExcelExportHelper.exportLeaveReportToCsv(
                context = getApplication(),
                companyName = companyName.value.ifBlank { "Attendance Pro" },
                summary = summary
            )
            withContext(Dispatchers.Main) { onResult(file) }
        }
    }

    fun exportLeaveReportPdf(summary: LeaveReportSummary, onResult: (File?) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            val file = PdfExportHelper.exportLeaveReportPdf(
                context = getApplication(),
                companyName = companyName.value.ifBlank { "Attendance Pro" },
                summary = summary
            )
            withContext(Dispatchers.Main) { onResult(file) }
        }
    }

    fun changeOwnEmployeePassword(newPassword: String, onResult: (Result<Unit>) -> Unit) {
        val code = cloudBoundCode.value
        if (code.isBlank() || cloudRole.value != CloudAuthCrypto.ROLE_EMPLOYEE) {
            onResult(Result.failure(IllegalStateException("غير مسجل كموظف")))
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val res = cloudSyncRepository.changeOwnPassword(code, newPassword)
            withContext(Dispatchers.Main) { onResult(res) }
        }
    }

    fun focusEmployeeAndDate(employeeCode: String, date: String, openDialog: Boolean = false) {
        val normalized = CloudAuthCrypto.normalizeEmployeeCode(employeeCode)
        val match = allEmployees.value.find {
            CloudAuthCrypto.normalizeEmployeeCode(it.code) == normalized
        }
        if (match != null) {
            setSelectedEmployee(match)
        }
        if (date.length >= 7) {
            _selectedMonth.value = date.take(7)
            _selectedDate.value = date
            if (openDialog) {
                _pendingOpenCommentDate.value = date
            }
        }
    }

    fun consumePendingOpenCommentDate() {
        _pendingOpenCommentDate.value = null
    }

    fun setAppLocked(locked: Boolean) {
        _isAppLocked.value = locked
    }

    fun setSelectedMonth(month: String) {
        _selectedMonth.value = month
    }

    fun setSelectedEmployee(employee: Employee?) {
        _selectedEmployee.value = employee
        if (employee != null) {
            _salarySettingsTargetId.value = employee.id
        }
    }

    fun setSalarySettingsTarget(employeeId: Long) {
        _salarySettingsTargetId.value = employeeId
        if (employeeId > 0L) {
            allEmployees.value.find { it.id == employeeId }?.let { emp ->
                _selectedEmployee.value = emp
            }
        }
    }

    fun selectDashboardPayrollTarget(targetId: Long) {
        _dashboardPayrollTargetId.value = targetId
        _salarySettingsTargetId.value = targetId
        if (targetId > 0L) {
            allEmployees.value.find { it.id == targetId }?.let { emp ->
                _selectedEmployee.value = emp
            }
        }
    }

    fun setAppLanguage(lang: String) {
        viewModelScope.launch(Dispatchers.IO) {
            preferencesRepository.setAppLanguage(lang)
        }
    }

    fun setThemeMode(mode: String) {
        viewModelScope.launch(Dispatchers.IO) {
            preferencesRepository.setThemeMode(mode)
        }
    }

    fun setUseDynamicColor(enabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            preferencesRepository.setUseDynamicColor(enabled)
        }
    }

    fun setThemePreset(preset: String) {
        viewModelScope.launch(Dispatchers.IO) {
            preferencesRepository.setThemePreset(preset)
        }
    }

    fun setAppIconPreset(preset: String) {
        viewModelScope.launch(Dispatchers.IO) {
            preferencesRepository.setAppIconPreset(preset)
        }
    }

    fun setAutoLockSeconds(seconds: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            preferencesRepository.setAutoLockSeconds(seconds)
        }
    }

    fun setScreenshotBlocked(blocked: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            preferencesRepository.setScreenshotBlocked(blocked)
        }
    }

    fun setPinLockoutUntil(epochMs: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            preferencesRepository.setPinLockoutUntil(epochMs)
        }
    }

    // Auto-Backup Controls
    fun updateAutoBackupConfig(enabled: Boolean, frequency: String? = null) {
        viewModelScope.launch(Dispatchers.IO) {
            val targetFreq = frequency ?: autoBackupFrequency.value
            preferencesRepository.setAutoBackupEnabled(enabled)
            if (frequency != null) {
                preferencesRepository.setAutoBackupFrequency(targetFreq)
            }
            AutoBackupScheduler.syncSchedule(getApplication(), enabled, targetFreq)
            if (enabled) {
                checkAndRunDueAutoBackup()
            }
        }
    }

    fun refreshSavedBackups() {
        viewModelScope.launch(Dispatchers.IO) {
            _savedBackups.value = BackupRestoreHelper.listBackups(getApplication())
        }
    }

    fun runAutoBackupNow(onResult: (File?) -> Unit = {}) {
        viewModelScope.launch(Dispatchers.IO) {
            val maxKeep = preferencesRepository.autoBackupMaxKeep.first()
            val file = BackupRestoreHelper.createBackup(
                context = getApplication(),
                repository = repository,
                isAuto = true,
                maxAutoKeep = maxKeep
            )
            if (file != null) {
                preferencesRepository.setLastAutoBackupTime(System.currentTimeMillis())
                _savedBackups.value = BackupRestoreHelper.listBackups(getApplication())
            }
            withContext(Dispatchers.Main) { onResult(file) }
        }
    }

    private suspend fun checkAndRunDueAutoBackup() {
        val enabled = preferencesRepository.autoBackupEnabled.first()
        if (!enabled) return
        val freq = preferencesRepository.autoBackupFrequency.first()
        val last = preferencesRepository.lastAutoBackupTime.first()
        val hasAnyData = repository.getAllEmployeesList().isNotEmpty() || repository.getAllAttendanceList().isNotEmpty()
        if (hasAnyData && AutoBackupScheduler.isDueForPeriodicBackup(last, freq)) {
            val maxKeep = preferencesRepository.autoBackupMaxKeep.first()
            val file = BackupRestoreHelper.createBackup(
                context = getApplication(),
                repository = repository,
                isAuto = true,
                maxAutoKeep = maxKeep
            )
            if (file != null) {
                preferencesRepository.setLastAutoBackupTime(System.currentTimeMillis())
                _savedBackups.value = BackupRestoreHelper.listBackups(getApplication())
            }
        }
    }

    private fun scheduleAutoBackupOnChange() {
        autoBackupDebounceJob?.cancel()
        autoBackupDebounceJob = viewModelScope.launch(Dispatchers.IO) {
            delay(2500) // debounce rapid edits
            try {
                val enabled = preferencesRepository.autoBackupEnabled.first()
                if (!enabled) return@launch
                val freq = preferencesRepository.autoBackupFrequency.first()
                val last = preferencesRepository.lastAutoBackupTime.first()
                val shouldRun = when (freq) {
                    "ON_CHANGE" -> AutoBackupScheduler.isDueForPeriodicBackup(last, "ON_CHANGE")
                    else -> AutoBackupScheduler.isDueForPeriodicBackup(last, freq)
                }
                if (shouldRun) {
                    val maxKeep = preferencesRepository.autoBackupMaxKeep.first()
                    val file = BackupRestoreHelper.createBackup(
                        context = getApplication(),
                        repository = repository,
                        isAuto = true,
                        maxAutoKeep = maxKeep
                    )
                    if (file != null) {
                        preferencesRepository.setLastAutoBackupTime(System.currentTimeMillis())
                        _savedBackups.value = BackupRestoreHelper.listBackups(getApplication())
                    }
                }
            } catch (_: Exception) {
            }
        }
    }

    fun restoreFromBackupFile(file: File, onResult: (Result<Int>) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            val result = BackupRestoreHelper.restoreFromFile(getApplication(), file, repository)
            withContext(Dispatchers.Main) { onResult(result) }
        }
    }

    fun deleteBackupEntry(entry: AutoBackupEntry) {
        viewModelScope.launch(Dispatchers.IO) {
            BackupRestoreHelper.deleteBackupFile(entry.file)
            _savedBackups.value = BackupRestoreHelper.listBackups(getApplication())
        }
    }

    // Employee CRUD (Admin only)
    fun saveEmployee(
        employee: Employee,
        onError: (String) -> Unit = {},
        onComplete: () -> Unit = {}
    ) {
        if (cloudRole.value == CloudAuthCrypto.ROLE_EMPLOYEE) return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val now = System.currentTimeMillis()
                val savedEmp = if (employee.id == 0L) {
                    val insertedId = repository.insertEmployee(employee)
                    val created = employee.copy(id = insertedId)
                    if (_selectedEmployee.value == null) {
                        _selectedEmployee.value = created
                    }
                    created
                } else {
                    repository.updateEmployee(employee)
                    employee
                }
                val syncedProfile = repository.updateSalaryProfileBasicFromEmployee(
                    employee = savedEmp,
                    currentMonth = _selectedMonth.value,
                    timestamp = now
                )
                if (cloudRole.value == CloudAuthCrypto.ROLE_ADMIN &&
                    cloudSyncRepository.currentFirebaseUser() != null &&
                    CloudAuthCrypto.isValidEmployeeCodeFormat(savedEmp.code)
                ) {
                    repository.markLocalSalaryPush(savedEmp.code)
                    cloudSyncRepository.pushEmployeeToCloud(savedEmp).getOrElse { throw it }
                    cloudSyncRepository.pushSalaryProfile(savedEmp.code, syncedProfile).getOrElse { throw it }
                    repository.getAllSnapshotsList()
                        .filter { it.employeeId == savedEmp.id && !it.isFinalized }
                        .forEach { snap ->
                            cloudSyncRepository.pushSalarySnapshot(savedEmp.code, snap).getOrElse { throw it }
                        }
                    preferencesRepository.setLastCloudSyncTime(System.currentTimeMillis())
                }
                scheduleAutoBackupOnChange()
                withContext(Dispatchers.Main) { onComplete() }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    onError(e.localizedMessage ?: "تعذر مزامنة بيانات الموظف والراتب مع السحابة")
                    onComplete()
                }
            }
        }
    }

    fun deleteEmployee(employee: Employee, onComplete: () -> Unit = {}) {
        if (cloudRole.value == CloudAuthCrypto.ROLE_EMPLOYEE) return
        viewModelScope.launch(Dispatchers.IO) {
            repository.deleteEmployee(employee)
            if (_selectedEmployee.value?.id == employee.id) {
                _selectedEmployee.value = null
            }
            if (_salarySettingsTargetId.value == employee.id) {
                _salarySettingsTargetId.value = null
            }
            if (cloudRole.value == CloudAuthCrypto.ROLE_ADMIN) {
                cloudSyncRepository.deleteEmployeeFromCloud(employee.code)
            }
            scheduleAutoBackupOnChange()
            withContext(Dispatchers.Main) { onComplete() }
        }
    }

    fun clearAllUserData(onComplete: () -> Unit = {}) {
        if (cloudRole.value == CloudAuthCrypto.ROLE_EMPLOYEE) return
        viewModelScope.launch(Dispatchers.IO) {
            repository.clearAllUserData()
            _selectedEmployee.value = null
            _salarySettingsTargetId.value = null
            withContext(Dispatchers.Main) { onComplete() }
        }
    }

    // Salary Settings, Custom Items, Historical Snapshots & Payslip Comparison
    private fun canCurrentSessionEditSalary(): Boolean {
        return cloudRole.value != CloudAuthCrypto.ROLE_EMPLOYEE || employeeCanEditSalary.value
    }

    private suspend fun resolveScopeCodeForEmployeeId(employeeId: Long): String {
        if (employeeId == 0L) {
            return if (cloudRole.value == CloudAuthCrypto.ROLE_EMPLOYEE && cloudBoundCode.value.isNotBlank()) {
                CloudAuthCrypto.normalizeEmployeeCode(cloudBoundCode.value)
            } else {
                CloudAuthCrypto.ADMIN_CODE
            }
        }
        val emp = repository.getEmployeeById(employeeId)
        return CloudAuthCrypto.salaryScopeCodeForEmployee(emp?.code ?: cloudBoundCode.value)
    }

    fun saveSalaryProfile(
        profile: SalaryProfile,
        onError: (String) -> Unit = {},
        onComplete: () -> Unit = {}
    ) {
        if (!canCurrentSessionEditSalary()) {
            onError("تعديل المرتب مقفل من قِبل الأدمن حالياً")
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val month = _selectedMonth.value
                val now = System.currentTimeMillis()
                val targetProfile = profile.copy(updatedAt = now)
                repository.saveSalaryProfile(targetProfile, month)
                if (cloudSyncRepository.currentFirebaseUser() != null) {
                    val code = resolveScopeCodeForEmployeeId(targetProfile.employeeId)
                    repository.markLocalSalaryPush(code)
                    cloudSyncRepository.pushSalaryProfile(code, targetProfile).getOrElse { throw it }
                    repository.getAllSnapshotsList()
                        .filter { it.employeeId == targetProfile.employeeId && !it.isFinalized }
                        .forEach { snap ->
                            cloudSyncRepository.pushSalarySnapshot(code, snap).getOrElse { throw it }
                        }
                    preferencesRepository.setLastCloudSyncTime(System.currentTimeMillis())
                }
                scheduleAutoBackupOnChange()
                withContext(Dispatchers.Main) { onComplete() }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    onError(e.localizedMessage ?: "تعذر حفظ بيانات المرتب")
                }
            }
        }
    }

    fun toggleSettingsLock(locked: Boolean) {
        if (!canCurrentSessionEditSalary()) return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val targetId = salarySettingsTargetId.value
                val current = repository.getSalaryProfileDirect(targetId)
                val updated = current.copy(settingsLocked = locked, updatedAt = System.currentTimeMillis())
                repository.saveSalaryProfile(updated, _selectedMonth.value)
                if (cloudSyncRepository.currentFirebaseUser() != null) {
                    val code = resolveScopeCodeForEmployeeId(targetId)
                    repository.markLocalSalaryPush(code)
                    cloudSyncRepository.pushSalaryProfile(code, updated)
                }
            } catch (_: Exception) {
            }
        }
    }

    fun saveSalaryItem(item: SalaryItemEntity, onComplete: () -> Unit = {}) {
        if (!canCurrentSessionEditSalary()) return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val scopeCode = when {
                    cloudRole.value == CloudAuthCrypto.ROLE_EMPLOYEE ->
                        CloudAuthCrypto.normalizeEmployeeCode(cloudBoundCode.value)
                    item.employeeId == 0L -> CloudAuthCrypto.ALL_SCOPE_CODE
                    else -> resolveScopeCodeForEmployeeId(item.employeeId)
                }
                val normalizedItem = if (cloudRole.value == CloudAuthCrypto.ROLE_EMPLOYEE && item.employeeId == 0L) {
                    item.copy(employeeId = _selectedEmployee.value?.id ?: 0L)
                } else {
                    item
                }
                val savedItem = repository.upsertSalaryItemWithCloudId(normalizedItem, scopeCode)
                if (cloudSyncRepository.currentFirebaseUser() != null) {
                    cloudSyncRepository.pushSalaryItem(scopeCode, savedItem, savedItem.cloudId)
                    preferencesRepository.setLastCloudSyncTime(System.currentTimeMillis())
                }
                scheduleAutoBackupOnChange()
                withContext(Dispatchers.Main) { onComplete() }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                withContext(Dispatchers.Main) { onComplete() }
            }
        }
    }

    fun deleteSalaryItem(item: SalaryItemEntity, onComplete: () -> Unit = {}) {
        if (!canCurrentSessionEditSalary()) return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                repository.deleteSalaryItem(item)
                if (cloudSyncRepository.currentFirebaseUser() != null && item.cloudId.isNotBlank()) {
                    cloudSyncRepository.deleteSalaryItemFromCloud(item.cloudId)
                }
                scheduleAutoBackupOnChange()
            } finally {
                withContext(Dispatchers.Main) { onComplete() }
            }
        }
    }

    fun toggleMonthFinalized(month: String, finalized: Boolean) {
        if (!canCurrentSessionEditSalary()) return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val empId = salarySettingsTargetId.value
                val profile = repository.getSalaryProfileDirect(empId)
                val existing = repository.getSnapshotForEmployeeAndMonthDirect(empId, month)
                val snap = MonthlySalarySnapshot.fromProfile(month, profile, existing, employeeId = empId).copy(
                    isFinalized = finalized,
                    updatedAt = System.currentTimeMillis()
                )
                repository.saveMonthlySnapshot(snap)
                if (cloudSyncRepository.currentFirebaseUser() != null) {
                    val code = resolveScopeCodeForEmployeeId(empId)
                    cloudSyncRepository.pushSalarySnapshot(code, snap)
                }
                scheduleAutoBackupOnChange()
            } catch (_: Exception) {
            }
        }
    }

    fun saveActualPayslipForMonth(
        month: String,
        actualGross: Double?,
        actualInsurance: Double?,
        actualTax: Double?,
        actualNet: Double?,
        note: String = "",
        onComplete: () -> Unit = {}
    ) {
        if (!canCurrentSessionEditSalary()) return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val empId = salarySettingsTargetId.value
                val profile = repository.getSalaryProfileDirect(empId)
                val existing = repository.getSnapshotForEmployeeAndMonthDirect(empId, month)
                val baseSnap = existing ?: MonthlySalarySnapshot.fromProfile(month, profile, employeeId = empId)
                val updatedSnap = baseSnap.copy(
                    actualGrossSalary = actualGross,
                    actualSocialInsurance = actualInsurance,
                    actualTax = actualTax,
                    actualNetSalary = actualNet,
                    actualNote = note,
                    updatedAt = System.currentTimeMillis()
                )
                repository.saveMonthlySnapshot(updatedSnap)
                if (cloudSyncRepository.currentFirebaseUser() != null) {
                    val code = resolveScopeCodeForEmployeeId(empId)
                    cloudSyncRepository.pushSalarySnapshot(code, updatedSnap)
                }
                scheduleAutoBackupOnChange()
            } finally {
                withContext(Dispatchers.Main) { onComplete() }
            }
        }
    }

    // Attendance Management (Admin only — Employees cannot modify attendance)
    fun recordQuickAttendance(employeeId: Long, status: String) {
        if (cloudRole.value == CloudAuthCrypto.ROLE_EMPLOYEE) return
        viewModelScope.launch(Dispatchers.IO) {
            val existing = repository.getAttendanceRecord(employeeId, todayDate)
            val updated = existing?.copy(
                status = status,
                hasOvertime = false,
                overtimeDaysCount = 0,
                hasNightShift = (status == "O"),
                nightShiftDaysCount = if (status == "O") 1 else 0,
                isOvernightWork = status.equals("Ns", ignoreCase = true) || status == "ON",
                isSaturdayWork = false,
                isFridayWork = false,
                isOfficialHolidayWork = false,
                updatedAt = System.currentTimeMillis()
            ) ?: AttendanceRecord(
                employeeId = employeeId,
                date = todayDate,
                status = status
            )

            repository.saveAttendanceRecordWithAutoCalculation(
                record = updated,
                weeklyRestDays = weeklyRestDays.value,
                holidays = allHolidays.value,
                standardCheckOutTime = standardCheckOutTime.value,
                symbols = allSymbols.value
            )
            pushSingleEmployeeMonthInBackground(employeeId, todayDate.take(7))
            scheduleAutoBackupOnChange()
        }
    }

    fun markAllActivePresentForDate(date: String) {
        if (cloudRole.value == CloudAuthCrypto.ROLE_EMPLOYEE) return
        viewModelScope.launch(Dispatchers.IO) {
            val actives = repository.getAllEmployeesList().filter { it.isActive }
            val symbolsList = allSymbols.value
            val records = actives.map { emp ->
                val baseRec = AttendanceRecord(
                    employeeId = emp.id,
                    date = date,
                    status = "1"
                )
                AttendanceRepository.applyAutoOvertimeAndNightShift(
                    record = baseRec,
                    weeklyRestDays = weeklyRestDays.value,
                    holidays = allHolidays.value,
                    standardCheckOutTime = standardCheckOutTime.value,
                    symbols = symbolsList
                )
            }
            repository.saveBulkAttendanceRecords(records)
            val month = date.take(7)
            actives.forEach { emp ->
                pushSingleEmployeeMonthInBackground(emp.id, month)
            }
            scheduleAutoBackupOnChange()
        }
    }

    fun saveDayAttendance(record: AttendanceRecord, onComplete: () -> Unit = {}) {
        if (cloudRole.value == CloudAuthCrypto.ROLE_EMPLOYEE) return
        viewModelScope.launch(Dispatchers.IO) {
            repository.saveAttendanceRecordWithAutoCalculation(
                record = record,
                weeklyRestDays = weeklyRestDays.value,
                holidays = allHolidays.value,
                standardCheckOutTime = standardCheckOutTime.value,
                symbols = allSymbols.value
            )
            if (record.date.length >= 7) {
                pushSingleEmployeeMonthInBackground(record.employeeId, record.date.take(7))
            }
            scheduleAutoBackupOnChange()
            withContext(Dispatchers.Main) { onComplete() }
        }
    }

    fun saveBulkAttendanceRecords(records: List<AttendanceRecord>, onComplete: () -> Unit = {}) {
        if (cloudRole.value == CloudAuthCrypto.ROLE_EMPLOYEE) return
        viewModelScope.launch(Dispatchers.IO) {
            val symbolsList = allSymbols.value
            val autoCalculated = records.map { rec ->
                AttendanceRepository.applyAutoOvertimeAndNightShift(
                    record = rec,
                    weeklyRestDays = weeklyRestDays.value,
                    holidays = allHolidays.value,
                    standardCheckOutTime = standardCheckOutTime.value,
                    symbols = symbolsList
                )
            }
            repository.saveBulkAttendanceRecords(autoCalculated)
            autoCalculated
                .filter { it.date.length >= 7 }
                .map { it.employeeId to it.date.take(7) }
                .distinct()
                .forEach { (empId, m) ->
                    pushSingleEmployeeMonthInBackground(empId, m)
                }
            scheduleAutoBackupOnChange()
            withContext(Dispatchers.Main) { onComplete() }
        }
    }

    fun deleteDayAttendance(employeeId: Long, date: String, onComplete: () -> Unit = {}) {
        if (cloudRole.value == CloudAuthCrypto.ROLE_EMPLOYEE) return
        viewModelScope.launch(Dispatchers.IO) {
            repository.deleteAttendanceByEmployeeAndDate(employeeId, date)
            if (date.length >= 7) {
                pushSingleEmployeeMonthInBackground(employeeId, date.take(7))
            }
            scheduleAutoBackupOnChange()
            withContext(Dispatchers.Main) { onComplete() }
        }
    }

    fun clearAttendanceForEmployeeMonth(employeeId: Long, month: String, onComplete: () -> Unit = {}) {
        if (cloudRole.value == CloudAuthCrypto.ROLE_EMPLOYEE) return
        viewModelScope.launch(Dispatchers.IO) {
            repository.deleteRecordsForEmployeeAndMonth(employeeId, month)
            pushSingleEmployeeMonthInBackground(employeeId, month)
            scheduleAutoBackupOnChange()
            withContext(Dispatchers.Main) { onComplete() }
        }
    }

    fun clearAttendanceForEmployeeAllTime(employeeId: Long, onComplete: () -> Unit = {}) {
        if (cloudRole.value == CloudAuthCrypto.ROLE_EMPLOYEE) return
        viewModelScope.launch(Dispatchers.IO) {
            val affectedMonths = (repository.getDistinctMonthsForEmployee(employeeId) + _selectedMonth.value).distinct()
            repository.deleteRecordsForEmployeeAllTime(employeeId)
            if (cloudRole.value == CloudAuthCrypto.ROLE_ADMIN) {
                val emp = repository.getEmployeeById(employeeId)
                if (emp != null) {
                    affectedMonths.forEach { m ->
                        cloudSyncRepository.pushEmployeeMonthToCloud(emp, m, emptyList())
                    }
                    preferencesRepository.setLastCloudSyncTime(System.currentTimeMillis())
                }
            }
            scheduleAutoBackupOnChange()
            withContext(Dispatchers.Main) { onComplete() }
        }
    }

    fun clearAttendanceForAllEmployeesMonth(month: String, onComplete: () -> Unit = {}) {
        if (cloudRole.value == CloudAuthCrypto.ROLE_EMPLOYEE) return
        viewModelScope.launch(Dispatchers.IO) {
            repository.deleteRecordsForAllEmployeesMonth(month)
            if (cloudRole.value == CloudAuthCrypto.ROLE_ADMIN) {
                repository.getAllEmployeesList().forEach { emp ->
                    cloudSyncRepository.pushEmployeeMonthToCloud(emp, month, emptyList())
                }
                preferencesRepository.setLastCloudSyncTime(System.currentTimeMillis())
            }
            scheduleAutoBackupOnChange()
            withContext(Dispatchers.Main) { onComplete() }
        }
    }

    fun clearAttendanceForAllEmployeesAllTime(onComplete: () -> Unit = {}) {
        if (cloudRole.value == CloudAuthCrypto.ROLE_EMPLOYEE) return
        viewModelScope.launch(Dispatchers.IO) {
            val affectedMonths = (repository.getAllDistinctMonths() + _selectedMonth.value).distinct()
            repository.deleteRecordsForAllEmployeesAllTime()
            if (cloudRole.value == CloudAuthCrypto.ROLE_ADMIN) {
                repository.getAllEmployeesList().forEach { emp ->
                    affectedMonths.forEach { m ->
                        cloudSyncRepository.pushEmployeeMonthToCloud(emp, m, emptyList())
                    }
                }
                preferencesRepository.setLastCloudSyncTime(System.currentTimeMillis())
            }
            scheduleAutoBackupOnChange()
            withContext(Dispatchers.Main) { onComplete() }
        }
    }

    fun clearAttendanceForDateAllEmployees(date: String, onComplete: () -> Unit = {}) {
        if (cloudRole.value == CloudAuthCrypto.ROLE_EMPLOYEE) return
        val cleanDate = date.trim()
        if (!cleanDate.matches(Regex("^[0-9]{4}-[0-9]{2}-[0-9]{2}$"))) return
        viewModelScope.launch(Dispatchers.IO) {
            repository.deleteRecordsForDateAllEmployees(cleanDate)
            val month = cleanDate.take(7)
            if (cloudRole.value == CloudAuthCrypto.ROLE_ADMIN) {
                repository.getAllEmployeesList().forEach { emp ->
                    val remaining = repository.getRecordsForEmployeeAndMonthList(emp.id, month)
                    cloudSyncRepository.pushEmployeeMonthToCloud(emp, month, remaining)
                }
                preferencesRepository.setLastCloudSyncTime(System.currentTimeMillis())
            }
            scheduleAutoBackupOnChange()
            withContext(Dispatchers.Main) { onComplete() }
        }
    }

    // Dynamic Symbol Management (Admin only)
    fun saveSymbol(symbol: AttendanceSymbolItem, onComplete: () -> Unit = {}) {
        saveOrRenameSymbol(null, symbol, onComplete)
    }

    fun saveOrRenameSymbol(oldCode: String?, symbol: AttendanceSymbolItem, onComplete: () -> Unit = {}) {
        if (cloudRole.value == CloudAuthCrypto.ROLE_EMPLOYEE) return
        viewModelScope.launch(Dispatchers.IO) {
            val codeRenamed = !oldCode.isNullOrBlank() && oldCode != symbol.code
            repository.saveOrRenameSymbol(oldCode, symbol)
            if (codeRenamed && oldCode != null) {
                cloudSyncRepository.renameLeaveTypeInCloud(oldCode, symbol.code)
                syncAllAdminDataToCloudInternal()
            } else {
                pushCompanyPolicyInBackground()
            }
            scheduleAutoBackupOnChange()
            withContext(Dispatchers.Main) { onComplete() }
        }
    }

    fun deleteSymbol(code: String, onComplete: () -> Unit = {}) {
        if (cloudRole.value == CloudAuthCrypto.ROLE_EMPLOYEE) return
        viewModelScope.launch(Dispatchers.IO) {
            repository.deleteSymbol(code)
            pushCompanyPolicyInBackground()
            scheduleAutoBackupOnChange()
            withContext(Dispatchers.Main) { onComplete() }
        }
    }

    fun resetDefaultSymbols(onComplete: () -> Unit = {}) {
        if (cloudRole.value == CloudAuthCrypto.ROLE_EMPLOYEE) return
        viewModelScope.launch(Dispatchers.IO) {
            repository.resetDefaultSymbols()
            pushCompanyPolicyInBackground()
            scheduleAutoBackupOnChange()
            withContext(Dispatchers.Main) { onComplete() }
        }
    }

    // ==================== EGYPT OFFICIAL HOLIDAYS SMART SYSTEM (ADMIN) ====================

    private suspend fun maybeAutoSyncEgyptHolidays(force: Boolean): Result<HolidaySyncResult>? {
        val enabled = preferencesRepository.holidayAutoSyncEnabled.first()
        if (!force && !enabled) return null
        if (cloudRole.value == CloudAuthCrypto.ROLE_EMPLOYEE) return null
        val online = EgyptHolidaySyncEngine.isNetworkAvailable(getApplication())
        _isNetworkOnline.value = online
        if (!online) return null

        val lastMs = preferencesRepository.lastHolidaySyncMs.first()
        val existingCount = repository.getAllHolidaysList().size
        val minIntervalMs = 6L * 60L * 60L * 1000L
        if (!force && existingCount > 0 && lastMs > 0L && (System.currentTimeMillis() - lastMs) < minIntervalMs) {
            return null
        }

        return syncEgyptOfficialHolidaysInternal()
    }

    private suspend fun syncEgyptOfficialHolidaysInternal(): Result<HolidaySyncResult> {
        return holidaySyncMutex.withLock {
            _holidaySyncBusy.value = true
            try {
                val existing = repository.getAllHolidaysList()
                val dismissed = preferencesRepository.dismissedHolidayKeys.first()
                val adminName = if (cloudRole.value == CloudAuthCrypto.ROLE_ADMIN) {
                    currentAdminDisplayName()
                } else {
                    "المزامنة التلقائية"
                }
                val result = EgyptHolidaySyncEngine.syncWithExternalSources(
                    existingHolidays = existing,
                    dismissedKeys = dismissed,
                    targetYears = EgyptHolidaySyncEngine.currentAndNextYear(),
                    adminName = adminName
                )

                val changed = result.outcome.addedCount > 0 ||
                    result.outcome.updatedCount > 0 ||
                    result.outcome.shiftedCount > 0
                if (changed || existing.isEmpty()) {
                    repository.mergeAutoSyncedHolidays(
                        mergedHolidays = result.outcome.mergedHolidays,
                        auditLogs = result.outcome.auditLogs
                    )
                } else if (result.outcome.auditLogs.isNotEmpty()) {
                    repository.insertHolidayAuditLogs(result.outcome.auditLogs)
                }

                val srcSummary = result.sourcesSucceeded.joinToString(" • ").ifBlank { "فشل الاتصال بالمصادر" }
                val errSummary = if (result.sourcesSucceeded.isEmpty()) {
                    result.sourceErrors.joinToString(" | ").ifBlank { "تعذر الاتصال بمصادر العطلات" }
                } else ""
                preferencesRepository.setHolidaySyncResult(
                    timestamp = if (result.sourcesSucceeded.isNotEmpty()) result.syncedAtMs else 0L,
                    source = srcSummary,
                    error = errSummary
                )

                if (cloudRole.value == CloudAuthCrypto.ROLE_ADMIN && cloudSyncRepository.currentFirebaseUser() != null) {
                    if (changed) {
                        pushCompanyPolicyInBackground()
                    }
                    result.outcome.auditLogs.take(20).forEach { log ->
                        cloudSyncRepository.pushHolidayAuditLog(log)
                    }
                }
                if (changed) {
                    scheduleAutoBackupOnChange()
                }
                Result.success(result)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                preferencesRepository.setHolidaySyncResult(
                    timestamp = 0L,
                    source = "",
                    error = e.localizedMessage ?: "خطأ في مزامنة العطلات"
                )
                Result.failure(e)
            } finally {
                _holidaySyncBusy.value = false
            }
        }
    }

    fun syncEgyptOfficialHolidaysNow(onResult: (Result<HolidaySyncResult>) -> Unit = {}) {
        viewModelScope.launch(Dispatchers.IO) {
            val online = EgyptHolidaySyncEngine.isNetworkAvailable(getApplication())
            _isNetworkOnline.value = online
            if (!online) {
                preferencesRepository.setHolidaySyncResult(
                    timestamp = 0L,
                    source = "",
                    error = "وضع عدم الاتصال: يتم العمل من آخر نسخة محفوظة محلياً"
                )
                withContext(Dispatchers.Main) {
                    onResult(Result.failure(IllegalStateException("لا يوجد اتصال بالإنترنت حالياً. تم الإبقاء على جدول العطلات المحلي.")))
                }
                return@launch
            }
            val res = syncEgyptOfficialHolidaysInternal()
            withContext(Dispatchers.Main) { onResult(res) }
        }
    }

    fun setHolidayAutoSyncEnabled(enabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            preferencesRepository.setHolidayAutoSyncEnabled(enabled)
            if (enabled) {
                maybeAutoSyncEgyptHolidays(force = false)
            }
        }
    }

    private suspend fun checkAndPromptRetroactiveHolidayIfNeeded(holiday: Holiday) {
        if (!holiday.isConfirmed()) return
        val currentYear = Calendar.getInstance().get(Calendar.YEAR)
        val holYear = holiday.date.take(4).toIntOrNull() ?: return
        // Protect past years strictly; only prompt Admin for currently open year
        if (holYear != currentYear) return
        val currentLeaves = combinedLocalLeavesSnapshot()
        val affected = currentLeaves.count { req ->
            req.status in setOf(LeaveCalculator.STATUS_APPROVED, LeaveCalculator.STATUS_PENDING) &&
                LeaveCalculator.expandDateRange(req.startDate, req.endDate.ifBlank { req.startDate })
                    .any { holiday.coversDate(it) }
        }
        if (affected > 0) {
            _pendingRetroactiveHolidayPrompt.value = RetroactiveHolidayPrompt(
                holiday = holiday,
                affectedYear = holYear,
                affectedOpenLeavesCount = affected
            )
        }
    }

    fun dismissRetroactiveHolidayPrompt() {
        _pendingRetroactiveHolidayPrompt.value = null
    }

    fun applyRetroactiveHolidayRecalculation(
        prompt: RetroactiveHolidayPrompt,
        onResult: (Result<Int>) -> Unit = {}
    ) {
        if (cloudRole.value != CloudAuthCrypto.ROLE_ADMIN) {
            onResult(Result.failure(IllegalStateException("متاح للأدمن فقط")))
            return
        }
        _pendingRetroactiveHolidayPrompt.value = null
        viewModelScope.launch(Dispatchers.IO) {
            val res = runCatching {
                val restDays = weeklyRestDays.value
                val holidays = repository.getAllHolidaysList()
                val updatedCount = repository.recalculateCurrentYearLeavesForHolidays(
                    targetYear = prompt.affectedYear,
                    weeklyRestDays = restDays,
                    holidays = holidays
                )
                val adminName = currentAdminDisplayName()
                val log = HolidayAuditLogEntity(
                    holidayUidKey = prompt.holiday.normalizedUidKey(),
                    holidayName = prompt.holiday.name,
                    holidayDate = prompt.holiday.date,
                    action = HolidayAuditLogEntity.ACTION_RECALCULATE,
                    adminName = adminName,
                    details = "إعادة احتساب إجازات السنة الحالية (${prompt.affectedYear}) بموافقة المسؤول ($updatedCount سجل)",
                    timestamp = System.currentTimeMillis()
                )
                repository.insertHolidayAuditLog(log)
                if (cloudSyncRepository.currentFirebaseUser() != null) {
                    cloudSyncRepository.pushHolidayAuditLog(log)
                }
                updatedCount
            }
            withContext(Dispatchers.Main) { onResult(res) }
        }
    }

    fun addOrUpdateOfficialHoliday(
        existing: Holiday? = null,
        name: String,
        nameEn: String = "",
        startDate: String,
        endDate: String = "",
        holidayType: String = Holiday.TYPE_NATIONAL,
        status: String = Holiday.STATUS_CONFIRMED,
        sourceName: String = "إدخال يدوي من المسؤول",
        sourceUrl: String = "",
        isCompanyException: Boolean = false,
        notes: String = "",
        onResult: (Result<Unit>) -> Unit = {}
    ) {
        if (cloudRole.value == CloudAuthCrypto.ROLE_EMPLOYEE) {
            onResult(Result.failure(IllegalStateException("متاح للأدمن فقط")))
            return
        }
        val cleanStart = LeaveCalculator.normalizeAsciiDigits(startDate.trim())
        val rawEnd = LeaveCalculator.normalizeAsciiDigits(endDate.trim())
        val cleanEnd = if (rawEnd.isNotBlank() && rawEnd >= cleanStart) rawEnd else ""
        val cleanName = name.trim()
        if (cleanName.isBlank() || !EgyptHolidaySyncEngine.isValidIsoDate(cleanStart)) {
            onResult(Result.failure(IllegalArgumentException("يرجى إدخال اسم العطلة وتاريخ صحيح (YYYY-MM-DD)")))
            return
        }

        viewModelScope.launch(Dispatchers.IO) {
            val allCurrent = repository.getAllHolidaysList()
            val normTargetName = EgyptHolidaySyncEngine.normalizeHolidayName(cleanName)
            val duplicate = allCurrent.firstOrNull { h ->
                h.id != (existing?.id ?: -1L) &&
                    h.date == cleanStart &&
                    EgyptHolidaySyncEngine.normalizeHolidayName(h.name) == normTargetName
            }
            if (duplicate != null) {
                withContext(Dispatchers.Main) {
                    onResult(Result.failure(IllegalArgumentException("هذه العطلة مسجلة بالفعل في نفس التاريخ (${duplicate.name})")))
                }
                return@launch
            }

            val now = System.currentTimeMillis()
            val adminName = currentAdminDisplayName()
            val effectiveType = if (isCompanyException) Holiday.TYPE_COMPANY_EXCEPTIONAL else holidayType
            val uidKey = existing?.uidKey?.takeIf { it.isNotBlank() }
                ?: Holiday.computeUidKey(cleanStart, cleanName, isCompanyException)

            val saved = Holiday(
                id = existing?.id ?: 0L,
                date = cleanStart,
                name = cleanName,
                endDate = cleanEnd,
                nameEn = nameEn.trim(),
                holidayType = effectiveType,
                status = status,
                sourceName = sourceName.trim().ifBlank { "إدارة النظام" },
                sourceUrl = sourceUrl.trim(),
                originalDate = existing?.originalDate.orEmpty(),
                uidKey = uidKey,
                isCompanyException = isCompanyException || effectiveType == Holiday.TYPE_COMPANY_EXCEPTIONAL,
                isManuallyModified = true,
                confirmedByAdminName = if (status == Holiday.STATUS_CONFIRMED) adminName else "",
                lastUpdatedAt = now,
                notes = notes.trim()
            )
            if (existing == null || existing.id == 0L) {
                repository.insertHoliday(saved)
            } else {
                repository.updateHoliday(saved)
            }

            val log = HolidayAuditLogEntity(
                holidayUidKey = uidKey,
                holidayName = cleanName,
                holidayDate = if (cleanEnd.isNotBlank()) "$cleanStart → $cleanEnd" else cleanStart,
                action = if (existing == null) HolidayAuditLogEntity.ACTION_ADD else HolidayAuditLogEntity.ACTION_EDIT,
                adminName = adminName,
                details = "${if (existing == null) "إضافة" else "تعديل"} عطلة (${saved.status}) - ${saved.sourceName}",
                previousValue = existing?.let { "${it.name} | ${it.date} | ${it.status}" }.orEmpty(),
                newValue = "${saved.name} | ${saved.date}${if (cleanEnd.isNotBlank()) "..$cleanEnd" else ""} | ${saved.status}",
                timestamp = now
            )
            repository.insertHolidayAuditLog(log)
            if (cloudRole.value == CloudAuthCrypto.ROLE_ADMIN) {
                pushCompanyPolicyInBackground()
                cloudSyncRepository.pushHolidayAuditLog(log)
            }
            scheduleAutoBackupOnChange()
            checkAndPromptRetroactiveHolidayIfNeeded(saved)
            withContext(Dispatchers.Main) { onResult(Result.success(Unit)) }
        }
    }

    fun confirmOrUnconfirmHoliday(
        holiday: Holiday,
        confirm: Boolean,
        onResult: (Result<Unit>) -> Unit = {}
    ) {
        if (cloudRole.value == CloudAuthCrypto.ROLE_EMPLOYEE) {
            onResult(Result.failure(IllegalStateException("متاح للأدمن فقط")))
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val adminName = currentAdminDisplayName()
            val newStatus = if (confirm) Holiday.STATUS_CONFIRMED else Holiday.STATUS_EXPECTED
            val updated = holiday.copy(
                status = newStatus,
                isManuallyModified = true,
                confirmedByAdminName = if (confirm) adminName else "",
                lastUpdatedAt = now
            )
            repository.updateHoliday(updated)
            val log = HolidayAuditLogEntity(
                holidayUidKey = updated.normalizedUidKey(),
                holidayName = updated.name,
                holidayDate = updated.date,
                action = if (confirm) HolidayAuditLogEntity.ACTION_CONFIRM else HolidayAuditLogEntity.ACTION_UNCONFIRM,
                adminName = adminName,
                details = if (confirm) "اعتماد العطلة رسمياً وتطبيقها على الإجازات والمرتبات" else "إرجاع العطلة إلى حالة متوقعة (غير مؤكدة)",
                previousValue = holiday.status,
                newValue = newStatus,
                timestamp = now
            )
            repository.insertHolidayAuditLog(log)
            if (cloudRole.value == CloudAuthCrypto.ROLE_ADMIN) {
                pushCompanyPolicyInBackground()
                cloudSyncRepository.pushHolidayAuditLog(log)
            }
            scheduleAutoBackupOnChange()
            if (confirm) {
                checkAndPromptRetroactiveHolidayIfNeeded(updated)
            }
            withContext(Dispatchers.Main) { onResult(Result.success(Unit)) }
        }
    }

    fun shiftPostponedHoliday(
        holiday: Holiday,
        newStartDate: String,
        newEndDate: String = "",
        notes: String = "",
        onResult: (Result<Unit>) -> Unit = {}
    ) {
        if (cloudRole.value == CloudAuthCrypto.ROLE_EMPLOYEE) {
            onResult(Result.failure(IllegalStateException("متاح للأدمن فقط")))
            return
        }
        val cleanNewStart = LeaveCalculator.normalizeAsciiDigits(newStartDate.trim())
        val rawNewEnd = LeaveCalculator.normalizeAsciiDigits(newEndDate.trim())
        val cleanNewEnd = if (rawNewEnd.isNotBlank() && rawNewEnd >= cleanNewStart) rawNewEnd else ""
        if (!EgyptHolidaySyncEngine.isValidIsoDate(cleanNewStart)) {
            onResult(Result.failure(IllegalArgumentException("يرجى إدخال تاريخ ترحيل صحيح (YYYY-MM-DD)")))
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val adminName = currentAdminDisplayName()
            val orig = holiday.originalDate.ifBlank { holiday.date }
            val updated = holiday.copy(
                date = cleanNewStart,
                endDate = cleanNewEnd,
                originalDate = orig,
                holidayType = Holiday.TYPE_SHIFTED,
                status = Holiday.STATUS_CONFIRMED,
                isManuallyModified = true,
                confirmedByAdminName = adminName,
                sourceName = "قرار ترحيل رسمي / $adminName",
                lastUpdatedAt = now,
                notes = notes.trim().ifBlank { "مرحّلة من $orig إلى $cleanNewStart" }
            )
            repository.updateHoliday(updated)
            val log = HolidayAuditLogEntity(
                holidayUidKey = updated.normalizedUidKey(),
                holidayName = updated.name,
                holidayDate = cleanNewStart,
                action = HolidayAuditLogEntity.ACTION_SHIFTED,
                adminName = adminName,
                details = "ترحيل العطلة من $orig إلى $cleanNewStart",
                previousValue = holiday.date,
                newValue = cleanNewStart,
                timestamp = now
            )
            repository.insertHolidayAuditLog(log)
            if (cloudRole.value == CloudAuthCrypto.ROLE_ADMIN) {
                pushCompanyPolicyInBackground()
                cloudSyncRepository.pushHolidayAuditLog(log)
            }
            scheduleAutoBackupOnChange()
            checkAndPromptRetroactiveHolidayIfNeeded(updated)
            withContext(Dispatchers.Main) { onResult(Result.success(Unit)) }
        }
    }

    fun deleteOfficialHoliday(
        holiday: Holiday,
        onResult: (Result<Unit>) -> Unit = {}
    ) {
        if (cloudRole.value == CloudAuthCrypto.ROLE_EMPLOYEE) {
            onResult(Result.failure(IllegalStateException("متاح للأدمن فقط")))
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val adminName = currentAdminDisplayName()
            preferencesRepository.addDismissedHolidayKey(holiday.normalizedUidKey())
            preferencesRepository.addDismissedHolidayKey("${holiday.date}_${EgyptHolidaySyncEngine.normalizeHolidayName(holiday.name)}")
            repository.deleteHoliday(holiday)
            val log = HolidayAuditLogEntity(
                holidayUidKey = holiday.normalizedUidKey(),
                holidayName = holiday.name,
                holidayDate = holiday.date,
                action = HolidayAuditLogEntity.ACTION_DELETE,
                adminName = adminName,
                details = "حذف العطلة من الجدول المعتمد ومنع إعادة إضافتها تلقائياً",
                previousValue = "${holiday.name} (${holiday.date})",
                newValue = "محذوفة",
                timestamp = now
            )
            repository.insertHolidayAuditLog(log)
            if (cloudRole.value == CloudAuthCrypto.ROLE_ADMIN) {
                pushCompanyPolicyInBackground()
                cloudSyncRepository.pushHolidayAuditLog(log)
            }
            scheduleAutoBackupOnChange()
            withContext(Dispatchers.Main) { onResult(Result.success(Unit)) }
        }
    }

    fun saveHoliday(date: String, name: String, onComplete: () -> Unit = {}) {
        addOrUpdateOfficialHoliday(
            existing = null,
            name = name,
            startDate = date,
            onResult = { onComplete() }
        )
    }

    fun deleteHoliday(holiday: Holiday, onComplete: () -> Unit = {}) {
        deleteOfficialHoliday(holiday) { onComplete() }
    }

    fun addHoliday(date: String, name: String, onComplete: () -> Unit = {}) {
        saveHoliday(date, name, onComplete)
    }

    override fun onCleared() {
        super.onCleared()
        holidayPeriodicJob?.cancel()
        networkCallbackRegistered?.let { cb ->
            runCatching {
                val cm = getApplication<Application>().getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                cm?.unregisterNetworkCallback(cb)
            }
        }
    }

    fun updateWeeklyRestDays(restDays: Set<Int>) {
        if (cloudRole.value == CloudAuthCrypto.ROLE_EMPLOYEE) return
        viewModelScope.launch(Dispatchers.IO) {
            preferencesRepository.setWeeklyRestDays(restDays)
            pushCompanyPolicyInBackground()
        }
    }

    fun updateStandardTimes(checkIn: String, checkOut: String) {
        if (cloudRole.value == CloudAuthCrypto.ROLE_EMPLOYEE) return
        viewModelScope.launch(Dispatchers.IO) {
            preferencesRepository.setStandardTimes(checkIn.trim(), checkOut.trim())
            pushCompanyPolicyInBackground()
        }
    }

    fun updateStandardCheckOutTime(checkOut: String) {
        if (cloudRole.value == CloudAuthCrypto.ROLE_EMPLOYEE) return
        viewModelScope.launch(Dispatchers.IO) {
            val inTime = standardCheckInTime.value
            preferencesRepository.setStandardTimes(inTime, checkOut.trim())
            pushCompanyPolicyInBackground()
        }
    }

    // Export Reports (Attendance & Payroll)
    fun exportReportToCsv(onResult: (File?) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            val file = ExcelExportHelper.exportMonthlyReportToCsv(
                context = getApplication(),
                month = _selectedMonth.value,
                companyName = companyName.value.ifBlank { "تقرير الحضور والغياب" },
                summaries = monthlySummaries.value
            )
            withContext(Dispatchers.Main) { onResult(file) }
        }
    }

    fun exportDailyMatrixToCsv(daysInMonth: Int, onResult: (File?) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            val emps = repository.getAllEmployeesList()
            val recs = currentMonthRecords.value
            val file = ExcelExportHelper.exportDailyMatrixToCsv(
                context = getApplication(),
                month = _selectedMonth.value,
                daysInMonth = daysInMonth,
                employees = emps,
                records = recs
            )
            withContext(Dispatchers.Main) { onResult(file) }
        }
    }

    fun exportReportToPdf(onResult: (File?) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            val file = PdfExportHelper.exportMonthlyReportPdf(
                context = getApplication(),
                month = _selectedMonth.value,
                companyName = companyName.value.ifBlank { "Attendance Pro" },
                summaries = monthlySummaries.value
            )
            withContext(Dispatchers.Main) { onResult(file) }
        }
    }

    private fun resolvePayrollTargetSuffix(): String {
        val targetId = salarySettingsTargetId.value
        val emp = if (targetId > 0L) allEmployees.value.find { it.id == targetId } else null
        return when {
            emp != null -> " - ${emp.name} (${emp.code})"
            targetId <= 0L && !isEmployeeMode.value -> " - الأدمن"
            else -> _selectedEmployee.value?.let { " - ${it.name}" } ?: ""
        }
    }

    fun exportPayrollCsv(annual: Boolean = false, onResult: (File?) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            val list = if (annual) yearlyPayrollHistory.value else listOf(currentPayrollBreakdown.value)
            val title = (if (annual) selectedYear.value else _selectedMonth.value) + resolvePayrollTargetSuffix()
            val file = ExcelExportHelper.exportPayrollReportToCsv(
                context = getApplication(),
                title = title,
                companyName = companyName.value.ifBlank { "Attendance Pro" },
                breakdowns = list
            )
            withContext(Dispatchers.Main) { onResult(file) }
        }
    }

    fun exportPayrollPdf(annual: Boolean = false, onResult: (File?) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            val list = if (annual) yearlyPayrollHistory.value else listOf(currentPayrollBreakdown.value)
            val title = (if (annual) selectedYear.value else _selectedMonth.value) + resolvePayrollTargetSuffix()
            val file = PdfExportHelper.exportPayrollReportPdf(
                context = getApplication(),
                title = title,
                companyName = companyName.value.ifBlank { "Attendance Pro" },
                breakdowns = list
            )
            withContext(Dispatchers.Main) { onResult(file) }
        }
    }

    fun exportSinglePayslipPdf(onResult: (File?) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            val targetId = salarySettingsTargetId.value
            val emp = if (targetId > 0L) allEmployees.value.find { it.id == targetId } else null
            val breakdown = currentPayrollBreakdown.value
            val summary = emp?.let { monthlySummaries.value.find { s -> s.employee.id == it.id } }
            val label = when {
                emp != null -> "${emp.name} (${emp.code})"
                !isEmployeeMode.value -> "الأدمن (${CloudAuthCrypto.ADMIN_CODE})"
                else -> cloudBoundCode.value.ifBlank { "موظف" }
            }
            val file = com.example.data.export.SinglePayslipPdfHelper.exportSinglePayslipPdf(
                context = getApplication(),
                companyName = companyName.value.ifBlank { "Attendance Pro" },
                employee = emp,
                employeeLabel = label,
                breakdown = breakdown,
                attendanceSummary = summary
            )
            withContext(Dispatchers.Main) { onResult(file) }
        }
    }

    // Backup & Restore
    fun createBackup(onResult: (File?) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            val file = BackupRestoreHelper.createBackup(getApplication(), repository, isAuto = false)
            if (file != null) {
                _savedBackups.value = BackupRestoreHelper.listBackups(getApplication())
            }
            withContext(Dispatchers.Main) { onResult(file) }
        }
    }

    fun restoreBackup(uri: Uri, onResult: (Result<Int>) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            val result = BackupRestoreHelper.restoreBackup(getApplication(), uri, repository)
            withContext(Dispatchers.Main) { onResult(result) }
        }
    }

    fun exportBackupToUri(uri: Uri, onResult: (Result<Unit>) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            val res = runCatching {
                val file = BackupRestoreHelper.createBackup(getApplication(), repository, isAuto = false)
                    ?: error("تعذر إنشاء ملف النسخة الاحتياطية")
                _savedBackups.value = BackupRestoreHelper.listBackups(getApplication())
                val bytes = file.readBytes()
                val os = getApplication<Application>().contentResolver.openOutputStream(uri)
                    ?: error("تعذر فتح مسار الحفظ المحدد")
                os.use { it.write(bytes) }
            }
            withContext(Dispatchers.Main) { onResult(res) }
        }
    }

    fun recordDriveLinkFailure(message: String) {
        viewModelScope.launch(Dispatchers.IO) {
            preferencesRepository.setLastDriveBackupResult(0L, message)
        }
    }

    fun setDriveAutoBackupEnabled(enabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            preferencesRepository.setDriveAutoBackupEnabled(enabled)
            val linked = preferencesRepository.driveLinked.first()
            AutoBackupScheduler.syncDriveSchedule(getApplication(), enabled && linked)
            if (enabled && linked) {
                checkAndRunDueDriveAutoBackup()
            }
        }
    }

    fun onDriveLinked(
        email: String,
        accessToken: String = "",
        runInitialIfDue: Boolean = false
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val resolvedEmail = email.trim().ifBlank {
                cloudSyncRepository.currentFirebaseUser()?.email.orEmpty()
            }
            preferencesRepository.setDriveLinked(resolvedEmail, linked = true)
            preferencesRepository.setLastDriveBackupResult(0L, "OK")
            val autoEnabled = preferencesRepository.driveAutoBackupEnabled.first()
            AutoBackupScheduler.syncDriveSchedule(getApplication(), autoEnabled)
            if (runInitialIfDue && autoEnabled) {
                val lastDrive = preferencesRepository.lastDriveBackupTime.first()
                if (AutoBackupScheduler.isDueForPeriodicBackup(lastDrive, "DAILY")) {
                    if (accessToken.isNotBlank()) {
                        uploadDriveAutoWithToken(resolvedEmail, accessToken)
                    } else {
                        checkAndRunDueDriveAutoBackup()
                    }
                }
            }
        }
    }

    fun disconnectDriveLink() {
        viewModelScope.launch(Dispatchers.IO) {
            preferencesRepository.clearDriveLink()
            AutoBackupScheduler.syncDriveSchedule(getApplication(), false)
        }
    }

    fun checkAndRunDueDriveAutoBackup(force: Boolean = false, onResult: (Result<DriveBackupItem?>) -> Unit = {}) {
        viewModelScope.launch(Dispatchers.IO) {
            val res = AutoBackupScheduler.performDailyDriveBackupIfDue(
                context = getApplication(),
                repository = repository,
                prefs = preferencesRepository,
                force = force
            )
            withContext(Dispatchers.Main) { onResult(res) }
        }
    }

    private suspend fun uploadDriveAutoWithToken(accountEmail: String, accessToken: String) {
        val hasData = repository.getAllEmployeesList().isNotEmpty() || repository.getAllAttendanceList().isNotEmpty()
        if (!hasData) return
        val maxKeep = preferencesRepository.autoBackupMaxKeep.first()
        val file = BackupRestoreHelper.createBackup(
            context = getApplication(),
            repository = repository,
            isAuto = true,
            maxAutoKeep = maxKeep
        ) ?: return
        val json = runCatching { file.readText(Charsets.UTF_8) }.getOrNull().orEmpty()
        if (json.isBlank()) return
        val stamp = SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.US).format(Date())
        val driveName = "AttendancePro_Auto_$stamp.json"
        val res = GoogleDriveBackupHelper.uploadJsonBackupWithRefresh(
            context = getApplication(),
            accountEmail = accountEmail,
            initialToken = accessToken,
            fileName = driveName,
            jsonContent = json
        )
        res.fold(
            onSuccess = { (_, freshToken) ->
                preferencesRepository.setLastDriveBackupResult(System.currentTimeMillis(), "OK")
                GoogleDriveBackupHelper.pruneOldDriveAutoBackups(freshToken, maxKeep = 14)
            },
            onFailure = { err ->
                preferencesRepository.setLastDriveBackupResult(0L, GoogleDriveBackupHelper.formatDriveError(err))
            }
        )
    }

    fun uploadBackupToDrive(
        accessToken: String,
        accountEmail: String = "",
        onResult: (Result<DriveBackupItem>) -> Unit
    ) {
        if (cloudRole.value == CloudAuthCrypto.ROLE_EMPLOYEE) {
            onResult(Result.failure(IllegalStateException("متاح للأدمن فقط")))
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val file = BackupRestoreHelper.createBackup(getApplication(), repository, isAuto = false)
            if (file == null) {
                withContext(Dispatchers.Main) {
                    onResult(Result.failure(IllegalStateException("تعذر إنشاء ملف النسخة الاحتياطية")))
                }
                return@launch
            }
            _savedBackups.value = BackupRestoreHelper.listBackups(getApplication())
            val json = runCatching { file.readText(Charsets.UTF_8) }.getOrNull()
            if (json.isNullOrBlank()) {
                withContext(Dispatchers.Main) {
                    onResult(Result.failure(IllegalStateException("تعذر قراءة ملف النسخة الاحتياطية")))
                }
                return@launch
            }
            val resolvedEmail = accountEmail.trim()
                .ifBlank { preferencesRepository.driveAccountEmail.first() }
                .ifBlank { cloudSyncRepository.currentFirebaseUser()?.email.orEmpty() }
            val res = GoogleDriveBackupHelper.uploadJsonBackupWithRefresh(
                context = getApplication(),
                accountEmail = resolvedEmail,
                initialToken = accessToken,
                fileName = file.name,
                jsonContent = json
            )
            res.fold(
                onSuccess = { (item, _) ->
                    preferencesRepository.setDriveLinked(resolvedEmail, linked = true)
                    preferencesRepository.setLastDriveBackupResult(System.currentTimeMillis(), "OK")
                    val autoEnabled = preferencesRepository.driveAutoBackupEnabled.first()
                    AutoBackupScheduler.syncDriveSchedule(getApplication(), autoEnabled)
                    withContext(Dispatchers.Main) { onResult(Result.success(item)) }
                },
                onFailure = { err ->
                    val friendly = IllegalStateException(GoogleDriveBackupHelper.formatDriveError(err), err)
                    preferencesRepository.setLastDriveBackupResult(0L, friendly.message ?: "")
                    withContext(Dispatchers.Main) { onResult(Result.failure(friendly)) }
                }
            )
        }
    }

    fun listDriveBackups(accessToken: String, onResult: (Result<List<DriveBackupItem>>) -> Unit) {
        if (cloudRole.value == CloudAuthCrypto.ROLE_EMPLOYEE) {
            onResult(Result.failure(IllegalStateException("متاح للأدمن فقط")))
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val res = GoogleDriveBackupHelper.listBackups(accessToken)
            val err = res.exceptionOrNull()
            if (err != null) {
                if (err is com.google.android.gms.auth.GoogleAuthException ||
                    err.message?.contains("(401)") == true
                ) {
                    GoogleDriveBackupHelper.invalidateToken(getApplication(), accessToken)
                }
                val friendly = IllegalStateException(GoogleDriveBackupHelper.formatDriveError(err), err)
                withContext(Dispatchers.Main) { onResult(Result.failure(friendly)) }
            } else {
                withContext(Dispatchers.Main) { onResult(res) }
            }
        }
    }

    fun restoreBackupFromDrive(accessToken: String, fileId: String, onResult: (Result<Int>) -> Unit) {
        if (cloudRole.value == CloudAuthCrypto.ROLE_EMPLOYEE) {
            onResult(Result.failure(IllegalStateException("متاح للأدمن فقط")))
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val downloadRes = GoogleDriveBackupHelper.downloadBackupContent(accessToken, fileId)
            val json = downloadRes.getOrElse { err ->
                if (err.message?.contains("(401)") == true) {
                    GoogleDriveBackupHelper.invalidateToken(getApplication(), accessToken)
                }
                val friendly = IllegalStateException(GoogleDriveBackupHelper.formatDriveError(err), err)
                withContext(Dispatchers.Main) { onResult(Result.failure(friendly)) }
                return@launch
            }
            val restoreRes = BackupRestoreHelper.restoreFromJson(json, repository)
            if (restoreRes.isSuccess) {
                runCatching { syncAllAdminDataToCloudInternal() }
            }
            withContext(Dispatchers.Main) { onResult(restoreRes) }
        }
    }

    // Settings
    fun updateSecuritySettings(pinEnabled: Boolean, pin: String, biometricEnabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            preferencesRepository.setPinEnabled(pinEnabled)
            if (pin.isNotBlank()) {
                preferencesRepository.setPinCode(pin)
            }
            preferencesRepository.setBiometricEnabled(biometricEnabled)
        }
    }

    fun updateCompanyProfile(name: String, phone: String, address: String, hours: Double) {
        if (cloudRole.value == CloudAuthCrypto.ROLE_EMPLOYEE) return
        viewModelScope.launch(Dispatchers.IO) {
            preferencesRepository.updateCompanyInfo(name, phone, address, hours)
            pushCompanyPolicyInBackground()
        }
    }
}
