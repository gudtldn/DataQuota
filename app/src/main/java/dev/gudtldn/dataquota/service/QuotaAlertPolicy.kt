package dev.gudtldn.dataquota.service

import dev.gudtldn.dataquota.domain.model.BlockReason
import dev.gudtldn.dataquota.domain.model.TodayStatus
import dev.gudtldn.dataquota.util.ByteFormatter
import java.time.LocalDate

enum class AlertKind {
    /** 오늘 한도의 경고 비율에 도달했습니다. */
    WARNING,

    /** 셀룰러 데이터 차단이 시작됐습니다. */
    BLOCK_STARTED,

    /** 셀룰러 데이터 차단이 풀렸습니다. */
    BLOCK_ENDED,

    /** 차단해야 하는데 다른 VPN 앱이 VPN 동의를 가져가서 차단하지 못하고 있습니다. */
    BLOCK_BYPASSED,
}

data class QuotaAlert(val kind: AlertKind, val title: String, val text: String)

/**
 * 같은 알림을 반복하지 않으려고 기억해 두는 값입니다.
 *
 * [wasBlocked]가 null이면 서비스가 막 시작해서 직전 상태를 모르는 것입니다. 이때는 차단 시작/해제 알림을 보내지 않아서,
 * 앱을 다시 열거나 프로세스가 다시 뜰 때마다 "차단했습니다" 알림이 반복되지 않게 합니다.
 */
data class AlertMemory(
    val wasBlocked: Boolean? = null,
    val lastDate: LocalDate? = null,
    /** 경고 알림을 마지막으로 보낸 날입니다. 경고는 하루에 한 번만 보냅니다. */
    val warnedDate: LocalDate? = null,
    /** 직전 주기에 VPN 동의가 없어 차단하지 못하고 있었는지입니다. 같은 상태가 이어지는 동안 알림을 반복하지 않습니다. */
    val wasBypassed: Boolean = false,
)

data class AlertEvaluation(val alerts: List<QuotaAlert>, val memory: AlertMemory)

/**
 * 감시 주기의 결과를 보고 어떤 알림을 보낼지 정하는 순수 함수입니다. 알림 표시는 [QuotaAlertTracker]가 맡습니다.
 *
 * - 차단 시작/해제: 직전 주기와 차단 여부가 달라졌을 때 한 번 보냅니다.
 * - 경고: 오늘 사용량이 한도의 [warnThresholdPercent]% 이상이 되면 하루에 한 번 보냅니다.
 *   이미 차단 중이거나 이번 주기에 차단이 시작됐으면 차단 알림이 더 정확하므로 경고는 건너뛰고 보낸 것으로 칩니다.
 * - 차단 풀림: 다른 VPN 앱 때문에 차단하지 못하게 되면 한 번 보냅니다. 이때는 해제·경고 알림 대신 이것만 보냅니다.
 */
object QuotaAlertPolicy {

    fun evaluate(memory: AlertMemory, result: TickResult, warnThresholdPercent: Int): AlertEvaluation {
        val status = result.status ?: return AlertEvaluation(emptyList(), memory)
        val alerts = mutableListOf<QuotaAlert>()

        // 서비스가 막 시작했더라도 지금 차단이 안 되고 있다는 사실은 바로 알려야 하므로 직전 상태와 상관없이 판단합니다.
        val isBypassed = result.problem == MonitorProblem.VPN_CONSENT_REQUIRED
        if (isBypassed && !memory.wasBypassed) {
            alerts += BYPASSED_ALERT
        }

        val blockStarted = memory.wasBlocked == false && status.isBlocked
        if (blockStarted) {
            alerts += blockStartedAlert(status)
        }
        // 우회 알림이 더 정확하므로 일반 해제 알림은 보내지 않습니다.
        if (memory.wasBlocked == true && !status.isBlocked && !isBypassed) {
            val isNewDay = memory.lastDate != null && memory.lastDate != status.date
            alerts += blockEndedAlert(status, result.decision?.reason, isNewDay)
        }

        var warnedDate = memory.warnedDate
        if (warnedDate != status.date && status.hasReachedWarning(warnThresholdPercent)) {
            if (!status.isBlocked && !blockStarted && !isBypassed) {
                alerts += warningAlert(status, warnThresholdPercent)
            }
            warnedDate = status.date
        }

        return AlertEvaluation(alerts, AlertMemory(status.isBlocked, status.date, warnedDate, isBypassed))
    }

    private val BYPASSED_ALERT = QuotaAlert(
        kind = AlertKind.BLOCK_BYPASSED,
        title = "차단이 풀렸습니다",
        text = "VPN 허용이 없어 한도를 넘었는데도 차단하지 못하고 있습니다. 다른 VPN 앱을 켜면 허용이 해제됩니다. " +
            "탭해서 다시 허용하면 바로 차단합니다.",
    )

    private fun warningAlert(status: TodayStatus, warnThresholdPercent: Int) = QuotaAlert(
        kind = AlertKind.WARNING,
        title = "오늘 데이터의 ${warnThresholdPercent}%를 썼습니다",
        text = "${ByteFormatter.format(status.usedBytes)} / ${ByteFormatter.format(status.allowanceBytes)} 사용 · " +
            "남은 ${ByteFormatter.format(status.remainingBytes.coerceAtLeast(0))}",
    )

    private fun blockStartedAlert(status: TodayStatus) = QuotaAlert(
        kind = AlertKind.BLOCK_STARTED,
        title = "셀룰러 데이터를 차단했습니다",
        text = "오늘 한도 ${ByteFormatter.format(status.allowanceBytes)}를 모두 썼습니다. " +
            "앱에서 미리 빌리거나 잠시 해제할 수 있습니다.",
    )

    private fun blockEndedAlert(status: TodayStatus, reason: BlockReason?, isNewDay: Boolean) = QuotaAlert(
        kind = AlertKind.BLOCK_ENDED,
        title = "셀룰러 데이터 차단을 풀었습니다",
        text = when {
            isNewDay -> "새 날이 시작됐습니다. 오늘 한도는 ${ByteFormatter.format(status.allowanceBytes)}입니다."
            reason == BlockReason.NOT_CELLULAR -> "Wi-Fi에 연결되어 차단할 필요가 없습니다."
            reason == BlockReason.WITHIN_ALLOWANCE ->
                "오늘 한도가 ${ByteFormatter.format(status.allowanceBytes)}로 늘었습니다."
            reason == BlockReason.TEMPORARILY_UNBLOCKED -> "임시 해제 중입니다. 시간이 지나면 다시 차단합니다."
            reason == BlockReason.BLOCKING_DISABLED -> "차단 기능이 꺼져 있습니다."
            else -> "차단 장치가 꺼졌습니다. 앱에서 상태를 확인해 주세요."
        },
    )
}
