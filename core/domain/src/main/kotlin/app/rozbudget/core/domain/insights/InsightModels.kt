package app.rozbudget.core.domain.insights

import app.rozbudget.core.domain.time.PeriodMath
import app.rozbudget.core.model.CategoryId
import app.rozbudget.core.model.DateRange
import app.rozbudget.core.model.Granularity
import app.rozbudget.core.model.PeriodConfig
import app.rozbudget.core.model.Transaction
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.Month

/**
 * The range Insights looks at and how it relates to its neighbours: a whole period of
 * [granularity] (a month, a week…) steps by that period; any other range ([granularity] null)
 * steps by its own length.
 */
data class PeriodFrame(val range: DateRange, val granularity: Granularity?) {

    /** The period [steps] before this one. */
    fun back(steps: Int, config: PeriodConfig): DateRange = if (granularity != null) {
        PeriodMath.shift(range.start, granularity, -steps, config)
    } else {
        val days = range.dayCount * steps
        DateRange(range.start.minusDays(days), range.endInclusive.minusDays(days))
    }

    fun previous(config: PeriodConfig): DateRange = back(1, config)

    /** The matching period a year earlier (the same weekday position for days and weeks). */
    fun lastYear(config: PeriodConfig): DateRange = when (granularity) {
        Granularity.MONTH -> back(12, config)
        Granularity.QUARTER -> back(4, config)
        Granularity.YEAR -> back(1, config)
        Granularity.DAY, Granularity.WEEK, Granularity.WEEKEND -> PeriodMath.periodOf(range.start.minusWeeks(52), granularity, config)
        null -> DateRange(range.start.minusYears(1), range.endInclusive.minusYears(1))
    }

    /** The part up to and including [today], or null when the whole range lies ahead. */
    fun toDate(today: LocalDate): DateRange? = if (today.isBefore(range.start)) null else DateRange(range.start, minOf(range.endInclusive, today))

    /** True while [today] is inside the range and before its last day. */
    fun isRunning(today: LocalDate): Boolean = today in range && today.isBefore(range.endInclusive)
}

/** The first [days] days of [range] (all of it when shorter). */
fun DateRange.firstDays(days: Long): DateRange = DateRange(start, minOf(endInclusive, start.plusDays(maxOf(days, 1) - 1)))

/** A total against a base total over [base]. [ratio] is 0.27 for +27%, null without a base. */
data class Change(val currentMinor: Long, val baseMinor: Long, val base: DateRange) {
    val deltaMinor: Long get() = currentMinor - baseMinor
    val ratio: Double? get() = if (baseMinor <= 0) null else currentMinor.toDouble() / baseMinor - 1.0
}

/**
 * Where a running month is heading. With at least three earlier months, [projectedMinor] is what has
 * been spent so far plus what those months usually added after this day ([fromHistory]); otherwise it
 * extends the pace so far.
 */
data class Projection(val soFarMinor: Long, val projectedMinor: Long, val usualMonthMinor: Long?, val fromHistory: Boolean)

data class Overview(
    val totalMinor: Long,
    val count: Int,
    /** Average per day over the days so far. */
    val perDayMinor: Long,
    val daysSoFar: Long,
    /** Against the previous period; while a period runs, both sides cover the same number of days. */
    val vsPrevious: Change?,
    val vsLastYear: Change?,
    val projection: Projection?,
)

/**
 * Cumulative spend by day of the period: this one up to today, the previous one, and the day-by-day
 * average of up to six earlier ones ([averageOf] of them).
 */
data class Pace(val length: Int, val current: List<Long>, val previous: List<Long>?, val average: List<Long>?, val averageOf: Int)

enum class CategoryLevel { GROUP, CATEGORY }

/** One category (or group) in a period: its share of the total, change and recent history. */
data class CategoryInsight(
    val categoryId: CategoryId,
    val totalMinor: Long,
    val count: Int,
    val share: Double,
    /** Against the previous period (same days so far while it runs); null when it had nothing. */
    val change: Change?,
    /** Totals of the last few periods, oldest first, ending with this one. */
    val spark: List<Long>,
)

/** One stacked part of a trend: a group's totals per bucket, or everything else ([categoryId] null). */
data class TrendStack(val categoryId: CategoryId?, val totals: List<Long>)

data class Trend(
    val granularity: Granularity,
    val buckets: List<DateRange>,
    val totals: List<Long>,
    val stacks: List<TrendStack>,
    /**
     * Average of each bucket and the two before it (null for the first two). An unfinished last
     * bucket gets the average of the three finished buckets before it instead.
     */
    val rolling: List<Long?>,
    /** The last bucket is still running. */
    val lastIsPartial: Boolean,
)

data class DayCell(val date: LocalDate, val totalMinor: Long)

data class Patterns(
    /** Average spend on each weekday (over the days so far), in week order. */
    val weekdayAverage: List<Pair<DayOfWeek, Long>>,
    /** Share of the spending that fell on weekend days, and the share of days that are weekend days. */
    val weekendShare: Double,
    val weekendDayShare: Double,
    val weekendPerDayMinor: Long,
    val weekdayPerDayMinor: Long,
    /** Totals by hour of day (0–23), from the expenses' local times. */
    val byHour: List<Long>,
    /** Every day so far with its total, for the calendar heatmap. */
    val calendar: List<DayCell>,
    /** Finished days without any expense, and the longest run of them. */
    val noSpendDays: Int,
    val longestNoSpend: DateRange?,
)

/** A year (fiscal when the year starts later than January) with its twelve month totals in year order. */
data class YearColumn(
    val range: DateRange,
    /** Null for months before the first expense or after today. */
    val months: List<Long?>,
    val totalMinor: Long,
)

/** Month × year table: [months] are the calendar months in year order (from the year's first month). */
data class YearMatrix(val months: List<Month>, val years: List<YearColumn>)

data class CategoryDiff(val categoryId: CategoryId, val currentMinor: Long, val baseMinor: Long) {
    val deltaMinor: Long get() = currentMinor - baseMinor
}

/** Two periods side by side, with the categories that differ most first. */
data class PeriodComparison(
    val current: DateRange,
    val base: DateRange,
    val currentMinor: Long,
    val baseMinor: Long,
    val currentCount: Int,
    val baseCount: Int,
    val rows: List<CategoryDiff>,
)

data class CategoryDetail(
    val categoryId: CategoryId,
    val totalMinor: Long,
    val count: Int,
    /** Share of all spending in the period. */
    val share: Double,
    val averageTicketMinor: Long,
    /** Expenses per week over the days so far. */
    val perWeek: Double,
    val change: Change?,
    /** Monthly totals of the last twelve months up to the period's end. */
    val trend: Trend,
    /** For a group: its categories in the period, largest first. */
    val children: List<CategoryInsight>,
    /** The period's expenses in this category, newest first. */
    val expenses: List<Transaction>,
)
