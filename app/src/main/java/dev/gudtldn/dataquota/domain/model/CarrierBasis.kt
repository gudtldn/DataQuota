package dev.gudtldn.dataquota.domain.model

import java.math.BigDecimal
import java.math.RoundingMode

/**
 * 폰이 잰 사용량을 통신사가 청구하는 기준으로 바꿉니다.
 *
 * 통신사는 폰 시스템보다 일정한 비율만큼 적게(또는 많게) 셉니다. 그 비율을 천분율(‰)로 한 번 정해 두면,
 * 감시와 화면은 모두 통신사 기준 숫자로 판단하고 보여 줍니다. 저장소에는 폰이 잰 원래 값을 그대로 두고
 * 읽어 쓸 때만 바꾸므로, 나중에 비율을 고쳐도 지난 기록이 어긋나지 않습니다.
 */
object CarrierBasis {
    /** 1000‰ = 100%, 즉 폰 기준 그대로입니다. */
    const val DEFAULT_PERMILLE = 1000
    const val MIN_PERMILLE = 500
    const val MAX_PERMILLE = 1500

    private const val PERMILLE_DENOMINATOR = 1000L

    fun toCarrier(phoneBytes: Long, permille: Int): Long = phoneBytes * permille / PERMILLE_DENOMINATOR

    /** 통신사 기준 양을 폰 기준으로 되돌립니다. 내림하므로 이 값으로 건 알람은 실제보다 조금 일찍 울립니다. */
    fun toPhone(carrierBytes: Long, permille: Int): Long = carrierBytes * PERMILLE_DENOMINATOR / permille

    /** 누적 사용량과 일별 사용량을 통신사 기준으로 바꿉니다. 총량, 한도, 원장은 원래 통신사 기준이라 그대로 둡니다. */
    fun scale(cycle: CycleState, permille: Int): CycleState {
        if (permille == DEFAULT_PERMILLE) return cycle
        return cycle.copy(
            cumulativeUsedBytes = toCarrier(cycle.cumulativeUsedBytes, permille),
            dailyRecords = cycle.dailyRecords.map { it.copy(usedBytes = toCarrier(it.usedBytes, permille)) },
        )
    }

    /** 같은 기간의 폰 사용량과 통신사 사용량으로 비율(‰, 반올림)을 구합니다. 계산할 수 없는 값이면 null입니다. */
    fun permilleFrom(phoneBytes: Long, carrierBytes: Long): Int? {
        if (phoneBytes <= 0 || carrierBytes < 0) return null
        // 폰 사용량이 아주 작으면 비율이 Int를 넘을 수 있어서, 넘치면 조용히 감기지 않고 null을 돌려줍니다.
        return BigDecimal(carrierBytes).multiply(BigDecimal(PERMILLE_DENOMINATOR))
            .divide(BigDecimal(phoneBytes), 0, RoundingMode.HALF_UP)
            .runCatching { intValueExact() }
            .getOrNull()
    }
}
