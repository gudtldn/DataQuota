package dev.gudtldn.dataquota.ui.home

import java.time.Duration
import java.time.Instant

object GraceText {

    /** 임시 해제가 끝날 때까지 남은 시간을 분 단위로 올림해서 보여 줍니다. 이미 끝났으면 "곧 종료"입니다. */
    fun remaining(graceUntil: Instant, now: Instant): String {
        val seconds = Duration.between(now, graceUntil).seconds
        if (seconds <= 0) return "곧 종료"
        return "${(seconds + 59) / 60}분 남음"
    }
}
