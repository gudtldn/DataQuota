package dev.gudtldn.dataquota.data.repository

import dev.gudtldn.dataquota.data.local.db.BlockEventDao
import dev.gudtldn.dataquota.data.local.db.BlockEventEntity
import dev.gudtldn.dataquota.domain.model.BlockReason
import dev.gudtldn.dataquota.domain.repository.BlockEventRepository
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class BlockEventRepositoryImpl @Inject constructor(
    private val blockEventDao: BlockEventDao,
) : BlockEventRepository {

    override suspend fun start(reason: BlockReason, engineId: String, at: Instant): Long =
        blockEventDao.insert(
            BlockEventEntity(startedAt = at.toEpochMilli(), reason = reason.name, engineId = engineId)
        )

    override suspend fun close(id: Long, at: Instant) {
        blockEventDao.close(id, at.toEpochMilli())
    }
}
