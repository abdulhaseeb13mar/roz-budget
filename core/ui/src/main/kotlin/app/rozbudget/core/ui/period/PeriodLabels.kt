package app.rozbudget.core.ui.period

import app.rozbudget.core.domain.explore.RangeSpec
import app.rozbudget.core.domain.time.PeriodMath
import app.rozbudget.core.domain.time.RangePreset
import app.rozbudget.core.model.DateRange
import app.rozbudget.core.model.Granularity
import app.rozbudget.core.model.PeriodConfig
import java.time.LocalDate
import java.time.Month
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/** Labels for ranges, bars and stats. English, like the rest of the app. */
object PeriodLabels {
    private val dayMonth = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)
    private val dayMonthYear = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)
    private val weekdayDay = DateTimeFormatter.ofPattern("EEE, d MMM", Locale.ENGLISH)
    private val weekdayDayYear = DateTimeFormatter.ofPattern("EEE, d MMM yyyy", Locale.ENGLISH)

    fun presetName(p: RangePreset): String = when (p) {
        RangePreset.TODAY -> "Today"
        RangePreset.YESTERDAY -> "Yesterday"
        RangePreset.THIS_WEEK -> "This week"
        RangePreset.LAST_WEEK -> "Last week"
        RangePreset.THIS_MONTH -> "This month"
        RangePreset.LAST_MONTH -> "Last month"
        RangePreset.THIS_QUARTER -> "This quarter"
        RangePreset.LAST_QUARTER -> "Last quarter"
        RangePreset.THIS_YEAR -> "This year"
        RangePreset.LAST_YEAR -> "Last year"
        RangePreset.LAST_7_DAYS -> "Last 7 days"
        RangePreset.LAST_30_DAYS -> "Last 30 days"
        RangePreset.LAST_90_DAYS -> "Last 90 days"
        RangePreset.LAST_365_DAYS -> "Last 365 days"
        RangePreset.YEAR_TO_DATE -> "Year to date"
    }

    /** "18 Dec 2026", "1 – 18 Dec 2026", "19 Nov – 18 Dec 2026", "1 Mar 2022 – 18 Dec 2026". */
    fun span(r: DateRange): String {
        val a = r.start
        val b = r.endInclusive
        return when {
            a == b -> a.format(dayMonthYear)
            a.year == b.year && a.month == b.month -> "${a.dayOfMonth} – ${b.format(dayMonthYear)}"
            a.year == b.year -> "${a.format(dayMonth)} – ${b.format(dayMonthYear)}"
            else -> "${a.format(dayMonthYear)} – ${b.format(dayMonthYear)}"
        }
    }

    /** Title and optional subtitle for the range header. */
    fun title(spec: RangeSpec, range: DateRange, today: LocalDate, config: PeriodConfig): Pair<String, String?> = when (spec) {
        RangeSpec.AllTime -> "All time" to span(range)

        is RangeSpec.Custom -> span(range) to null

        is RangeSpec.Preset -> {
            val concrete = spec.concrete(today, config)
            if (concrete is RangeSpec.Period) {
                periodTitle(concrete.granularity, range, today, config).first to presetName(spec.preset)
            } else {
                presetName(spec.preset) to span(range)
            }
        }

        is RangeSpec.Period -> periodTitle(spec.granularity, range, today, config)
    }

    private fun periodTitle(g: Granularity, range: DateRange, today: LocalDate, config: PeriodConfig): Pair<String, String?> {
        val calendarMonths = config.monthStartDay == 1
        return when (g) {
            Granularity.DAY -> range.start.format(if (range.start.year == today.year) weekdayDay else weekdayDayYear) to null

            Granularity.WEEK, Granularity.WEEKEND -> span(range) to null

            Granularity.MONTH -> {
                val label = PeriodMath.monthLabelOf(range.start, config)
                "${label.month.full()} ${label.year}" to if (calendarMonths) null else span(range)
            }

            Granularity.QUARTER -> bucket(Granularity.QUARTER, range, config) to if (calendarMonths) null else span(range)

            Granularity.YEAR -> bucket(Granularity.YEAR, range, config) to if (calendarMonths && config.yearStartMonth == Month.JANUARY) null else span(range)
        }
    }

    /** Short label of one bar. */
    fun bucket(g: Granularity, r: DateRange, config: PeriodConfig): String = when (g) {
        Granularity.DAY -> r.start.format(weekdayDay)

        Granularity.WEEK, Granularity.WEEKEND -> span(r).removeSuffix(" ${r.endInclusive.year}")

        Granularity.MONTH -> PeriodMath.monthLabelOf(r.start, config).let { "${it.month.short()} ${it.year}" }

        Granularity.QUARTER -> {
            val first = PeriodMath.monthLabelOf(PeriodMath.periodOf(r.start, Granularity.QUARTER, config).start, config)
            if (config.yearStartMonth == Month.JANUARY) {
                "Q${(first.monthValue - 1) / 3 + 1} ${first.year}"
            } else {
                val last = first.plusMonths(2)
                "${first.month.short()} – ${last.month.short()} ${last.year}"
            }
        }

        Granularity.YEAR -> {
            val first = PeriodMath.monthLabelOf(PeriodMath.periodOf(r.start, Granularity.YEAR, config).start, config)
            if (config.yearStartMonth == Month.JANUARY) first.year.toString() else "${first.year}–${(first.year + 1) % 100}"
        }
    }

    fun per(g: Granularity): String = when (g) {
        Granularity.DAY -> "day"
        Granularity.WEEK -> "week"
        Granularity.WEEKEND -> "weekend"
        Granularity.MONTH -> "month"
        Granularity.QUARTER -> "quarter"
        Granularity.YEAR -> "year"
    }

    private fun Month.full() = getDisplayName(TextStyle.FULL, Locale.ENGLISH)
    private fun Month.short() = getDisplayName(TextStyle.SHORT, Locale.ENGLISH)
}
