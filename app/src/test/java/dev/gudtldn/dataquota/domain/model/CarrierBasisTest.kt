package dev.gudtldn.dataquota.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test
import java.time.LocalDate

class CarrierBasisTest {

    private val day1 = LocalDate.of(2027, 1, 1)
    private val cycle = CycleState(
        cycleStart = day1,
        cycleEnd = LocalDate.of(2027, 1, 31),
        monthlyQuotaBytes = 3_000_000_000L,
        cumulativeUsedBytes = 1_000_000_000L,
        dailyRecords = listOf(DailyRecord(day1, usedBytes = 400_000_000L, allowanceBytes = 100_000_000L)),
    )

    @Test
    fun convertsPhoneBytesToCarrierBytes() {
        assertEquals(930_000_000L, CarrierBasis.toCarrier(1_000_000_000L, permille = 930))
        assertEquals(1_000_000_000L, CarrierBasis.toCarrier(1_000_000_000L, permille = CarrierBasis.DEFAULT_PERMILLE))
    }

    @Test
    fun convertsCarrierBytesBackToPhoneBytesRoundingDown() {
        assertEquals(1_000_000_000L, CarrierBasis.toPhone(930_000_000L, permille = 930))
        // 1000 / 0.93 = 1075.26...이므로 내림해서 알람이 조금 일찍 울리게 합니다.
        assertEquals(1_075L, CarrierBasis.toPhone(1_000L, permille = 930))
    }

    @Test
    fun scalesUsageButNotQuotaOrAllowance() {
        val scaled = CarrierBasis.scale(cycle, permille = 900)

        assertEquals(900_000_000L, scaled.cumulativeUsedBytes)
        assertEquals(360_000_000L, scaled.dailyRecords.single().usedBytes)
        assertEquals(100_000_000L, scaled.dailyRecords.single().allowanceBytes)
        assertEquals(3_000_000_000L, scaled.monthlyQuotaBytes)
    }

    @Test
    fun defaultRatioLeavesCycleUntouched() {
        assertSame(cycle, CarrierBasis.scale(cycle, permille = CarrierBasis.DEFAULT_PERMILLE))
    }

    @Test
    fun computesPermilleFromPhoneAndCarrierUsage() {
        // 지난달 기록 예시: 폰 20.39GB, 통신사 18.99GB → 93.13...%이므로 반올림해서 931‰입니다.
        assertEquals(931, CarrierBasis.permilleFrom(phoneBytes = 20_390_000_000L, carrierBytes = 18_990_000_000L))
        assertNull(CarrierBasis.permilleFrom(phoneBytes = 0L, carrierBytes = 1L))
        assertNull(CarrierBasis.permilleFrom(phoneBytes = 1L, carrierBytes = -1L))
    }
}
