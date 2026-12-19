package app.rozbudget.core.domain.insights

import app.rozbudget.core.domain.time.PeriodMath
import app.rozbudget.core.model.CategoryId
import app.rozbudget.core.model.CategoryTree
import app.rozbudget.core.model.DateRange
import app.rozbudget.core.model.Granularity
import app.rozbudget.core.model.PeriodConfig
import app.rozbudget.core.model.Transaction
import app.rozbudget.core.model.TransactionType
import java.time.LocalDate

/**
 * Summary Engine v2: comparisons, projections, pace, category movement, trends, patterns and
 * tables for Insights. Pure functions over the daily rollup ([DailyIndex]) and, where single
 * expenses matter (hours, top expenses, a category's list), over raw expenses.
 *
 * While a period is still running, comparisons use the same number of days of the other period, so
 * the 18th of this month is compared with the 18th of the last.
 */
object InsightsEngine {

    const val HISTORY = 6

    // ---- Overview ------------------------------------------------------------------------

    fun overview(index: DailyIndex, frame: PeriodFrame, today: LocalDate, config: PeriodConfig): Overview {
        val soFar = frame.toDate(today)
        val days = soFar?.dayCount ?: 0
        val total = index.total(frame.range)
        return Overview(
            totalMinor = total,
            count = index.count(frame.range),
            perDayMinor = if (days > 0 && soFar != null) index.total(soFar) / days else 0,
            daysSoFar = days,
            vsPrevious = change(index, frame, frame.previous(config), today),
            vsLastYear = change(index, frame, frame.lastYear(config), today),
            projection = projection(index, frame, today, config),
        )
    }

    /** This period (so far, while it runs) against [base] (the same days of it, while it runs). */
    fun change(index: DailyIndex, frame: PeriodFrame, base: DateRange, today: LocalDate): Change? {
        val soFar = frame.toDate(today) ?: return null
        val running = frame.isRunning(today)
        val current = if (running) soFar else frame.range
        val baseRange = if (running) base.firstDays(soFar.dayCount) else base
        if (!index.covers(baseRange)) return null
        val baseTotal = index.total(baseRange)
        if (baseTotal <= 0) return null
        return Change(index.total(current), baseTotal, baseRange)
    }

    private fun projection(index: DailyIndex, frame: PeriodFrame, today: LocalDate, config: PeriodConfig): Projection? {
        if (frame.granularity != Granularity.MONTH || !frame.isRunning(today)) return null
        val soFarRange = frame.toDate(today) ?: return null
        val elapsed = soFarRange.dayCount
        val soFar = index.total(soFarRange)
        val history = (1..HISTORY).map { frame.back(it, config) }.filter { index.covers(it) && index.total(it) > 0 }
        if (history.size >= 3) {
            val usual = history.map { index.total(it) }.average()
            val rest = history.map { index.total(it) - index.total(it.firstDays(elapsed)) }.average()
            return Projection(soFar, soFar + Math.round(rest), Math.round(usual), fromHistory = true)
        }
        if (elapsed < 7) return null
        return Projection(soFar, soFar * frame.range.dayCount / elapsed, null, fromHistory = false)
    }

    // ---- Pace ----------------------------------------------------------------------------

    /** Cumulative spend through the period, against the previous one and the recent average. */
    fun pace(index: DailyIndex, frame: PeriodFrame, today: LocalDate, config: PeriodConfig): Pace? {
        val range = frame.range
        if (range.dayCount < 2 || range.dayCount > MAX_PACE_DAYS) return null
        val soFar = frame.toDate(today) ?: return null
        val length = range.dayCount.toInt()
        val previous = frame.previous(config).takeIf { index.covers(it) }
        val history = (1..HISTORY).map { frame.back(it, config) }.filter { index.covers(it) }
        val average = if (history.size >= 2) {
            List(length) { i -> Math.round(history.map { index.total(it.firstDays(i + 1L)) }.average()) }
        } else {
            null
        }
        return Pace(
            length = length,
            current = cumulative(index, range.start, soFar.dayCount.toInt()),
            previous = previous?.let { cumulative(index, it.start, it.dayCount.toInt()) },
            average = average,
            averageOf = if (average != null) history.size else 0,
        )
    }

    private fun cumulative(index: DailyIndex, start: LocalDate, days: Int): List<Long> = List(days) { i ->
        index.total(DateRange(start, start.plusDays(i.toLong())))
    }

    // ---- Categories ----------------------------------------------------------------------

    fun categories(
        index: DailyIndex,
        frame: PeriodFrame,
        today: LocalDate,
        config: PeriodConfig,
        tree: CategoryTree,
        level: CategoryLevel,
        sparks: Int = HISTORY,
    ): List<CategoryInsight> {
        val current = categoryTotals(index, frame.range, tree, level)
        val grand = current.values.sumOf { it[0] }
        val soFar = frame.toDate(today)
        val running = frame.isRunning(today) && soFar != null
        val currentForChange = if (running) categoryTotals(index, soFar!!, tree, level) else current
        val base = frame.previous(config).let { if (running) it.firstDays(soFar!!.dayCount) else it }
        val previous = if (index.covers(base)) categoryTotals(index, base, tree, level) else null
        val sparkTotals = ((sparks - 1) downTo 1).map { categoryTotals(index, frame.back(it, config), tree, level) } + listOf(current)
        return current.entries
            .filter { it.value[0] > 0 }
            .map { (id, acc) ->
                val baseTotal = previous?.get(id)?.get(0) ?: 0L
                CategoryInsight(
                    categoryId = id,
                    totalMinor = acc[0],
                    count = acc[1].toInt(),
                    share = if (grand > 0) acc[0].toDouble() / grand else 0.0,
                    change = if (baseTotal > 0) Change(currentForChange[id]?.get(0) ?: 0L, baseTotal, base) else null,
                    spark = sparkTotals.map { it[id]?.get(0) ?: 0L },
                )
            }
            .sortedWith(compareByDescending<CategoryInsight> { it.totalMinor }.thenBy { it.categoryId.value })
    }

    /** Total and count per category (or per group) in [range]. */
    fun categoryTotals(index: DailyIndex, range: DateRange, tree: CategoryTree, level: CategoryLevel): Map<CategoryId, LongArray> {
        val result = LinkedHashMap<CategoryId, LongArray>()
        for (row in index.rowsIn(range)) {
            val key = if (level == CategoryLevel.GROUP) tree.groupOf(row.categoryId)?.id ?: row.categoryId else row.categoryId
            val acc = result.getOrPut(key) { LongArray(2) }
            acc[0] += row.totalMinor
            acc[1] += row.count.toLong()
        }
        return result
    }

    // ---- Trend ---------------------------------------------------------------------------

    /**
     * The [count] periods of [granularity] up to the one containing [end], stacked by the
     * [stackTop] largest groups of the window (the rest as one "other" stack). Periods before the
     * first expense are left out.
     */
    fun trend(
        index: DailyIndex,
        end: LocalDate,
        granularity: Granularity,
        count: Int,
        today: LocalDate,
        config: PeriodConfig,
        tree: CategoryTree,
        stackTop: Int = 5,
    ): Trend {
        val all = ((count - 1) downTo 0).map { PeriodMath.shift(end, granularity, -it, config) }
        val firstData = index.bounds?.start
        val buckets = all.dropWhile { firstData != null && it.endInclusive.isBefore(firstData) }.ifEmpty { listOf(all.last()) }
        val totals = buckets.map(index::total)
        val perBucket = buckets.map { categoryTotals(index, it, tree, CategoryLevel.GROUP) }
        val top = if (stackTop <= 0) {
            emptyList()
        } else {
            perBucket.flatMap { it.entries }
                .groupBy({ it.key }, { it.value[0] })
                .mapValues { it.value.sum() }
                .entries.filter { it.value > 0 }
                .sortedWith(compareByDescending<Map.Entry<CategoryId, Long>> { it.value }.thenBy { it.key.value })
                .take(stackTop)
                .map { it.key }
        }
        val stacks = top.map { id -> TrendStack(id, perBucket.map { it[id]?.get(0) ?: 0L }) }
        val other = totals.mapIndexed { i, t -> t - stacks.sumOf { it.totals[i] } }
        val withOther = if (top.isNotEmpty() && other.any { it > 0 }) stacks + TrendStack(null, other) else stacks
        val last = buckets.last()
        val partial = today in last && today.isBefore(last.endInclusive)
        // Three buckets ending here; an unfinished bucket is measured against the three finished
        // ones before it, since averaging it in would drag the yardstick down.
        val rolling = totals.indices.map { i ->
            val end = if (partial && i == totals.lastIndex) i else i + 1
            if (end < 3) null else Math.round(totals.subList(end - 3, end).average())
        }
        return Trend(granularity, buckets, totals, withOther, rolling, lastIsPartial = partial)
    }

    // ---- Patterns ------------------------------------------------------------------------

    fun patterns(index: DailyIndex, expenses: List<Transaction>, frame: PeriodFrame, today: LocalDate, config: PeriodConfig): Patterns? {
        val span = frame.toDate(today) ?: return null
        val sums = LongArray(7)
        val dayCounts = IntArray(7)
        var total = 0L
        var weekend = 0L
        var weekendDays = 0
        val calendar = ArrayList<DayCell>(span.dayCount.toInt())
        var noSpend = 0
        var runStart: LocalDate? = null
        var longest: DateRange? = null
        for (day in span.days()) {
            val t = index.on(day)
            val i = day.dayOfWeek.value - 1
            sums[i] += t
            dayCounts[i]++
            total += t
            if (config.isWeekend(day)) {
                weekend += t
                weekendDays++
            }
            calendar += DayCell(day, t)
            // Today isn't over yet, so it can't be a no-spend day.
            if (t == 0L && day.isBefore(today)) {
                noSpend++
                if (runStart == null) runStart = day
                val run = DateRange(runStart, day)
                if (longest == null || run.dayCount > longest.dayCount) longest = run
            } else {
                runStart = null
            }
        }
        val days = calendar.size
        val byHour = LongArray(24)
        for (tx in expenses) {
            if (tx.type == TransactionType.EXPENSE && !tx.isDeleted && tx.localDate in span) byHour[tx.localDateTime.hour] += tx.amountMinor
        }
        return Patterns(
            weekdayAverage = (0L until 7L).map { config.weekStart.plus(it) }.map { d ->
                d to
                    (if (dayCounts[d.value - 1] > 0) sums[d.value - 1] / dayCounts[d.value - 1] else 0L)
            },
            weekendShare = if (total > 0) weekend.toDouble() / total else 0.0,
            weekendDayShare = if (days > 0) weekendDays.toDouble() / days else 0.0,
            weekendPerDayMinor = if (weekendDays > 0) weekend / weekendDays else 0,
            weekdayPerDayMinor = if (days > weekendDays) (total - weekend) / (days - weekendDays) else 0,
            byHour = byHour.toList(),
            calendar = calendar,
            noSpendDays = noSpend,
            longestNoSpend = longest,
        )
    }

    /** The [n] largest expenses in [range], newest first among equal amounts. */
    fun top(expenses: List<Transaction>, range: DateRange, n: Int): List<Transaction> = expenses
        .filter { it.type == TransactionType.EXPENSE && !it.isDeleted && it.localDate in range }
        .sortedWith(compareByDescending<Transaction> { it.amountMinor }.thenByDescending { it.occurredAt })
        .take(n)

    // ---- Tables --------------------------------------------------------------------------

    /** Month × year totals from the first expense's year to today's. */
    fun yearMatrix(index: DailyIndex, today: LocalDate, config: PeriodConfig): YearMatrix? {
        val bounds = index.bounds ?: return null
        val months = (0L until 12L).map { config.yearStartMonth.plus(it) }
        val lastYear = PeriodMath.periodOf(maxOf(today, bounds.start), Granularity.YEAR, config)
        val years = ArrayList<YearColumn>()
        var year = PeriodMath.periodOf(bounds.start, Granularity.YEAR, config)
        while (!year.start.isAfter(lastYear.start)) {
            val cells = (0 until 12).map { i ->
                val month = PeriodMath.shift(year.start, Granularity.MONTH, i, config)
                if (month.endInclusive.isBefore(bounds.start) || month.start.isAfter(today)) null else index.total(month)
            }
            years += YearColumn(year, cells, index.total(year))
            year = PeriodMath.shift(year.start, Granularity.YEAR, 1, config)
        }
        return YearMatrix(months, years)
    }

    fun compare(index: DailyIndex, current: DateRange, base: DateRange, tree: CategoryTree, level: CategoryLevel): PeriodComparison {
        val a = categoryTotals(index, current, tree, level)
        val b = categoryTotals(index, base, tree, level)
        val rows = (a.keys + b.keys).map { CategoryDiff(it, a[it]?.get(0) ?: 0L, b[it]?.get(0) ?: 0L) }
            .sortedWith(compareByDescending<CategoryDiff> { kotlin.math.abs(it.deltaMinor) }.thenBy { it.categoryId.value })
        return PeriodComparison(current, base, index.total(current), index.total(base), index.count(current), index.count(base), rows)
    }

    // ---- Category detail -----------------------------------------------------------------

    fun categoryDetail(
        index: DailyIndex,
        expenses: List<Transaction>,
        frame: PeriodFrame,
        today: LocalDate,
        config: PeriodConfig,
        tree: CategoryTree,
        id: CategoryId,
    ): CategoryDetail {
        val ids = tree.withDescendants(id)
        val own = index.only(ids)
        val range = frame.range
        val total = own.total(range)
        val count = own.count(range)
        val all = index.total(range)
        val days = frame.toDate(today)?.dayCount ?: 0
        val isGroup = tree[id]?.isGroup == true
        return CategoryDetail(
            categoryId = id,
            totalMinor = total,
            count = count,
            share = if (all > 0) total.toDouble() / all else 0.0,
            averageTicketMinor = if (count > 0) total / count else 0,
            perWeek = if (days > 0) count * 7.0 / days else 0.0,
            change = change(own, frame, frame.previous(config), today),
            trend = trend(own, minOf(range.endInclusive, maxOf(today, range.start)), Granularity.MONTH, 12, today, config, tree, stackTop = 0),
            children = if (isGroup) categories(own, frame, today, config, tree, CategoryLevel.CATEGORY) else emptyList(),
            expenses = expenses
                .filter { it.type == TransactionType.EXPENSE && !it.isDeleted && it.categoryId in ids && it.localDate in range }
                .sortedWith(compareByDescending<Transaction> { it.occurredAt }.thenByDescending { it.id.value }),
        )
    }

    /** Longest range the pace chart draws day by day (a year and a bit). */
    private const val MAX_PACE_DAYS = 400L
}
