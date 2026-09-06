package dev.gudtldn.dataquota.data.local.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

@Dao
interface LedgerDao {
    @Insert
    suspend fun insert(entity: LedgerEntity): Long

    @Query("SELECT * FROM ledger WHERE date BETWEEN :start AND :end")
    fun observeRange(start: LocalDate, end: LocalDate): Flow<List<LedgerEntity>>
}
