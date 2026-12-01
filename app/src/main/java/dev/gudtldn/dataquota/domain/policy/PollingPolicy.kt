package dev.gudtldn.dataquota.domain.policy

import java.time.Duration

/**
 * 감시 루프가 다음 측정까지 얼마나 쉴지 정합니다.
 *
 * 한도가 임박할수록 자주 확인해야 초과량을 줄일 수 있습니다. 반대로 이미 차단 중이거나 셀룰러가 아니면
 * 사용량이 늘 일이 없으므로 가장 긴 주기로 쉽니다(연결 상태가 바뀌면 루프가 즉시 깨어납니다).
 * 차단할 수 없는 상태(차단 기능 꺼짐, VPN 동의 없음)에서 이미 한도를 넘었다면 자주 확인해도 할 일이 없으므로 역시 길게 쉽니다.
 * 한도에 닿기 전에는 경고 알림 때문에 평소처럼 확인합니다.
 *
 * | 상태 | 주기 |
 * |---|---|
 * | 차단 중, 또는 셀룰러가 아님 | 5분 |
 * | 차단할 수 없고 이미 한도를 넘음 | 5분 |
 * | 잔량 50% 초과 | 5분 |
 * | 잔량 20% 이상 50% 이하 | 2분 |
 * | 잔량 20% 미만, 또는 한도가 0 | 30초 |
 */
object PollingPolicy {

    val RELAXED: Duration = Duration.ofMinutes(5)
    val MODERATE: Duration = Duration.ofMinutes(2)
    val URGENT: Duration = Duration.ofSeconds(30)

    fun nextInterval(
        remainingBytes: Long,
        allowanceBytes: Long,
        isBlocked: Boolean,
        isCellular: Boolean,
        canBlock: Boolean = true,
        isLastDay: Boolean = false,
    ): Duration {
        if (isBlocked || !isCellular) return RELAXED
        if (!canBlock && remainingBytes < 0) return RELAXED
        if (allowanceBytes <= 0) return URGENT
        // 마지막 날의 초과는 다음 날이 메워 주지 못하므로, 차단할 수 있는 한 잔량과 관계없이 촘촘하게 확인합니다.
        if (isLastDay && canBlock) return URGENT

        val remainingRatio = remainingBytes.toDouble() / allowanceBytes.toDouble()
        return when {
            remainingRatio > 0.5 -> RELAXED
            remainingRatio >= 0.2 -> MODERATE
            else -> URGENT
        }
    }
}
