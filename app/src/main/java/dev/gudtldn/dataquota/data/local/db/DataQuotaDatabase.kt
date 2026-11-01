package dev.gudtldn.dataquota.data.local.db

import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.DeleteColumn
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.AutoMigrationSpec

/**
 * 스키마를 바꿀 때는 버전을 올리고 마이그레이션을 추가해야 합니다. 버전을 그대로 두면 이미 설치된 기기에서
 * Room이 스키마 불일치로 앱 시작 시 예외를 던집니다. 이전 버전의 스키마 JSON은 `app/schemas/`에 있습니다.
 *
 * - 2: `usage_snapshot`에 (주기, 시각) 인덱스 추가, `daily_usage`에서 쓰이지 않던 `carriedInBytes`/`borrowedBytes` 삭제
 *   (고정+원장 정책을 없애면서 항상 0이던 열입니다).
 */
@Database(
    entities = [
        UsageSnapshotEntity::class,
        DailyUsageEntity::class,
        LedgerEntity::class,
        BlockEventEntity::class,
    ],
    version = 2,
    exportSchema = true,
    autoMigrations = [AutoMigration(from = 1, to = 2, spec = DataQuotaDatabase.Migration1To2::class)],
)
@TypeConverters(Converters::class)
abstract class DataQuotaDatabase : RoomDatabase() {
    abstract fun usageSnapshotDao(): UsageSnapshotDao
    abstract fun dailyUsageDao(): DailyUsageDao
    abstract fun ledgerDao(): LedgerDao
    abstract fun blockEventDao(): BlockEventDao

    @DeleteColumn(tableName = "daily_usage", columnName = "carriedInBytes")
    @DeleteColumn(tableName = "daily_usage", columnName = "borrowedBytes")
    class Migration1To2 : AutoMigrationSpec
}
