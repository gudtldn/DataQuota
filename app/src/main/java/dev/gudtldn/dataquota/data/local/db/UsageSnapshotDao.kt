package dev.gudtldn.dataquota.data.local.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface UsageSnapshotDao {
    @Insert
    suspend fun insert(entity: UsageSnapshotEntity): Long

    /** 특정 주기의 가장 최근 스냅샷을 구합니다. 없으면 null이며, 아직 폴링을 한 번도 못 했다는 뜻입니다. */
    @Query("SELECT * FROM usage_snapshot WHERE cycleStartMs = :cycleStartMs ORDER BY timestampMs DESC LIMIT 1")
    suspend fun latest(cycleStartMs: Long): UsageSnapshotEntity?

    @Query("SELECT * FROM usage_snapshot WHERE timestampMs BETWEEN :startMs AND :endMs ORDER BY timestampMs ASC")
    fun observeBetween(startMs: Long, endMs: Long): Flow<List<UsageSnapshotEntity>>

    /** 주기가 끝나면 이전 주기의 스냅샷은 필요 없으므로 정리합니다(무한정 쌓이는 것을 방지). */
    @Query("DELETE FROM usage_snapshot WHERE cycleStartMs < :cycleStartMs")
    suspend fun deleteOlderCycles(cycleStartMs: Long)
}
