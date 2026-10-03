package dev.gudtldn.dataquota.domain.repository

import dev.gudtldn.dataquota.domain.model.LedgerEntry
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

/** 원장(차용) 데이터의 출입구입니다. */
interface LedgerRepository {
    fun observeLedger(cycleStart: LocalDate, cycleEnd: LocalDate): Flow<List<LedgerEntry>>
    suspend fun addEntry(entry: LedgerEntry)
}
