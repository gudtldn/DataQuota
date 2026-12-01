package dev.gudtldn.dataquota.domain.repository

/**
 * "지금부터 이만큼 더 쓰면 알려 달라"는 사용량 알람입니다. 감시 루프가 쉬는 동안 한도를 넘기는 것을 줄이려고 씁니다.
 *
 * 알람은 하나만 유지합니다. [arm]을 다시 부르면 앞의 알람을 풀고 새 기준으로 겁니다.
 * 알람이 오지 않거나 늦을 수 있으므로, 감시 루프의 주기적인 확인을 대신하지 않고 보탭니다.
 */
interface UsageAlarm {
    /** 지금부터 셀룰러로 [thresholdBytes]만큼 더 쓰면 [onReached]를 부릅니다. */
    fun arm(thresholdBytes: Long, onReached: () -> Unit)

    /** 걸어 둔 알람을 풉니다. 걸린 알람이 없으면 아무것도 하지 않습니다. */
    fun disarm()
}
