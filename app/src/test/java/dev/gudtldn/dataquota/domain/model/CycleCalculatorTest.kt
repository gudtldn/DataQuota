package dev.gudtldn.dataquota.domain.model

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class CycleCalculatorTest {

    // --- totalDaysInCycle: 윤년/월 길이 ---

    @Test
    fun februaryOfNonLeapYearHas28Days() {
        val start = LocalDate.of(2027, 2, 1)
        val end = CycleCalculator.resolveCycleEnd(start)
        assertEquals(28, CycleCalculator.totalDaysInCycle(start, end))
    }

    @Test
    fun februaryOfLeapYearHas29Days() {
        val start = LocalDate.of(2028, 2, 1)
        val end = CycleCalculator.resolveCycleEnd(start)
        assertEquals(29, CycleCalculator.totalDaysInCycle(start, end))
    }

    @Test
    fun cycleStartingOn28thCoversNonLeapFebruaryIn28Days() {
        val start = LocalDate.of(2027, 2, 28)
        val end = LocalDate.of(2027, 3, 28)
        assertEquals(28, CycleCalculator.totalDaysInCycle(start, end))
    }

    @Test
    fun cycleStartingOn28thCoversLeapFebruaryIn29Days() {
        val start = LocalDate.of(2028, 2, 28)
        val end = LocalDate.of(2028, 3, 28)
        assertEquals(29, CycleCalculator.totalDaysInCycle(start, end))
    }

    @Test
    fun cycleOf31DayMonthHas31Days() {
        val start = LocalDate.of(2027, 1, 1)
        val end = CycleCalculator.resolveCycleEnd(start)
        assertEquals(31, CycleCalculator.totalDaysInCycle(start, end))
    }

    @Test
    fun cycleOf30DayMonthHas30Days() {
        val start = LocalDate.of(2027, 4, 1)
        val end = CycleCalculator.resolveCycleEnd(start)
        assertEquals(30, CycleCalculator.totalDaysInCycle(start, end))
    }

    // --- resolveCycleStart: 월 넘김 ---

    @Test
    fun referenceBeforeStartDayResolvesToPreviousMonth() {
        // cycleStartDay=28, 2026-03-15는 아직 이번 달 28일 전이므로 2026-02-28이 주기 시작
        val result = CycleCalculator.resolveCycleStart(LocalDate.of(2026, 3, 15), cycleStartDay = 28)
        assertEquals(LocalDate.of(2026, 2, 28), result)
    }

    @Test
    fun referenceAfterStartDayResolvesToThisMonth() {
        val result = CycleCalculator.resolveCycleStart(LocalDate.of(2026, 3, 30), cycleStartDay = 28)
        assertEquals(LocalDate.of(2026, 3, 28), result)
    }

    @Test
    fun referenceOnStartDayResolvesToThatDay() {
        val result = CycleCalculator.resolveCycleStart(LocalDate.of(2026, 3, 28), cycleStartDay = 28)
        assertEquals(LocalDate.of(2026, 3, 28), result)
    }

    // --- remainingDaysInclusive ---

    @Test
    fun remainingDaysOnFirstDayEqualsTotalDays() {
        val start = LocalDate.of(2028, 2, 1)
        val end = CycleCalculator.resolveCycleEnd(start)
        val remaining = CycleCalculator.remainingDaysInclusive(end, today = start)
        assertEquals(CycleCalculator.totalDaysInCycle(start, end), remaining)
    }

    @Test
    fun remainingDaysOnLastDayIsOne() {
        val start = LocalDate.of(2027, 2, 1)
        val end = CycleCalculator.resolveCycleEnd(start) // 2027-03-01
        val lastDay = end.minusDays(1) // 2027-02-28
        assertEquals(1, CycleCalculator.remainingDaysInclusive(end, today = lastDay))
    }
}
