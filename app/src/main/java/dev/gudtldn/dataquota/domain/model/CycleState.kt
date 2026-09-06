package dev.gudtldn.dataquota.domain.model

import java.time.LocalDate

/**
 * 하나의 청구 주기 상태. [dev.gudtldn.dataquota.domain.policy.QuotaPolicy]와 UseCase들이
 * 참조하는 유일한 입력 모델이다. 이 클래스는 데이터만 담고, 날짜 계산은 [CycleCalculator]에 위임한다.
 */
data class CycleState(
    val cycleStart: LocalDate,
    /** 다음 주기 시작일과 동일 (exclusive). */
    val cycleEnd: LocalDate,
    val monthlyQuotaBytes: Long,
    /** 주기 시작일부터 지금까지의 누적 사용량. */
    val cumulativeUsedBytes: Long,
    val dailyRecords: List<DailyRecord> = emptyList(),
    val ledger: List<LedgerEntry> = emptyList(),
)

/** 하루치 확정 기록. Room의 DailyUsageEntity와 1:1 대응하지만 domain은 Room을 모른다. */
data class DailyRecord(
    val date: LocalDate,
    val usedBytes: Long,
    val allowanceBytes: Long,
    val carriedInBytes: Long = 0,
    val borrowedBytes: Long = 0,
)
