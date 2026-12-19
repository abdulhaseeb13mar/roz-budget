package app.rozbudget.core.domain.insights

import app.rozbudget.core.model.CategoryId
import app.rozbudget.core.model.CategoryTree
import app.rozbudget.core.model.DateRange
import app.rozbudget.core.model.Granularity
import app.rozbudget.core.model.PeriodConfig
import app.rozbudget.core.model.Transaction
import app.rozbudget.core.model.TransactionType
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.abs

/** A finding worth a card. [score] orders the cards; each kind says what its evidence is. */
sealed interface Insight {
    val score: Double

    /** A category spent [ratio] more (or less) than its average over [periods] earlier periods (same days so far). */
    data class Mover(
        val categoryId: CategoryId,
        val currentMinor: Long,
        val averageMinor: Long,
        val periods: Int,
        val range: DateRange,
        override val score: Double,
    ) : Insight {
        val ratio: Double get() = currentMinor.toDouble() / averageMinor - 1
    }

    /** One expense far above what its category usually sees: [multiple] × its 90th-percentile amount. */
    data class Unusual(val expense: Transaction, val typicalLargeMinor: Long, val multiple: Double, override val score: Double) : Insight

    /** About [monthlyMinor] in a category (with the same note, if any) every month for [months] months. */
    data class Recurring(
        val categoryId: CategoryId,
        val note: String?,
        val monthlyMinor: Long,
        val months: Int,
        val last: LocalDate,
        override val score: Double,
    ) : Insight

    /** Weekend days averaged [ratio] × a weekday, and took [share] of the spending. */
    data class WeekendHeavy(val share: Double, val weekendPerDayMinor: Long, val weekdayPerDayMinor: Long, override val score: Double) : Insight {
        val ratio: Double get() = weekendPerDayMinor.toDouble() / weekdayPerDayMinor
    }

    data class NoSpendDays(val days: Int, val longest: DateRange?, override val score: Double) : Insight

    /** A running month heading [ratio] above (or below) the usual month. */
    data class PaceWarning(val projectedMinor: Long, val usualMinor: Long, override val score: Double) : Insight {
        val ratio: Double get() = projectedMinor.toDouble() / usualMinor - 1
    }

    /** One group took [share] of the period's spending. */
    data class Concentration(val categoryId: CategoryId, val share: Double, val totalMinor: Long, override val score: Double) : Insight
}

/** The thresholds of each rule, in one place (and each pinned by a unit test). */
object InsightThresholds {
    /** Movers: at least this change against the average… */
    const val MOVER_RATIO = 0.30

    /** …worth at least this share of a usual period's total… */
    const val MOVER_SHARE_OF_TOTAL = 0.05

    /** …with at least this many earlier periods to average, and this many days into the period. */
    const val MOVER_MIN_PERIODS = 3
    const val MIN_DAYS = 7L

    /** Unusual: at least this many × the category's 90th percentile over the year before… */
    const val UNUSUAL_MULTIPLE = 3.0

    /** …a modified z-score at least this high (when amounts vary at all)… */
    const val UNUSUAL_Z = 3.5

    /** …and at least this many earlier expenses in the category to judge by. */
    const val UNUSUAL_MIN_HISTORY = 8

    /** Recurring: at least this many monthly payments within this tolerance, the last one recent. */
    const val RECURRING_MIN_MONTHS = 3
    const val RECURRING_TOLERANCE = 0.15
    const val RECURRING_MIN_GAP_DAYS = 26L
    const val RECURRING_MAX_GAP_DAYS = 35L
    const val RECURRING_ACTIVE_DAYS = 40L
    const val RECURRING_LOOKBACK_DAYS = 200L

    /** Other expenses allowed in the same category (and note) during a recurring run. */
    const val RECURRING_STRAYS = 1

    /** Weekend-heavy: a weekend day at least this many × a weekday, over at least two weeks. */
    const val WEEKEND_RATIO = 1.5
    const val WEEKEND_MIN_DAYS = 14L

    /** No-spend days: at least this many finished days without spending. */
    const val NO_SPEND_DAYS = 3

    /** Pace: heading at least this far from the usual month, five days in. */
    const val PACE_RATIO = 0.15
    const val PACE_MIN_DAYS = 5L

    /** Concentration: one group with at least this share of the period. */
    const val CONCENTRATION_SHARE = 0.5

    const val MAX_CARDS = 6
}

object InsightRules {

    /**
     * The insights for [frame], best first. [expenses] must cover the frame and the year before it
     * (for unusual amounts) and the months before today (for recurring payments).
     */
    fun evaluate(
        index: DailyIndex,
        expenses: List<Transaction>,
        frame: PeriodFrame,
        today: LocalDate,
        config: PeriodConfig,
        tree: CategoryTree,
    ): List<Insight> {
        val live = expenses.filter { it.type == TransactionType.EXPENSE && !it.isDeleted }
        val all = movers(index, frame, today, config) +
            unusual(live, frame, today) +
            recurring(live, frame, today) +
            listOfNotNull(
                weekendHeavy(index, frame, today, config),
                noSpend(index, frame, today, config),
                pace(index, frame, today, config),
                concentration(index, frame, tree),
            )
        return all.sortedByDescending { it.score }.take(InsightThresholds.MAX_CARDS)
    }

    // ---- movers ---------------------------------------------------------------------------

    fun movers(index: DailyIndex, frame: PeriodFrame, today: LocalDate, config: PeriodConfig): List<Insight.Mover> {
        val soFar = frame.toDate(today) ?: return emptyList()
        if (soFar.dayCount < minOf(InsightThresholds.MIN_DAYS, frame.range.dayCount)) return emptyList()
        val running = frame.isRunning(today)
        val bases = (1..InsightsEngine.HISTORY)
            .map { frame.back(it, config).let { b -> if (running) b.firstDays(soFar.dayCount) else b } }
            .filter { index.covers(it) && index.total(it) > 0 }
        if (bases.size < InsightThresholds.MOVER_MIN_PERIODS) return emptyList()
        val usualTotal = bases.sumOf { index.total(it) }.toDouble() / bases.size
        val current = InsightsEngine.categoryTotals(index, soFar, CategoryTree(emptyList()), CategoryLevel.CATEGORY)
        val history = bases.map { InsightsEngine.categoryTotals(index, it, CategoryTree(emptyList()), CategoryLevel.CATEGORY) }
        val ids = current.keys + history.flatMap { it.keys }
        val found = ids.mapNotNull { id ->
            val cur = current[id]?.get(0) ?: 0L
            val avg = Math.round(history.sumOf { it[id]?.get(0) ?: 0L }.toDouble() / bases.size)
            if (avg <= 0) return@mapNotNull null
            val delta = cur - avg
            val ratio = cur.toDouble() / avg - 1
            if (abs(ratio) < InsightThresholds.MOVER_RATIO || abs(delta) < InsightThresholds.MOVER_SHARE_OF_TOTAL * usualTotal) return@mapNotNull null
            Insight.Mover(id, cur, avg, bases.size, soFar, score = abs(delta) / usualTotal * 10)
        }
        val rises = found.filter { it.currentMinor > it.averageMinor }.sortedByDescending { it.score }.take(2)
        val drops = found.filter { it.currentMinor < it.averageMinor }.sortedByDescending { it.score }.take(1)
        return rises + drops
    }

    // ---- unusual expenses -----------------------------------------------------------------

    fun unusual(expenses: List<Transaction>, frame: PeriodFrame, today: LocalDate): List<Insight.Unusual> {
        val soFar = frame.toDate(today) ?: return emptyList()
        val byCategory = expenses.groupBy { it.categoryId }
        return expenses.filter { it.localDate in soFar }.mapNotNull { tx ->
            val history = byCategory[tx.categoryId].orEmpty()
                .filter { it.id != tx.id && it.localDate.isBefore(tx.localDate) && !it.localDate.isBefore(tx.localDate.minusDays(365)) }
                .map { it.amountMinor }
                .sorted()
            if (history.size < InsightThresholds.UNUSUAL_MIN_HISTORY) return@mapNotNull null
            val p90 = percentile(history, 0.9)
            if (p90 <= 0 || tx.amountMinor < InsightThresholds.UNUSUAL_MULTIPLE * p90) return@mapNotNull null
            val median = percentile(history, 0.5)
            val mad = percentile(history.map { abs(it - median) }.sorted(), 0.5)
            if (mad > 0 && 0.6745 * (tx.amountMinor - median) / mad < InsightThresholds.UNUSUAL_Z) return@mapNotNull null
            val multiple = tx.amountMinor.toDouble() / p90
            Insight.Unusual(tx, p90, multiple, score = minOf(multiple, 10.0) / 2)
        }.sortedByDescending { it.multiple }.take(2)
    }

    /** Nearest-rank percentile of sorted [values]. */
    internal fun percentile(values: List<Long>, p: Double): Long = values[(Math.ceil(p * values.size).toInt() - 1).coerceIn(0, values.lastIndex)]

    // ---- recurring ------------------------------------------------------------------------

    fun recurring(expenses: List<Transaction>, frame: PeriodFrame, today: LocalDate): List<Insight.Recurring> {
        if (today !in frame.range) return emptyList()
        val since = today.minusDays(InsightThresholds.RECURRING_LOOKBACK_DAYS)
        val groups = expenses
            .filter { !it.localDate.isBefore(since) && !it.localDate.isAfter(today) }
            .groupBy { it.categoryId to it.note?.trim()?.lowercase()?.takeIf(String::isNotEmpty) }
        return groups.mapNotNull { (key, items) ->
            val chain = longestMonthlyChain(items.sortedBy { it.localDate }) ?: return@mapNotNull null
            if (ChronoUnit.DAYS.between(chain.last().localDate, today) > InsightThresholds.RECURRING_ACTIVE_DAYS) return@mapNotNull null
            // A payment a month, not frequent spending that happens to contain one: daily groceries
            // or weekly dinners hold monthly-spaced chains too, but much else besides.
            val span = chain.first().localDate..chain.last().localDate
            if (items.count { it.localDate in span } > chain.size + InsightThresholds.RECURRING_STRAYS) return@mapNotNull null
            val monthly = percentile(chain.map { it.amountMinor }.sorted(), 0.5)
            val note = items.firstNotNullOfOrNull { it.note?.trim()?.takeIf(String::isNotEmpty) }.takeIf { key.second != null }
            Insight.Recurring(key.first, note, monthly, chain.size, chain.last().localDate, score = 0.8 + 0.05 * chain.size)
        }.sortedByDescending { it.monthlyMinor }.take(2)
    }

    /** The longest run of payments about a month apart with amounts close to the first one's. */
    internal fun longestMonthlyChain(sorted: List<Transaction>): List<Transaction>? {
        var best: List<Transaction>? = null
        for (start in sorted.indices) {
            val first = sorted[start]
            val chain = arrayListOf(first)
            var i = start + 1
            while (i < sorted.size) {
                val gap = ChronoUnit.DAYS.between(chain.last().localDate, sorted[i].localDate)
                if (gap > InsightThresholds.RECURRING_MAX_GAP_DAYS) break
                val close = abs(sorted[i].amountMinor - first.amountMinor) <= InsightThresholds.RECURRING_TOLERANCE * first.amountMinor
                if (gap >= InsightThresholds.RECURRING_MIN_GAP_DAYS && close) chain += sorted[i]
                i++
            }
            if (chain.size >= InsightThresholds.RECURRING_MIN_MONTHS && chain.size > (best?.size ?: 0)) best = chain
        }
        return best
    }

    // ---- period shape ---------------------------------------------------------------------

    fun weekendHeavy(index: DailyIndex, frame: PeriodFrame, today: LocalDate, config: PeriodConfig): Insight.WeekendHeavy? {
        val soFar = frame.toDate(today) ?: return null
        if (soFar.dayCount < InsightThresholds.WEEKEND_MIN_DAYS || config.weekendDays.isEmpty()) return null
        val p = InsightsEngine.patterns(index, emptyList(), frame, today, config) ?: return null
        if (p.weekdayPerDayMinor <= 0 || p.weekendPerDayMinor < InsightThresholds.WEEKEND_RATIO * p.weekdayPerDayMinor) return null
        val ratio = p.weekendPerDayMinor.toDouble() / p.weekdayPerDayMinor
        return Insight.WeekendHeavy(p.weekendShare, p.weekendPerDayMinor, p.weekdayPerDayMinor, score = 0.5 + (ratio - InsightThresholds.WEEKEND_RATIO) / 2)
    }

    fun noSpend(index: DailyIndex, frame: PeriodFrame, today: LocalDate, config: PeriodConfig): Insight.NoSpendDays? {
        val soFar = frame.toDate(today) ?: return null
        if (soFar.dayCount < InsightThresholds.MIN_DAYS || index.bounds == null || !index.covers(soFar)) return null
        val p = InsightsEngine.patterns(index, emptyList(), frame, today, config) ?: return null
        if (p.noSpendDays < InsightThresholds.NO_SPEND_DAYS) return null
        return Insight.NoSpendDays(p.noSpendDays, p.longestNoSpend, score = 0.4 + 0.02 * p.noSpendDays)
    }

    fun pace(index: DailyIndex, frame: PeriodFrame, today: LocalDate, config: PeriodConfig): Insight.PaceWarning? {
        if (frame.granularity != Granularity.MONTH) return null
        val soFar = frame.toDate(today) ?: return null
        if (soFar.dayCount < InsightThresholds.PACE_MIN_DAYS) return null
        val projection = InsightsEngine.overview(index, frame, today, config).projection ?: return null
        val usual = projection.usualMonthMinor ?: return null
        if (!projection.fromHistory || usual <= 0) return null
        val ratio = projection.projectedMinor.toDouble() / usual - 1
        if (abs(ratio) < InsightThresholds.PACE_RATIO) return null
        return Insight.PaceWarning(projection.projectedMinor, usual, score = abs(ratio) * 5)
    }

    fun concentration(index: DailyIndex, frame: PeriodFrame, tree: CategoryTree): Insight.Concentration? {
        val groups = InsightsEngine.categoryTotals(index, frame.range, tree, CategoryLevel.GROUP).filterValues { it[0] > 0 }
        if (groups.size < 2) return null
        val total = groups.values.sumOf { it[0] }
        val (id, top) = groups.maxBy { it.value[0] }
        val share = top[0].toDouble() / total
        if (share < InsightThresholds.CONCENTRATION_SHARE) return null
        return Insight.Concentration(id, share, top[0], score = share)
    }
}
