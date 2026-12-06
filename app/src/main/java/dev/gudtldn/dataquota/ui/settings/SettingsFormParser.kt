package dev.gudtldn.dataquota.ui.settings

import dev.gudtldn.dataquota.domain.model.CarrierBasis
import dev.gudtldn.dataquota.domain.model.UserSettings
import java.math.BigDecimal
import java.math.RoundingMode

/** 설정 화면의 입력 칸에 들어 있는 문자열입니다. 저장하기 전까지는 검증하지 않은 값입니다. */
data class SettingsForm(
    val quotaGb: String = "",
    val cycleStartDay: String = "",
    /** 폰 사용량 대비 통신사 집계(%)입니다. 0.1% 단위까지 받습니다. */
    val carrierRatioPercent: String = "100",
    val warnThresholdPercent: Int = 80,
    val lastDayReserveMb: String = "",
)

/** 칸마다 검증 실패 이유를 담습니다. null이면 그 칸은 문제가 없습니다. */
data class SettingsErrors(
    val quotaGb: String? = null,
    val cycleStartDay: String? = null,
    val carrierRatioPercent: String? = null,
    val lastDayReserveMb: String? = null,
) {
    val hasError: Boolean
        get() = quotaGb != null || cycleStartDay != null || carrierRatioPercent != null || lastDayReserveMb != null
}

/** 검증을 통과한 값을 저장 단위(바이트, 정수)로 바꾼 결과입니다. */
data class ParsedSettings(
    val monthlyQuotaBytes: Long,
    val cycleStartDay: Int,
    val warnThresholdPercent: Int,
    val lastDayReserveBytes: Long,
    val carrierRatioPermille: Int,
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
    private val PERMILLE_PER_PERCENT = BigDecimal.TEN
    private val MAX_RESERVE_MB = BigDecimal("10000")

    const val MIN_WARN_PERCENT = 10
    const val MAX_WARN_PERCENT = 100

    fun parse(form: SettingsForm): SettingsParseResult {
        val quotaGb = parseDecimal(form.quotaGb)?.takeIf { it >= MIN_QUOTA_GB && it <= MAX_QUOTA_GB }
        val cycleStartDay = form.cycleStartDay.trim().toIntOrNull()?.takeIf { it in 1..28 }
        val ratioPermille = parseRatioPermille(form.carrierRatioPercent)
        val reserveMb = if (form.lastDayReserveMb.isBlank()) BigDecimal.ZERO else parseDecimal(form.lastDayReserveMb)
        val validReserveMb = reserveMb?.takeIf { it.signum() >= 0 && it <= MAX_RESERVE_MB }

        val errors = SettingsErrors(
            quotaGb = if (quotaGb == null) "0.1GB 이상 1000GB 이하의 숫자를 입력해 주세요" else null,
            cycleStartDay = if (cycleStartDay == null) "1부터 28 사이의 정수를 입력해 주세요" else null,
            carrierRatioPercent = if (ratioPermille == null) "50% 이상 150% 이하, 소수점 한 자리까지 입력해 주세요(비워 두면 100)" else null,
            lastDayReserveMb = if (validReserveMb == null) "0MB 이상 10000MB 이하의 숫자를 입력해 주세요(비워 두면 0)" else null,
        )
        if (errors.hasError) return SettingsParseResult.Invalid(errors)

        return SettingsParseResult.Valid(
            ParsedSettings(
                monthlyQuotaBytes = toBytes(quotaGb!!, BYTES_PER_GB),
                cycleStartDay = cycleStartDay!!,
                warnThresholdPercent = form.warnThresholdPercent.coerceIn(MIN_WARN_PERCENT, MAX_WARN_PERCENT),
                lastDayReserveBytes = toBytes(validReserveMb!!, BYTES_PER_MB),
                carrierRatioPermille = ratioPermille!!,
            )
        )
    }

    /** 저장된 설정을 입력 칸에 채울 문자열로 바꿉니다. 불필요한 소수점 0은 지웁니다(예: 2.4GB). */
    fun toForm(settings: UserSettings): SettingsForm = SettingsForm(
        quotaGb = format(BigDecimal(settings.monthlyQuotaBytes).divide(BYTES_PER_GB)),
        cycleStartDay = settings.cycleStartDay.toString(),
        carrierRatioPercent = format(BigDecimal(settings.carrierRatioPermille).divide(PERMILLE_PER_PERCENT)),
        warnThresholdPercent = settings.warnThresholdPercent,
        lastDayReserveMb = format(BigDecimal(settings.lastDayReserveBytes).divide(BYTES_PER_MB)),
    )

    /**
     * 같은 기간의 폰 사용량과 통신사 사용량(GB)으로 비율 칸에 넣을 퍼센트 문자열을 만듭니다(예: "93.1").
     * 두 숫자는 비율을 구하는 데만 쓰고 저장하지 않습니다. 계산할 수 없거나 허용 범위 밖이면 null입니다.
     */
    fun ratioPercentFrom(phoneGb: String, carrierGb: String): String? {
        // 바이트로 바꿀 때 Long이 넘치지 않도록 월 총량과 같은 상한을 둡니다.
        val phone = parseDecimal(phoneGb)?.takeIf { it <= MAX_QUOTA_GB } ?: return null
        val carrier = parseDecimal(carrierGb)?.takeIf { it <= MAX_QUOTA_GB } ?: return null
        val permille = CarrierBasis.permilleFrom(toBytes(phone, BYTES_PER_GB), toBytes(carrier, BYTES_PER_GB))
            ?.takeIf { it in CarrierBasis.MIN_PERMILLE..CarrierBasis.MAX_PERMILLE }
            ?: return null
        return format(BigDecimal(permille).divide(PERMILLE_PER_PERCENT))
    }

    /** 퍼센트 문자열을 천분율로 바꿉니다. 비어 있으면 100%이고, 범위 밖이거나 소수점 둘째 자리가 있으면 null입니다. */
    private fun parseRatioPermille(text: String): Int? {
        if (text.isBlank()) return CarrierBasis.DEFAULT_PERMILLE
        val permille = parseDecimal(text)?.multiply(PERMILLE_PER_PERCENT) ?: return null
        if (permille.stripTrailingZeros().scale() > 0) return null
        // 지수 표기(1E+999...)처럼 터무니없이 큰 값을 정수로 바꾸기 전에 범위부터 확인합니다.
        if (permille < BigDecimal(CarrierBasis.MIN_PERMILLE) || permille > BigDecimal(CarrierBasis.MAX_PERMILLE)) return null
        return permille.toInt()
    }

    /** 쉼표를 소수점으로 받아 주고, 숫자가 아니면 null을 돌려줍니다. */
    private fun parseDecimal(text: String): BigDecimal? = text.trim().replace(',', '.').toBigDecimalOrNull()

    private fun toBytes(value: BigDecimal, unit: BigDecimal): Long =
        value.multiply(unit).setScale(0, RoundingMode.HALF_UP).toLong()

    private fun format(value: BigDecimal): String =
        if (value.signum() == 0) "0" else value.stripTrailingZeros().toPlainString()
}
