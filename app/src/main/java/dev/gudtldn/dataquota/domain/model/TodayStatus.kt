package dev.gudtldn.dataquota.domain.model

import java.time.LocalDate

/**
 * 오늘 하루의 데이터 사용 상태입니다. 홈 화면(Phase 4)에 그대로 노출될 값들이지만,
 * 계산 자체는 [dev.gudtldn.dataquota.domain.usecase.GetTodayStatusUseCase]에서 순수하게 이뤄집니다.
 */
data class TodayStatus(
    val date: LocalDate,
    val allowanceBytes: Long,
    val usedBytes: Long,
    /** allowanceBytes - usedBytes. 초과 시 음수를 허용합니다(할당을 넘겼다는 사실 자체가 정보). */
    val remainingBytes: Long,
    /** 주기 경과율입니다(0.0~1.0). */
    val cycleProgressPercent: Float,
    /** 오늘까지의 페이스를 주기 전체로 외삽했을 때 예상되는 누적 사용량입니다. */
    val projectedCycleEndUsageBytes: Long,
    val isBlocked: Boolean,
)
