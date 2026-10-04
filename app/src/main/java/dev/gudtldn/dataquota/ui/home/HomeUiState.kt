package dev.gudtldn.dataquota.ui.home

import dev.gudtldn.dataquota.domain.model.TodayStatus
import java.time.Instant

/** 미리 빌리기 화면에 보여 줄 선택지입니다. [allowed]가 false이면 최소 보장량을 침범하므로 누를 수 없습니다. */
data class BorrowOption(val bytes: Long, val allowed: Boolean)

/**
 * 앱이 제대로 동작하는 데 필요한 권한 상태입니다. 기본값을 true로 둬서, 첫 확인이 끝나기 전에
 * 안내 카드가 잠깐 나타났다 사라지는 깜빡임을 막습니다.
 */
data class PermissionState(
    val usageAccess: Boolean = true,
    val vpnConsent: Boolean = true,
    val notifications: Boolean = true,
) {
    val allGranted: Boolean get() = usageAccess && vpnConsent && notifications
}

data class HomeUiState(
    /** 아직 첫 측정 전이면 null입니다. */
    val status: TodayStatus? = null,
    val badge: HomeBadge = HomeBadge.NORMAL,
    /** 주기의 며칠째인지(1부터)와 주기의 총 일수입니다. */
    val cycleDay: Int = 0,
    val cycleTotalDays: Int = 0,
    val monthlyQuotaBytes: Long = 0,
    /** 임시 해제가 진행 중일 때만 만료 시각이 들어 있습니다. */
    val graceUntil: Instant? = null,
    val borrowOptions: List<BorrowOption> = emptyList(),
    val permissions: PermissionState = PermissionState(),
)
