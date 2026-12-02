package com.example.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.model.AttendanceSymbolItem
import kotlinx.coroutines.flow.Flow

@Dao
interface SymbolDao {

    @Query("SELECT * FROM attendance_symbols ORDER BY sortOrder ASC, code ASC")
    fun getAllSymbols(): Flow<List<AttendanceSymbolItem>>

    @Query("SELECT * FROM attendance_symbols ORDER BY sortOrder ASC, code ASC")
    suspend fun getAllSymbolsList(): List<AttendanceSymbolItem>

    @Query("SELECT * FROM attendance_symbols WHERE code = :code LIMIT 1")
    suspend fun getSymbolByCode(code: String): AttendanceSymbolItem?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSymbol(symbol: AttendanceSymbolItem)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(symbols: List<AttendanceSymbolItem>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertMissingSymbols(symbols: List<AttendanceSymbolItem>)

    @Update
    suspend fun updateSymbol(symbol: AttendanceSymbolItem)

    @Delete
    suspend fun deleteSymbol(symbol: AttendanceSymbolItem)

    @Query("DELETE FROM attendance_symbols WHERE code = :code")
    suspend fun deleteSymbolByCode(code: String)

    @Query("DELETE FROM attendance_symbols WHERE isSystem = 1 AND code IN ('SAT', 'FRI', 'OH', 'OT', 'ON')")
    suspend fun deleteRemovedSystemSymbols()

    @Query("DELETE FROM attendance_symbols")
    suspend fun clearAllSymbols()
}
