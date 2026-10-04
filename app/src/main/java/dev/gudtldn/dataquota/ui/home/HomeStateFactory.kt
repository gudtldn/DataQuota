package dev.gudtldn.dataquota.ui.home

import dev.gudtldn.dataquota.domain.model.CycleCalculator
import dev.gudtldn.dataquota.domain.model.CycleState
import dev.gudtldn.dataquota.domain.model.MonitorSettings
import dev.gudtldn.dataquota.domain.model.TodayStatus
import dev.gudtldn.dataquota.domain.policy.QuotaPolicy
import dev.gudtldn.dataquota.domain.usecase.BorrowFromFutureUseCase
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** 도메인 값들을 홈 화면 상태로 바꾸는 순수 함수입니다. ViewModel을 얇게 두고 JVM에서 테스트하려고 분리했습니다. */
object HomeStateFactory {

    /** 미리 빌리기 화면에 보여 줄 금액 선택지입니다. */
    val BORROW_STEPS: List<Long> = listOf(10_000_000L, 30_000_000L, 50_000_000L, 100_000_000L)

    fun create(
        cycle: CycleState,
        status: TodayStatus,
        settings: MonitorSettings,
        warnThresholdPercent: Int,
        today: LocalDate,
        now: Instant,
        policy: QuotaPolicy,
        permissions: PermissionState,
    ): HomeUiState {
        val graceUntil = settings.graceUnblockUntilMs
            .takeIf { it > 0 }
            ?.let { Instant.ofEpochMilli(it) }
            ?.takeIf { it.isAfter(now) }

        val totalDays = CycleCalculator.totalDaysInCycle(cycle.cycleStart, cycle.cycleEnd)
        val cycleDay = (ChronoUnit.DAYS.between(cycle.cycleStart, today) + 1).toInt().coerceIn(1, totalDays)

        val minGuaranteed = BorrowFromFutureUseCase.defaultMinGuaranteedBytesPerDay(cycle, today, policy)
        val borrowOptions = BORROW_STEPS.map { bytes ->
            BorrowOption(bytes, BorrowFromFutureUseCase.canBorrow(cycle, today, bytes, minGuaranteed, policy))
        }

        return HomeUiState(
            status = status,
            badge = HomeBadgePolicy.of(status, graceActive = graceUntil != null, warnThresholdPercent = warnThresholdPercent),
            cycleDay = cycleDay,
            cycleTotalDays = totalDays,
            monthlyQuotaBytes = settings.monthlyQuotaBytes,
            graceUntil = graceUntil,
            borrowOptions = borrowOptions,
            permissions = permissions,
        )
    }
}
