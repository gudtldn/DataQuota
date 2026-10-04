package dev.gudtldn.dataquota.util

import org.junit.Assert.assertEquals
import org.junit.Test

class ByteFormatterTest {

    @Test
    fun formatsBytesBelowOneKilobyte() {
        assertEquals("0B", ByteFormatter.format(0))
        assertEquals("999B", ByteFormatter.format(999))
    }

    @Test
    fun formatsKilobytesWithoutDecimals() {
        assertEquals("1KB", ByteFormatter.format(1_000))
        assertEquals("512KB", ByteFormatter.format(512_000))
    }

    @Test
    fun formatsMegabytesWithOneDecimal() {
        assertEquals("78.6MB", ByteFormatter.format(78_620_689))
        assertEquals("80.0MB", ByteFormatter.format(80_000_000))
    }

    @Test
    fun formatsGigabytesWithTwoDecimals() {
        assertEquals("2.40GB", ByteFormatter.format(2_400_000_000))
    }

    @Test
    fun keepsSignForNegativeValues() {
        assertEquals("-30.0MB", ByteFormatter.format(-30_000_000))
    }
}
