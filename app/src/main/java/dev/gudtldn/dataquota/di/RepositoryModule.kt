package dev.gudtldn.dataquota.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dev.gudtldn.dataquota.data.repository.BlockEventRepositoryImpl
import dev.gudtldn.dataquota.data.repository.LedgerRepositoryImpl
import dev.gudtldn.dataquota.data.repository.UsageRepositoryImpl
import dev.gudtldn.dataquota.data.system.NetworkStatsDataSource
import dev.gudtldn.dataquota.data.system.NetworkStatsUsageAlarm
import dev.gudtldn.dataquota.domain.repository.BlockEventRepository
import dev.gudtldn.dataquota.domain.repository.CellularUsageSource
import dev.gudtldn.dataquota.domain.repository.LedgerRepository
import dev.gudtldn.dataquota.domain.repository.UsageAlarm
import dev.gudtldn.dataquota.domain.repository.UsageRepository

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {

    @Binds
    abstract fun bindUsageRepository(impl: UsageRepositoryImpl): UsageRepository

    @Binds
    abstract fun bindLedgerRepository(impl: LedgerRepositoryImpl): LedgerRepository

    @Binds
    abstract fun bindBlockEventRepository(impl: BlockEventRepositoryImpl): BlockEventRepository

    @Binds
    abstract fun bindCellularUsageSource(impl: NetworkStatsDataSource): CellularUsageSource

    @Binds
    abstract fun bindUsageAlarm(impl: NetworkStatsUsageAlarm): UsageAlarm
}
