package dev.gudtldn.dataquota.service

import androidx.annotation.DrawableRes
import dev.gudtldn.dataquota.R
import dev.gudtldn.dataquota.domain.model.TodayStatus

/**
 * 상시 알림의 상태 표시줄 아이콘을 오늘 사용량에 맞게 고릅니다.
 *
 * 상태 표시줄 아이콘은 시스템이 모양(알파)만 쓰므로 색으로는 구분할 수 없습니다. 그래서 고리가 차는 정도를 10% 단위
 * 리소스로 미리 만들어 두고 바꿔 끼웁니다. 비트맵을 그때그때 그리는 것보다 선명하고 기기마다 다르게 보이지 않습니다.
 */
object StatusIcon {

    /** 고리를 꽉 채우고 화살표 대신 막대를 그린 차단 중 아이콘입니다. */
    const val LEVEL_BLOCKED = -1

    /**
     * 오늘 사용량을 0~10 단계로 바꿉니다. 실제보다 많이 쓴 것처럼 보이지 않게 내림하므로, 고리가 꽉 차는 건 한도를
     * 다 쓴 뒤입니다. 차단 중이면 [LEVEL_BLOCKED], 상태를 아직 모르면 null입니다.
     */
    fun level(status: TodayStatus?): Int? {
        if (status == null) return null
        if (status.isBlocked) return LEVEL_BLOCKED
        if (status.allowanceBytes <= 0) return 10
        val used = status.usedBytes.coerceAtLeast(0)
        if (used >= status.allowanceBytes) return 10
        // 큰 값끼리 곱해도 넘치지 않게 나눗셈으로 비율을 구합니다.
        return (used.toDouble() / status.allowanceBytes * 10).toInt().coerceIn(0, 9)
    }

    @DrawableRes
    fun drawableFor(status: TodayStatus?): Int = when (level(status)) {
        null -> R.drawable.ic_stat_dataquota
        LEVEL_BLOCKED -> R.drawable.ic_stat_quota_blocked
        0 -> R.drawable.ic_stat_quota_0
        1 -> R.drawable.ic_stat_quota_10
        2 -> R.drawable.ic_stat_quota_20
        3 -> R.drawable.ic_stat_quota_30
        4 -> R.drawable.ic_stat_quota_40
        5 -> R.drawable.ic_stat_quota_50
        6 -> R.drawable.ic_stat_quota_60
        7 -> R.drawable.ic_stat_quota_70
        8 -> R.drawable.ic_stat_quota_80
        9 -> R.drawable.ic_stat_quota_90
        else -> R.drawable.ic_stat_quota_100
    }
}
