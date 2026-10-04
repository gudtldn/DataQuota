package dev.gudtldn.dataquota.domain.repository

import dev.gudtldn.dataquota.domain.model.BlockReason
import java.time.Instant

/** 차단 이력의 출입구입니다. "언제 왜 차단됐었는지"를 나중에 확인할 수 있게 남깁니다. */
interface BlockEventRepository {
    /** 차단이 시작됐음을 기록하고, 나중에 [close]에 넘길 이력 id를 돌려줍니다. */
    suspend fun start(reason: BlockReason, engineId: String, at: Instant): Long

    /** [start]가 돌려준 이력의 종료 시각을 기록합니다. */
    suspend fun close(id: Long, at: Instant)
}
