package app.rozbudget.core.model

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.Month
import java.time.temporal.ChronoUnit

/** An inclusive range of local dates. */
data class DateRange(val start: LocalDate, val endInclusive: LocalDate) {
    init {
        require(!endInclusive.isBefore(start)) { "Range end $endInclusive is before start $start" }
    }

    val dayCount: Long get() = ChronoUnit.DAYS.between(start, endInclusive) + 1

    operator fun contains(date: LocalDate): Boolean = !date.isBefore(start) && !date.isAfter(endInclusive)

    fun days(): Sequence<LocalDate> = generateSequence(start) { it.plusDays(1) }.takeWhile { !it.isAfter(endInclusive) }

    fun intersect(other: DateRange): DateRange? {
        val s = maxOf(start, other.start)
        val e = minOf(endInclusive, other.endInclusive)
        return if (e.isBefore(s)) null else DateRange(s, e)
    }

    companion object {
        fun single(date: LocalDate) = DateRange(date, date)
    }
}

enum class Granularity { DAY, WEEK, WEEKEND, MONTH, QUARTER, YEAR }

/** User-adjustable definitions of weeks, weekends, months and years. */
data class PeriodConfig(
    val weekStart: DayOfWeek = DayOfWeek.MONDAY,
    val weekendDays: Set<DayOfWeek> = setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY),
    val monthStartDay: Int = 1,
    val yearStartMonth: Month = Month.JANUARY,
) {
    init {
        require(monthStartDay in 1..31) { "monthStartDay must be 1..31" }
    }

    fun isWeekend(date: LocalDate): Boolean = date.dayOfWeek in weekendDays
}
