package dev.gudtldn.dataquota.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dev.gudtldn.dataquota.domain.policy.DynamicRedistributionPolicy
import dev.gudtldn.dataquota.domain.policy.QuotaPolicy

/** 할당 정책 구현체를 바인딩합니다. 정책은 동적 재분배 하나입니다. */
@Module
@InstallIn(SingletonComponent::class)
abstract class PolicyModule {

    @Binds
    abstract fun bindQuotaPolicy(impl: DynamicRedistributionPolicy): QuotaPolicy
}
