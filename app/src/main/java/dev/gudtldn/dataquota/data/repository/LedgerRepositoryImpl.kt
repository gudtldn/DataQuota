package dev.gudtldn.dataquota.data.repository

import dev.gudtldn.dataquota.data.local.db.LedgerDao
import dev.gudtldn.dataquota.data.local.db.LedgerEntity
import dev.gudtldn.dataquota.domain.model.LedgerEntry
import dev.gudtldn.dataquota.domain.repository.LedgerRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LedgerRepositoryImpl @Inject constructor(
    private val ledgerDao: LedgerDao,
) : LedgerRepository {

    override fun observeLedger(cycleStart: LocalDate, cycleEnd: LocalDate): Flow<List<LedgerEntry>> {
        return ledgerDao.observeRange(cycleStart, cycleEnd.minusDays(1)).map { entities ->
            entities.map { it.toDomain() }
        }
    }

    override suspend fun addEntry(entry: LedgerEntry) {
        ledgerDao.insert(entry.toEntity())
    }

    private fun LedgerEntity.toDomain() = LedgerEntry(
        id = id, date = date, type = type, bytes = bytes, memo = memo,
        createdAt = Instant.ofEpochMilli(createdAt),
    )

    private fun LedgerEntry.toEntity() = LedgerEntity(
        id = id, date = date, type = type, bytes = bytes, memo = memo,
        createdAt = createdAt.toEpochMilli(),
    )
}
