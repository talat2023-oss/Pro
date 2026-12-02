package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.data.model.AttendanceRecord
import kotlinx.coroutines.flow.Flow

@Dao
interface AttendanceDao {

    @Query("""
        SELECT * FROM attendance_records 
        WHERE employeeId = :employeeId AND date LIKE :monthPrefix || '%' 
        ORDER BY date ASC
    """)
    fun getRecordsForEmployeeAndMonth(employeeId: Long, monthPrefix: String): Flow<List<AttendanceRecord>>

    @Query("""
        SELECT * FROM attendance_records 
        WHERE date LIKE :monthPrefix || '%' 
        ORDER BY date ASC, employeeId ASC
    """)
    fun getRecordsForMonth(monthPrefix: String): Flow<List<AttendanceRecord>>

    @Query("SELECT * FROM attendance_records WHERE date = :date")
    fun getRecordsForDate(date: String): Flow<List<AttendanceRecord>>

    @Query("SELECT * FROM attendance_records WHERE employeeId = :employeeId AND date = :date LIMIT 1")
    suspend fun getRecord(employeeId: Long, date: String): AttendanceRecord?

    @Query("""
        SELECT * FROM attendance_records 
        WHERE date LIKE :monthPrefix || '%' 
          AND (
            hasOvertime = 1 OR hasNightShift = 1 
            OR isOvernightWork = 1 OR isSaturdayWork = 1 
            OR isFridayWork = 1 OR isOfficialHolidayWork = 1
            OR status IN ('OT', 'O', 'Ns', 'NS', 'ON', 'SAT', 'FRI', 'OH') 
            OR overtimeHours > 0 OR nightShiftHours > 0
          )
        ORDER BY date DESC
    """)
    fun getOvertimeAndNightShiftRecords(monthPrefix: String): Flow<List<AttendanceRecord>>

    @Query("""
        SELECT * FROM attendance_records 
        WHERE date LIKE :yearPrefix || '%' 
        ORDER BY date ASC, employeeId ASC
    """)
    fun getRecordsForYear(yearPrefix: String): Flow<List<AttendanceRecord>>

    @Query("SELECT * FROM attendance_records ORDER BY date ASC")
    fun getAllRecords(): Flow<List<AttendanceRecord>>

    @Query("SELECT * FROM attendance_records ORDER BY date ASC")
    suspend fun getAllRecordsList(): List<AttendanceRecord>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrUpdate(record: AttendanceRecord): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrUpdateAll(records: List<AttendanceRecord>)

    @Query("DELETE FROM attendance_records WHERE id = :id")
    suspend fun deleteRecord(id: Long)

    @Query("DELETE FROM attendance_records WHERE employeeId = :employeeId AND date = :date")
    suspend fun deleteRecordByEmployeeAndDate(employeeId: Long, date: String)

    @Query("DELETE FROM attendance_records WHERE employeeId = :employeeId")
    suspend fun deleteRecordsForEmployee(employeeId: Long)

    @Query("UPDATE attendance_records SET status = 'Ns', isOvernightWork = 1 WHERE status = 'ON'")
    suspend fun migrateOvernightStatusToNs()

    @Query("UPDATE attendance_records SET status = :newCode WHERE status = :oldCode OR UPPER(status) = UPPER(:oldCode)")
    suspend fun renameStatusCode(oldCode: String, newCode: String)

    @Query("DELETE FROM attendance_records")
    suspend fun clearAllAttendance()

    @Query("SELECT * FROM attendance_records WHERE employeeId = :employeeId AND date LIKE :monthPrefix || '%' ORDER BY date ASC")
    suspend fun getRecordsForEmployeeAndMonthList(employeeId: Long, monthPrefix: String): List<AttendanceRecord>

    @Query("DELETE FROM attendance_records WHERE employeeId = :employeeId AND date LIKE :monthPrefix || '%'")
    suspend fun deleteRecordsForEmployeeAndMonth(employeeId: Long, monthPrefix: String)

    @Query("DELETE FROM attendance_records WHERE date = :date")
    suspend fun deleteRecordsForDate(date: String)

    @Query("DELETE FROM attendance_records WHERE date LIKE :monthPrefix || '%'")
    suspend fun deleteRecordsForMonth(monthPrefix: String)

    @Query("SELECT DISTINCT SUBSTR(date, 1, 7) FROM attendance_records WHERE employeeId = :employeeId AND LENGTH(date) >= 7")
    suspend fun getDistinctMonthsForEmployee(employeeId: Long): List<String>

    @Query("SELECT DISTINCT SUBSTR(date, 1, 7) FROM attendance_records WHERE LENGTH(date) >= 7")
    suspend fun getAllDistinctMonths(): List<String>
}
