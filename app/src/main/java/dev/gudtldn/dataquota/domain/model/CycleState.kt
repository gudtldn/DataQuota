package dev.gudtldn.dataquota.domain.model

import java.time.LocalDate

/**
 * 하나의 청구 주기 상태입니다. [dev.gudtldn.dataquota.domain.policy.QuotaPolicy]와 UseCase들이
 * 참조하는 유일한 입력 모델이며, 데이터만 담고 날짜 계산은 [CycleCalculator]에 맡깁니다.
 */
data class CycleState(
    val cycleStart: LocalDate,
    /** 다음 주기 시작일과 같습니다(exclusive). */
    val cycleEnd: LocalDate,
    val monthlyQuotaBytes: Long,
    /** 주기 시작일부터 지금까지의 누적 사용량입니다. */
    val cumulativeUsedBytes: Long,
    val dailyRecords: List<DailyRecord> = emptyList(),
    val ledger: List<LedgerEntry> = emptyList(),
    /**
     * 통신사 집계와 맞추기 위한 사용량 보정값입니다. 부호가 있으며, 이미 사용한 양에 더해서 남은 총량에서 한 번만 뺍니다.
     * 일별 사용량에는 영향을 주지 않습니다.
     */
    val manualOffsetBytes: Long = 0,
    /**
     * 주기 마지막 날에 쓰지 않고 남겨 둘 양입니다. 마지막 날의 초과는 다음 날이 메워 주지 못하므로,
     * 측정 지연과 확인 간격 사이에 새는 양을 이만큼 미리 남겨 둡니다. 0이면 남은 양을 끝까지 씁니다.
     */
    val lastDayReserveBytes: Long = 0,
)

/** 하루치 확정 기록입니다. Room의 DailyUsageEntity와 1:1로 대응하지만 domain은 Room을 모릅니다. */
data class DailyRecord(
    val date: LocalDate,
    val usedBytes: Long,
    val allowanceBytes: Long,
)
