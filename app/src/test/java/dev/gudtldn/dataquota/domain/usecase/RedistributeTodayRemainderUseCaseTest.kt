package dev.gudtldn.dataquota.domain.usecase

import org.junit.Assert.assertEquals
import org.junit.Test

class RedistributeTodayRemainderUseCaseTest {

    @Test
    fun `균등히 나눠떨어지는 경우`() {
        assertEquals(30L, RedistributeTodayRemainderUseCase.perDayShare(remainderBytes = 90L, remainingDaysExcludingToday = 3))
    }

    @Test
    fun `나눠떨어지지 않으면 버림 처리한다`() {
        // 100 / 3 = 33.33... → 33 (나머지 1은 버려진다)
        assertEquals(33L, RedistributeTodayRemainderUseCase.perDayShare(remainderBytes = 100L, remainingDaysExcludingToday = 3))
    }

    @Test
    fun `남은 날이 0이면 0을 반환한다`() {
        assertEquals(0L, RedistributeTodayRemainderUseCase.perDayShare(remainderBytes = 100L, remainingDaysExcludingToday = 0))
    }

    @Test
    fun `남은 날이 음수여도 0을 반환한다`() {
        assertEquals(0L, RedistributeTodayRemainderUseCase.perDayShare(remainderBytes = 100L, remainingDaysExcludingToday = -1))
    }
}
