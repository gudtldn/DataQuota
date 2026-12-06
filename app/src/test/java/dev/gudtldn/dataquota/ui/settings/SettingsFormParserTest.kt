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
        ratioPercent: String = "100",
        warn: Int = 80,
        reserveMb: String = "100",
    ) = SettingsForm(quotaGb, cycleStartDay, ratioPercent, warn, reserveMb)

    private fun settings(
        monthlyQuotaBytes: Long = 2_400_000_000L,
        cycleStartDay: Int = 1,
        warnThresholdPercent: Int = 80,
        lastDayReserveBytes: Long = 0,
        carrierRatioPermille: Int = 1000,
    ) = UserSettings(
        monthlyQuotaBytes = monthlyQuotaBytes,
        cycleStartDay = cycleStartDay,
        blockingEnabled = true,
        whitelistedPackages = emptySet(),
        warnThresholdPercent = warnThresholdPercent,
        lastDayReserveBytes = lastDayReserveBytes,
        carrierRatioPermille = carrierRatioPermille,
    )

    private fun valid(form: SettingsForm): ParsedSettings =
        (SettingsFormParser.parse(form) as SettingsParseResult.Valid).value

    private fun errors(form: SettingsForm): SettingsErrors =
        (SettingsFormParser.parse(form) as SettingsParseResult.Invalid).errors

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
        val form = SettingsFormParser.toForm(settings(lastDayReserveBytes = 150_000_000L))

        assertEquals("150", form.lastDayReserveMb)
        assertEquals(150_000_000L, valid(form).lastDayReserveBytes)
    }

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
    fun parsesCarrierRatioPercentToPermille() {
        assertEquals(930, valid(form(ratioPercent = "93")).carrierRatioPermille)
        assertEquals(935, valid(form(ratioPercent = "93.5")).carrierRatioPermille)
        assertEquals(1000, valid(form(ratioPercent = "")).carrierRatioPermille) // 비워 두면 폰 기준 그대로입니다.
    }

    @Test
    fun rejectsCarrierRatioOutOfRangeOrTooPrecise() {
        assertNotNull(errors(form(ratioPercent = "49.9")).carrierRatioPercent)
        assertNotNull(errors(form(ratioPercent = "150.1")).carrierRatioPercent)
        assertNotNull(errors(form(ratioPercent = "93.15")).carrierRatioPercent) // 0.1% 단위까지만 받습니다.
        assertNotNull(errors(form(ratioPercent = "x")).carrierRatioPercent)
        assertNotNull(errors(form(ratioPercent = "1E+999999999")).carrierRatioPercent)
        valid(form(ratioPercent = "50"))
        valid(form(ratioPercent = "150"))
    }

    @Test
    fun computesRatioPercentFromPhoneAndCarrierUsage() {
        assertEquals("93.1", SettingsFormParser.ratioPercentFrom(phoneGb = "20.39", carrierGb = "18.99"))
        assertEquals("100", SettingsFormParser.ratioPercentFrom(phoneGb = "10", carrierGb = "10"))
    }

    @Test
    fun refusesRatioCalculationForUnusableInput() {
        assertNull(SettingsFormParser.ratioPercentFrom(phoneGb = "", carrierGb = "18.99"))
        assertNull(SettingsFormParser.ratioPercentFrom(phoneGb = "0", carrierGb = "1"))
        assertNull(SettingsFormParser.ratioPercentFrom(phoneGb = "10", carrierGb = "x"))
        assertNull(SettingsFormParser.ratioPercentFrom(phoneGb = "10", carrierGb = "20")) // 200%는 허용 범위 밖입니다.
        assertNull(SettingsFormParser.ratioPercentFrom(phoneGb = "0.000000001", carrierGb = "4.3")) // 비율이 Int를 넘습니다.
        assertNull(SettingsFormParser.ratioPercentFrom(phoneGb = "1e30", carrierGb = "1e30"))
    }

    @Test
    fun clampsWarnThresholdIntoAllowedRange() {
        assertEquals(10, valid(form(warn = 0)).warnThresholdPercent)
        assertEquals(100, valid(form(warn = 150)).warnThresholdPercent)
        assertEquals(75, valid(form(warn = 75)).warnThresholdPercent)
    }

    @Test
    fun reportsEveryInvalidFieldAtOnce() {
        val result = errors(form(quotaGb = "x", cycleStartDay = "40", ratioPercent = "y"))

        assertTrue(result.hasError)
        assertNotNull(result.quotaGb)
        assertNotNull(result.cycleStartDay)
        assertNotNull(result.carrierRatioPercent)
    }

    @Test
    fun reportsNoErrorForValidInput() {
        assertTrue(SettingsFormParser.parse(form()) is SettingsParseResult.Valid)
        assertNull(SettingsErrors().quotaGb)
    }

    @Test
    fun fillsFormFromStoredSettingsWithoutTrailingZeros() {
        val form = SettingsFormParser.toForm(
            settings(cycleStartDay = 15, warnThresholdPercent = 70, carrierRatioPermille = 930)
        )

        assertEquals("2.4", form.quotaGb)
        assertEquals("15", form.cycleStartDay)
        assertEquals("93", form.carrierRatioPercent)
        assertEquals(70, form.warnThresholdPercent)
    }

    @Test
    fun showsWholeGigabytesAndDefaultRatioPlainly() {
        val form = SettingsFormParser.toForm(settings(monthlyQuotaBytes = 10_000_000_000L))

        assertEquals("10", form.quotaGb)
        assertEquals("100", form.carrierRatioPercent)
    }

    @Test
    fun roundTripKeepsValues() {
        val stored = settings(
            monthlyQuotaBytes = 1_234_567_890L,
            cycleStartDay = 28,
            warnThresholdPercent = 55,
            carrierRatioPermille = 935,
        )

        val parsed = valid(SettingsFormParser.toForm(stored))

        assertEquals(stored.monthlyQuotaBytes, parsed.monthlyQuotaBytes)
        assertEquals(stored.cycleStartDay, parsed.cycleStartDay)
        assertEquals(stored.carrierRatioPermille, parsed.carrierRatioPermille)
        assertEquals(stored.warnThresholdPercent, parsed.warnThresholdPercent)
    }
}
