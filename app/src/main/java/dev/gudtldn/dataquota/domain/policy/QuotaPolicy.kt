package dev.gudtldn.dataquota.domain.policy

import dev.gudtldn.dataquota.domain.model.CycleState
import java.time.LocalDate

/**
 * 하루 데이터 할당량을 계산하는 정책입니다. 구현체는 반드시 [CycleState]만 입력받는 순수 함수여야 합니다
 * (Room, Flow 같은 부수효과 없음). 그래야 실기기 없이 JUnit으로 윤년과 월경계까지 모두 검증할 수 있습니다.
 */
interface QuotaPolicy {
    val id: String
    fun computeDailyAllowance(cycle: CycleState, date: LocalDate): Long
}
