package com.example.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.model.Employee
import kotlinx.coroutines.flow.Flow

@Dao
interface EmployeeDao {

    @Query("SELECT * FROM employees ORDER BY isActive DESC, name ASC")
    fun getAllEmployees(): Flow<List<Employee>>

    @Query("SELECT * FROM employees WHERE isActive = 1 ORDER BY name ASC")
    fun getActiveEmployees(): Flow<List<Employee>>

    @Query("SELECT * FROM employees WHERE id = :id LIMIT 1")
    fun getEmployeeById(id: Long): Flow<Employee?>

    @Query("SELECT * FROM employees WHERE id = :id LIMIT 1")
    suspend fun getEmployeeByIdDirect(id: Long): Employee?

    @Query("""
        SELECT * FROM employees 
        WHERE name LIKE '%' || :query || '%' 
           OR code LIKE '%' || :query || '%' 
           OR department LIKE '%' || :query || '%' 
           OR phone LIKE '%' || :query || '%'
        ORDER BY isActive DESC, name ASC
    """)
    fun searchEmployees(query: String): Flow<List<Employee>>

    @Query("SELECT DISTINCT department FROM employees WHERE department != '' ORDER BY department ASC")
    fun getAllDepartments(): Flow<List<String>>

    @Query("SELECT * FROM employees ORDER BY id ASC")
    suspend fun getAllEmployeesList(): List<Employee>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEmployee(employee: Employee): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEmployeesList(employees: List<Employee>)

    @Update
    suspend fun updateEmployee(employee: Employee)

    @Delete
    suspend fun deleteEmployee(employee: Employee)

    @Query("DELETE FROM employees WHERE id = :id")
    suspend fun deleteEmployeeById(id: Long)

    @Query("DELETE FROM employees")
    suspend fun clearAllEmployees()

    @Query("SELECT * FROM employees WHERE UPPER(code) = UPPER(:code) LIMIT 1")
    suspend fun getEmployeeByCodeDirect(code: String): Employee?

    @Query("DELETE FROM employees WHERE UPPER(code) != UPPER(:keepCode)")
    suspend fun deleteEmployeesExceptCode(keepCode: String)
}
