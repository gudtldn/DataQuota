package dev.gudtldn.dataquota.ui.settings

import dev.gudtldn.dataquota.domain.model.UserSettings
import java.math.BigDecimal
import java.math.RoundingMode

/** 설정 화면의 입력 칸에 들어 있는 문자열입니다. 저장하기 전까지는 검증하지 않은 값입니다. */
data class SettingsForm(
    val quotaGb: String = "",
    val cycleStartDay: String = "",
    val manualOffsetMb: String = "",
    val warnThresholdPercent: Int = 80,
    val lastDayReserveMb: String = "",
)

/** 칸마다 검증 실패 이유를 담습니다. null이면 그 칸은 문제가 없습니다. */
data class SettingsErrors(
    val quotaGb: String? = null,
    val cycleStartDay: String? = null,
    val manualOffsetMb: String? = null,
    val lastDayReserveMb: String? = null,
) {
    val hasError: Boolean
        get() = quotaGb != null || cycleStartDay != null || manualOffsetMb != null || lastDayReserveMb != null
}

/** 검증을 통과한 값을 저장 단위(바이트, 정수)로 바꾼 결과입니다. */
data class ParsedSettings(
    val monthlyQuotaBytes: Long,
    val cycleStartDay: Int,
    val manualOffsetBytes: Long,
    val warnThresholdPercent: Int,
    val lastDayReserveBytes: Long,
)

sealed interface SettingsParseResult {
    data class Valid(val value: ParsedSettings) : SettingsParseResult
    data class Invalid(val errors: SettingsErrors) : SettingsParseResult
}

/**
 * 설정 입력 문자열을 검증하고 바이트 단위로 바꾸는 순수 함수 모음입니다.
 * 십진 단위(1GB = 1,000,000,000바이트, 1MB = 1,000,000바이트)를 쓰며, 부동소수점 오차를 피하려고 [BigDecimal]로 계산합니다.
 */
object SettingsFormParser {

    private val BYTES_PER_GB = BigDecimal(1_000_000_000L)
    private val BYTES_PER_MB = BigDecimal(1_000_000L)

    private val MIN_QUOTA_GB = BigDecimal("0.1")
    private val MAX_QUOTA_GB = BigDecimal("1000")
    private val MAX_OFFSET_MB = BigDecimal("100000")
    private val MAX_RESERVE_MB = BigDecimal("10000")

    const val MIN_WARN_PERCENT = 10
    const val MAX_WARN_PERCENT = 100

    fun parse(form: SettingsForm): SettingsParseResult {
        val quotaGb = parseDecimal(form.quotaGb)?.takeIf { it >= MIN_QUOTA_GB && it <= MAX_QUOTA_GB }
        val cycleStartDay = form.cycleStartDay.trim().toIntOrNull()?.takeIf { it in 1..28 }
        val offsetMb = if (form.manualOffsetMb.isBlank()) BigDecimal.ZERO else parseDecimal(form.manualOffsetMb)
        val validOffsetMb = offsetMb?.takeIf { it.abs() <= MAX_OFFSET_MB }
        val reserveMb = if (form.lastDayReserveMb.isBlank()) BigDecimal.ZERO else parseDecimal(form.lastDayReserveMb)
        val validReserveMb = reserveMb?.takeIf { it.signum() >= 0 && it <= MAX_RESERVE_MB }

        val errors = SettingsErrors(
            quotaGb = if (quotaGb == null) "0.1GB 이상 1000GB 이하의 숫자를 입력해 주세요" else null,
            cycleStartDay = if (cycleStartDay == null) "1부터 28 사이의 정수를 입력해 주세요" else null,
            manualOffsetMb = if (validOffsetMb == null) "-100000MB 이상 100000MB 이하의 숫자를 입력해 주세요(비워 두면 0)" else null,
            lastDayReserveMb = if (validReserveMb == null) "0MB 이상 10000MB 이하의 숫자를 입력해 주세요(비워 두면 0)" else null,
        )
        if (errors.hasError) return SettingsParseResult.Invalid(errors)

        return SettingsParseResult.Valid(
            ParsedSettings(
                monthlyQuotaBytes = toBytes(quotaGb!!, BYTES_PER_GB),
                cycleStartDay = cycleStartDay!!,
                manualOffsetBytes = toBytes(validOffsetMb!!, BYTES_PER_MB),
                warnThresholdPercent = form.warnThresholdPercent.coerceIn(MIN_WARN_PERCENT, MAX_WARN_PERCENT),
                lastDayReserveBytes = toBytes(validReserveMb!!, BYTES_PER_MB),
            )
        )
    }

    /** 저장된 설정을 입력 칸에 채울 문자열로 바꿉니다. 불필요한 소수점 0은 지웁니다(예: 2.4GB). */
    fun toForm(settings: UserSettings): SettingsForm = SettingsForm(
        quotaGb = format(BigDecimal(settings.monthlyQuotaBytes).divide(BYTES_PER_GB)),
        cycleStartDay = settings.cycleStartDay.toString(),
        manualOffsetMb = format(BigDecimal(settings.manualOffsetBytes).divide(BYTES_PER_MB)),
        warnThresholdPercent = settings.warnThresholdPercent,
        lastDayReserveMb = format(BigDecimal(settings.lastDayReserveBytes).divide(BYTES_PER_MB)),
    )

    /** 쉼표를 소수점으로 받아 주고, 숫자가 아니면 null을 돌려줍니다. */
    private fun parseDecimal(text: String): BigDecimal? = text.trim().replace(',', '.').toBigDecimalOrNull()

    private fun toBytes(value: BigDecimal, unit: BigDecimal): Long =
        value.multiply(unit).setScale(0, RoundingMode.HALF_UP).toLong()

    private fun format(value: BigDecimal): String =
        if (value.signum() == 0) "0" else value.stripTrailingZeros().toPlainString()
}
