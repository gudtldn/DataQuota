package dev.gudtldn.dataquota.data.local.db

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

@Dao
interface DailyUsageDao {
    /** 같은 날짜 레코드가 있으면 갱신하고 없으면 삽입합니다(하루 안에 여러 번 확정을 재시도해도 안전합니다). */
    @Upsert
    suspend fun upsert(entity: DailyUsageEntity)

    @Query("SELECT * FROM daily_usage WHERE date BETWEEN :start AND :end ORDER BY date ASC")
    fun observeRange(start: LocalDate, end: LocalDate): Flow<List<DailyUsageEntity>>
}
