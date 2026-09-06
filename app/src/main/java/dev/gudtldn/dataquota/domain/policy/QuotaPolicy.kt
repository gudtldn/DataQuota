package dev.gudtldn.dataquota.domain.policy

import dev.gudtldn.dataquota.domain.model.CycleState
import java.time.LocalDate

/**
 * 하루 데이터 할당량을 계산하는 정책. 구현체는 반드시 [CycleState]만 입력받는 순수 함수여야 한다
 * (Room·Flow 등 부수효과 없음) — 그래야 실기기 없이 JUnit으로 윤년/월경계까지 완전히 검증할 수 있다.
 */
interface QuotaPolicy {
    val id: String
    fun computeDailyAllowance(cycle: CycleState, date: LocalDate): Long
}
