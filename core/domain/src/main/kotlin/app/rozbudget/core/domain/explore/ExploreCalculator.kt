package app.rozbudget.core.domain.explore

import app.rozbudget.core.domain.time.PeriodMath
import app.rozbudget.core.model.CategoryId
import app.rozbudget.core.model.CategoryTree
import app.rozbudget.core.model.DateRange
import app.rozbudget.core.model.Granularity
import app.rozbudget.core.model.PeriodConfig
import app.rozbudget.core.model.PeriodTotal
import app.rozbudget.core.model.Transaction
import app.rozbudget.core.model.TransactionType
import java.time.LocalDate

/**
 * Totals per period across a range, with the figures shown under the bars. With [today], periods still to come are left out unless they hold expenses, and
 * only finished periods can be the lowest (a month 18 days in isn't a "low" month). For the same reason the average of weeks, months and longer
 * periods leaves out the unfinished one when finished ones exist; a day average counts today, like the per-day figure.
 */
data class PeriodBreakdown(val granularity: Granularity, val buckets: List<PeriodTotal>, val today: LocalDate? = null) {
    val totalMinor: Long get() = buckets.sumOf { it.totalMinor }
    private val averaged: List<PeriodTotal>
        get() = if (today == null || granularity == Granularity.DAY) buckets else buckets.filter { it.range.endInclusive < today }.ifEmpty { buckets }

    /** True when [averageMinor] leaves out an unfinished period. */
    val averageOfFinished: Boolean get() = averaged.size < buckets.size
    val averageMinor: Long get() = averaged.let { a -> if (a.isEmpty()) 0 else a.sumOf { it.totalMinor } / a.size }
    val highest: PeriodTotal? get() = buckets.filter { it.totalMinor > 0 }.maxByOrNull { it.totalMinor }
    val lowest: PeriodTotal? get() = buckets.filter { today == null || it.range.endInclusive < today }.minByOrNull { it.totalMinor }
    val maxMinor: Long get() = buckets.maxOfOrNull { it.totalMinor } ?: 0
}

/** Pure Explore logic: filtering, breakdowns and drill-down. */
object ExploreCalculator {

    /**
     * A predicate for [filter]. Built once per filter change: category sets are expanded (a group
     * includes its categories) and the search text is normalised up front.
     */
    fun matcher(filter: ExpenseFilter, tree: CategoryTree, config: PeriodConfig): (Transaction) -> Boolean {
        val categories: Set<CategoryId>? = filter.categoryIds.takeIf { it.isNotEmpty() }
            ?.flatMapTo(mutableSetOf()) { tree.withDescendants(it) }
        val query = filter.text.trim().lowercase()
        val amountQuery = query.replace(",", "").takeIf { q -> q.isNotEmpty() && q.all { it.isDigit() || it == '.' } }
            ?.toBigDecimalOrNull()?.movePointRight(2)?.toLong()
        val weekdays = when (filter.days) {
            DayFilter.ALL -> null
            DayFilter.WEEKDAYS -> java.time.DayOfWeek.entries.filterNot { it in config.weekendDays }.toSet()
            DayFilter.WEEKENDS -> config.weekendDays
            DayFilter.SPECIFIC -> filter.weekdays.takeIf { it.isNotEmpty() }
        }
        val min = filter.minAmountMinor
        val max = filter.maxAmountMinor
        return { tx ->
            (categories == null || tx.categoryId in categories) &&
                (min == null || tx.amountMinor >= min) &&
                (max == null || tx.amountMinor <= max) &&
                (weekdays == null || tx.localDate.dayOfWeek in weekdays) &&
                (filter.hasNote == null || (tx.note != null) == filter.hasNote) &&
                (filter.sources.isEmpty() || tx.source in filter.sources) &&
                (query.isEmpty() || matchesText(tx, query, amountQuery, tree))
        }
    }

    private fun matchesText(tx: Transaction, query: String, amountQuery: Long?, tree: CategoryTree): Boolean {
        if (tx.note?.lowercase()?.contains(query) == true) return true
        if (tree[tx.categoryId]?.name?.lowercase()?.contains(query) == true) return true
        if (tree.parentOf(tx.categoryId)?.name?.lowercase()?.contains(query) == true) return true
        return amountQuery != null && tx.amountMinor == amountQuery
    }

    /** Live expenses of [all] that match [filter], newest first. */
    fun filter(all: List<Transaction>, filter: ExpenseFilter, tree: CategoryTree, config: PeriodConfig): List<Transaction> {
        val match = matcher(filter, tree, config)
        return all.filter { it.type == TransactionType.EXPENSE && !it.isDeleted && match(it) }
            .sortedWith(compareByDescending<Transaction> { it.occurredAt }.thenByDescending { it.id.value })
    }

    /**
     * Totals of [expenses] per [granularity] bucket of [range] (weekends: weekend days only). With
     * [today], empty buckets that start after it are dropped.
     */
    fun breakdown(expenses: List<Transaction>, range: DateRange, granularity: Granularity, config: PeriodConfig, today: LocalDate? = null): PeriodBreakdown {
        val byDate = HashMap<LocalDate, LongArray>()
        expenses.forEach { tx ->
            if (tx.localDate in range) {
                val cell = byDate.getOrPut(tx.localDate) { LongArray(2) }
                cell[0] += tx.amountMinor
                cell[1] += 1
            }
        }
        val buckets = PeriodMath.buckets(range, granularity, config).map { bucket ->
            var total = 0L
            var count = 0
            bucket.days().forEach { day ->
                byDate[day]?.let {
                    total += it[0]
                    count += it[1].toInt()
                }
            }
            PeriodTotal(bucket, total, count)
        }.filter { today == null || it.range.start <= today || it.count > 0 }
        return PeriodBreakdown(granularity, buckets, today)
    }

    /**
     * Where tapping a bar leads: the bucket as the new range, shown one level finer
     * (year/quarter → months, month/week → days, a day or weekend → its expenses).
     */
    fun drillDown(bucket: DateRange, granularity: Granularity, config: PeriodConfig): Pair<RangeSpec, ExploreView> {
        val full = PeriodMath.periodOf(bucket.start, granularity, config)
        val spec = if (granularity != Granularity.WEEKEND && full == bucket) RangeSpec.Period(granularity, bucket.start) else RangeSpec.Custom(bucket)
        val view = when (granularity) {
            Granularity.YEAR, Granularity.QUARTER -> ExploreView.MONTH
            Granularity.MONTH, Granularity.WEEK -> ExploreView.DAY
            Granularity.DAY, Granularity.WEEKEND -> ExploreView.LIST
        }
        return spec to view
    }
}
