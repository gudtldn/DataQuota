package dev.gudtldn.dataquota.domain.model

import java.time.Instant
import java.time.LocalDate

/**
 * 원장 항목의 종류.
 * - [BANKED]: 오늘 아낀 몫을 저축(재분배)한 기록. 해당 날짜의 할당을 늘린다.
 * - [BORROWED]: 미래 몫을 미리 끌어 쓴 기록. 해당 날짜의 할당을 줄인다.
 * - [MANUAL_OFFSET]: 통신사 집계와의 오차를 사용자가 수동으로 보정한 기록. 부호(+/-)를 그대로 반영한다.
 */
enum class LedgerType { BANKED, BORROWED, MANUAL_OFFSET }

data class LedgerEntry(
    val id: Long = 0,
    val date: LocalDate,
    val type: LedgerType,
    val bytes: Long,
    val memo: String? = null,
    val createdAt: Instant,
)
