package com.example.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.model.Holiday
import com.example.data.model.HolidayAuditLogEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface HolidayDao {

    @Query("SELECT * FROM holidays ORDER BY date ASC")
    fun getAllHolidays(): Flow<List<Holiday>>

    @Query("SELECT * FROM holidays ORDER BY date ASC")
    suspend fun getAllHolidaysList(): List<Holiday>

    @Query("SELECT * FROM holidays WHERE date <= :date AND (CASE WHEN endDate = '' THEN date ELSE endDate END) >= :date LIMIT 1")
    suspend fun getHolidayByDate(date: String): Holiday?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHoliday(holiday: Holiday): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(holidays: List<Holiday>)

    @Update
    suspend fun updateHoliday(holiday: Holiday)

    @Delete
    suspend fun deleteHoliday(holiday: Holiday)

    @Query("DELETE FROM holidays WHERE id = :id")
    suspend fun deleteHolidayById(id: Long)

    @Query("DELETE FROM holidays")
    suspend fun clearAllHolidays()

    // Audit Logs
    @Query("SELECT * FROM holiday_audit_logs ORDER BY timestamp DESC")
    fun getAllHolidayAuditLogs(): Flow<List<HolidayAuditLogEntity>>

    @Query("SELECT * FROM holiday_audit_logs ORDER BY timestamp DESC")
    suspend fun getAllHolidayAuditLogsList(): List<HolidayAuditLogEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAuditLog(log: HolidayAuditLogEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAuditLogs(logs: List<HolidayAuditLogEntity>)

    @Query("DELETE FROM holiday_audit_logs")
    suspend fun clearAllAuditLogs()
}
