package app.rozbudget.core.domain.insights

import app.rozbudget.core.model.CategoryId
import app.rozbudget.core.model.DailyCategoryTotal
import app.rozbudget.core.model.DateRange
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * The daily rollup, indexed for the questions Insights asks many times over: the total and count of
 * any date range in constant time (prefix sums over days), and the rows of a range by binary search.
 * Days without spending count as zero, including days before the first and after the last expense.
 */
class DailyIndex private constructor(
    /** Rollup rows sorted by date. */
    private val rows: List<DailyCategoryTotal>,
    private val first: LocalDate?,
    /** prefix[i] is the total of the first i days from [first]. */
    private val prefix: LongArray,
    private val countPrefix: LongArray,
) {
    /** First and last day with an expense, or null when there are none. */
    val bounds: DateRange? = if (rows.isEmpty()) null else DateRange(rows.first().date, rows.last().date)

    fun total(range: DateRange): Long = span(range)?.let { (a, b) -> prefix[b] - prefix[a] } ?: 0L

    fun count(range: DateRange): Int = span(range)?.let { (a, b) -> (countPrefix[b] - countPrefix[a]).toInt() } ?: 0

    fun on(date: LocalDate): Long = total(DateRange.single(date))

    /** True when the data reaches back to [range]'s start, so a total over it is complete. */
    fun covers(range: DateRange): Boolean = bounds?.let { !it.start.isAfter(range.start) } ?: false

    /** Rollup rows inside [range], in date order. */
    fun rowsIn(range: DateRange): List<DailyCategoryTotal> = rows.subList(lowerBound(range.start), lowerBound(range.endInclusive.plusDays(1)))

    /** The same index restricted to [ids]. */
    fun only(ids: Set<CategoryId>): DailyIndex = of(rows.filter { it.categoryId in ids })

    /** [from, to) day positions of [range] clipped to the data, or null when they don't meet. */
    private fun span(range: DateRange): Pair<Int, Int>? {
        val f = first ?: return null
        val days = prefix.size - 1L
        val a = ChronoUnit.DAYS.between(f, range.start).coerceIn(0L, days).toInt()
        val b = (ChronoUnit.DAYS.between(f, range.endInclusive) + 1).coerceIn(0L, days).toInt()
        return if (b <= a) null else a to b
    }

    private fun lowerBound(date: LocalDate): Int {
        var lo = 0
        var hi = rows.size
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (rows[mid].date.isBefore(date)) lo = mid + 1 else hi = mid
        }
        return lo
    }

    companion object {
        fun of(daily: List<DailyCategoryTotal>): DailyIndex {
            val sorted = daily.sortedBy { it.date }
            if (sorted.isEmpty()) return DailyIndex(sorted, null, LongArray(1), LongArray(1))
            val first = sorted.first().date
            val days = ChronoUnit.DAYS.between(first, sorted.last().date).toInt() + 1
            val totals = LongArray(days)
            val counts = LongArray(days)
            for (row in sorted) {
                val i = ChronoUnit.DAYS.between(first, row.date).toInt()
                totals[i] += row.totalMinor
                counts[i] += row.count.toLong()
            }
            val prefix = LongArray(days + 1)
            val countPrefix = LongArray(days + 1)
            for (i in 0 until days) {
                prefix[i + 1] = prefix[i] + totals[i]
                countPrefix[i + 1] = countPrefix[i] + counts[i]
            }
            return DailyIndex(sorted, first, prefix, countPrefix)
        }
    }
}
