package dev.gudtldn.dataquota.domain.usecase

import dev.gudtldn.dataquota.domain.model.CycleCalculator
import dev.gudtldn.dataquota.domain.model.CycleState
import dev.gudtldn.dataquota.domain.model.LedgerEntry
import dev.gudtldn.dataquota.domain.model.LedgerType
import dev.gudtldn.dataquota.domain.repository.LedgerRepository
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject

/**
 * 미래 날짜에서 데이터를 미리 끌어와 오늘 몫을 늘린다.
 *
 * 원장에 두 항목을 남긴다: 오늘 날짜의 BANKED(오늘 몫 증가) + 주기 마지막 날의 BORROWED(그만큼 상환).
 * "마지막 날에서 갚는다"는 단순화된 설계 선택이다 — 특정 미래 날짜 하나를 골라야 하는데,
 * 매일 조금씩 나눠 갚는 방식은 재분배 로직과 상호작용이 복잡해지므로 이번 범위에서는 배제했다.
 *
 * 이 UseCase의 효과는 [dev.gudtldn.dataquota.domain.policy.FixedWithLedgerPolicy]에서만 실제로 나타난다
 * (DynamicRedistributionPolicy는 원장을 읽지 않고 누적 사용량만으로 매일 재계산하기 때문).
 */
class BorrowFromFutureUseCase @Inject constructor(
    private val ledgerRepository: LedgerRepository,
) {
    suspend operator fun invoke(
        cycle: CycleState,
        today: LocalDate,
        bytes: Long,
        minGuaranteedBytesPerDay: Long,
    ): Result<Unit> {
        if (!canBorrow(cycle, today, bytes, minGuaranteedBytesPerDay)) {
            return Result.failure(
                IllegalStateException("차용 후 남은 날의 평균 할당이 최소 보장량 아래로 내려가 허용되지 않습니다.")
            )
        }
        val now = Instant.now()
        val borrowFromDate = cycle.cycleEnd.minusDays(1)
        ledgerRepository.addEntry(
            LedgerEntry(date = today, type = LedgerType.BANKED, bytes = bytes, memo = "차용", createdAt = now)
        )
        ledgerRepository.addEntry(
            LedgerEntry(date = borrowFromDate, type = LedgerType.BORROWED, bytes = bytes, memo = "차용 상환", createdAt = now)
        )
        return Result.success(Unit)
    }

    companion object {
        /**
         * [bytes]를 오늘 차용했을 때, 남은(오늘 제외) 날들의 평균 할당이 [minGuaranteedBytesPerDay]
         * 이상으로 유지되는지 순수하게 검증한다.
         */
        fun canBorrow(cycle: CycleState, today: LocalDate, bytes: Long, minGuaranteedBytesPerDay: Long): Boolean {
            val remainingDaysInclusive = CycleCalculator.remainingDaysInclusive(cycle.cycleEnd, today)
            val remainingDaysAfterToday = remainingDaysInclusive - 1
            if (remainingDaysAfterToday <= 0) return false // 마지막 날엔 빌려올 미래가 없다

            val remainingQuota = cycle.monthlyQuotaBytes - cycle.cumulativeUsedBytes
            val quotaAfterBorrow = remainingQuota - bytes
            if (quotaAfterBorrow < 0) return false // 남은 총량보다 많이 빌릴 수 없다

            val averagePerDayAfterBorrow = quotaAfterBorrow / remainingDaysAfterToday
            return averagePerDayAfterBorrow >= minGuaranteedBytesPerDay
        }
    }
}
