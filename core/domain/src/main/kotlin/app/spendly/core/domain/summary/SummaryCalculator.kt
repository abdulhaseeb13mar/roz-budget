package app.spendly.core.domain.summary

import app.spendly.core.domain.time.PeriodMath
import app.spendly.core.model.CategoryId
import app.spendly.core.model.CategoryTotal
import app.spendly.core.model.CategoryTree
import app.spendly.core.model.DailyCategoryTotal
import app.spendly.core.model.DateRange
import app.spendly.core.model.Granularity
import app.spendly.core.model.PeriodConfig
import app.spendly.core.model.PeriodTotal
import app.spendly.core.model.Totals

/**
 * Turns daily rollup rows into the summaries every screen needs. Pure: the same functions back
 * Home, Explore, Insights, the widget and (later) the AI tools.
 */
object SummaryCalculator {

    fun totals(daily: List<DailyCategoryTotal>, range: DateRange): Totals {
        var total = 0L
        var count = 0
        for (d in daily) {
            if (d.date in range) {
                total += d.totalMinor
                count += d.count
            }
        }
        return Totals(totalMinor = total, count = count, dayCount = range.dayCount)
    }

    /** Zero-filled totals per bucket of [granularity] covering [range]. */
    fun series(
        daily: List<DailyCategoryTotal>,
        range: DateRange,
        granularity: Granularity,
        config: PeriodConfig,
    ): List<PeriodTotal> {
        val buckets = PeriodMath.buckets(range, granularity, config)
        if (buckets.isEmpty()) return emptyList()
        val totals = LongArray(buckets.size)
        val counts = IntArray(buckets.size)
        val sorted = daily.filter { it.date in range }.sortedBy { it.date }
        var b = 0
        for (d in sorted) {
            while (b < buckets.size && d.date.isAfter(buckets[b].endInclusive)) b++
            if (b >= buckets.size) break
            if (d.date in buckets[b]) {
                totals[b] += d.totalMinor
                counts[b] += d.count
            }
        }
        return buckets.mapIndexed { i, r -> PeriodTotal(r, totals[i], counts[i]) }
    }

    /** Total per category inside [range], largest first. */
    fun byCategory(daily: List<DailyCategoryTotal>, range: DateRange): List<CategoryTotal> {
        val totals = HashMap<CategoryId, LongArray>()
        for (d in daily) {
            if (d.date !in range) continue
            val acc = totals.getOrPut(d.categoryId) { LongArray(2) }
            acc[0] += d.totalMinor
            acc[1] += d.count.toLong()
        }
        return totals.map { (id, acc) -> CategoryTotal(id, acc[0], acc[1].toInt()) }
            .sortedWith(compareByDescending<CategoryTotal> { it.totalMinor }.thenBy { it.categoryId.value })
    }

    /** Folds category totals into their groups (a group's own entries count towards itself). */
    fun rollUpToGroups(totals: List<CategoryTotal>, tree: CategoryTree): List<CategoryTotal> {
        val byGroup = LinkedHashMap<CategoryId, LongArray>()
        for (t in totals) {
            val groupId = tree.groupOf(t.categoryId)?.id ?: t.categoryId
            val acc = byGroup.getOrPut(groupId) { LongArray(2) }
            acc[0] += t.totalMinor
            acc[1] += t.count.toLong()
        }
        return byGroup.map { (id, acc) -> CategoryTotal(id, acc[0], acc[1].toInt()) }
            .sortedWith(compareByDescending<CategoryTotal> { it.totalMinor }.thenBy { it.categoryId.value })
    }

    /** Keeps the [keep] largest entries and folds the rest into one "other" total (id = null). */
    fun topWithOther(totals: List<CategoryTotal>, keep: Int): Pair<List<CategoryTotal>, Long> {
        val sorted = totals.sortedByDescending { it.totalMinor }
        val top = sorted.take(keep)
        val other = sorted.drop(keep).sumOf { it.totalMinor }
        return top to other
    }
}
