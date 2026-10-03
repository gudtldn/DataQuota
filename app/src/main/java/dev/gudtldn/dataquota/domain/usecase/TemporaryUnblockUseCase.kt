package dev.gudtldn.dataquota.domain.usecase

import java.time.Duration
import java.time.Instant
import javax.inject.Inject

/**
 * "지금부터 N분간 차단 해제" 요청을 만료 시각으로 변환하는 순수 함수입니다.
 * 설정 저장(DataStore의 graceUnblockUntilMs)은 Phase 4/5 UI 몫이라 이번엔 계산만 담당합니다.
 *
 * UI는 15/30/60분 버튼 3개만 노출할 계획이지만, 이 함수 자체를 그 3개 값으로 제한하지는 않습니다
 * (도메인 로직을 특정 UI 선택지에 결합시키지 않기 위함). 0 이하 값만 명시적으로 거부합니다.
 */
class TemporaryUnblockUseCase @Inject constructor() {

    operator fun invoke(minutes: Int, now: Instant = Instant.now()): Instant {
        require(minutes > 0) { "minutes must be positive, got $minutes" }
        return now.plus(Duration.ofMinutes(minutes.toLong()))
    }
}
