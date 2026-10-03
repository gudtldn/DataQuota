package dev.gudtldn.dataquota.domain.usecase

import dev.gudtldn.dataquota.domain.model.BlockDecision
import dev.gudtldn.dataquota.domain.model.BlockReason
import dev.gudtldn.dataquota.domain.model.TodayStatus
import java.time.Instant
import javax.inject.Inject

/**
 * 지금 이 순간 데이터를 차단해야 하는지 판정하는 완전한 순수 함수.
 * Repository·Room·Flow에 전혀 의존하지 않아 실기기 없이도 모든 분기를 JUnit으로 검증할 수 있습니다.
 */
class EvaluateBlockingUseCase @Inject constructor() {

    operator fun invoke(
        todayStatus: TodayStatus,
        isCellularConnected: Boolean,
        blockingEnabled: Boolean,
        graceUnblockUntil: Instant?,
        now: Instant = Instant.now(),
    ): BlockDecision {
        if (!blockingEnabled) {
            return BlockDecision(shouldBlock = false, reason = BlockReason.BLOCKING_DISABLED)
        }
        if (!isCellularConnected) {
            return BlockDecision(shouldBlock = false, reason = BlockReason.NOT_CELLULAR)
        }
        val isOverAllowance = todayStatus.usedBytes > todayStatus.allowanceBytes
        if (!isOverAllowance) {
            return BlockDecision(shouldBlock = false, reason = BlockReason.WITHIN_ALLOWANCE)
        }
        val isGraceActive = graceUnblockUntil != null && graceUnblockUntil.isAfter(now)
        if (isGraceActive) {
            return BlockDecision(shouldBlock = false, reason = BlockReason.TEMPORARILY_UNBLOCKED)
        }
        return BlockDecision(shouldBlock = true, reason = BlockReason.OVER_ALLOWANCE)
    }
}
