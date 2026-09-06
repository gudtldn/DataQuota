package dev.gudtldn.dataquota.di

import android.content.Context
import androidx.room.Room
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dev.gudtldn.dataquota.data.local.db.BlockEventDao
import dev.gudtldn.dataquota.data.local.db.DailyUsageDao
import dev.gudtldn.dataquota.data.local.db.DataQuotaDatabase
import dev.gudtldn.dataquota.data.local.db.LedgerDao
import dev.gudtldn.dataquota.data.local.db.UsageSnapshotDao
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): DataQuotaDatabase =
        Room.databaseBuilder(context, DataQuotaDatabase::class.java, "dataquota.db").build()

    @Provides
    fun provideUsageSnapshotDao(database: DataQuotaDatabase): UsageSnapshotDao = database.usageSnapshotDao()

    @Provides
    fun provideDailyUsageDao(database: DataQuotaDatabase): DailyUsageDao = database.dailyUsageDao()

    @Provides
    fun provideLedgerDao(database: DataQuotaDatabase): LedgerDao = database.ledgerDao()

    @Provides
    fun provideBlockEventDao(database: DataQuotaDatabase): BlockEventDao = database.blockEventDao()
}
