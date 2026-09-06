package dev.gudtldn.dataquota.data.local.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

@Database(
    entities = [
        UsageSnapshotEntity::class,
        DailyUsageEntity::class,
        LedgerEntity::class,
        BlockEventEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class DataQuotaDatabase : RoomDatabase() {
    abstract fun usageSnapshotDao(): UsageSnapshotDao
    abstract fun dailyUsageDao(): DailyUsageDao
    abstract fun ledgerDao(): LedgerDao
    abstract fun blockEventDao(): BlockEventDao
}
