package dev.gudtldn.dataquota.domain.model

/**
 * 감시 루프가 한 번의 주기를 돌 때 필요한 설정 스냅샷입니다.
 * DataStore에서 읽은 값을 이 객체로 묶어서 넘기면, 루프 로직이 Android 의존성 없이 테스트됩니다.
 */
data class MonitorSettings(
    val monthlyQuotaBytes: Long,
    /** 1~28 사이의 청구 주기 시작일입니다. */
    val cycleStartDay: Int,
    val blockingEnabled: Boolean,
    /** 임시 해제가 끝나는 시각(epoch millis)입니다. 0이면 임시 해제 중이 아닙니다. */
    val graceUnblockUntilMs: Long,
    /** 주기 마지막 날에 남겨 둘 예비분입니다([CycleState.lastDayReserveBytes]). */
    val lastDayReserveBytes: Long = 0,
    /** 폰이 잰 사용량을 통신사 기준으로 바꾸는 비율(‰)입니다([CarrierBasis]). */
    val carrierRatioPermille: Int = CarrierBasis.DEFAULT_PERMILLE,
)
