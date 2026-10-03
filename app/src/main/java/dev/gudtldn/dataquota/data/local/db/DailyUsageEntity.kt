package dev.gudtldn.dataquota.data.local.db

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.time.LocalDate

/** 하루가 끝나(자정 경과) 확정된 일별 사용 기록입니다. [dev.gudtldn.dataquota.domain.model.DailyRecord]와 1:1로 대응합니다. */
@Entity(tableName = "daily_usage")
data class DailyUsageEntity(
    @PrimaryKey val date: LocalDate,
    val usedBytes: Long,
    val allowanceBytes: Long,
    val carriedInBytes: Long = 0,
    val borrowedBytes: Long = 0,
)
