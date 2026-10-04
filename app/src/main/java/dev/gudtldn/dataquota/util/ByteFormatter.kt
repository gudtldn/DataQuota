package dev.gudtldn.dataquota.util

import java.util.Locale
import kotlin.math.abs

/**
 * 바이트 수를 사람이 읽기 쉬운 문자열로 바꿉니다. 통신사 요금제와 같은 십진 단위(1GB = 1,000,000,000바이트)를 씁니다.
 * 음수는 앞에 "-"를 붙입니다(할당을 초과한 잔량을 표시할 때 필요합니다).
 */
object ByteFormatter {

    fun format(bytes: Long): String {
        val sign = if (bytes < 0) "-" else ""
        val absolute = abs(bytes)
        val text = when {
            absolute >= 1_000_000_000L -> String.format(Locale.US, "%.2fGB", absolute / 1_000_000_000.0)
            absolute >= 1_000_000L -> String.format(Locale.US, "%.1fMB", absolute / 1_000_000.0)
            absolute >= 1_000L -> String.format(Locale.US, "%.0fKB", absolute / 1_000.0)
            else -> "${absolute}B"
        }
        return sign + text
    }
}
