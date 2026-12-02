package com.example.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.model.MonthlySalarySnapshot
import com.example.data.model.SalaryItemEntity
import com.example.data.model.SalaryProfile
import kotlinx.coroutines.flow.Flow

@Dao
interface SalaryDao {

    // Per-employee & Template Salary Profiles (employeeId = 0L is global template)
    @Query("SELECT * FROM salary_profiles ORDER BY employeeId ASC")
    fun getAllSalaryProfiles(): Flow<List<SalaryProfile>>

    @Query("SELECT * FROM salary_profiles ORDER BY employeeId ASC")
    suspend fun getAllSalaryProfilesList(): List<SalaryProfile>

    @Query("SELECT * FROM salary_profiles WHERE employeeId = :employeeId LIMIT 1")
    fun getSalaryProfileForEmployee(employeeId: Long): Flow<SalaryProfile?>

    @Query("SELECT * FROM salary_profiles WHERE employeeId = :employeeId LIMIT 1")
    suspend fun getSalaryProfileDirect(employeeId: Long = 0L): SalaryProfile?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSalaryProfile(profile: SalaryProfile)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSalaryProfiles(profiles: List<SalaryProfile>)

    @Query("DELETE FROM salary_profiles WHERE employeeId = :employeeId AND employeeId > 0")
    suspend fun deleteSalaryProfileForEmployee(employeeId: Long)

    // Dynamic Salary Items (employeeId = 0L applies to all, > 0L specific employee)
    @Query("SELECT * FROM salary_items ORDER BY isDeduction ASC, createdAt ASC")
    fun getAllSalaryItems(): Flow<List<SalaryItemEntity>>

    @Query("SELECT * FROM salary_items ORDER BY isDeduction ASC, createdAt ASC")
    suspend fun getAllSalaryItemsList(): List<SalaryItemEntity>

    @Query("SELECT * FROM salary_items WHERE cloudId = :cloudId LIMIT 1")
    suspend fun getSalaryItemByCloudId(cloudId: String): SalaryItemEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSalaryItem(item: SalaryItemEntity): Long

    @Update
    suspend fun updateSalaryItem(item: SalaryItemEntity)

    @Delete
    suspend fun deleteSalaryItem(item: SalaryItemEntity)

    @Query("DELETE FROM salary_items WHERE id = :id")
    suspend fun deleteSalaryItemById(id: Long)

    @Query("DELETE FROM salary_items WHERE employeeId = :employeeId")
    suspend fun deleteSalaryItemsForEmployee(employeeId: Long)

    // Historical Monthly Snapshots & Payslip Comparison (keyed by "${employeeId}_${month}")
    @Query("SELECT * FROM monthly_salary_snapshots ORDER BY month DESC")
    fun getAllSnapshots(): Flow<List<MonthlySalarySnapshot>>

    @Query("SELECT * FROM monthly_salary_snapshots ORDER BY month ASC")
    suspend fun getAllSnapshotsList(): List<MonthlySalarySnapshot>

    @Query("SELECT * FROM monthly_salary_snapshots WHERE employeeId = :employeeId AND month = :month LIMIT 1")
    fun getSnapshotForEmployeeAndMonth(employeeId: Long, month: String): Flow<MonthlySalarySnapshot?>

    @Query("SELECT * FROM monthly_salary_snapshots WHERE employeeId = :employeeId AND month = :month LIMIT 1")
    suspend fun getSnapshotForEmployeeAndMonthDirect(employeeId: Long, month: String): MonthlySalarySnapshot?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSnapshot(snapshot: MonthlySalarySnapshot)

    @Query("DELETE FROM monthly_salary_snapshots WHERE employeeId = :employeeId")
    suspend fun deleteSnapshotsForEmployee(employeeId: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSalaryItemsList(items: List<SalaryItemEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSnapshotsList(snapshots: List<MonthlySalarySnapshot>)

    @Query("DELETE FROM salary_profiles")
    suspend fun clearAllSalaryProfiles()

    @Query("DELETE FROM salary_items")
    suspend fun clearAllSalaryItems()

    @Query("DELETE FROM monthly_salary_snapshots")
    suspend fun clearAllSnapshots()
}
