package app.spendly.core.domain.suggest

import app.spendly.core.model.CategoryId
import app.spendly.core.model.PeriodConfig
import java.time.Duration
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.min

/** One past expense, reduced to what the ranker needs. */
data class UsageSample(
    val categoryId: CategoryId,
    val at: LocalDateTime,
    val amountMinor: Long,
)

/**
 * Ranks categories for the Add screen's suggestion chips, and finds a category's usual amounts.
 *
 * Score = 3 × uses near this time of day on the same kind of day (weekday/weekend, last 180 days)
 *       + 1 × uses in the last 90 days
 *       + recency bonus (10 / (1 + days since last use)).
 * Pure and deterministic so it can be unit tested against fixed histories.
 */
object SuggestionRanker {
    private val TIME_WINDOW: Duration = Duration.ofHours(2)
    private const val CONTEXT_DAYS = 180L
    private const val FREQUENCY_DAYS = 90L

    fun rank(
        history: List<UsageSample>,
        now: LocalDateTime,
        config: PeriodConfig,
        eligible: Set<CategoryId>,
        limit: Int = 8,
    ): List<CategoryId> {
        if (eligible.isEmpty()) return emptyList()
        val nowIsWeekend = config.isWeekend(now.toLocalDate())
        val scores = HashMap<CategoryId, Double>()
        val lastUse = HashMap<CategoryId, LocalDateTime>()
        for (s in history) {
            if (s.categoryId !in eligible || s.at.isAfter(now)) continue
            val ageDays = ChronoUnit.DAYS.between(s.at.toLocalDate(), now.toLocalDate())
            var score = 0.0
            if (ageDays <= FREQUENCY_DAYS) score += 1.0
            if (ageDays <= CONTEXT_DAYS &&
                config.isWeekend(s.at.toLocalDate()) == nowIsWeekend &&
                minutesApartOnClock(s.at, now) <= TIME_WINDOW.toMinutes()
            ) {
                score += 3.0
            }
            if (score > 0) scores.merge(s.categoryId, score, Double::plus)
            val prev = lastUse[s.categoryId]
            if (prev == null || s.at.isAfter(prev)) lastUse[s.categoryId] = s.at
        }
        for ((id, last) in lastUse) {
            val days = ChronoUnit.DAYS.between(last.toLocalDate(), now.toLocalDate()).coerceAtLeast(0)
            scores.merge(id, 10.0 / (1 + days), Double::plus)
        }
        return scores.entries
            .sortedWith(compareByDescending<Map.Entry<CategoryId, Double>> { it.value }.thenBy { it.key.value })
            .take(limit)
            .map { it.key }
    }

    /** Circular distance between two times of day, in minutes (23:30 and 00:30 are 60 apart). */
    internal fun minutesApartOnClock(a: LocalDateTime, b: LocalDateTime): Long {
        val ma = a.hour * 60 + a.minute
        val mb = b.hour * 60 + b.minute
        val d = abs(ma - mb)
        return min(d, 24 * 60 - d).toLong()
    }

    /**
     * The category's most used amounts in the last [days] days, most frequent first
     * (ties: most recent first). Only amounts used at least [minUses] times qualify.
     */
    fun frequentAmounts(
        history: List<UsageSample>,
        categoryId: CategoryId,
        now: LocalDateTime,
        days: Long = FREQUENCY_DAYS,
        limit: Int = 3,
        minUses: Int = 2,
    ): List<Long> {
        val cutoff = now.toLocalDate().minusDays(days)
        data class Agg(var count: Int, var last: LocalDateTime)
        val agg = LinkedHashMap<Long, Agg>()
        for (s in history) {
            if (s.categoryId != categoryId || s.at.toLocalDate().isBefore(cutoff) || s.at.isAfter(now)) continue
            val a = agg.getOrPut(s.amountMinor) { Agg(0, s.at) }
            a.count++
            if (s.at.isAfter(a.last)) a.last = s.at
        }
        return agg.entries
            .filter { it.value.count >= minUses }
            .sortedWith(
                compareByDescending<Map.Entry<Long, Agg>> { it.value.count }
                    .thenByDescending { it.value.last }
                    .thenBy { it.key },
            )
            .take(limit)
            .map { it.key }
    }
}
