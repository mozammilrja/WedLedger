package com.wedledger.core.database

import androidx.room.TypeConverter
import com.wedledger.core.model.Money
import com.wedledger.core.model.Qty
import java.time.LocalDate
import java.time.LocalTime

/**
 * Amounts are stored as whole paise and quantities in thousandths, dates as days and times as minutes. Nothing is
 * stored as a fraction.
 */
class Converters {
    @TypeConverter fun paise(m: Money?): Long? = m?.paise

    @TypeConverter fun money(paise: Long?): Money? = paise?.let(::Money)

    @TypeConverter fun milli(q: Qty?): Long? = q?.milli

    @TypeConverter fun qty(milli: Long?): Qty? = milli?.let(::Qty)

    @TypeConverter fun day(d: LocalDate?): Long? = d?.toEpochDay()

    @TypeConverter fun date(day: Long?): LocalDate? = day?.let(LocalDate::ofEpochDay)

    @TypeConverter fun minute(t: LocalTime?): Int? = t?.let { it.hour * 60 + it.minute }

    @TypeConverter fun time(minute: Int?): LocalTime? = minute?.let { LocalTime.of(it / 60, it % 60) }
}
