package dev.gudtldn.dataquota.data.local.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * 폴링 시점의 셀룰러 누적 바이트 스냅샷입니다. 일별 사용량은 이 스냅샷들의 차분으로 유도합니다
 * (짧은 구간을 NetworkStatsManager에 직접 질의하면 버킷 보간 오차가 커지기 때문 — 자세한 근거는
 * docs/DevelopmentPlan.md 2-1절 참고).
 *
 * 감시 주기마다 "이 주기의 가장 최근 스냅샷"을 찾으므로 (주기, 시각) 순서로 인덱스를 둡니다(DB 버전 2).
 */
@Entity(tableName = "usage_snapshot", indices = [Index(value = ["cycleStartMs", "timestampMs"])])
data class UsageSnapshotEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestampMs: Long,
    val cycleStartMs: Long,
    val cumulativeBytes: Long,
)
