package app.rozbudget.core.domain.suggest

import app.rozbudget.core.model.CategoryId
import app.rozbudget.core.model.PeriodConfig
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.time.LocalDateTime

class SuggestionRankerTest {
    private val fuel = CategoryId("fuel")
    private val lunch = CategoryId("lunch")
    private val parking = CategoryId("parking")
    private val gifts = CategoryId("gifts")
    private val all = setOf(fuel, lunch, parking, gifts)
    private val config = PeriodConfig()

    // Thursday 17 Dec 2026, 13:05
    private val now = LocalDateTime.of(2026, 12, 17, 13, 5)

    private fun s(id: CategoryId, at: String, amount: Long = 10_000) = UsageSample(id, LocalDateTime.parse(at), amount)

    @Test fun `time of day context beats raw frequency`() {
        val history = buildList {
            // Fuel: frequent, but always in the evening.
            repeat(10) { add(s(fuel, "2026-12-%02dT20:00".format(it + 1))) }
            // Lunch: fewer uses, but at lunchtime on weekdays.
            add(s(lunch, "2026-12-14T13:00"))
            add(s(lunch, "2026-12-15T12:45"))
            add(s(lunch, "2026-12-16T13:20"))
        }
        val ranked = SuggestionRanker.rank(history, now, config, all)
        assertThat(ranked.first()).isEqualTo(lunch)
        assertThat(ranked).containsExactly(lunch, fuel).inOrder()
    }

    @Test fun `weekend context is separate from weekdays`() {
        val saturdayNoon = LocalDateTime.of(2026, 12, 19, 12, 0)
        val history = listOf(
            s(lunch, "2026-12-14T12:00"),
            s(lunch, "2026-12-15T12:00"),
            s(lunch, "2026-12-16T12:00"),
            s(gifts, "2026-12-12T12:10"),
            s(gifts, "2026-12-13T11:50"),
        )
        assertThat(SuggestionRanker.rank(history, saturdayNoon, config, all).first()).isEqualTo(gifts)
    }

    @Test fun `ineligible archived categories are never suggested`() {
        val history = listOf(s(parking, "2026-12-17T13:00"), s(fuel, "2026-12-10T09:00"))
        assertThat(SuggestionRanker.rank(history, now, config, setOf(fuel))).containsExactly(fuel)
        assertThat(SuggestionRanker.rank(history, now, config, emptySet())).isEmpty()
    }

    @Test fun `future samples are ignored and limit applies`() {
        val history = listOf(s(parking, "2026-12-18T13:00")) +
            (1..9).map { s(CategoryId("c$it"), "2026-12-1${it % 7}T10:00") }
        val eligible = history.map { it.categoryId }.toSet()
        val ranked = SuggestionRanker.rank(history, now, config, eligible, limit = 5)
        assertThat(ranked).hasSize(5)
        assertThat(ranked).doesNotContain(parking)
    }

    @Test fun `ranking is deterministic on ties`() {
        val history = listOf(s(gifts, "2026-12-10T08:00"), s(fuel, "2026-12-10T08:00"))
        assertThat(SuggestionRanker.rank(history, now, config, all)).containsExactly(fuel, gifts).inOrder()
    }

    @Test fun `clock distance wraps around midnight`() {
        val a = LocalDateTime.of(2026, 1, 1, 23, 30)
        val b = LocalDateTime.of(2026, 1, 2, 0, 30)
        assertThat(SuggestionRanker.minutesApartOnClock(a, b)).isEqualTo(60)
    }

    @Test fun `frequent amounts are the most repeated recent amounts`() {
        val history = listOf(
            s(parking, "2026-12-01T10:00", 3_000), s(parking, "2026-12-02T10:00", 3_000), s(parking, "2026-12-03T10:00", 3_000),
            s(parking, "2026-12-04T10:00", 5_000), s(parking, "2026-12-15T10:00", 5_000),
            s(parking, "2026-12-16T10:00", 10_000),
            s(parking, "2026-01-01T10:00", 7_000), s(parking, "2026-01-02T10:00", 7_000), s(parking, "2026-01-03T10:00", 7_000),
            s(fuel, "2026-12-10T10:00", 50_000), s(fuel, "2026-12-11T10:00", 50_000),
        )
        assertThat(SuggestionRanker.frequentAmounts(history, parking, now)).containsExactly(3_000L, 5_000L).inOrder()
        assertThat(SuggestionRanker.frequentAmounts(history, parking, now, days = 400)).containsExactly(3_000L, 7_000L, 5_000L).inOrder()
        assertThat(SuggestionRanker.frequentAmounts(history, gifts, now)).isEmpty()
    }
}
