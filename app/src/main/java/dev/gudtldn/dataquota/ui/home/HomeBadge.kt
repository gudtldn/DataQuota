package dev.gudtldn.dataquota.ui.home

import dev.gudtldn.dataquota.domain.model.TodayStatus

/** 홈 화면 상단에 표시하는 상태 배지입니다. */
enum class HomeBadge {
    NORMAL,

    /** 오늘 한도의 경고 비율 이상을 썼습니다. */
    WARNING,

    /** 한도를 넘었지만 아직 차단되지 않았습니다(Wi-Fi 연결 중, 차단 기능 꺼짐, VPN 동의 없음 등). */
    OVER_LIMIT,

    /** 한도를 넘었지만 임시 해제 중입니다. */
    GRACE,

    BLOCKED,
}

object HomeBadgePolicy {

    /**
     * 우선순위는 차단 중 > 한도 초과(임시 해제 여부로 구분) > 경고 > 정상입니다.
     * 한도가 0이면 비율을 계산할 수 없으므로 경고로 보지 않습니다.
     */
    fun of(status: TodayStatus, graceActive: Boolean, warnThresholdPercent: Int): HomeBadge = when {
        status.isBlocked -> HomeBadge.BLOCKED
        status.usedBytes > status.allowanceBytes -> if (graceActive) HomeBadge.GRACE else HomeBadge.OVER_LIMIT
        status.allowanceBytes > 0 && status.usedBytes * 100 >= status.allowanceBytes * warnThresholdPercent -> HomeBadge.WARNING
        else -> HomeBadge.NORMAL
    }
}
