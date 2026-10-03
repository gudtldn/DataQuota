package dev.gudtldn.dataquota.data.local.db

import androidx.room.TypeConverter
import dev.gudtldn.dataquota.domain.model.LedgerType
import java.time.LocalDate

/** Room이 직접 다루지 못하는 타입(LocalDate, LedgerType)을 문자열로 왕복 변환합니다. */
class Converters {
    @TypeConverter
    fun fromLocalDate(value: LocalDate?): String? = value?.toString() // ISO-8601 형식입니다. 예: "2027-01-15"

    @TypeConverter
    fun toLocalDate(value: String?): LocalDate? = value?.let(LocalDate::parse)

    @TypeConverter
    fun fromLedgerType(value: LedgerType): String = value.name

    @TypeConverter
    fun toLedgerType(value: String): LedgerType = LedgerType.valueOf(value)
}
