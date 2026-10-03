package dev.gudtldn.dataquota.domain.model

import java.time.Instant
import java.time.LocalDate

/**
 * 원장 항목의 종류입니다.
 * - [BORROWED]: 미래 날짜의 몫을 미리 끌어 쓴 기록입니다. 해당 날짜의 한도를 그만큼 올립니다.
 *   이후 날짜의 몫은 다음 날 재계산에서 자동으로 줄어들기 때문에 상환 기록은 따로 남기지 않습니다.
 */
enum class LedgerType { BORROWED }

data class LedgerEntry(
    val id: Long = 0,
    val date: LocalDate,
    val type: LedgerType,
    val bytes: Long,
    val memo: String? = null,
    val createdAt: Instant,
)
