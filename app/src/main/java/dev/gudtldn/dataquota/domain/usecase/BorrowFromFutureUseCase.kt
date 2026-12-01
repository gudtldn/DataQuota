package dev.gudtldn.dataquota.domain.usecase

import dev.gudtldn.dataquota.domain.model.CycleCalculator
import dev.gudtldn.dataquota.domain.model.CycleState
import dev.gudtldn.dataquota.domain.model.LedgerEntry
import dev.gudtldn.dataquota.domain.model.LedgerType
import dev.gudtldn.dataquota.domain.policy.DynamicRedistributionPolicy
import dev.gudtldn.dataquota.domain.policy.QuotaPolicy
import dev.gudtldn.dataquota.domain.repository.LedgerRepository
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject

/**
 * 미래 날짜의 몫을 미리 끌어와서 오늘 한도를 올립니다.
 *
 * 원장에는 오늘 날짜의 BORROWED 항목 하나만 남깁니다. 이후 날짜의 몫은 정책이 매일 "남은 총량 / 남은 일수"로
 * 다시 계산하므로, 오늘 더 쓴 만큼 다음 날부터 자동으로 줄어듭니다. 그래서 상환 기록은 필요하지 않습니다.
 */
class BorrowFromFutureUseCase @Inject constructor(
    private val ledgerRepository: LedgerRepository,
) {
    suspend operator fun invoke(
        cycle: CycleState,
        today: LocalDate,
        bytes: Long,
        minGuaranteedBytesPerDay: Long,
        policy: QuotaPolicy,
    ): Result<Unit> {
        if (!canBorrow(cycle, today, bytes, minGuaranteedBytesPerDay, policy)) {
            return Result.failure(
                IllegalStateException("차용 후 남은 날의 평균 할당이 최소 보장량 아래로 내려가서 허용되지 않습니다.")
            )
        }
        ledgerRepository.addEntry(
            LedgerEntry(date = today, type = LedgerType.BORROWED, bytes = bytes, memo = "차용", createdAt = Instant.now())
        )
        return Result.success(Unit)
    }

    companion object {
        /**
         * [bytes]를 오늘 차용했을 때, 오늘 한도를 모두 쓰고 나서 남는 총량을 남은 날(오늘 제외)로 나눈 평균이
         * [minGuaranteedBytesPerDay] 이상으로 유지되는지 확인합니다. 오늘 이미 차용한 양도 한도에 포함해서 계산합니다.
         */
        fun canBorrow(
            cycle: CycleState,
            today: LocalDate,
            bytes: Long,
            minGuaranteedBytesPerDay: Long,
            policy: QuotaPolicy,
        ): Boolean {
            if (bytes <= 0) return false

            val remainingDaysAfterToday = CycleCalculator.remainingDaysInclusive(cycle.cycleEnd, today) - 1
            if (remainingDaysAfterToday <= 0) return false // 마지막 날에는 빌려올 미래가 없습니다.

            val remainingQuota = DynamicRedistributionPolicy.remainingQuotaAtStartOf(cycle, today)
            val capAfterBorrow = policy.computeDailyAllowance(cycle, today) + bytes
            val quotaAfterToday = remainingQuota - capAfterBorrow
            if (quotaAfterToday < 0) return false // 남은 총량보다 많이 빌릴 수 없습니다.

            // 마지막 날 예비분은 끝까지 쓰지 않는 양이므로, 남은 날에 실제로 나눠 줄 수 있는 양에서 뺍니다.
            val usableAfterToday = quotaAfterToday - cycle.lastDayReserveBytes
            return usableAfterToday / remainingDaysAfterToday >= minGuaranteedBytesPerDay
        }

        /** 최소 보장량의 기본값입니다. 차용분을 뺀 오늘 기본 몫의 절반입니다. */
        fun defaultMinGuaranteedBytesPerDay(cycle: CycleState, today: LocalDate, policy: QuotaPolicy): Long {
            val baseAllowance = policy.computeDailyAllowance(cycle.copy(ledger = emptyList()), today)
            return baseAllowance / 2
        }
    }
}
