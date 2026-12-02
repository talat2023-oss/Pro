package com.example

import android.content.Context
import android.net.Uri
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.cloud.CloudDayRecord
import com.example.data.cloud.CloudEmployeeAccount
import com.example.data.cloud.CloudEmployeeMonth
import com.example.data.local.AppDatabase
import com.example.data.model.AttendanceRecord
import com.example.data.model.AttendanceSymbol
import com.example.data.model.Employee
import com.example.data.model.Holiday
import com.example.data.model.SalaryProfile
import com.example.data.repository.AttendanceRepository
import com.example.ui.MainViewModel
import com.example.ui.navigation.Screen
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import android.graphics.Bitmap
import com.example.data.leaves.ShinshinExitPermissionRenderer
import com.example.data.model.ShinshinExitPermissionCalibration
import com.example.data.model.ShinshinExitPermissionData
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ExampleRobolectricTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun testAppConfiguration() {
        assertNotNull(AttendanceSymbol.PRESENT)
        assertEquals("1", AttendanceSymbol.PRESENT.code)
        assertEquals("0", AttendanceSymbol.ABSENT.code)
        assertEquals("S", AttendanceSymbol.SICK.code)
        assertEquals("V", AttendanceSymbol.VACATION.code)
        assertEquals("L", AttendanceSymbol.LATE.code)
        assertEquals("O", AttendanceSymbol.NIGHT_SHIFT.code)
        assertEquals("Ns", AttendanceSymbol.OVERNIGHT.code)
        assertEquals("OFF", AttendanceSymbol.OFF.code)
    }

    @Test
    fun testMainActivityLaunchesToCloudAuthGateSafely() {
        composeTestRule.waitForIdle()
        // When unauthenticated, MainActivity gates behind Google Sign-In on AuthScreen
        assertTrue(
            composeTestRule.onAllNodesWithTag("google_sign_in_btn").fetchSemanticsNodes().isNotEmpty()
        )
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = AppDatabase.getInstance(context)
        assertNotNull(db)
    }

    @Test
    fun testEmployeeScopeIsolationAndEmptySalaryInitialization() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = AppDatabase.getInstance(context)
        val repo = AttendanceRepository(
            db.employeeDao(),
            db.attendanceDao(),
            db.holidayDao(),
            db.symbolDao(),
            db.salaryDao()
        )

        // Seed Admin-like multi-employee state with non-zero salaries
        repo.clearAllUserData()
        val emp1Id = repo.insertEmployee(Employee(code = "101", name = "أحمد علي", department = "الإنتاج", jobTitle = "مشرف", baseSalary = 12000.0))
        val emp2Id = repo.insertEmployee(Employee(code = "102", name = "محمود حسن", department = "الصيانة", jobTitle = "فني", baseSalary = 18000.0))
        repo.saveSalaryProfile(SalaryProfile(employeeId = emp1Id, basicSalary = 12000.0, socialInsurance = 1400.0), "2026-08")
        repo.saveSalaryProfile(SalaryProfile(employeeId = emp2Id, basicSalary = 18000.0, socialInsurance = 2000.0), "2026-08")
        repo.saveAttendanceRecord(AttendanceRecord(employeeId = emp2Id, date = "2026-08-01", status = "1"))

        // Now sync as Employee 101 claiming their own isolated workspace
        val account101 = CloudEmployeeAccount(
            employeeCode = "101",
            employeeName = "أحمد علي",
            department = "الإنتاج",
            jobTitle = "مشرف",
            active = true
        )
        val monthBundle = CloudEmployeeMonth(
            employeeCode = "101",
            month = "2026-08",
            records = listOf(CloudDayRecord(date = "2026-08-02", status = "1"))
        )

        val isolatedEmp = repo.syncEmployeeScopeFromCloud(
            account = account101,
            months = listOf(monthBundle),
            policy = null,
            shouldInitializeEmptySalary = true
        )

        val remainingEmployees = repo.getAllEmployeesList()
        assertEquals(1, remainingEmployees.size)
        assertEquals("101", remainingEmployees.first().code)
        assertNull(db.employeeDao().getEmployeeByCodeDirect("102"))

        // Verify Employee 101's local salary starts completely empty (0.0) so employee fills it themselves
        val empProfile = repo.getSalaryProfileDirect(isolatedEmp.id)
        assertEquals(0.0, empProfile.basicSalary, 0.001)
        assertEquals(0.0, empProfile.socialInsurance, 0.001)
        assertEquals(0.0, empProfile.fixedAllowances, 0.001)

        // Verify synced attendance record from Admin is present in Room and emp2's record was purged
        assertEquals(1, repo.getAllAttendanceList().size)
        val syncedRec = repo.getAttendanceRecord(isolatedEmp.id, "2026-08-02")
        assertNotNull(syncedRec)
        assertEquals("1", syncedRec!!.status)
    }

    @Test
    fun testBulkAttendanceDeletionScopes() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = AppDatabase.getInstance(context)
        val repo = AttendanceRepository(
            db.employeeDao(),
            db.attendanceDao(),
            db.holidayDao(),
            db.symbolDao(),
            db.salaryDao()
        )
        repo.clearAllUserData()

        val emp1 = repo.insertEmployee(Employee(code = "201", name = "علي", department = "الإنتاج", jobTitle = "فني"))
        val emp2 = repo.insertEmployee(Employee(code = "202", name = "كريم", department = "الصيانة", jobTitle = "فني"))

        repo.saveBulkAttendanceRecords(
            listOf(
                AttendanceRecord(employeeId = emp1, date = "2026-08-01", status = "1"),
                AttendanceRecord(employeeId = emp1, date = "2026-08-02", status = "O"),
                AttendanceRecord(employeeId = emp1, date = "2026-09-01", status = "1"),
                AttendanceRecord(employeeId = emp2, date = "2026-08-01", status = "1"),
                AttendanceRecord(employeeId = emp2, date = "2026-08-02", status = "0"),
                AttendanceRecord(employeeId = emp2, date = "2026-09-01", status = "V")
            )
        )
        assertEquals(6, repo.getAllAttendanceList().size)

        // 1. Delete specific date for ALL employees
        repo.deleteRecordsForDateAllEmployees("2026-08-01")
        assertNull(repo.getAttendanceRecord(emp1, "2026-08-01"))
        assertNull(repo.getAttendanceRecord(emp2, "2026-08-01"))
        assertEquals(4, repo.getAllAttendanceList().size)

        // 2. Delete selected employee's single month (keeps emp1's 2026-09 & emp2's 2026-08)
        repo.deleteRecordsForEmployeeAndMonth(emp1, "2026-08")
        assertNull(repo.getAttendanceRecord(emp1, "2026-08-02"))
        assertNotNull(repo.getAttendanceRecord(emp1, "2026-09-01"))
        assertNotNull(repo.getAttendanceRecord(emp2, "2026-08-02"))
        assertEquals(3, repo.getAllAttendanceList().size)

        // 3. Delete ALL employees for month 2026-09
        repo.deleteRecordsForAllEmployeesMonth("2026-09")
        assertNull(repo.getAttendanceRecord(emp1, "2026-09-01"))
        assertNull(repo.getAttendanceRecord(emp2, "2026-09-01"))
        assertEquals(1, repo.getAllAttendanceList().size)

        // 4. Delete emp2 all time & verify empty
        repo.saveAttendanceRecord(AttendanceRecord(employeeId = emp1, date = "2026-10-05", status = "1"))
        repo.deleteRecordsForEmployeeAllTime(emp2)
        assertNull(repo.getAttendanceRecord(emp2, "2026-08-02"))
        assertEquals(1, repo.getAllAttendanceList().size)

        // 5. Delete ALL employees all time
        repo.deleteRecordsForAllEmployeesAllTime()
        assertEquals(0, repo.getAllAttendanceList().size)
    }

    @Test
    fun testSalaryProfileSaveAndEmployeePermissionFlag() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = AppDatabase.getInstance(context)
        val repo = AttendanceRepository(
            db.employeeDao(),
            db.attendanceDao(),
            db.holidayDao(),
            db.symbolDao(),
            db.salaryDao()
        )
        val prefs = com.example.data.repository.PreferencesRepository(context)
        repo.clearAllUserData()

        val empId = repo.insertEmployee(Employee(code = "301", name = "سالم", department = "الجودة", jobTitle = "مراقب"))
        val profile = SalaryProfile(
            employeeId = empId,
            basicSalary = 9500.0,
            socialInsurance = 1100.0,
            fixedAllowances = 750.0,
            overtimeMealAmount = 85.0
        )
        repo.saveSalaryProfile(profile, "2026-08")
        val saved = repo.getSalaryProfileDirect(empId)
        assertEquals(9500.0, saved.basicSalary, 0.001)
        assertEquals(750.0, saved.fixedAllowances, 0.001)

        prefs.setEmployeeCanEditSalary(true)
        assertEquals(true, prefs.employeeCanEditSalary.first())
        prefs.clearCloudSession()
        assertEquals(false, prefs.employeeCanEditSalary.first())
    }

    @Test
    fun testDeepLinkParsingForCodeAndTabs() {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val vm = MainViewModel(app)

        vm.handleDeepLinkUri(Uri.parse("attendancepro://open?code=emp-105&tab=calendar"))
        assertEquals("EMP-105", vm.deepLinkEmployeeCode.value)
        assertEquals(Screen.Calendar.route, vm.pendingDeepLinkTab.value)
        vm.consumeDeepLinkEmployeeCode()
        vm.consumePendingDeepLinkTab()
        assertEquals("", vm.deepLinkEmployeeCode.value)
        assertNull(vm.pendingDeepLinkTab.value)

        vm.handleDeepLinkUri(
            Uri.parse("https://ais-pre-pzrta373iejz7ovbyxizhy-636942774592.europe-west2.run.app/?code=1001&tab=reports")
        )
        assertEquals("1001", vm.deepLinkEmployeeCode.value)
        assertEquals(Screen.Reports.route, vm.pendingDeepLinkTab.value)
    }

    @Test
    fun testThemePresetsAndSecurityPreferences() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = com.example.data.repository.PreferencesRepository(context)

        assertEquals(6, com.example.ui.theme.AppThemePreset.entries.size)
        assertEquals(
            com.example.ui.theme.AppThemePreset.EMERALD_EXECUTIVE,
            com.example.ui.theme.AppThemePreset.fromKey("EMERALD_EXECUTIVE")
        )
        assertEquals(
            com.example.ui.theme.AppThemePreset.ROYAL_NAVY,
            com.example.ui.theme.AppThemePreset.fromKey("UNKNOWN_KEY")
        )

        prefs.setThemePreset("GOLDEN_OBSIDIAN")
        assertEquals("GOLDEN_OBSIDIAN", prefs.themePreset.first())

        prefs.setAutoLockSeconds(60)
        assertEquals(60, prefs.autoLockSeconds.first())

        prefs.setScreenshotBlocked(true)
        assertEquals(true, prefs.isScreenshotBlocked.first())

        val lockout = System.currentTimeMillis() + 30_000L
        prefs.setPinLockoutUntil(lockout)
        assertEquals(lockout, prefs.pinLockoutUntil.first())

        prefs.setAdminAnnouncement("إجازة رسمية يوم الخميس")
        assertEquals("إجازة رسمية يوم الخميس", prefs.adminAnnouncement.first())

        val adminHash = com.example.data.cloud.CloudAuthCrypto.sha256Password("1001", "6792")
        assertEquals(com.example.data.cloud.CloudAuthCrypto.ADMIN_PASSWORD_SHA256, adminHash)
        assertEquals(64, adminHash.length)

        prefs.setAppIconPreset("EMERALD")
        assertEquals("EMERALD", prefs.appIconPreset.first())
        assertTrue(com.example.ui.settings.AppIconManager.applyAppIcon(context, "EMERALD"))

        prefs.setDriveLinked("admin@company.com", linked = true)
        assertEquals(true, prefs.driveLinked.first())
        assertEquals("admin@company.com", prefs.driveAccountEmail.first())
        prefs.setDriveAutoBackupEnabled(true)
        assertEquals(true, prefs.driveAutoBackupEnabled.first())
        prefs.setLastDriveBackupResult(998877L, "OK")
        assertEquals(998877L, prefs.lastDriveBackupTime.first())
        assertEquals("OK", prefs.lastDriveBackupStatus.first())
        prefs.clearDriveLink()
        assertEquals(false, prefs.driveLinked.first())
        assertEquals("", prefs.driveAccountEmail.first())

        com.example.ui.theme.AppThemePreset.entries.forEach { preset ->
            val light = preset.lightScheme()
            val dark = preset.darkScheme()
            assertNotEquals(light.primaryContainer, light.onPrimaryContainer)
            assertNotEquals(dark.secondary, dark.onSecondary)
            assertNotEquals(dark.surface, dark.onSurfaceVariant)
        }
    }

    @Test
    fun testSymbolRenameMigrationCustomCategoryAndCommentFocus() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = AppDatabase.getInstance(context)
        val repo = AttendanceRepository(
            db.employeeDao(),
            db.attendanceDao(),
            db.holidayDao(),
            db.symbolDao(),
            db.salaryDao()
        )
        repo.clearAllUserData()
        repo.resetDefaultSymbols()

        val empId = repo.insertEmployee(Employee(code = "501", name = "طارق", department = "الإنتاج", jobTitle = "فني"))
        repo.saveBulkAttendanceRecords(
            listOf(
                AttendanceRecord(employeeId = empId, date = "2026-11-01", status = "S"),
                AttendanceRecord(employeeId = empId, date = "2026-11-02", status = "1")
            )
        )

        val renamedSick = com.example.data.model.AttendanceSymbolItem(
            code = "MR",
            titleAr = "مرضي خاص",
            descriptionAr = "تعديل رمز المرضي",
            colorHex = "#F59E0B",
            isSystem = false,
            sortOrder = 5,
            titleEn = "Custom Sick",
            category = com.example.data.model.AttendanceSymbolItem.CAT_LEAVE_SICK
        )
        repo.saveOrRenameSymbol(oldCode = "S", symbol = renamedSick)

        val migratedRecord = repo.getAttendanceRecord(empId, "2026-11-01")
        assertNotNull(migratedRecord)
        assertEquals("MR", migratedRecord!!.status)
        assertNull(db.symbolDao().getSymbolByCode("S"))
        assertNotNull(db.symbolDao().getSymbolByCode("MR"))

        val customLeave = com.example.data.model.AttendanceSymbolItem(
            code = "TR",
            titleAr = "إجازة تدريب",
            descriptionAr = "رمز جديد سنوي",
            colorHex = "#3B82F6",
            isSystem = false,
            sortOrder = 25,
            titleEn = "Training Leave",
            category = com.example.data.model.AttendanceSymbolItem.CAT_LEAVE_ANNUAL
        )
        repo.saveOrRenameSymbol(oldCode = null, symbol = customLeave)
        repo.saveAttendanceRecord(AttendanceRecord(employeeId = empId, date = "2026-11-03", status = "TR"))

        val allSymbols = db.symbolDao().getAllSymbolsList()
        val monthRecords = repo.getAllAttendanceList().filter { it.employeeId == empId }
        val breakdown = com.example.data.payroll.PayrollCalculator.calculateMonthlyPayroll(
            month = "2026-11",
            profile = SalaryProfile(employeeId = empId, basicSalary = 6000.0),
            records = monthRecords,
            symbols = allSymbols
        )
        assertEquals(1, breakdown.sickDays)
        assertEquals(1, breakdown.annualLeaveDays)
        assertEquals(1, breakdown.presentDays)

        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val vm = MainViewModel(app)
        vm.focusEmployeeAndDate("501", "2026-11-01", openDialog = true)
        assertEquals("2026-11-01", vm.pendingOpenCommentDate.value)
        assertEquals("2026-11", vm.selectedMonth.value)
        vm.consumePendingOpenCommentDate()
        assertNull(vm.pendingOpenCommentDate.value)
    }

    @Test
    fun testCloudPayrollMergesAndStableItemCloudIds() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = AppDatabase.getInstance(context)
        val repo = AttendanceRepository(
            db.employeeDao(),
            db.attendanceDao(),
            db.holidayDao(),
            db.symbolDao(),
            db.salaryDao()
        )
        repo.clearAllUserData()
        db.salaryDao().clearAllSalaryProfiles()
        db.salaryDao().clearAllSalaryItems()
        db.salaryDao().clearAllSnapshots()

        val emp441Id = repo.insertEmployee(Employee(code = "441", name = "موظف ٤٤١", department = "الإنتاج", jobTitle = "فني"))
        val empId = repo.insertEmployee(Employee(code = "601", name = "كريم", department = "الإنتاج", jobTitle = "مهندس"))
        val employees = repo.getAllEmployeesList()

        // 1. Merge cloud profiles (Admin 1001 -> 0L, Employee 441 -> emp441Id, Employee 601 -> empId)
        val nowMs = System.currentTimeMillis()
        repo.mergeCloudSalaryProfiles(
            cloudProfiles = listOf(
                com.example.data.cloud.CloudSalaryProfile(
                    employeeCode = "1001",
                    basicSalary = 14000.0,
                    socialInsurance = 1500.0,
                    clientUpdatedAt = nowMs
                ),
                com.example.data.cloud.CloudSalaryProfile(
                    employeeCode = "441",
                    basicSalary = 8500.0,
                    socialInsurance = 1000.0,
                    clientUpdatedAt = nowMs
                ),
                com.example.data.cloud.CloudSalaryProfile(
                    employeeCode = "601",
                    basicSalary = 9200.0,
                    socialInsurance = 1100.0,
                    clientUpdatedAt = nowMs
                )
            ),
            employees = employees
        )
        assertEquals(14000.0, repo.getSalaryProfileDirect(0L).basicSalary, 0.001)
        assertEquals(8500.0, repo.getSalaryProfileDirect(emp441Id).basicSalary, 0.001)
        assertEquals(9200.0, repo.getSalaryProfileDirect(empId).basicSalary, 0.001)

        // 2. Older cloud update must NOT overwrite newer local profile
        repo.mergeCloudSalaryProfiles(
            cloudProfiles = listOf(
                com.example.data.cloud.CloudSalaryProfile(
                    employeeCode = "601",
                    basicSalary = 5000.0,
                    clientUpdatedAt = nowMs - 10_000L
                )
            ),
            employees = employees
        )
        assertEquals(9200.0, repo.getSalaryProfileDirect(empId).basicSalary, 0.001)

        // 3. Upsert local item assigns stable cloudId; mergeCloudSalaryItems merges ALL + 601
        val localItem = repo.upsertSalaryItemWithCloudId(
            com.example.data.model.SalaryItemEntity(employeeId = empId, name = "بدل محلي", amount = 200.0),
            scopeCode = "601"
        )
        assertTrue(localItem.cloudId.startsWith("601_"))

        repo.mergeCloudSalaryItems(
            cloudItems = listOf(
                com.example.data.cloud.CloudSalaryItem(
                    id = "ALL_cloud_1",
                    employeeCode = "ALL",
                    name = "حافز جماعي",
                    amount = 600.0,
                    category = "BONUS",
                    enabled = true
                ),
                com.example.data.cloud.CloudSalaryItem(
                    id = localItem.cloudId,
                    employeeCode = "601",
                    name = "بدل محلي محدث",
                    amount = 350.0,
                    enabled = true
                )
            ),
            employees = employees,
            pruneSyncedRemoved = true
        )
        val mergedItems = repo.getAllSalaryItemsList()
        assertEquals(2, mergedItems.size)
        val globalItem = mergedItems.first { it.cloudId == "ALL_cloud_1" }
        assertEquals(0L, globalItem.employeeId)
        assertEquals(600.0, globalItem.amount, 0.001)
        val updatedLocal = mergedItems.first { it.cloudId == localItem.cloudId }
        assertEquals("بدل محلي محدث", updatedLocal.name)
        assertEquals(350.0, updatedLocal.amount, 0.001)

        // 4. Merge cloud monthly snapshot
        repo.mergeCloudSalarySnapshots(
            cloudSnapshots = listOf(
                com.example.data.cloud.CloudSalarySnapshot(
                    employeeCode = "601",
                    month = "2026-08",
                    basicSalary = 9200.0,
                    finalized = true,
                    actualNetSalary = 8450.0,
                    clientUpdatedAt = nowMs
                )
            ),
            employees = employees
        )
        val snap = repo.getSnapshotForEmployeeAndMonthDirect(empId, "2026-08")
        assertNotNull(snap)
        assertTrue(snap!!.isFinalized)
        assertEquals(8450.0, snap.actualNetSalary!!, 0.001)
    }

    @Test
    fun testAdminEmployeeSalaryUpdateRefreshesNonFinalizedSnapshotsOnly() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = AppDatabase.getInstance(context)
        val repo = AttendanceRepository(
            db.employeeDao(),
            db.attendanceDao(),
            db.holidayDao(),
            db.symbolDao(),
            db.salaryDao()
        )
        repo.clearAllUserData()
        db.salaryDao().clearAllSalaryProfiles()
        db.salaryDao().clearAllSalaryItems()
        db.salaryDao().clearAllSnapshots()

        val empId = repo.insertEmployee(
            Employee(code = "701", name = "رامي", department = "الإنتاج", jobTitle = "فني", baseSalary = 8000.0)
        )
        val initialProf = SalaryProfile(employeeId = empId, basicSalary = 8000.0, socialInsurance = 1000.0)
        repo.saveSalaryProfile(initialProf, "2026-08")
        db.salaryDao().upsertSnapshot(
            com.example.data.model.MonthlySalarySnapshot.fromProfile("2026-07", initialProf).copy(isFinalized = true)
        )

        val currentEmp = repo.getEmployeeById(empId)!!
        val updatedEmp = currentEmp.copy(baseSalary = 12500.0)
        repo.updateEmployee(updatedEmp)
        repo.updateSalaryProfileBasicFromEmployee(updatedEmp, currentMonth = "2026-08")

        assertEquals(12500.0, repo.getSalaryProfileDirect(empId).basicSalary, 0.001)
        val augSnap = repo.getSnapshotForEmployeeAndMonthDirect(empId, "2026-08")
        val julSnap = repo.getSnapshotForEmployeeAndMonthDirect(empId, "2026-07")
        assertNotNull(augSnap)
        assertNotNull(julSnap)
        assertEquals(12500.0, augSnap!!.basicSalary, 0.001)
        assertEquals(8000.0, julSnap!!.basicSalary, 0.001)
    }

    @Test
    fun testSyncEmployeeScopeAuthoritativeAdminSalaryOverrideAndItemPrune() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = AppDatabase.getInstance(context)
        val repo = AttendanceRepository(
            db.employeeDao(),
            db.attendanceDao(),
            db.holidayDao(),
            db.symbolDao(),
            db.salaryDao()
        )
        repo.clearAllUserData()
        db.salaryDao().clearAllSalaryProfiles()
        db.salaryDao().clearAllSalaryItems()
        db.salaryDao().clearAllSnapshots()

        val empId = repo.insertEmployee(
            Employee(code = "702", name = "كريم", department = "المبيعات", jobTitle = "مندوب", baseSalary = 0.0)
        )
        // Simulate clock skew on employee device where local placeholder has a future timestamp
        db.salaryDao().upsertSalaryProfile(
            SalaryProfile(employeeId = empId, basicSalary = 0.0, updatedAt = System.currentTimeMillis() + 86_400_000L)
        )
        db.salaryDao().upsertSnapshot(
            com.example.data.model.MonthlySalarySnapshot.fromProfile(
                "2026-09",
                SalaryProfile(employeeId = empId, basicSalary = 0.0)
            )
        )
        repo.upsertSalaryItemWithCloudId(
            com.example.data.model.SalaryItemEntity(employeeId = empId, name = "بدل قديم", amount = 500.0, cloudId = "702_old"),
            scopeCode = "702"
        )

        val account702 = CloudEmployeeAccount(
            employeeCode = "702",
            employeeName = "كريم",
            department = "المبيعات",
            jobTitle = "مندوب",
            active = true,
            canEditSalary = false
        )
        val adminCloudProfile = com.example.data.cloud.CloudSalaryProfile(
            employeeCode = "702",
            basicSalary = 11200.0,
            socialInsurance = 1300.0,
            clientUpdatedAt = 1000L, // deliberately older than skewed local placeholder
            updatedByUid = "admin-uid"
        )

        val syncedEmp = repo.syncEmployeeScopeFromCloud(
            account = account702,
            months = emptyList(),
            policy = null,
            shouldInitializeEmptySalary = false,
            cloudSalaryProfile = adminCloudProfile,
            cloudSalaryItems = emptyList(),
            cloudSnapshots = emptyList(),
            currentUid = "emp-uid"
        )

        assertEquals(11200.0, syncedEmp.baseSalary, 0.001)
        assertEquals(11200.0, repo.getSalaryProfileDirect(syncedEmp.id).basicSalary, 0.001)
        val sepSnap = repo.getSnapshotForEmployeeAndMonthDirect(syncedEmp.id, "2026-09")
        assertNotNull(sepSnap)
        assertEquals(11200.0, sepSnap!!.basicSalary, 0.001)
        // Cloud item removed from Firestore should be pruned locally even when cloudSalaryItems is empty
        assertTrue(repo.getAllSalaryItemsList().none { it.cloudId == "702_old" })
    }

    @Test
    fun testLeaveImageHelperCompressesLargeUriAndDecodesCleanly(): Unit = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val tempFile = java.io.File(context.cacheDir, "test_leave_photo.jpg")
        val largeBitmap = android.graphics.Bitmap.createBitmap(1600, 1200, android.graphics.Bitmap.Config.ARGB_8888)
        largeBitmap.eraseColor(android.graphics.Color.rgb(40, 110, 180))
        java.io.FileOutputStream(tempFile).use { fos ->
            largeBitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, fos)
        }
        largeBitmap.recycle()

        val uri = Uri.fromFile(tempFile)
        val result = com.example.data.leaves.LeaveImageHelper.compressImageUriToBase64(context, uri)
        assertTrue("Expected image compression to succeed, got: ${result.exceptionOrNull()}", result.isSuccess)
        val encoded = result.getOrThrow()
        assertTrue(encoded.isNotBlank())
        assertTrue(encoded.length <= 380_000)

        val decoded = com.example.data.leaves.LeaveImageHelper.decodeBase64ToBitmap(encoded)
        assertNotNull(decoded)
        assertTrue(decoded!!.width <= 960)
        assertTrue(decoded.height <= 960)
        decoded.recycle()
        tempFile.delete()
    }

    @Test
    fun testMigration9To10PreservesEmployeesAndDefaultsPhotoBase64() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "test_migration_9_10.db"
        context.deleteDatabase(dbName)
        val factory = androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory()
        val helper = factory.create(
            androidx.sqlite.db.SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : androidx.sqlite.db.SupportSQLiteOpenHelper.Callback(9) {
                    override fun onCreate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                        db.execSQL("""
                            CREATE TABLE IF NOT EXISTS employees (
                                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                                code TEXT NOT NULL,
                                name TEXT NOT NULL,
                                department TEXT NOT NULL,
                                jobTitle TEXT NOT NULL,
                                baseSalary REAL NOT NULL,
                                hireDate TEXT NOT NULL,
                                isActive INTEGER NOT NULL,
                                createdAt INTEGER NOT NULL
                            )
                        """.trimIndent())
                        db.execSQL("""
                            INSERT INTO employees (id, code, name, department, jobTitle, baseSalary, hireDate, isActive, createdAt)
                            VALUES (42, '901', 'أحمد سعيد', 'الإنتاج', 'فني', 7500.0, '2024-01-01', 1, 1000)
                        """.trimIndent())
                    }
                    override fun onUpgrade(db: androidx.sqlite.db.SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
                })
                .build()
        )
        val writable = helper.writableDatabase
        AppDatabase.MIGRATION_9_10.migrate(writable)
        writable.query("SELECT id, code, name, photoBase64 FROM employees WHERE id = 42").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("901", cursor.getString(1))
            assertEquals("أحمد سعيد", cursor.getString(2))
            assertEquals("", cursor.getString(3))
        }
        helper.close()
        context.deleteDatabase(dbName)
    }

    @Test
    fun testLeaveImageHelperAvatarUriAndCompressionLimits(): Unit = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val cameraUri = com.example.data.leaves.LeaveImageHelper.createCameraPhotoUri(context)
        assertNotNull(cameraUri)
        assertTrue(cameraUri.toString().startsWith("content://"))

        val tempFile = java.io.File(context.cacheDir, "test_avatar_photo.jpg")
        val largeBitmap = android.graphics.Bitmap.createBitmap(1200, 1200, android.graphics.Bitmap.Config.ARGB_8888)
        largeBitmap.eraseColor(android.graphics.Color.rgb(25, 95, 160))
        java.io.FileOutputStream(tempFile).use { fos ->
            largeBitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 92, fos)
        }
        largeBitmap.recycle()

        val result = com.example.data.leaves.LeaveImageHelper.compressAvatarUriToBase64(context, Uri.fromFile(tempFile))
        assertTrue("Expected avatar compression to succeed: ${result.exceptionOrNull()}", result.isSuccess)
        val encoded = result.getOrThrow()
        assertTrue(encoded.isNotBlank())
        assertTrue(encoded.length <= 180_000)

        val decoded = com.example.data.leaves.LeaveImageHelper.decodeBase64ToBitmap(encoded)
        assertNotNull(decoded)
        assertTrue(decoded!!.width <= 360)
        assertTrue(decoded.height <= 360)
        tempFile.delete()
    }

    @Test
    fun testMigration10To11PreservesDataAndCreatesLeaveFormArchiveTable() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "test_migration_10_11.db"
        context.deleteDatabase(dbName)
        val factory = androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory()
        val helper = factory.create(
            androidx.sqlite.db.SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : androidx.sqlite.db.SupportSQLiteOpenHelper.Callback(10) {
                    override fun onCreate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                        db.execSQL("""
                            CREATE TABLE IF NOT EXISTS employees (
                                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                                code TEXT NOT NULL,
                                name TEXT NOT NULL,
                                department TEXT NOT NULL,
                                jobTitle TEXT NOT NULL,
                                baseSalary REAL NOT NULL,
                                hireDate TEXT NOT NULL,
                                isActive INTEGER NOT NULL,
                                photoBase64 TEXT NOT NULL DEFAULT '',
                                createdAt INTEGER NOT NULL
                            )
                        """.trimIndent())
                        db.execSQL("""
                            CREATE TABLE IF NOT EXISTS local_leave_records (
                                id TEXT PRIMARY KEY NOT NULL,
                                employeeCode TEXT NOT NULL,
                                employeeName TEXT NOT NULL,
                                employeeUid TEXT NOT NULL DEFAULT '',
                                leaveType TEXT NOT NULL,
                                startDate TEXT NOT NULL,
                                endDate TEXT NOT NULL,
                                daysCount INTEGER NOT NULL DEFAULT 1,
                                reason TEXT NOT NULL DEFAULT '',
                                attachmentImageBase64 TEXT NOT NULL DEFAULT '',
                                status TEXT NOT NULL DEFAULT 'PENDING',
                                adminReply TEXT NOT NULL DEFAULT '',
                                reviewedByUid TEXT NOT NULL DEFAULT '',
                                reviewedByName TEXT NOT NULL DEFAULT '',
                                reviewedAtMs INTEGER NOT NULL DEFAULT 0,
                                exceptionOverride INTEGER NOT NULL DEFAULT 0,
                                lastEditedByName TEXT NOT NULL DEFAULT '',
                                lastEditedAtMs INTEGER NOT NULL DEFAULT 0,
                                editHistory TEXT NOT NULL DEFAULT '',
                                createdByRole TEXT NOT NULL DEFAULT 'EMPLOYEE',
                                createdAtMs INTEGER NOT NULL DEFAULT 0,
                                updatedAtMs INTEGER NOT NULL DEFAULT 0
                            )
                        """.trimIndent())
                        db.execSQL("""
                            INSERT INTO employees (id, code, name, department, jobTitle, baseSalary, hireDate, isActive, photoBase64, createdAt)
                            VALUES (45, '1045', 'أحمد محمد علي', 'الإنتاج', 'فني تشغيل', 9000.0, '2023-05-01', 1, '', 1000)
                        """.trimIndent())
                    }
                    override fun onUpgrade(db: androidx.sqlite.db.SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
                })
                .build()
        )
        val writable = helper.writableDatabase
        AppDatabase.MIGRATION_10_11.migrate(writable)
        writable.query("SELECT id, code, name, section FROM employees WHERE id = 45").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("1045", cursor.getString(1))
            assertEquals("أحمد محمد علي", cursor.getString(2))
            assertEquals("", cursor.getString(3))
        }
        writable.execSQL("""
            INSERT INTO leave_form_archives (id, leaveRequestId, employeeCode, employeeName, leaveType, startDate, endDate, daysCount, returnToWorkDate, snapshotJson, pdfFilePath, createdByName, createdAtMs)
            VALUES ('arch_1', 'req_1', '1045', 'أحمد محمد علي', 'V', '2026-12-01', '2026-12-05', 5, '2026-12-06', '{}', '/tmp/a.pdf', 'Admin', 123456)
        """.trimIndent())
        writable.query("SELECT id, returnToWorkDate, daysCount FROM leave_form_archives WHERE id = 'arch_1'").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("2026-12-06", cursor.getString(1))
            assertEquals(5, cursor.getInt(2))
        }
        helper.close()
        context.deleteDatabase(dbName)
    }

    @Test
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun testShinshinFormRendererGeneratesPdfBitmapAndImmutableArchive(): Unit = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val empId = db.employeeDao().insertEmployee(
                Employee(
                    code = "1045",
                    name = "أحمد محمد علي",
                    department = "الإنتاج",
                    section = "الوردية أ",
                    jobTitle = "فني تشغيل",
                    baseSalary = 9000.0
                )
            )
            val emp = db.employeeDao().getEmployeeByIdDirect(empId)!!
            val snapshot = com.example.data.leaves.ShinshinFormHelper.buildSnapshot(
                employee = emp,
                employeeCodeFallback = emp.code,
                employeeNameFallback = emp.name,
                leaveType = com.example.data.leaves.LeaveCalculator.TYPE_ANNUAL,
                startDate = "2026-12-01",
                endDate = "2026-12-05",
                requestDate = "2026-11-26",
                replacingEmployeeName = "محمد حسن",
                allLeaves = emptyList(),
                balances = emptyList(),
                adjustments = emptyList(),
                attendanceRecords = emptyList(),
                symbols = com.example.data.model.AttendanceSymbolItem.DEFAULT_SYMBOLS,
                createdByAdminName = "المسؤول"
            )
            val calibration = com.example.data.model.ShinshinFormCalibration.default()

            // Render A4 Portrait Bitmap preview
            val blankTemplate = com.example.data.leaves.ShinshinFormRenderer.loadTemplateBitmap(context)!!
            val bmp = com.example.data.leaves.ShinshinFormRenderer.renderPreviewBitmap(
                context,
                snapshot.copy(directManagerName = "يُفترض تجاهله", directSupervisorName = "يُفترض تجاهله"),
                calibration
            )
            assertEquals(1055, bmp.width)
            assertEquals(1491, bmp.height)

            // Save rendered sample PNG to build dir (for view_file visual check) and artifact dir
            val buildPreviewFile = java.io.File("build/shinshin_sample_preview.png").apply { parentFile?.mkdirs() }
            java.io.FileOutputStream(buildPreviewFile).use { fos ->
                bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, fos)
            }
            runCatching {
                val artifactFile = java.io.File("/.aistudio/artifacts/brain/415b7679-862e-447a-8066-c284773393e9/shinshin_sample_preview.png")
                artifactFile.parentFile?.mkdirs()
                java.io.FileOutputStream(artifactFile).use { fos ->
                    bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, fos)
                }
            }

            // Verify Employee Signature & Direct Supervisor stay untouched (identical to template)
            val untouchedCoords = listOf(
                0.70f to 0.517f, // مقدمه (توقيع الموظف)
                calibration.directSupervisor.x to calibration.directSupervisor.y // الرئيس المباشر
            )
            untouchedCoords.forEach { (nx, ny) ->
                val cx = (nx * bmp.width).toInt()
                val cy = (ny * bmp.height).toInt()
                for (dx in -8..8 step 4) {
                    for (dy in -6..6 step 3) {
                        assertEquals(
                            "Expected pixel ($cx+$dx, $cy+$dy) to remain blank",
                            blankTemplate.getPixel(cx + dx, cy + dy),
                            bmp.getPixel(cx + dx, cy + dy)
                        )
                    }
                }
            }

            // Verify the 4 white balance cell dividers & bottom "التاريخ :" are masked to near-white (>240 RGB)
            val maskedPoints = listOf(
                0.391f to 0.802f, // center cross of the 4 boxes
                0.305f to 0.802f, // horizontal divider under Normal
                0.479f to 0.802f, // horizontal divider under Sudden
                0.415f to 0.914f, // "التاريخ :" text area
                0.200f to 0.914f  // dotted line to left of "التاريخ :"
            )
            maskedPoints.forEach { (nx, ny) ->
                val px = bmp.getPixel((nx * bmp.width).toInt(), (ny * bmp.height).toInt())
                assertTrue("Expected masked pixel at ($nx,$ny) to be near-white", android.graphics.Color.red(px) >= 240 && android.graphics.Color.green(px) >= 240 && android.graphics.Color.blue(px) >= 240)
            }
            blankTemplate.recycle()
            bmp.recycle()

            // Render PDF file
            val pdfFile = java.io.File(context.cacheDir, "shinshin_1045_test.pdf")
            val pdfRes = com.example.data.leaves.ShinshinFormRenderer.generatePdfFile(context, snapshot, calibration, pdfFile)
            assertTrue("Expected PDF generation to succeed: ${pdfRes.exceptionOrNull()}", pdfRes.isSuccess)
            assertTrue(pdfFile.exists() && pdfFile.length() > 10_000L)
            val pdfHeader = pdfFile.inputStream().use { it.readNBytes(5).toString(Charsets.US_ASCII) }
            assertEquals("%PDF-", pdfHeader)

            // Save immutable archive in Room
            val archive = com.example.data.model.LeaveFormArchiveEntity(
                id = "arch_1045_dec",
                leaveRequestId = "req_1045",
                employeeCode = snapshot.employeeCode,
                employeeName = snapshot.employeeName,
                leaveType = snapshot.leaveType,
                startDate = snapshot.startDate,
                endDate = snapshot.endDate,
                daysCount = snapshot.daysCount,
                returnToWorkDate = snapshot.returnToWorkDate,
                snapshotJson = snapshot.toJson(),
                pdfFilePath = pdfFile.absolutePath,
                createdByName = "المسؤول"
            )
            db.leaveDao().upsertLeaveFormArchive(archive)

            // Mutate Employee name, department, and balances AFTER archiving
            db.employeeDao().updateEmployee(emp.copy(name = "اسم معدل لاحقاً", department = "الصيانة"))
            db.leaveDao().upsertLeaveBalance(
                com.example.data.model.LeaveBalanceEntity("1045_2026", "1045", 2026, annualQuota = 30.0, casualQuota = 10.0)
            )

            // Verify archived snapshot remains 100% immutable!
            val stored = db.leaveDao().getLeaveFormArchiveById("arch_1045_dec")!!
            val restoredSnap = com.example.data.model.ShinshinFormSnapshot.fromJson(stored.snapshotJson)!!
            assertEquals("أحمد محمد علي", restoredSnap.employeeName)
            assertEquals("الإنتاج", restoredSnap.department)
            assertEquals("الوردية أ", restoredSnap.section)
            assertEquals("21", restoredSnap.annualBeforeText)
            assertEquals("18", restoredSnap.annualAfterText)
            assertEquals("2026-12-06", restoredSnap.returnToWorkDate)
            assertEquals("محمد حسن", restoredSnap.replacingEmployeeName)
            pdfFile.delete()
        } finally {
            db.close()
        }
    }

    @Test
    fun testDirectAdminLeaveValidationAndAsciiNormalization() {
        val rawDate = "٢٠٢٦-١٢-٠١"
        val cleanDate = com.example.data.leaves.LeaveCalculator.normalizeAsciiDigits(rawDate)
        assertEquals("2026-12-01", cleanDate)
        assertTrue(com.example.data.leaves.LeaveCalculator.isValidDate(cleanDate))
        assertEquals("1045", com.example.data.leaves.LeaveCalculator.normalizeCode(" ١٠٤٥ "))

        val endDate = com.example.data.leaves.ShinshinFormHelper.calculateEndDateFromDuration(cleanDate, 3)
        assertEquals("2026-12-03", endDate)
        val returnDate = com.example.data.leaves.ShinshinFormHelper.calculateReturnToWorkFromEndDate(endDate)
        assertEquals("2026-12-04", returnDate)

        val validOther = com.example.data.leaves.LeaveCalculator.validateLeaveAction(
            employeeCode = "1045",
            employeeName = "أحمد",
            startDate = cleanDate,
            endDate = endDate,
            assignedLeaveType = com.example.data.leaves.LeaveCalculator.TYPE_OTHER,
            existingLeaves = emptyList(),
            balances = emptyList(),
            adjustments = emptyList()
        )
        assertTrue(validOther.valid)
        assertEquals(3, validOther.daysCount)

        // Insufficient balance requires override
        val tooManyCasual = com.example.data.leaves.LeaveCalculator.validateLeaveAction(
            employeeCode = "1045",
            employeeName = "أحمد",
            startDate = "2026-12-01",
            endDate = "2026-12-10",
            assignedLeaveType = com.example.data.leaves.LeaveCalculator.TYPE_CASUAL,
            existingLeaves = emptyList(),
            balances = emptyList(),
            adjustments = emptyList(),
            allowExceptionOverride = false
        )
        assertTrue(!tooManyCasual.valid)
        assertTrue(tooManyCasual.requiresExceptionOverride)

        val overriddenCasual = com.example.data.leaves.LeaveCalculator.validateLeaveAction(
            employeeCode = "1045",
            employeeName = "أحمد",
            startDate = "2026-12-01",
            endDate = "2026-12-10",
            assignedLeaveType = com.example.data.leaves.LeaveCalculator.TYPE_CASUAL,
            existingLeaves = emptyList(),
            balances = emptyList(),
            adjustments = emptyList(),
            allowExceptionOverride = true
        )
        assertTrue(overriddenCasual.valid)
        assertEquals(10, overriddenCasual.daysCount)
    }

    @Test
    fun testCustomCasualLeaveSymbolUsedWhenSyncingApprovedLeaveToAttendance(): Unit = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val repo = AttendanceRepository(
                db.employeeDao(),
                db.attendanceDao(),
                db.holidayDao(),
                db.symbolDao(),
                db.salaryDao(),
                db.leaveDao()
            )
            // Seed defaults, then simulate Admin renaming Casual Leave ("C") -> "E"
            db.symbolDao().insertAll(com.example.data.model.AttendanceSymbolItem.DEFAULT_SYMBOLS)
            val casualRenamed = com.example.data.model.AttendanceSymbolItem(
                code = "E",
                titleAr = "إجازة عارضة",
                titleEn = "Casual Leave",
                descriptionAr = "رمز عارضة مخصص",
                colorHex = "#0EA5E9",
                isSystem = true,
                sortOrder = 4,
                category = com.example.data.model.AttendanceSymbolItem.CAT_LEAVE_CASUAL
            )
            repo.saveOrRenameSymbol("C", casualRenamed)

            val empId = repo.insertEmployee(
                Employee(code = "880", name = "عمر علي", department = "الإنتاج", jobTitle = "فني", baseSalary = 6000.0)
            )
            val touched = repo.syncApprovedLeaveToAttendance(
                employeeCode = "880",
                startDate = "2026-11-26",
                endDate = "2026-11-26",
                leaveType = com.example.data.leaves.LeaveCalculator.TYPE_CASUAL,
                note = "إجازة معتمدة"
            )
            assertTrue("2026-11" in touched)
            val rec = repo.getAttendanceRecord(empId, "2026-11-26")
            assertNotNull(rec)
            assertEquals("E", rec!!.status)

            // Verify LeaveCalculator recognizes "E" as Casual Leave
            val allSyms = db.symbolDao().getAllSymbolsList()
            assertEquals(
                com.example.data.leaves.LeaveCalculator.TYPE_CASUAL,
                com.example.data.leaves.LeaveCalculator.resolveAttendanceLeaveType("E", allSyms)
            )
            assertEquals(
                "E",
                com.example.data.leaves.LeaveCalculator.resolveAttendanceStatusForLeaveType(
                    com.example.data.leaves.LeaveCalculator.TYPE_CASUAL,
                    allSyms
                )
            )

            // Verify rollback cleanly deletes custom leave symbol record
            val removedMonths = repo.removeSyncedLeaveDatesFromAttendance("880", "2026-11-26", "2026-11-26")
            assertTrue("2026-11" in removedMonths)
            assertNull(repo.getAttendanceRecord(empId, "2026-11-26"))

            // Also verify adding a custom (!isSystem) symbol alongside default "C" prefers custom symbol
            repo.resetDefaultSymbols()
            repo.saveOrRenameSymbol(
                null,
                com.example.data.model.AttendanceSymbolItem(
                    code = "ع",
                    titleAr = "عارضة مخصصة",
                    titleEn = "Custom Casual",
                    descriptionAr = "",
                    colorHex = "#0EA5E9",
                    isSystem = false,
                    sortOrder = 20,
                    category = com.example.data.model.AttendanceSymbolItem.CAT_LEAVE_CASUAL
                )
            )
            repo.syncApprovedLeaveToAttendance("880", "2026-11-27", "2026-11-27", com.example.data.leaves.LeaveCalculator.TYPE_CASUAL)
            assertEquals("ع", repo.getAttendanceRecord(empId, "2026-11-27")?.status)
        } finally {
            db.close()
        }
    }

    @Test
    fun testBidirectionalSalarySync_employeeEditWithClockSkewUpdatesAdminAndEmployeeBaseSalary(): Unit = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val repo = AttendanceRepository(
                db.employeeDao(),
                db.attendanceDao(),
                db.holidayDao(),
                db.symbolDao(),
                db.salaryDao(),
                db.leaveDao()
            )
            val empId = repo.insertEmployee(
                Employee(code = "1050", name = "سارة محمود", department = "الجودة", jobTitle = "مراقب", baseSalary = 5000.0)
            )
            // Admin already has a newer local client clock timestamp (e.g. +1 hour ahead)
            val adminFutureTs = System.currentTimeMillis() + 3_600_000L
            db.salaryDao().upsertSalaryProfile(
                SalaryProfile(employeeId = empId, basicSalary = 5000.0, updatedAt = adminFutureTs)
            )

            // Permitted employee saves 8200.0 from a device whose clock is behind Admin's clock
            val employeeCloudProfile = com.example.data.cloud.CloudSalaryProfile(
                employeeCode = "1050",
                basicSalary = 8200.0,
                fixedAllowances = 600.0,
                clientUpdatedAt = adminFutureTs - 7_200_000L,
                updatedByUid = "employee_uid_1050"
            )
            val emp = db.employeeDao().getEmployeeByIdDirect(empId)!!
            repo.mergeCloudSalaryProfiles(
                cloudProfiles = listOf(employeeCloudProfile),
                employees = listOf(emp),
                currentUid = "admin_uid_0000"
            )

            val mergedProfile = db.salaryDao().getSalaryProfileDirect(empId)
            assertNotNull(mergedProfile)
            assertEquals(8200.0, mergedProfile!!.basicSalary, 0.01)
            assertEquals(600.0, mergedProfile.fixedAllowances, 0.01)
            val updatedEmp = db.employeeDao().getEmployeeByIdDirect(empId)!!
            assertEquals(8200.0, updatedEmp.baseSalary, 0.01)
        } finally {
            db.close()
        }
    }

    @Test
    fun testBidirectionalSalarySync_adminEditWithClockSkewUpdatesPermittedEmployee(): Unit = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val repo = AttendanceRepository(
                db.employeeDao(),
                db.attendanceDao(),
                db.holidayDao(),
                db.symbolDao(),
                db.salaryDao(),
                db.leaveDao()
            )
            val empId = repo.insertEmployee(
                Employee(code = "1051", name = "كريم حسن", department = "الإنتاج", jobTitle = "مشرف", baseSalary = 6000.0)
            )
            // Employee device clock is ahead of Admin
            val empFutureTs = System.currentTimeMillis() + 3_600_000L
            db.salaryDao().upsertSalaryProfile(
                SalaryProfile(employeeId = empId, basicSalary = 6000.0, updatedAt = empFutureTs)
            )

            val account = CloudEmployeeAccount(
                employeeCode = "1051",
                employeeName = "كريم حسن",
                department = "الإنتاج",
                jobTitle = "مشرف",
                active = true,
                canEditSalary = true
            )
            val adminCloudProfile = com.example.data.cloud.CloudSalaryProfile(
                employeeCode = "1051",
                basicSalary = 9500.0,
                mealAllowance = 450.0,
                clientUpdatedAt = empFutureTs - 7_200_000L,
                updatedByUid = "admin_uid_0000"
            )

            val syncedEmp = repo.syncEmployeeScopeFromCloud(
                account = account,
                months = emptyList(),
                policy = null,
                shouldInitializeEmptySalary = false,
                cloudSalaryProfile = adminCloudProfile,
                cloudSalaryItems = emptyList(),
                cloudSnapshots = emptyList(),
                currentUid = "employee_uid_1051"
            )

            val localProf = db.salaryDao().getSalaryProfileDirect(syncedEmp.id)!!
            assertEquals(9500.0, localProf.basicSalary, 0.01)
            assertEquals(450.0, localProf.mealAllowance, 0.01)
            assertEquals(9500.0, syncedEmp.baseSalary, 0.01)
        } finally {
            db.close()
        }
    }

    @Test
    fun testPrePushSignatureGuard_skipsStaleEchoButAcceptsRemoteUpdate(): Unit = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val repo = AttendanceRepository(
                db.employeeDao(),
                db.attendanceDao(),
                db.holidayDao(),
                db.symbolDao(),
                db.salaryDao(),
                db.leaveDao()
            )
            val empId = repo.insertEmployee(
                Employee(code = "1052", name = "نور الدين", department = "المخازن", jobTitle = "أمين مخزن", baseSalary = 5000.0)
            )
            val oldCloudProfile = com.example.data.cloud.CloudSalaryProfile(
                employeeCode = "1052",
                basicSalary = 5000.0,
                clientUpdatedAt = 1000L,
                updatedByUid = "employee_uid_1052"
            )
            // Observe initial cloud profile first so lastSeenCloudProfileSigByScope caches 5000.0
            repo.mergeCloudSalaryProfiles(
                cloudProfiles = listOf(oldCloudProfile),
                employees = listOf(db.employeeDao().getEmployeeByIdDirect(empId)!!),
                currentUid = "admin_uid_0000"
            )

            // Admin writes 7000.0 locally and marks push (records 5000.0 signature as pre-push state)
            repo.markLocalSalaryPush("1052")
            db.salaryDao().upsertSalaryProfile(
                SalaryProfile(employeeId = empId, basicSalary = 7000.0, updatedAt = System.currentTimeMillis())
            )
            db.employeeDao().updateEmployee(
                db.employeeDao().getEmployeeByIdDirect(empId)!!.copy(baseSalary = 7000.0)
            )

            // Stale pre-push echo (5000.0 from other UID before Firestore finishes commit) must be ignored
            repo.mergeCloudSalaryProfiles(
                cloudProfiles = listOf(oldCloudProfile),
                employees = listOf(db.employeeDao().getEmployeeByIdDirect(empId)!!),
                currentUid = "admin_uid_0000"
            )
            assertEquals(7000.0, db.salaryDao().getSalaryProfileDirect(empId)!!.basicSalary, 0.01)

            // Genuine subsequent remote update (8500.0 from employee) MUST be applied immediately!
            val newRemoteProfile = oldCloudProfile.copy(
                basicSalary = 8500.0,
                clientUpdatedAt = 2000L,
                updatedByUid = "employee_uid_1052"
            )
            repo.mergeCloudSalaryProfiles(
                cloudProfiles = listOf(newRemoteProfile),
                employees = listOf(db.employeeDao().getEmployeeByIdDirect(empId)!!),
                currentUid = "admin_uid_0000"
            )
            assertEquals(8500.0, db.salaryDao().getSalaryProfileDirect(empId)!!.basicSalary, 0.01)
            assertEquals(8500.0, db.employeeDao().getEmployeeByIdDirect(empId)!!.baseSalary, 0.01)
        } finally {
            db.close()
        }
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun testShinshinExitPermissionRendererGeneratesA4PdfAndPreservesEnglishSide() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val template = ShinshinExitPermissionRenderer.loadTemplateBitmap(context)
        assertNotNull("Official SHINSHIN Exit Permission asset must load", template)
        val blankBmp = template!!
        assertEquals(1653, blankBmp.width)
        assertEquals(2480, blankBmp.height)

        val data = ShinshinExitPermissionData(
            employeeCode = "1045",
            employeeName = "أحمد محمد علي",
            jobTitle = "فني تشغيل",
            department = "الإنتاج",
            section = "الوردية أ",
            date = "2026-11-30",
            timeFrom = "12:30",
            timeTo = "17:00",
            reason = "إذن خروج نصف يوم"
        )
        val calibration = ShinshinExitPermissionCalibration.default()
        val rendered = ShinshinExitPermissionRenderer.renderPreviewBitmap(
            context = context,
            data = data,
            calibration = calibration
        )
        assertEquals(blankBmp.width, rendered.width)
        assertEquals(blankBmp.height, rendered.height)

        // Export visual sample PNG for inspection
        val samplePng = java.io.File("build/shinshin_exit_permission_sample.png")
        samplePng.parentFile?.mkdirs()
        java.io.FileOutputStream(samplePng).use { out ->
            rendered.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        assertTrue(samplePng.exists() && samplePng.length() > 50_000L)

        fun countChangedPixels(
            x1Frac: Float,
            y1Frac: Float,
            x2Frac: Float,
            y2Frac: Float
        ): Int {
            val x1 = (x1Frac * rendered.width).toInt().coerceIn(0, rendered.width - 1)
            val y1 = (y1Frac * rendered.height).toInt().coerceIn(0, rendered.height - 1)
            val x2 = (x2Frac * rendered.width).toInt().coerceIn(x1 + 1, rendered.width)
            val y2 = (y2Frac * rendered.height).toInt().coerceIn(y1 + 1, rendered.height)
            var changed = 0
            for (y in y1 until y2) {
                for (x in x1 until x2) {
                    if (blankBmp.getPixel(x, y) != rendered.getPixel(x, y)) {
                        changed++
                    }
                }
            }
            return changed
        }

        // Verify every Arabic-side slot received rendered pixels
        for (field in calibration.allFields()) {
            val halfW = (field.maxWidthFraction / 2f) + 0.01f
            val changed = countChangedPixels(
                x1Frac = field.x - halfW,
                y1Frac = field.y - 0.02f,
                x2Frac = field.x + halfW,
                y2Frac = field.y + 0.02f
            )
            assertTrue("Expected drawn Arabic text in field ${field.key}", changed > 25)
        }

        // Verify English left side, Issue Date, Signatures, and Footer remain 100% pixel-identical
        assertEquals("Issue Date must remain untouched", 0, countChangedPixels(0.76f, 0.05f, 0.97f, 0.09f))
        assertEquals("English Day dots must remain untouched", 0, countChangedPixels(0.10f, 0.20f, 0.34f, 0.24f))
        assertEquals("English Date dots must remain untouched", 0, countChangedPixels(0.10f, 0.245f, 0.34f, 0.28f))
        assertEquals("English Employee Name left side must remain untouched", 0, countChangedPixels(0.26f, 0.295f, 0.46f, 0.33f))
        assertEquals("English Position left side must remain untouched", 0, countChangedPixels(0.18f, 0.345f, 0.42f, 0.38f))
        assertEquals("English Department left side must remain untouched", 0, countChangedPixels(0.22f, 0.39f, 0.44f, 0.43f))
        assertEquals("English To far left must remain untouched", 0, countChangedPixels(0.09f, 0.44f, 0.22f, 0.48f))
        assertEquals("English Permission Reason left side must remain untouched", 0, countChangedPixels(0.30f, 0.495f, 0.46f, 0.53f))
        assertEquals("Signature lines must remain untouched", 0, countChangedPixels(0.04f, 0.64f, 0.96f, 0.78f))
        assertEquals("Footer must remain untouched", 0, countChangedPixels(0.04f, 0.90f, 0.96f, 0.96f))

        // Verify A4 PDF generation
        val pdfFile = java.io.File("build/shinshin_exit_permission_sample.pdf")
        val pdfRes = ShinshinExitPermissionRenderer.generatePdfFile(
            context = context,
            data = data,
            calibration = calibration,
            outputFile = pdfFile
        )
        assertTrue(pdfRes.isSuccess)
        assertTrue(pdfFile.exists() && pdfFile.length() > 20_000L)
        val header = java.io.FileInputStream(pdfFile).use { fis ->
            val bytes = ByteArray(5)
            fis.read(bytes)
            String(bytes, Charsets.US_ASCII)
        }
        assertEquals("%PDF-", header)
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun testMonthlyReportCsvAndPdfIncludeHalfDayExits() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val emp = Employee(
            id = 99L,
            code = "4200",
            name = "احمد عبد الستار",
            department = "الجودة",
            jobTitle = "مراقب",
            baseSalary = 4111.0
        )
        val hdRecord = AttendanceRecord(
            employeeId = 99L,
            date = "2026-11-18",
            status = "HD",
            checkInTime = "08:00",
            checkOutTime = "12:30",
            delayMinutes = 210
        )
        val summary = AttendanceRepository.calculateEmployeeMonthlySummary(
            employee = emp,
            month = "2026-11",
            records = listOf(hdRecord),
            weeklyRestDays = setOf(java.util.Calendar.FRIDAY, java.util.Calendar.SATURDAY),
            holidays = emptyList(),
            salaryProfile = SalaryProfile(employeeId = 99L, basicSalary = 4111.0, monthlyWorkingHours = 240.0),
            standardCheckOutTime = "17:00",
            standardCheckInTime = "08:00"
        )
        assertEquals(1, summary.halfDays)
        assertEquals(210, summary.halfDayMissedMinutesTotal)

        val csvFile = com.example.data.export.ExcelExportHelper.exportMonthlyReportToCsv(
            context = context,
            month = "2026-11",
            companyName = "SHINSHIN",
            summaries = listOf(summary)
        )
        assertNotNull(csvFile)
        val csvText = csvFile!!.readText()
        assertTrue(csvText.contains("أيام نص يوم"))
        assertTrue(csvText.contains("دقائق نقص نص يوم"))
        assertTrue(csvText.contains("\"1\",\"210\""))

        val payrollBreakdown = com.example.data.payroll.PayrollCalculator.calculateMonthlyPayroll(
            month = "2026-11",
            profile = SalaryProfile(employeeId = 99L, basicSalary = 4111.0, monthlyWorkingHours = 240.0),
            records = listOf(hdRecord),
            weeklyRestDays = setOf(java.util.Calendar.FRIDAY, java.util.Calendar.SATURDAY),
            holidays = emptyList(),
            standardCheckOutTime = "17:00",
            standardCheckInTime = "08:00"
        )
        assertEquals(1, payrollBreakdown.halfDays)
        assertTrue(payrollBreakdown.halfDayDeduction > 0.0)

        val payrollCsv = com.example.data.export.ExcelExportHelper.exportPayrollReportToCsv(
            context = context,
            title = "2026-11",
            companyName = "SHINSHIN",
            breakdowns = listOf(payrollBreakdown)
        )
        assertNotNull(payrollCsv)
        val payrollCsvText = payrollCsv!!.readText()
        assertTrue(payrollCsvText.contains("\"نص يوم\""))
        assertTrue(payrollCsvText.contains("\"2026-11\",\"0\",\"0\",\"1\""))
    }

    @Test
    fun testEgyptHolidayMergeAvoidsDateCollisionAndPopulatesAuditDate() {
        val companyDayOff = Holiday(
            id = 1L,
            date = "2026-04-25",
            name = "إجازة شركة استثنائية",
            holidayType = Holiday.TYPE_COMPANY_EXCEPTIONAL,
            status = Holiday.STATUS_CONFIRMED,
            isCompanyException = true,
            uidKey = "company_exc_2026_04_25"
        )
        val existingDistinct = Holiday(
            id = 2L,
            date = "2026-05-01",
            name = "مناسبة خاصة بالفرع",
            holidayType = Holiday.TYPE_NATIONAL,
            status = Holiday.STATUS_CONFIRMED,
            uidKey = "branch_event_2026_05_01"
        )
        val remoteSinai = Holiday(
            date = "2026-04-25",
            name = "عيد تحرير سيناء",
            nameEn = "Sinai Liberation Day",
            holidayType = Holiday.TYPE_NATIONAL,
            status = Holiday.STATUS_CONFIRMED,
            sourceName = "Nager.Date",
            uidKey = "eg_sinai_2026"
        )
        val remoteLabor = Holiday(
            date = "2026-05-01",
            name = "عيد العمال",
            nameEn = "Labour Day",
            holidayType = Holiday.TYPE_NATIONAL,
            status = Holiday.STATUS_CONFIRMED,
            sourceName = "Nager.Date",
            uidKey = "eg_labor_2026"
        )

        val outcome = com.example.data.holidays.EgyptHolidaySyncEngine.mergeHolidays(
            existing = listOf(companyDayOff, existingDistinct),
            remote = listOf(remoteSinai, remoteLabor),
            dismissedKeys = emptySet(),
            nowMs = 1_700_000_000_000L,
            syncSourceSummary = "Nager.Date",
            adminName = "النظام"
        )

        // All 4 distinct holidays must remain intact without conflating different names on same date
        assertEquals(4, outcome.mergedHolidays.size)
        assertTrue(outcome.mergedHolidays.any { it.name == "إجازة شركة استثنائية" && it.isCompanyException })
        assertTrue(outcome.mergedHolidays.any { it.name == "عيد تحرير سيناء" })
        assertTrue(outcome.mergedHolidays.any { it.name == "مناسبة خاصة بالفرع" })
        assertTrue(outcome.mergedHolidays.any { it.name == "عيد العمال" })

        // Every generated audit log must carry a non-blank holidayDate matching its holiday
        assertEquals(2, outcome.addedCount)
        assertTrue(outcome.auditLogs.isNotEmpty())
        assertTrue(outcome.auditLogs.all { it.holidayDate.isNotBlank() })
        assertTrue(outcome.auditLogs.any { it.holidayName == "عيد تحرير سيناء" && it.holidayDate == "2026-04-25" })
    }

    @Test
    fun testEgyptHolidayCountdownComputesUpcomingAndOngoingProperly() {
        val pastHoliday = Holiday(
            date = "2026-01-07",
            name = "عيد الميلاد المجيد",
            status = Holiday.STATUS_CONFIRMED
        )
        val expectedOnly = Holiday(
            date = "2026-03-20",
            name = "عيد الفطر (متوقع)",
            status = Holiday.STATUS_EXPECTED
        )
        val confirmedUpcoming = Holiday(
            date = "2026-04-25",
            name = "عيد تحرير سيناء",
            status = Holiday.STATUS_CONFIRMED
        )

        val info = com.example.data.holidays.EgyptHolidaySyncEngine.computeNextConfirmedHoliday(
            holidays = listOf(pastHoliday, expectedOnly, confirmedUpcoming),
            todayIso = "2026-04-20"
        )
        assertNotNull(info)
        assertEquals("عيد تحرير سيناء", info!!.holiday.name)
        assertEquals(5, info.daysUntil)
        assertFalse(info.isOngoingToday)

        val multiDay = Holiday(
            date = "2026-06-05",
            endDate = "2026-06-08",
            name = "عيد الأضحى المبارك",
            status = Holiday.STATUS_CONFIRMED
        )
        val ongoing = com.example.data.holidays.EgyptHolidaySyncEngine.computeNextConfirmedHoliday(
            holidays = listOf(multiDay),
            todayIso = "2026-06-06"
        )
        assertNotNull(ongoing)
        assertTrue(ongoing!!.isOngoingToday)
        assertEquals(0, ongoing.daysUntil)
    }

    @Test
    fun testAdminPersonalPayrollExcludesOtherEmployeesPrivateSalaryItems() {
        val adminProfile = SalaryProfile(employeeId = 0L, basicSalary = 8000.0, monthlyWorkingHours = 240.0)
        val globalBonus = com.example.data.model.SalaryItemEntity(
            employeeId = 0L,
            name = "حافز عام",
            amount = 500.0,
            isDeduction = false,
            category = "BONUS",
            isTaxable = true
        )
        val otherEmployeePrivateBonus = com.example.data.model.SalaryItemEntity(
            employeeId = 42L,
            name = "مكافأة خاصة بموظف 42",
            amount = 2000.0,
            isDeduction = false,
            category = "BONUS",
            isTaxable = true
        )
        val otherEmployeePrivateDeduction = com.example.data.model.SalaryItemEntity(
            employeeId = 42L,
            name = "سلفة موظف 42",
            amount = 900.0,
            isDeduction = true,
            category = "DEDUCTION"
        )

        val breakdown = com.example.data.payroll.PayrollCalculator.calculateMonthlyPayroll(
            month = "2026-11",
            profile = adminProfile,
            records = emptyList(),
            customItems = listOf(globalBonus, otherEmployeePrivateBonus, otherEmployeePrivateDeduction)
        )

        // Admin profile (employeeId == 0L) must include only global items (500.0), not employee 42's 2000.0 or 900.0
        assertEquals(500.0, breakdown.bonusesTotal, 0.01)
        assertEquals(0.0, breakdown.customDeductionsTotal, 0.01)
        assertEquals(8500.0, breakdown.grossSalary, 0.01)
    }

    @Test
    fun testRestoreDatabaseClearsStaleSecondaryTables() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val repo = AttendanceRepository(
                db.employeeDao(),
                db.attendanceDao(),
                db.holidayDao(),
                db.symbolDao(),
                db.salaryDao(),
                db.leaveDao()
            )
            // Populate stale rows in secondary tables before restore
            db.salaryDao().insertSalaryItem(
                com.example.data.model.SalaryItemEntity(
                    employeeId = 0L,
                    name = "بند قديم يجب مسحه",
                    amount = 1234.0
                )
            )
            db.holidayDao().insertHoliday(
                Holiday(date = "2026-12-31", name = "عطلة قديمة")
            )
            db.leaveDao().upsertLocalLeaveRecord(
                com.example.data.model.LocalLeaveRecordEntity(
                    id = "stale_leave_1",
                    employeeCode = "1001",
                    employeeName = "قديم",
                    leaveType = "ANNUAL",
                    startDate = "2026-11-01",
                    endDate = "2026-11-01",
                    daysCount = 1,
                    deductedDays = 1
                )
            )

            val restoredEmp = Employee(
                id = 10L,
                code = "1001",
                name = "موظف مستعاد",
                department = "الإدارة",
                jobTitle = "محاسب",
                baseSalary = 6000.0
            )
            val restoredHoliday = Holiday(date = "2026-07-23", name = "ثورة 23 يوليو")

            repo.restoreDatabase(
                employees = listOf(restoredEmp),
                records = emptyList(),
                holidays = listOf(restoredHoliday)
            )

            assertEquals(1, db.employeeDao().getAllEmployeesList().size)
            assertTrue(db.salaryDao().getAllSalaryItemsList().isEmpty())
            assertTrue(db.leaveDao().getAllLocalLeaveRecordsList().isEmpty())
            val remainingHolidays = db.holidayDao().getAllHolidaysList()
            assertEquals(1, remainingHolidays.size)
            assertEquals("ثورة 23 يوليو", remainingHolidays.first().name)
            // Default profile for employeeId=0L must still be guaranteed after restore
            assertNotNull(db.salaryDao().getSalaryProfileDirect(0L))
        } finally {
            db.close()
        }
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun testSinglePayslipPdfHelperGeneratesValidPdf() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val emp = Employee(
            id = 55L,
            code = "2055",
            name = "كريم محمود",
            department = "الحسابات",
            jobTitle = "محاسب أول",
            baseSalary = 7500.0
        )
        val profile = SalaryProfile(
            employeeId = 55L,
            basicSalary = 7500.0,
            workAllowance = 500.0,
            mealAllowance = 300.0,
            socialInsurance = 700.0,
            monthlyWorkingHours = 240.0
        )
        val hdRecord = AttendanceRecord(
            employeeId = 55L,
            date = "2026-11-12",
            status = "HD",
            checkInTime = "08:00",
            checkOutTime = "13:00",
            delayMinutes = 240
        )
        val snapshot = com.example.data.model.MonthlySalarySnapshot(
            snapshotKey = "55_2026-11",
            employeeId = 55L,
            month = "2026-11",
            basicSalary = 7500.0,
            workAllowance = 500.0,
            mealAllowance = 300.0,
            socialInsurance = 700.0,
            actualGrossSalary = 8300.0,
            actualNetSalary = 7100.0
        )
        val breakdown = com.example.data.payroll.PayrollCalculator.calculateMonthlyPayroll(
            month = "2026-11",
            profile = profile,
            records = listOf(hdRecord),
            snapshot = snapshot
        )
        val summary = AttendanceRepository.calculateEmployeeMonthlySummary(
            employee = emp,
            month = "2026-11",
            records = listOf(hdRecord),
            weeklyRestDays = setOf(java.util.Calendar.FRIDAY, java.util.Calendar.SATURDAY),
            holidays = emptyList(),
            salaryProfile = profile
        )

        val pdfFile = com.example.data.export.SinglePayslipPdfHelper.exportSinglePayslipPdf(
            context = context,
            companyName = "SHINSHIN",
            employee = emp,
            employeeLabel = "${emp.name} (${emp.code})",
            breakdown = breakdown,
            attendanceSummary = summary
        )
        assertNotNull("Payslip PDF file should be generated", pdfFile)
        assertTrue(pdfFile!!.exists() && pdfFile.length() > 1500L)
        val header = java.io.FileInputStream(pdfFile).use { fis ->
            val bytes = ByteArray(5)
            fis.read(bytes)
            String(bytes, Charsets.US_ASCII)
        }
        assertEquals("%PDF-", header)
    }
}
