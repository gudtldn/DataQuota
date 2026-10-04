package dev.gudtldn.dataquota.ui.home

import dev.gudtldn.dataquota.domain.model.CycleState
import dev.gudtldn.dataquota.domain.model.DailyRecord
import dev.gudtldn.dataquota.domain.model.MonitorSettings
import dev.gudtldn.dataquota.domain.policy.DynamicRedistributionPolicy
import dev.gudtldn.dataquota.domain.usecase.GetTodayStatusUseCase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class HomeStateFactoryTest {

    private val policy = DynamicRedistributionPolicy()
    private val now = Instant.parse("2027-01-10T10:00:00Z")

    private val settings = MonitorSettings(
        monthlyQuotaBytes = 3_100_000_000L,
        cycleStartDay = 1,
        blockingEnabled = true,
        manualOffsetBytes = 0,
        graceUnblockUntilMs = 0,
    )

    private fun cycleOf(vararg records: DailyRecord) = CycleState(
        cycleStart = LocalDate.of(2027, 1, 1),
        cycleEnd = LocalDate.of(2027, 2, 1),
        monthlyQuotaBytes = 3_100_000_000L,
        cumulativeUsedBytes = records.sumOf { it.usedBytes },
        dailyRecords = records.toList(),
    )

    private fun create(
        cycle: CycleState,
        today: LocalDate,
        settings: MonitorSettings = this.settings,
        permissions: PermissionState = PermissionState(),
    ): HomeUiState {
        val status = GetTodayStatusUseCase.computeStatus(cycle, policy, today, isBlocked = false)
        return HomeStateFactory.create(
            cycle = cycle,
            status = status,
            settings = settings,
            warnThresholdPercent = 80,
            today = today,
            now = now,
            policy = policy,
            permissions = permissions,
        )
    }

    @Test
    fun computesCycleDayAndTotalDays() {
        val state = create(cycleOf(), today = LocalDate.of(2027, 1, 10))

        assertEquals(10, state.cycleDay)
        assertEquals(31, state.cycleTotalDays)
        assertEquals(3_100_000_000L, state.monthlyQuotaBytes)
    }

    @Test
    fun allBorrowOptionsAreAllowedWhenPlentyRemains() {
        val state = create(cycleOf(), today = LocalDate.of(2027, 1, 10))

        assertEquals(HomeStateFactory.BORROW_STEPS, state.borrowOptions.map { it.bytes })
        assertEquals(listOf(true, true, true, true), state.borrowOptions.map { it.allowed })
    }

    @Test
    fun disablesBorrowOptionsThatBreakTheMinimumGuarantee() {
        // 1/5에 30억을 써서 남은 총량이 1억입니다. 오늘 기본 몫은 약 454만이라 큰 금액은 빌릴 수 없습니다.
        val spent = DailyRecord(date = LocalDate.of(2027, 1, 5), usedBytes = 3_000_000_000L, allowanceBytes = 0)

        val state = create(cycleOf(spent), today = LocalDate.of(2027, 1, 10))

        assertEquals(listOf(true, true, false, false), state.borrowOptions.map { it.allowed })
    }

    @Test
    fun disablesEveryBorrowOptionOnLastDay() {
        val state = create(cycleOf(), today = LocalDate.of(2027, 1, 31))

        assertEquals(listOf(false, false, false, false), state.borrowOptions.map { it.allowed })
    }

    @Test
    fun keepsGraceUntilOnlyWhileItIsInTheFuture() {
        val active = settings.copy(graceUnblockUntilMs = now.plusSeconds(600).toEpochMilli())
        val expired = settings.copy(graceUnblockUntilMs = now.minusSeconds(1).toEpochMilli())

        assertEquals(now.plusSeconds(600), create(cycleOf(), LocalDate.of(2027, 1, 10), active).graceUntil)
        assertNull(create(cycleOf(), LocalDate.of(2027, 1, 10), expired).graceUntil)
        assertNull(create(cycleOf(), LocalDate.of(2027, 1, 10), settings).graceUntil)
    }

    @Test
    fun passesStatusAndPermissionsThrough() {
        val permissions = PermissionState(usageAccess = false, vpnConsent = true, notifications = true)

        val state = create(cycleOf(), LocalDate.of(2027, 1, 10), permissions = permissions)

        assertNotNull(state.status)
        assertEquals(permissions, state.permissions)
    }
}
