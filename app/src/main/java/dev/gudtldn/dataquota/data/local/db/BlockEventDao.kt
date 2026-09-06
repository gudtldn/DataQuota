package dev.gudtldn.dataquota.data.local.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query

@Dao
interface BlockEventDao {
    @Insert
    suspend fun insert(entity: BlockEventEntity): Long

    @Query("UPDATE block_event SET endedAt = :endedAt WHERE id = :id")
    suspend fun close(id: Long, endedAt: Long)
}
