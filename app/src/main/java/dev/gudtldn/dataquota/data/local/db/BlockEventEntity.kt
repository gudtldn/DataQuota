package dev.gudtldn.dataquota.data.local.db

import androidx.room.Entity
import androidx.room.PrimaryKey

/** 차단 이력. 디버깅·회고용 — "언제 왜 차단됐었는지"를 나중에 확인할 수 있게 남깁니다. */
@Entity(tableName = "block_event")
data class BlockEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val startedAt: Long,
    val endedAt: Long? = null,
    val reason: String,
    val engineId: String,
)
