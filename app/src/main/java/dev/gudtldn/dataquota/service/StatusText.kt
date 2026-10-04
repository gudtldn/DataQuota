package dev.gudtldn.dataquota.service

import dev.gudtldn.dataquota.domain.model.BlockReason
import dev.gudtldn.dataquota.util.ByteFormatter

/** 감시 주기의 결과를 상시 알림에 표시할 한 줄 문구로 바꿉니다. */
object StatusText {

    fun of(result: TickResult): String {
        if (result.problem == MonitorProblem.USAGE_PERMISSION_MISSING) {
            return "사용정보 접근 권한이 필요합니다. 설정에서 허용해 주세요."
        }
        val status = result.status ?: return "사용량을 측정하는 중입니다"

        val usage = "오늘 ${ByteFormatter.format(status.usedBytes)} / ${ByteFormatter.format(status.allowanceBytes)}"
        return when {
            status.isBlocked -> "차단 중 · $usage"
            result.problem == MonitorProblem.VPN_CONSENT_REQUIRED -> "VPN 동의가 필요합니다 · $usage"
            result.problem == MonitorProblem.ENGINE_FAILURE -> "차단 장치 오류 · $usage"
            result.decision?.reason == BlockReason.TEMPORARILY_UNBLOCKED -> "임시 해제 중 · $usage"
            result.decision?.reason == BlockReason.NOT_CELLULAR -> "$usage (Wi-Fi 연결 중)"
            else -> "$usage (남은 ${ByteFormatter.format(status.remainingBytes)})"
        }
    }
}
