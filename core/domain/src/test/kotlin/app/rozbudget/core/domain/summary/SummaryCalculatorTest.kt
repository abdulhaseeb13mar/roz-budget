package app.rozbudget.core.domain.summary

import app.rozbudget.core.model.Category
import app.rozbudget.core.model.CategoryId
import app.rozbudget.core.model.CategoryTotal
import app.rozbudget.core.model.CategoryTree
import app.rozbudget.core.model.DailyCategoryTotal
import app.rozbudget.core.model.DateRange
import app.rozbudget.core.model.Granularity
import app.rozbudget.core.model.PeriodConfig
import com.google.common.truth.Truth.assertThat
import io.kotest.property.Arb
import io.kotest.property.arbitrary.element
import io.kotest.property.arbitrary.int
import io.kotest.property.arbitrary.list
import io.kotest.property.arbitrary.long
import io.kotest.property.checkAll
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class SummaryCalculatorTest {
    private val food = CategoryId("food")
    private val fuel = CategoryId("fuel")
    private val groceries = CategoryId("groceries")
    private val config = PeriodConfig()
    private fun d(s: String) = LocalDate.parse(s)
    private fun row(date: String, cat: CategoryId, rupees: Long, count: Int = 1) = DailyCategoryTotal(d(date), cat, rupees * 100, count)

    private val daily = listOf(
        row("2026-11-30", food, 500),
        row("2026-12-01", food, 1_000, 2),
        row("2026-12-01", fuel, 3_000),
        row("2026-12-13", groceries, 2_500, 3),
        row("2026-12-17", food, 750),
    )
    private val december = DateRange(d("2026-12-01"), d("2026-12-31"))

    @Test fun `totals only count rows inside the range`() {
        val t = SummaryCalculator.totals(daily, december)
        assertThat(t.totalMinor).isEqualTo(725_000)
        assertThat(t.count).isEqualTo(7)
        assertThat(t.dayCount).isEqualTo(31)
        assertThat(t.averagePerDayMinor).isEqualTo(725_000 / 31)
    }

    @Test fun `weekly series is zero filled`() {
        val series = SummaryCalculator.series(daily, december, Granularity.WEEK, config)
        assertThat(series.map { it.totalMinor }).containsExactly(400_000L, 250_000L, 75_000L, 0L, 0L).inOrder()
        assertThat(series.first().range).isEqualTo(DateRange(d("2026-12-01"), d("2026-12-06")))
    }

    @Test fun `weekend series only counts weekend days`() {
        val series = SummaryCalculator.series(daily, december, Granularity.WEEKEND, config)
        assertThat(series).hasSize(4)
        assertThat(series.sumOf { it.totalMinor }).isEqualTo(250_000)
        assertThat(series[1].totalMinor).isEqualTo(250_000)
    }

    @Test fun `by category is sorted largest first`() {
        val byCat = SummaryCalculator.byCategory(daily, december)
        assertThat(byCat.map { it.categoryId }).containsExactly(fuel, groceries, food).inOrder()
        assertThat(byCat.first { it.categoryId == food }.count).isEqualTo(3)
    }

    @Test fun `roll up to groups and top with other`() {
        val now = Instant.EPOCH
        fun cat(id: String, parent: String?) = Category(CategoryId(id), parent?.let(::CategoryId), id, "x", "c", 0, createdAt = now, updatedAt = now)
        val tree = CategoryTree(listOf(cat("Food", null), cat("food", "Food"), cat("groceries", "Food"), cat("Transport", null), cat("fuel", "Transport")))
        val groups = SummaryCalculator.rollUpToGroups(SummaryCalculator.byCategory(daily, december), tree)
        assertThat(groups).containsExactly(
            CategoryTotal(CategoryId("Food"), 425_000, 6),
            CategoryTotal(CategoryId("Transport"), 300_000, 1),
        ).inOrder()
        val (top, other) = SummaryCalculator.topWithOther(SummaryCalculator.byCategory(daily, december), keep = 1)
        assertThat(top.single().categoryId).isEqualTo(fuel)
        assertThat(other).isEqualTo(425_000)
    }

    @Test fun `series total equals range total for tiling granularities`() = runTest {
        val cats = listOf(food, fuel, groceries)
        val grans = listOf(Granularity.DAY, Granularity.WEEK, Granularity.MONTH, Granularity.QUARTER, Granularity.YEAR)
        checkAll(
            200,
            Arb.list(Arb.long(0L, 1500L), 0..80),
            Arb.element(grans),
            Arb.int(1, 28),
            Arb.long(0L, 1000L),
        ) { offsets, g, monthStart, rangeLen ->
            val base = d("2024-01-01")
            val rows = offsets.mapIndexed { i, o -> DailyCategoryTotal(base.plusDays(o), cats[i % 3], (i + 1) * 100L, 1) }
            val range = DateRange(base.plusDays(200), base.plusDays(200 + rangeLen))
            val cfg = PeriodConfig(monthStartDay = monthStart)
            val series = SummaryCalculator.series(rows, range, g, cfg)
            assertThat(series.sumOf { it.totalMinor }).isEqualTo(SummaryCalculator.totals(rows, range).totalMinor)
            assertThat(series.sumOf { it.count }).isEqualTo(SummaryCalculator.totals(rows, range).count)
        }
    }
}
