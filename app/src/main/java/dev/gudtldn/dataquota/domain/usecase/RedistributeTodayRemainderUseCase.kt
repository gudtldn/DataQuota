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
 * 오늘 남은 몫을 남은(오늘 제외) 날짜들에 균등 분배해 원장에 BANKED 항목으로 남긴다.
 * [BorrowFromFutureUseCase]와 마찬가지로 [dev.gudtldn.dataquota.domain.policy.FixedWithLedgerPolicy]에서만
 * 실제 효과가 나타난다.
 */
class RedistributeTodayRemainderUseCase @Inject constructor(
    private val ledgerRepository: LedgerRepository,
) {
    suspend operator fun invoke(cycle: CycleState, today: LocalDate, todayRemainderBytes: Long): Result<Unit> {
        val remainingDaysAfterToday = CycleCalculator.remainingDaysInclusive(cycle.cycleEnd, today) - 1
        val share = perDayShare(todayRemainderBytes, remainingDaysAfterToday)
        if (share <= 0) {
            return Result.failure(IllegalStateException("재분배할 남은 날이 없거나 재분배량이 0입니다."))
        }

        val now = Instant.now()
        var date = today.plusDays(1)
        repeat(remainingDaysAfterToday) {
            ledgerRepository.addEntry(
                LedgerEntry(date = date, type = LedgerType.BANKED, bytes = share, memo = "재분배", createdAt = now)
            )
            date = date.plusDays(1)
        }
        return Result.success(Unit)
    }

    companion object {
        /**
         * [remainderBytes]를 [remainingDaysExcludingToday]일에 균등 분배했을 때 하루 몫.
         * 정수 나눗셈(버림)을 쓴다 — 나머지는 버려진다. 바이트 단위 오차는 MB 단위 할당량에 비해
         * 무시할 수 있는 수준이라 별도 이월 로직을 두지 않았다.
         */
        fun perDayShare(remainderBytes: Long, remainingDaysExcludingToday: Int): Long {
            if (remainingDaysExcludingToday <= 0) return 0
            return remainderBytes / remainingDaysExcludingToday
        }
    }
}
