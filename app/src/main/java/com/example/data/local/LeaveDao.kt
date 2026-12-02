package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.data.model.LeaveAdjustmentEntity
import com.example.data.model.LeaveBalanceEntity
import com.example.data.model.LeaveFormArchiveEntity
import com.example.data.model.LocalLeaveRecordEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface LeaveDao {
    // Balances
    @Query("SELECT * FROM leave_balances ORDER BY year DESC, employeeCode ASC")
    fun getAllLeaveBalances(): Flow<List<LeaveBalanceEntity>>

    @Query("SELECT * FROM leave_balances ORDER BY year DESC, employeeCode ASC")
    suspend fun getAllLeaveBalancesList(): List<LeaveBalanceEntity>

    @Query("SELECT * FROM leave_balances WHERE employeeCode = :employeeCode AND year = :year LIMIT 1")
    suspend fun getLeaveBalanceDirect(employeeCode: String, year: Int): LeaveBalanceEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLeaveBalance(balance: LeaveBalanceEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLeaveBalances(balances: List<LeaveBalanceEntity>)

    @Query("DELETE FROM leave_balances WHERE employeeCode = :employeeCode AND year = :year")
    suspend fun deleteLeaveBalance(employeeCode: String, year: Int)

    @Query("DELETE FROM leave_balances")
    suspend fun clearAllLeaveBalances()

    // Adjustments
    @Query("SELECT * FROM leave_adjustments ORDER BY adjustmentDate DESC, createdAt DESC")
    fun getAllLeaveAdjustments(): Flow<List<LeaveAdjustmentEntity>>

    @Query("SELECT * FROM leave_adjustments ORDER BY adjustmentDate DESC, createdAt DESC")
    suspend fun getAllLeaveAdjustmentsList(): List<LeaveAdjustmentEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLeaveAdjustment(adjustment: LeaveAdjustmentEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLeaveAdjustments(adjustments: List<LeaveAdjustmentEntity>)

    @Query("DELETE FROM leave_adjustments WHERE id = :id")
    suspend fun deleteLeaveAdjustmentById(id: String)

    @Query("UPDATE leave_adjustments SET leaveType = :newCode WHERE leaveType = :oldCode OR UPPER(leaveType) = UPPER(:oldCode)")
    suspend fun renameAdjustmentLeaveType(oldCode: String, newCode: String)

    @Query("DELETE FROM leave_adjustments")
    suspend fun clearAllLeaveAdjustments()

    // Local Leave Records
    @Query("SELECT * FROM local_leave_records ORDER BY CASE WHEN status = 'PENDING' THEN 0 ELSE 1 END, updatedAtMs DESC, startDate DESC")
    fun getAllLocalLeaveRecords(): Flow<List<LocalLeaveRecordEntity>>

    @Query("SELECT * FROM local_leave_records ORDER BY updatedAtMs DESC, startDate DESC")
    suspend fun getAllLocalLeaveRecordsList(): List<LocalLeaveRecordEntity>

    @Query("SELECT * FROM local_leave_records WHERE id = :id LIMIT 1")
    suspend fun getLocalLeaveRecordById(id: String): LocalLeaveRecordEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLocalLeaveRecord(record: LocalLeaveRecordEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLocalLeaveRecords(records: List<LocalLeaveRecordEntity>)

    @Query("DELETE FROM local_leave_records WHERE id = :id")
    suspend fun deleteLocalLeaveRecordById(id: String)

    @Query("UPDATE local_leave_records SET leaveType = :newCode WHERE leaveType = :oldCode OR UPPER(leaveType) = UPPER(:oldCode)")
    suspend fun renameLeaveType(oldCode: String, newCode: String)

    @Query("DELETE FROM local_leave_records")
    suspend fun clearAllLocalLeaveRecords()

    // Immutable SHINSHIN Leave Form Archives
    @Query("SELECT * FROM leave_form_archives ORDER BY createdAtMs DESC")
    fun getAllLeaveFormArchives(): Flow<List<LeaveFormArchiveEntity>>

    @Query("SELECT * FROM leave_form_archives ORDER BY createdAtMs DESC")
    suspend fun getAllLeaveFormArchivesList(): List<LeaveFormArchiveEntity>

    @Query("SELECT * FROM leave_form_archives WHERE id = :id LIMIT 1")
    suspend fun getLeaveFormArchiveById(id: String): LeaveFormArchiveEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLeaveFormArchive(archive: LeaveFormArchiveEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLeaveFormArchives(archives: List<LeaveFormArchiveEntity>)

    @Query("DELETE FROM leave_form_archives WHERE id = :id")
    suspend fun deleteLeaveFormArchiveById(id: String)

    @Query("UPDATE leave_form_archives SET leaveType = :newCode WHERE leaveType = :oldCode OR UPPER(leaveType) = UPPER(:oldCode)")
    suspend fun renameArchiveLeaveType(oldCode: String, newCode: String)

    @Query("DELETE FROM leave_form_archives")
    suspend fun clearAllLeaveFormArchives()
}
