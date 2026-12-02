package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

@Database(
    entities = [
        Employee::class,
        AttendanceRecord::class,
        Holiday::class,
        HolidayAuditLogEntity::class,
        AttendanceSymbolItem::class,
        SalaryProfile::class,
        SalaryItemEntity::class,
        MonthlySalarySnapshot::class,
        LeaveBalanceEntity::class,
        LeaveAdjustmentEntity::class,
        LocalLeaveRecordEntity::class,
        LeaveFormArchiveEntity::class
    ],
    version = 12,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun employeeDao(): EmployeeDao
    abstract fun attendanceDao(): AttendanceDao
    abstract fun holidayDao(): HolidayDao
    abstract fun symbolDao(): SymbolDao
    abstract fun salaryDao(): SalaryDao
    abstract fun leaveDao(): LeaveDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null
        private val seedMutex = Mutex()

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // 1. Migrate salary_profiles from id=1 singleton to employeeId PK (0 = default template)
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS salary_profiles_new (
                        employeeId INTEGER NOT NULL PRIMARY KEY,
                        basicSalary REAL NOT NULL DEFAULT 0.0,
                        socialInsurance REAL NOT NULL DEFAULT 0.0,
                        fixedAllowances REAL NOT NULL DEFAULT 0.0,
                        workAllowance REAL NOT NULL DEFAULT 0.0,
                        mealAllowance REAL NOT NULL DEFAULT 0.0,
                        specialAllowance REAL NOT NULL DEFAULT 0.0,
                        attendanceBonus REAL NOT NULL DEFAULT 0.0,
                        otherFixedEarnings REAL NOT NULL DEFAULT 0.0,
                        otherDeductions REAL NOT NULL DEFAULT 0.0,
                        monthlyWorkingHours REAL NOT NULL DEFAULT 240.0,
                        nightShiftHours INTEGER NOT NULL DEFAULT 3,
                        nightShiftMultipliers TEXT NOT NULL DEFAULT '1.70,1.35,1.35',
                        overtimeMealAmount REAL NOT NULL DEFAULT 85.0,
                        saturdayHours REAL NOT NULL DEFAULT 16.0,
                        saturdayNightHours REAL NOT NULL DEFAULT 22.0,
                        overnightHours REAL NOT NULL DEFAULT 25.5,
                        fridayCalcMode TEXT NOT NULL DEFAULT 'HOURS_MULTIPLIER',
                        fridayHours REAL NOT NULL DEFAULT 0.0,
                        fridayMultiplier REAL NOT NULL DEFAULT 0.0,
                        fridayIncludeMeal INTEGER NOT NULL DEFAULT 0,
                        officialHolidayCalcMode TEXT NOT NULL DEFAULT 'HOURS_MULTIPLIER',
                        officialHolidayHours REAL NOT NULL DEFAULT 0.0,
                        officialHolidayMultiplier REAL NOT NULL DEFAULT 0.0,
                        officialHolidayIncludeMeal INTEGER NOT NULL DEFAULT 0,
                        taxYear INTEGER NOT NULL DEFAULT 2025,
                        personalExemptionAnnual REAL NOT NULL DEFAULT 20000.0,
                        customTaxBracketsJson TEXT NOT NULL DEFAULT '',
                        isMealAllowanceTaxExempt INTEGER NOT NULL DEFAULT 0,
                        isSpecialAllowanceTaxExempt INTEGER NOT NULL DEFAULT 0,
                        settingsLocked INTEGER NOT NULL DEFAULT 0,
                        updatedAt INTEGER NOT NULL DEFAULT 0
                    )
                """.trimIndent())

                db.execSQL("""
                    INSERT OR REPLACE INTO salary_profiles_new (
                        employeeId, basicSalary, socialInsurance, fixedAllowances, workAllowance,
                        mealAllowance, specialAllowance, attendanceBonus, otherFixedEarnings,
                        otherDeductions, monthlyWorkingHours, nightShiftHours, nightShiftMultipliers,
                        overtimeMealAmount, saturdayHours, saturdayNightHours, overnightHours,
                        fridayCalcMode, fridayHours, fridayMultiplier, fridayIncludeMeal,
                        officialHolidayCalcMode, officialHolidayHours, officialHolidayMultiplier,
                        officialHolidayIncludeMeal, taxYear, personalExemptionAnnual,
                        customTaxBracketsJson, isMealAllowanceTaxExempt, isSpecialAllowanceTaxExempt,
                        settingsLocked, updatedAt
                    )
                    SELECT 
                        0, basicSalary, socialInsurance, fixedAllowances, workAllowance,
                        mealAllowance, specialAllowance, attendanceBonus, otherFixedEarnings,
                        otherDeductions, monthlyWorkingHours, nightShiftHours, nightShiftMultipliers,
                        overtimeMealAmount, saturdayHours, saturdayNightHours, overnightHours,
                        fridayCalcMode, fridayHours, fridayMultiplier, fridayIncludeMeal,
                        officialHolidayCalcMode, officialHolidayHours, officialHolidayMultiplier,
                        officialHolidayIncludeMeal, taxYear, personalExemptionAnnual,
                        customTaxBracketsJson, isMealAllowanceTaxExempt, isSpecialAllowanceTaxExempt,
                        settingsLocked, updatedAt
                    FROM salary_profiles
                """.trimIndent())

                db.execSQL("DROP TABLE salary_profiles")
                db.execSQL("ALTER TABLE salary_profiles_new RENAME TO salary_profiles")

                // 2. Add employeeId to salary_items (0 = applies to all)
                db.execSQL("ALTER TABLE salary_items ADD COLUMN employeeId INTEGER NOT NULL DEFAULT 0")

                // 3. Migrate monthly_salary_snapshots to snapshotKey PK ("${employeeId}_${month}")
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS monthly_salary_snapshots_new (
                        snapshotKey TEXT NOT NULL PRIMARY KEY,
                        employeeId INTEGER NOT NULL DEFAULT 0,
                        month TEXT NOT NULL,
                        basicSalary REAL NOT NULL DEFAULT 0.0,
                        socialInsurance REAL NOT NULL DEFAULT 0.0,
                        fixedAllowances REAL NOT NULL DEFAULT 0.0,
                        workAllowance REAL NOT NULL DEFAULT 0.0,
                        mealAllowance REAL NOT NULL DEFAULT 0.0,
                        specialAllowance REAL NOT NULL DEFAULT 0.0,
                        attendanceBonus REAL NOT NULL DEFAULT 0.0,
                        otherFixedEarnings REAL NOT NULL DEFAULT 0.0,
                        otherDeductions REAL NOT NULL DEFAULT 0.0,
                        monthlyWorkingHours REAL NOT NULL DEFAULT 240.0,
                        nightShiftHours INTEGER NOT NULL DEFAULT 3,
                        nightShiftMultipliers TEXT NOT NULL DEFAULT '1.70,1.35,1.35',
                        overtimeMealAmount REAL NOT NULL DEFAULT 85.0,
                        saturdayHours REAL NOT NULL DEFAULT 16.0,
                        saturdayNightHours REAL NOT NULL DEFAULT 22.0,
                        overnightHours REAL NOT NULL DEFAULT 25.5,
                        fridayCalcMode TEXT NOT NULL DEFAULT 'HOURS_MULTIPLIER',
                        fridayHours REAL NOT NULL DEFAULT 0.0,
                        fridayMultiplier REAL NOT NULL DEFAULT 0.0,
                        fridayIncludeMeal INTEGER NOT NULL DEFAULT 0,
                        officialHolidayCalcMode TEXT NOT NULL DEFAULT 'HOURS_MULTIPLIER',
                        officialHolidayHours REAL NOT NULL DEFAULT 0.0,
                        officialHolidayMultiplier REAL NOT NULL DEFAULT 0.0,
                        officialHolidayIncludeMeal INTEGER NOT NULL DEFAULT 0,
                        taxYear INTEGER NOT NULL DEFAULT 2025,
                        personalExemptionAnnual REAL NOT NULL DEFAULT 20000.0,
                        customTaxBracketsJson TEXT NOT NULL DEFAULT '',
                        isMealAllowanceTaxExempt INTEGER NOT NULL DEFAULT 0,
                        isSpecialAllowanceTaxExempt INTEGER NOT NULL DEFAULT 0,
                        isFinalized INTEGER NOT NULL DEFAULT 0,
                        actualGrossSalary REAL,
                        actualSocialInsurance REAL,
                        actualTax REAL,
                        actualNetSalary REAL,
                        actualNote TEXT NOT NULL DEFAULT '',
                        updatedAt INTEGER NOT NULL DEFAULT 0
                    )
                """.trimIndent())

                db.execSQL("""
                    INSERT OR REPLACE INTO monthly_salary_snapshots_new (
                        snapshotKey, employeeId, month, basicSalary, socialInsurance, fixedAllowances,
                        workAllowance, mealAllowance, specialAllowance, attendanceBonus, otherFixedEarnings,
                        otherDeductions, monthlyWorkingHours, nightShiftHours, nightShiftMultipliers,
                        overtimeMealAmount, saturdayHours, saturdayNightHours, overnightHours,
                        fridayCalcMode, fridayHours, fridayMultiplier, fridayIncludeMeal,
                        officialHolidayCalcMode, officialHolidayHours, officialHolidayMultiplier,
                        officialHolidayIncludeMeal, taxYear, personalExemptionAnnual,
                        customTaxBracketsJson, isMealAllowanceTaxExempt, isSpecialAllowanceTaxExempt,
                        isFinalized, actualGrossSalary, actualSocialInsurance, actualTax,
                        actualNetSalary, actualNote, updatedAt
                    )
                    SELECT 
                        '0_' || month, 0, month, basicSalary, socialInsurance, fixedAllowances,
                        workAllowance, mealAllowance, specialAllowance, attendanceBonus, otherFixedEarnings,
                        otherDeductions, monthlyWorkingHours, nightShiftHours, nightShiftMultipliers,
                        overtimeMealAmount, saturdayHours, saturdayNightHours, overnightHours,
                        fridayCalcMode, fridayHours, fridayMultiplier, fridayIncludeMeal,
                        officialHolidayCalcMode, officialHolidayHours, officialHolidayMultiplier,
                        officialHolidayIncludeMeal, taxYear, personalExemptionAnnual,
                        customTaxBracketsJson, isMealAllowanceTaxExempt, isSpecialAllowanceTaxExempt,
                        isFinalized, actualGrossSalary, actualSocialInsurance, actualTax,
                        actualNetSalary, actualNote, updatedAt
                    FROM monthly_salary_snapshots
                """.trimIndent())

                db.execSQL("DROP TABLE monthly_salary_snapshots")
                db.execSQL("ALTER TABLE monthly_salary_snapshots_new RENAME TO monthly_salary_snapshots")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("DELETE FROM attendance_symbols WHERE isSystem = 1 AND code IN ('SAT', 'FRI', 'OH', 'OT', 'ON')")
                db.execSQL("UPDATE attendance_records SET status = 'Ns', isOvernightWork = 1 WHERE status = 'ON'")
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE attendance_symbols ADD COLUMN category TEXT NOT NULL DEFAULT ''")
                db.execSQL("UPDATE attendance_symbols SET category = 'PRESENT' WHERE code = '1'")
                db.execSQL("UPDATE attendance_symbols SET category = 'ABSENT' WHERE code = '0'")
                db.execSQL("UPDATE attendance_symbols SET category = 'LEAVE_ANNUAL' WHERE code = 'V'")
                db.execSQL("UPDATE attendance_symbols SET category = 'LEAVE_CASUAL' WHERE code = 'C'")
                db.execSQL("UPDATE attendance_symbols SET category = 'LEAVE_SICK' WHERE code = 'S'")
                db.execSQL("UPDATE attendance_symbols SET category = 'LEAVE_FACTORY' WHERE code = 'FH'")
                db.execSQL("UPDATE attendance_symbols SET category = 'NIGHT_SHIFT' WHERE code = 'O'")
                db.execSQL("UPDATE attendance_symbols SET category = 'OVERNIGHT' WHERE code = 'Ns' OR code = 'ON'")
                db.execSQL("UPDATE attendance_symbols SET category = 'LATE' WHERE code = 'L'")
                db.execSQL("UPDATE attendance_symbols SET category = 'REST' WHERE code = 'OFF'")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE attendance_records ADD COLUMN isOvernightWork INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE attendance_records ADD COLUMN isSaturdayWork INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE attendance_records ADD COLUMN isFridayWork INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE attendance_records ADD COLUMN isOfficialHolidayWork INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE attendance_symbols ADD COLUMN titleEn TEXT NOT NULL DEFAULT ''")
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE salary_items ADD COLUMN cloudId TEXT NOT NULL DEFAULT ''")
            }
        }

        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS leave_balances (
                        balanceKey TEXT NOT NULL PRIMARY KEY,
                        employeeCode TEXT NOT NULL,
                        year INTEGER NOT NULL,
                        annualQuota REAL NOT NULL DEFAULT 21.0,
                        casualQuota REAL NOT NULL DEFAULT 7.0,
                        updatedByName TEXT NOT NULL DEFAULT '',
                        updatedAt INTEGER NOT NULL DEFAULT 0
                    )
                """.trimIndent())
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS leave_adjustments (
                        id TEXT NOT NULL PRIMARY KEY,
                        employeeCode TEXT NOT NULL,
                        year INTEGER NOT NULL,
                        leaveType TEXT NOT NULL,
                        deltaDays REAL NOT NULL,
                        reason TEXT NOT NULL,
                        adjustmentDate TEXT NOT NULL,
                        adminName TEXT NOT NULL,
                        createdAt INTEGER NOT NULL DEFAULT 0
                    )
                """.trimIndent())
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS local_leave_records (
                        id TEXT NOT NULL PRIMARY KEY,
                        employeeCode TEXT NOT NULL,
                        employeeName TEXT NOT NULL,
                        employeeUid TEXT NOT NULL DEFAULT '',
                        leaveType TEXT NOT NULL DEFAULT 'UNASSIGNED',
                        startDate TEXT NOT NULL,
                        endDate TEXT NOT NULL,
                        daysCount INTEGER NOT NULL DEFAULT 1,
                        reason TEXT NOT NULL DEFAULT '',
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
            }
        }

        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE local_leave_records ADD COLUMN attachmentImageBase64 TEXT NOT NULL DEFAULT ''")
            }
        }

        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE employees ADD COLUMN photoBase64 TEXT NOT NULL DEFAULT ''")
            }
        }

        val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE employees ADD COLUMN section TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE local_leave_records ADD COLUMN replacingEmployeeName TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE local_leave_records ADD COLUMN directManagerName TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE local_leave_records ADD COLUMN directSupervisorName TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE local_leave_records ADD COLUMN returnToWorkDate TEXT NOT NULL DEFAULT ''")
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS leave_form_archives (
                        id TEXT NOT NULL PRIMARY KEY,
                        leaveRequestId TEXT NOT NULL DEFAULT '',
                        employeeCode TEXT NOT NULL,
                        employeeName TEXT NOT NULL,
                        leaveType TEXT NOT NULL,
                        startDate TEXT NOT NULL,
                        endDate TEXT NOT NULL,
                        daysCount INTEGER NOT NULL DEFAULT 1,
                        returnToWorkDate TEXT NOT NULL DEFAULT '',
                        snapshotJson TEXT NOT NULL,
                        pdfFilePath TEXT NOT NULL DEFAULT '',
                        createdByName TEXT NOT NULL DEFAULT '',
                        createdAtMs INTEGER NOT NULL DEFAULT 0
                    )
                """.trimIndent())
            }
        }

        val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE holidays ADD COLUMN endDate TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE holidays ADD COLUMN nameEn TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE holidays ADD COLUMN holidayType TEXT NOT NULL DEFAULT 'NATIONAL'")
                db.execSQL("ALTER TABLE holidays ADD COLUMN status TEXT NOT NULL DEFAULT 'CONFIRMED'")
                db.execSQL("ALTER TABLE holidays ADD COLUMN sourceName TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE holidays ADD COLUMN sourceUrl TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE holidays ADD COLUMN originalDate TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE holidays ADD COLUMN uidKey TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE holidays ADD COLUMN isCompanyException INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE holidays ADD COLUMN isManuallyModified INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE holidays ADD COLUMN confirmedByAdminName TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE holidays ADD COLUMN lastUpdatedAt INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE holidays ADD COLUMN notes TEXT NOT NULL DEFAULT ''")
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS holiday_audit_logs (
                        id TEXT NOT NULL PRIMARY KEY,
                        holidayUidKey TEXT NOT NULL DEFAULT '',
                        holidayName TEXT NOT NULL DEFAULT '',
                        holidayDate TEXT NOT NULL DEFAULT '',
                        action TEXT NOT NULL DEFAULT '',
                        adminName TEXT NOT NULL DEFAULT '',
                        details TEXT NOT NULL DEFAULT '',
                        previousValue TEXT NOT NULL DEFAULT '',
                        newValue TEXT NOT NULL DEFAULT '',
                        timestamp INTEGER NOT NULL DEFAULT 0
                    )
                """.trimIndent())
                db.execSQL("ALTER TABLE salary_profiles ADD COLUMN sickLeaveDeductionRate REAL NOT NULL DEFAULT 0.75")
                db.execSQL("ALTER TABLE monthly_salary_snapshots ADD COLUMN sickLeaveDeductionRate REAL NOT NULL DEFAULT 0.75")
                db.execSQL("ALTER TABLE local_leave_records ADD COLUMN deductedDays INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE local_leave_records ADD COLUMN weekendDaysCount INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE local_leave_records ADD COLUMN officialHolidayDaysCount INTEGER NOT NULL DEFAULT 0")
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "attendance_pro.db"
                )
                    .addMigrations(MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11, MIGRATION_11_12)
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .fallbackToDestructiveMigrationOnDowngrade(dropAllTables = true)
                    .addCallback(DatabaseCallback())
                    .build()
                INSTANCE = instance
                instance
            }
        }

        private class DatabaseCallback : RoomDatabase.Callback() {
            override fun onCreate(db: SupportSQLiteDatabase) {
                super.onCreate(db)
                INSTANCE?.let { database ->
                    CoroutineScope(Dispatchers.IO).launch {
                        seedDefaultSymbols(database)
                        ensureDefaultSalaryProfile(database)
                    }
                }
            }
        }

        suspend fun seedDefaultSymbols(database: AppDatabase) {
            seedMutex.withLock {
                try {
                    val symbolDao = database.symbolDao()
                    symbolDao.deleteRemovedSystemSymbols()
                    val existing = symbolDao.getAllSymbolsList()
                    if (existing.isEmpty()) {
                        symbolDao.insertMissingSymbols(AttendanceSymbolItem.DEFAULT_SYMBOLS)
                    } else if (existing.none {
                            it.resolveCategory() == AttendanceSymbolItem.CAT_HALF_DAY ||
                                it.code.equals("HD", ignoreCase = true)
                        }
                    ) {
                        AttendanceSymbolItem.DEFAULT_SYMBOLS.find { it.code == "HD" }?.let { halfDay ->
                            symbolDao.insertMissingSymbols(listOf(halfDay))
                        }
                    }
                    database.attendanceDao().migrateOvernightStatusToNs()
                } catch (_: Exception) {
                }
            }
        }

        suspend fun ensureDefaultSalaryProfile(database: AppDatabase) {
            seedMutex.withLock {
                try {
                    val salaryDao = database.salaryDao()
                    if (salaryDao.getSalaryProfileDirect(0L) == null) {
                        salaryDao.upsertSalaryProfile(SalaryProfile(employeeId = 0L))
                    }
                } catch (_: Exception) {
                }
            }
        }
    }
}
