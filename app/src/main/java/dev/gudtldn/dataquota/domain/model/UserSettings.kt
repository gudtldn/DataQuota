package dev.gudtldn.dataquota.domain.model

/** 설정 화면에서 사용자가 바꿀 수 있는 값 전체입니다. 감시 루프가 쓰는 [MonitorSettings]보다 항목이 많습니다. */
data class UserSettings(
    val monthlyQuotaBytes: Long,
    /** 1~28 사이의 청구 주기 시작일입니다. */
    val cycleStartDay: Int,
    val blockingEnabled: Boolean,
    /** 차단 중에도 통신을 허용할 앱의 패키지 이름입니다. */
    val whitelistedPackages: Set<String>,
    /** 오늘 한도의 몇 퍼센트를 쓰면 경고로 표시할지입니다. */
    val warnThresholdPercent: Int,
    /** 주기 마지막 날에 남겨 둘 예비분입니다([CycleState.lastDayReserveBytes]). */
    val lastDayReserveBytes: Long = 0,
    /** 폰이 잰 사용량을 통신사 기준으로 바꾸는 비율(‰)입니다([CarrierBasis]). */
    val carrierRatioPermille: Int = CarrierBasis.DEFAULT_PERMILLE,
)
