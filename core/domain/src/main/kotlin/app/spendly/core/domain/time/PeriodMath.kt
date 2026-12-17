package app.spendly.core.domain.time

import app.spendly.core.model.DateRange
import app.spendly.core.model.Granularity
import app.spendly.core.model.PeriodConfig
import java.time.LocalDate
import java.time.YearMonth

/**
 * All calendar arithmetic used by summaries and navigation. Every function is pure and honours
 * the user's [PeriodConfig]: week start, weekend days, month start day (e.g. payday on the 25th)
 * and year start month (e.g. a July fiscal year).
 *
 * Definitions:
 * - A *month period* starts on `monthStartDay` (clamped to the month's length) and ends the day
 *   before the next one starts. With the default (1) it is the calendar month.
 * - Quarter and year periods are made of three / twelve consecutive month periods, aligned so the
 *   year begins with the month period whose label month is `yearStartMonth`.
 * - A *week* starts on `weekStart`.
 * - A *weekend* is a run of consecutive weekend days (e.g. Sat–Sun, or Fri–Sat), independent of
 *   the week start, capped at 7 days. For a non-weekend date the "current" weekend is the most
 *   recent one.
 */
object PeriodMath {

    // ---- Month periods -------------------------------------------------------------------

    /** First day of the month period labelled with [yearMonth]. */
    fun monthPeriodStartOf(yearMonth: YearMonth, config: PeriodConfig): LocalDate =
        yearMonth.atDay(minOf(config.monthStartDay, yearMonth.lengthOfMonth()))

    /** The label month (YearMonth of its start day) of the month period containing [date]. */
    fun monthLabelOf(date: LocalDate, config: PeriodConfig): YearMonth {
        val ym = YearMonth.from(date)
        return if (date.isBefore(monthPeriodStartOf(ym, config))) ym.minusMonths(1) else ym
    }

    fun monthRangeOf(label: YearMonth, config: PeriodConfig): DateRange =
        DateRange(
            monthPeriodStartOf(label, config),
            monthPeriodStartOf(label.plusMonths(1), config).minusDays(1),
        )

    // ---- Bucketing -----------------------------------------------------------------------

    /** The full period of [granularity] that contains [date]. For WEEKEND it is the whole week. */
    fun periodOf(date: LocalDate, granularity: Granularity, config: PeriodConfig): DateRange =
        when (granularity) {
            Granularity.DAY -> DateRange.single(date)
            Granularity.WEEK -> {
                val offset = (date.dayOfWeek.value - config.weekStart.value + 7) % 7
                val start = date.minusDays(offset.toLong())
                DateRange(start, start.plusDays(6))
            }
            Granularity.WEEKEND -> weekendRunOf(date, config)
            Granularity.MONTH -> monthRangeOf(monthLabelOf(date, config), config)
            Granularity.QUARTER -> {
                val label = monthLabelOf(date, config)
                val offset = monthOffsetInYear(label, config)
                val first = label.minusMonths((offset % 3).toLong())
                DateRange(
                    monthPeriodStartOf(first, config),
                    monthPeriodStartOf(first.plusMonths(3), config).minusDays(1),
                )
            }
            Granularity.YEAR -> {
                val label = monthLabelOf(date, config)
                val first = label.minusMonths(monthOffsetInYear(label, config).toLong())
                DateRange(
                    monthPeriodStartOf(first, config),
                    monthPeriodStartOf(first.plusMonths(12), config).minusDays(1),
                )
            }
        }

    /** Months between the year's first month and [label] (0..11). */
    private fun monthOffsetInYear(label: YearMonth, config: PeriodConfig): Int =
        (label.monthValue - config.yearStartMonth.value + 12) % 12

    /**
     * Buckets covering [range] at [granularity], each clipped to [range], in chronological order.
     * WEEKEND buckets contain only weekend days (one bucket per run of consecutive weekend days);
     * weekdays are not covered by any WEEKEND bucket.
     */
    fun buckets(range: DateRange, granularity: Granularity, config: PeriodConfig): List<DateRange> {
        if (granularity == Granularity.WEEKEND) return weekendBuckets(range, config)
        val result = ArrayList<DateRange>()
        var cursor = range.start
        while (!cursor.isAfter(range.endInclusive)) {
            val period = periodOf(cursor, granularity, config)
            result += period.intersect(range) ?: break
            cursor = period.endInclusive.plusDays(1)
        }
        return result
    }

    private fun weekendBuckets(range: DateRange, config: PeriodConfig): List<DateRange> {
        if (config.weekendDays.isEmpty()) return emptyList()
        val result = ArrayList<DateRange>()
        var runStart: LocalDate? = null
        var runEnd: LocalDate? = null
        for (day in range.days()) {
            val weekend = config.isWeekend(day)
            if (weekend && runStart != null && runEnd != null &&
                runEnd.plusDays(1) == day && runStart.plusDays(MAX_WEEKEND_DAYS - 1) >= day
            ) {
                runEnd = day
            } else {
                if (runStart != null) result += DateRange(runStart, runEnd!!)
                runStart = if (weekend) day else null
                runEnd = if (weekend) day else null
            }
        }
        if (runStart != null) result += DateRange(runStart, runEnd!!)
        return result
    }

    /** The weekend run containing [date], or the most recent one before it. */
    private fun weekendRunOf(date: LocalDate, config: PeriodConfig): DateRange {
        if (config.weekendDays.isEmpty()) return DateRange.single(date)
        var anchor = date
        while (!config.isWeekend(anchor)) anchor = anchor.minusDays(1)
        var start = anchor
        while (config.isWeekend(start.minusDays(1)) && start.minusDays(1) > anchor.minusDays(MAX_WEEKEND_DAYS)) {
            start = start.minusDays(1)
        }
        var end = start
        while (config.isWeekend(end.plusDays(1)) && end.plusDays(1) < start.plusDays(MAX_WEEKEND_DAYS)) {
            end = end.plusDays(1)
        }
        return DateRange(start, end)
    }

    private const val MAX_WEEKEND_DAYS = 7L

    /** Key of the bucket containing [date]: the start of its full period. */
    fun bucketKey(date: LocalDate, granularity: Granularity, config: PeriodConfig): LocalDate =
        periodOf(date, granularity, config).start

    // ---- Navigation ----------------------------------------------------------------------

    /** The period of the same granularity [steps] periods away from the one containing [date]. */
    fun shift(date: LocalDate, granularity: Granularity, steps: Int, config: PeriodConfig): DateRange {
        var current = periodOf(date, granularity, config)
        repeat(kotlin.math.abs(steps)) {
            current = if (steps > 0) {
                var next = current.endInclusive.plusDays(1)
                if (granularity == Granularity.WEEKEND) {
                    // Skip forward to the next weekend day; periodOf would look backwards.
                    while (!config.isWeekend(next) && config.weekendDays.isNotEmpty()) next = next.plusDays(1)
                }
                periodOf(next, granularity, config)
            } else {
                periodOf(current.start.minusDays(1), granularity, config)
            }
        }
        return current
    }

    /** Range of the previous period with equal length (for "vs previous period" comparisons). */
    fun previousOfSameLength(range: DateRange): DateRange {
        val len = range.dayCount
        val end = range.start.minusDays(1)
        return DateRange(end.minusDays(len - 1), end)
    }
}

/** Ready-made ranges offered in pickers. */
enum class RangePreset {
    TODAY, YESTERDAY,
    THIS_WEEK, LAST_WEEK,
    THIS_MONTH, LAST_MONTH,
    THIS_QUARTER, LAST_QUARTER,
    THIS_YEAR, LAST_YEAR,
    LAST_7_DAYS, LAST_30_DAYS, LAST_90_DAYS, LAST_365_DAYS,
    YEAR_TO_DATE,
    ;

    fun resolve(today: LocalDate, config: PeriodConfig): DateRange = when (this) {
        TODAY -> DateRange.single(today)
        YESTERDAY -> DateRange.single(today.minusDays(1))
        THIS_WEEK -> PeriodMath.periodOf(today, Granularity.WEEK, config)
        LAST_WEEK -> PeriodMath.shift(today, Granularity.WEEK, -1, config)
        THIS_MONTH -> PeriodMath.periodOf(today, Granularity.MONTH, config)
        LAST_MONTH -> PeriodMath.shift(today, Granularity.MONTH, -1, config)
        THIS_QUARTER -> PeriodMath.periodOf(today, Granularity.QUARTER, config)
        LAST_QUARTER -> PeriodMath.shift(today, Granularity.QUARTER, -1, config)
        THIS_YEAR -> PeriodMath.periodOf(today, Granularity.YEAR, config)
        LAST_YEAR -> PeriodMath.shift(today, Granularity.YEAR, -1, config)
        LAST_7_DAYS -> DateRange(today.minusDays(6), today)
        LAST_30_DAYS -> DateRange(today.minusDays(29), today)
        LAST_90_DAYS -> DateRange(today.minusDays(89), today)
        LAST_365_DAYS -> DateRange(today.minusDays(364), today)
        YEAR_TO_DATE -> DateRange(PeriodMath.periodOf(today, Granularity.YEAR, config).start, today)
    }
}
