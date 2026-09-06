package dev.gudtldn.dataquota.data.local.db

import androidx.room.Entity
import androidx.room.PrimaryKey
import dev.gudtldn.dataquota.domain.model.LedgerType
import java.time.LocalDate

/**
 * 차용/저축/수동보정 원장. [dev.gudtldn.dataquota.domain.model.LedgerEntry]와 대응하지만,
 * createdAt은 Instant 대신 epoch millis(Long)로 저장한다 — Converters에 Instant 변환까지
 * 추가하지 않고, 매핑 지점(리포지토리 구현체)에서만 Instant.toEpochMilli()로 변환해 책임을 좁혔다.
 */
@Entity(tableName = "ledger")
data class LedgerEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val date: LocalDate,
    val type: LedgerType,
    val bytes: Long,
    val memo: String? = null,
    val createdAt: Long,
)
