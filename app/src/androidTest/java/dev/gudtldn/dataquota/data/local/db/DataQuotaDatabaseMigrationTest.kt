package dev.gudtldn.dataquota.data.local.db

import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 이미 설치된 기기의 DB가 새 버전으로 안전하게 넘어가는지 확인합니다. 스키마 JSON(`app/schemas/`)을 기준으로
 * 옛 버전 DB를 만들고 마이그레이션한 뒤, Room이 기대하는 스키마와 같은지 검증합니다.
 */
@RunWith(AndroidJUnit4::class)
class DataQuotaDatabaseMigrationTest {

    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), DataQuotaDatabase::class.java)

    @Test
    fun migrate1To2KeepsDailyUsageAndSnapshots() {
        helper.createDatabase(DB_NAME, 1).use { db ->
            db.execSQL("INSERT INTO daily_usage VALUES ('2027-01-01', 111, 222, 0, 0)")
            db.execSQL("INSERT INTO usage_snapshot (timestampMs, cycleStartMs, cumulativeBytes) VALUES (1, 10, 100)")
        }

        helper.runMigrationsAndValidate(DB_NAME, 2, true).use { db ->
            db.query("SELECT date, usedBytes, allowanceBytes FROM daily_usage").use { cursor ->
                cursor.moveToFirst()
                assertEquals("2027-01-01", cursor.getString(0))
                assertEquals(111L, cursor.getLong(1))
                assertEquals(222L, cursor.getLong(2))
            }
            db.query("SELECT COUNT(*) FROM usage_snapshot").use { cursor ->
                cursor.moveToFirst()
                assertEquals(1, cursor.getInt(0))
            }
        }
    }

    private companion object {
        const val DB_NAME = "migration-test.db"
    }
}
