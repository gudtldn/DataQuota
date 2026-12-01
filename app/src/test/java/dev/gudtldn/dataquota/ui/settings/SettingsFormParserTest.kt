package dev.gudtldn.dataquota.ui.settings

import dev.gudtldn.dataquota.domain.model.UserSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsFormParserTest {

    private fun form(
        quotaGb: String = "2.4",
        cycleStartDay: String = "1",
        manualOffsetMb: String = "",
        warn: Int = 80,
        reserveMb: String = "100",
    ) = SettingsForm(quotaGb, cycleStartDay, manualOffsetMb, warn, reserveMb)

    @Test
    fun parsesLastDayReserveInMegabytes() {
        assertEquals(100_000_000L, valid(form(reserveMb = "100")).lastDayReserveBytes)
        assertEquals(50_500_000L, valid(form(reserveMb = "50.5")).lastDayReserveBytes)
        assertEquals(0L, valid(form(reserveMb = "")).lastDayReserveBytes) // 비워 두면 예비분 없이 끝까지 씁니다.
    }

    @Test
    fun rejectsNegativeOrHugeLastDayReserve() {
        assertNotNull(errors(form(reserveMb = "-1")).lastDayReserveMb)
        assertNotNull(errors(form(reserveMb = "10001")).lastDayReserveMb)
        assertNotNull(errors(form(reserveMb = "x")).lastDayReserveMb)
    }

    @Test
    fun fillsLastDayReserveFromStoredSettings() {
        val settings = UserSettings(
            monthlyQuotaBytes = 2_400_000_000L,
            cycleStartDay = 1,
            blockingEnabled = true,
            whitelistedPackages = emptySet(),
            warnThresholdPercent = 80,
            manualOffsetBytes = 0,
            lastDayReserveBytes = 150_000_000L,
        )

        val form = SettingsFormParser.toForm(settings)

        assertEquals("150", form.lastDayReserveMb)
        assertEquals(150_000_000L, valid(form).lastDayReserveBytes)
    }

    private fun valid(form: SettingsForm): ParsedSettings =
        (SettingsFormParser.parse(form) as SettingsParseResult.Valid).value

    private fun errors(form: SettingsForm): SettingsErrors =
        (SettingsFormParser.parse(form) as SettingsParseResult.Invalid).errors

    @Test
    fun convertsGigabytesToDecimalBytes() {
        assertEquals(2_400_000_000L, valid(form(quotaGb = "2.4")).monthlyQuotaBytes)
        assertEquals(10_000_000_000L, valid(form(quotaGb = "10")).monthlyQuotaBytes)
        assertEquals(100_000_000L, valid(form(quotaGb = "0.1")).monthlyQuotaBytes)
    }

    @Test
    fun acceptsCommaAsDecimalSeparatorAndSurroundingSpaces() {
        assertEquals(2_500_000_000L, valid(form(quotaGb = " 2,5 ")).monthlyQuotaBytes)
    }

    @Test
    fun rejectsQuotaOutOfRangeOrNotANumber() {
        assertNotNull(errors(form(quotaGb = "0.09")).quotaGb)
        assertNotNull(errors(form(quotaGb = "1000.1")).quotaGb)
        assertNotNull(errors(form(quotaGb = "")).quotaGb)
        assertNotNull(errors(form(quotaGb = "abc")).quotaGb)
    }

    @Test
    fun acceptsQuotaBoundaries() {
        valid(form(quotaGb = "0.1"))
        valid(form(quotaGb = "1000"))
    }

    @Test
    fun acceptsOnlyCycleStartDaysFrom1To28() {
        assertEquals(1, valid(form(cycleStartDay = "1")).cycleStartDay)
        assertEquals(28, valid(form(cycleStartDay = "28")).cycleStartDay)
        assertNotNull(errors(form(cycleStartDay = "0")).cycleStartDay)
        assertNotNull(errors(form(cycleStartDay = "29")).cycleStartDay)
        assertNotNull(errors(form(cycleStartDay = "1.5")).cycleStartDay)
        assertNotNull(errors(form(cycleStartDay = "")).cycleStartDay)
    }

    @Test
    fun parsesSignedManualOffsetInMegabytes() {
        assertEquals(30_000_000L, valid(form(manualOffsetMb = "30")).manualOffsetBytes)
        assertEquals(-12_500_000L, valid(form(manualOffsetMb = "-12.5")).manualOffsetBytes)
    }

    @Test
    fun treatsBlankManualOffsetAsZero() {
        assertEquals(0L, valid(form(manualOffsetMb = "")).manualOffsetBytes)
        assertEquals(0L, valid(form(manualOffsetMb = "  ")).manualOffsetBytes)
    }

    @Test
    fun rejectsManualOffsetOutOfRangeOrNotANumber() {
        assertNotNull(errors(form(manualOffsetMb = "100001")).manualOffsetMb)
        assertNotNull(errors(form(manualOffsetMb = "-100001")).manualOffsetMb)
        assertNotNull(errors(form(manualOffsetMb = "x")).manualOffsetMb)
    }

    @Test
    fun clampsWarnThresholdIntoAllowedRange() {
        assertEquals(10, valid(form(warn = 0)).warnThresholdPercent)
        assertEquals(100, valid(form(warn = 150)).warnThresholdPercent)
        assertEquals(75, valid(form(warn = 75)).warnThresholdPercent)
    }

    @Test
    fun reportsEveryInvalidFieldAtOnce() {
        val result = errors(form(quotaGb = "x", cycleStartDay = "40", manualOffsetMb = "y"))

        assertTrue(result.hasError)
        assertNotNull(result.quotaGb)
        assertNotNull(result.cycleStartDay)
        assertNotNull(result.manualOffsetMb)
    }

    @Test
    fun reportsNoErrorForValidInput() {
        assertTrue(SettingsFormParser.parse(form()) is SettingsParseResult.Valid)
        assertNull(SettingsErrors().quotaGb)
    }

    @Test
    fun fillsFormFromStoredSettingsWithoutTrailingZeros() {
        val settings = UserSettings(
            monthlyQuotaBytes = 2_400_000_000L,
            cycleStartDay = 15,
            blockingEnabled = true,
            whitelistedPackages = emptySet(),
            warnThresholdPercent = 70,
            manualOffsetBytes = -30_000_000L,
        )

        val form = SettingsFormParser.toForm(settings)

        assertEquals("2.4", form.quotaGb)
        assertEquals("15", form.cycleStartDay)
        assertEquals("-30", form.manualOffsetMb)
        assertEquals(70, form.warnThresholdPercent)
    }

    @Test
    fun showsWholeGigabytesAndZeroOffsetPlainly() {
        val settings = UserSettings(
            monthlyQuotaBytes = 10_000_000_000L,
            cycleStartDay = 1,
            blockingEnabled = true,
            whitelistedPackages = emptySet(),
            warnThresholdPercent = 80,
            manualOffsetBytes = 0,
        )

        val form = SettingsFormParser.toForm(settings)

        assertEquals("10", form.quotaGb)
        assertEquals("0", form.manualOffsetMb)
    }

    @Test
    fun roundTripKeepsValues() {
        val settings = UserSettings(
            monthlyQuotaBytes = 1_234_567_890L,
            cycleStartDay = 28,
            blockingEnabled = false,
            whitelistedPackages = setOf("a.b"),
            warnThresholdPercent = 55,
            manualOffsetBytes = 7_000_000L,
        )

        val parsed = valid(SettingsFormParser.toForm(settings))

        assertEquals(settings.monthlyQuotaBytes, parsed.monthlyQuotaBytes)
        assertEquals(settings.cycleStartDay, parsed.cycleStartDay)
        assertEquals(settings.manualOffsetBytes, parsed.manualOffsetBytes)
        assertEquals(settings.warnThresholdPercent, parsed.warnThresholdPercent)
    }
}
