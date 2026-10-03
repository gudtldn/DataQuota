package dev.gudtldn.dataquota.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dev.gudtldn.dataquota.blocking.BlockingEngine
import dev.gudtldn.dataquota.blocking.vpn.VpnBlockingEngine

/**
 * 기본 차단 엔진으로 VPN을 바인딩합니다(docs/DevelopmentPlan.md 2-2절 — VPN이 재부팅·Doze와
 * 무관하게 항상 동작해 "차단이 언제나 걸린다"는 보장을 줍니다). Shizuku 등 대체 엔진은
 * Phase 6에서 같은 인터페이스의 별도 바인딩으로 추가합니다.
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class EngineModule {

    @Binds
    abstract fun bindBlockingEngine(impl: VpnBlockingEngine): BlockingEngine
}
