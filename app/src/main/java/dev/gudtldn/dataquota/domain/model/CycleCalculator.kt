package dev.gudtldn.dataquota.domain.model

import java.time.LocalDate

/**
 * 청구 주기(요금제 갱신 주기)의 경계와 일수를 계산하는 순수 함수 모음입니다.
 *
 * [cycleStartDay]는 반드시 1~28 사이 값이어야 합니다. `LocalDate.plusMonths(1)`은
 * dayOfMonth가 29 이상일 때만 "말일 클램핑"이 발생하므로(예: 1/31 + 1개월 = 2/28),
 * 28 이하로 제한해 두면 윤년·월 길이와 무관하게 항상 안전하게 달을 넘나들 수 있습니다.
 * 이 제약은 UI(설정 화면)에서 걸어야 하며, 여기서는 그 전제를 신뢰하고 계산만 합니다.
 */
object CycleCalculator {

    /**
     * [referenceDate]가 속한 주기의 시작일을 구합니다.
     * 예: cycleStartDay=28, referenceDate=2026-03-15 → 2026-02-28 (아직 이번 달 28일이 안 지났으므로 지난달 시작)
     * 예: cycleStartDay=28, referenceDate=2026-03-30 → 2026-03-28 (이번 달 28일이 지났으므로 이번 달 시작)
     */
    fun resolveCycleStart(referenceDate: LocalDate, cycleStartDay: Int): LocalDate {
        return if (referenceDate.dayOfMonth >= cycleStartDay) {
            referenceDate.withDayOfMonth(cycleStartDay)
        } else {
            referenceDate.minusMonths(1).withDayOfMonth(cycleStartDay)
        }
    }

    /** 주기 종료일(다음 주기 시작일과 동일, exclusive)을 구합니다. */
    fun resolveCycleEnd(cycleStart: LocalDate): LocalDate = cycleStart.plusMonths(1)

    /** 주기의 총 일수. 윤년 2월(29일)·30일 달·31일 달이 여기서 자동 반영됩니다. */
    fun totalDaysInCycle(cycleStart: LocalDate, cycleEnd: LocalDate): Int {
        return java.time.temporal.ChronoUnit.DAYS.between(cycleStart, cycleEnd).toInt()
    }

    /**
     * [today]를 포함해 주기 종료일 전까지 남은 일수.
     * 주기 마지막 날(today == cycleEnd.minusDays(1))이면 1을 반환합니다.
     */
    fun remainingDaysInclusive(cycleEnd: LocalDate, today: LocalDate): Int {
        val remaining = java.time.temporal.ChronoUnit.DAYS.between(today, cycleEnd).toInt()
        return remaining.coerceAtLeast(0)
    }
}
