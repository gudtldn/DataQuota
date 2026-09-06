package dev.gudtldn.dataquota.domain.model

/** [BlockDecision]이 그 값을 낸 이유. UI에 그대로 노출해 사용자가 "왜 지금 이런 상태인지" 알 수 있게 한다. */
enum class BlockReason {
    /** 아직 오늘 할당 이내. */
    WITHIN_ALLOWANCE,
    /** 오늘 할당을 초과해 차단. */
    OVER_ALLOWANCE,
    /** 초과했지만 임시 해제 중이라 차단하지 않음. */
    TEMPORARILY_UNBLOCKED,
    /** 사용자가 차단 기능 자체를 꺼둠. */
    BLOCKING_DISABLED,
    /** 셀룰러가 아니라(Wi-Fi 등) 애초에 차단 대상이 아님. */
    NOT_CELLULAR,
}

data class BlockDecision(val shouldBlock: Boolean, val reason: BlockReason)
