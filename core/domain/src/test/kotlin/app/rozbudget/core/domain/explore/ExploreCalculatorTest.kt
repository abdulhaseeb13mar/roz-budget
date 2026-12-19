package app.rozbudget.core.domain.explore

import app.rozbudget.core.domain.time.RangePreset
import app.rozbudget.core.model.Category
import app.rozbudget.core.model.CategoryId
import app.rozbudget.core.model.CategoryTree
import app.rozbudget.core.model.DateRange
import app.rozbudget.core.model.Granularity
import app.rozbudget.core.model.PeriodConfig
import app.rozbudget.core.model.Transaction
import app.rozbudget.core.model.TransactionId
import app.rozbudget.core.model.TransactionSource
import app.rozbudget.core.model.TransactionType
import com.google.common.truth.Truth.assertThat
import io.kotest.property.Arb
import io.kotest.property.arbitrary.element
import io.kotest.property.arbitrary.int
import io.kotest.property.arbitrary.list
import io.kotest.property.arbitrary.long
import io.kotest.property.checkAll
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.Month
import java.time.ZoneOffset

class ExploreCalculatorTest {
    private val config = PeriodConfig()
    private val t0 = Instant.parse("2026-01-01T00:00:00Z")
    private fun d(s: String) = LocalDate.parse(s)
    private fun r(a: String, b: String) = DateRange(d(a), d(b))

    private fun cat(id: String, parent: String? = null, name: String = id) =
        Category(CategoryId(id), parent?.let(::CategoryId), name, "category", "cat_lime", 0, createdAt = t0, updatedAt = t0)

    private val tree = CategoryTree(
        listOf(
            cat("food", name = "Food & Drinks"),
            cat("rest", "food", "Restaurants"),
            cat("groc", "food", "Groceries"),
            cat("car", name = "Vehicle"),
            cat("fuel", "car", "Fuel"),
        ),
    )

    private var n = 0
    private fun tx(
        category: String,
        rupees: Long,
        date: String,
        note: String? = null,
        source: TransactionSource = TransactionSource.APP,
        type: TransactionType = TransactionType.EXPENSE,
        deleted: Boolean = false,
        hour: Int = 12,
    ): Transaction {
        val at = LocalDateTime.of(d(date), java.time.LocalTime.of(hour, 0))
        return Transaction(
            TransactionId("t${n++}"), type, rupees * 100, "PKR", CategoryId(category), at.toInstant(ZoneOffset.ofHours(5)), 300, at.toLocalDate(), note, source,
            createdAt = t0, updatedAt = t0, deletedAt = if (deleted) t0 else null,
        )
    }

    private val data = listOf(
        tx("rest", 1_200, "2026-12-05", note = "Biryani with friends"), // Saturday
        tx("groc", 3_500, "2026-12-07"), // Monday
        tx("fuel", 5_000, "2026-12-13", source = TransactionSource.QUICK_ADD), // Sunday
        tx("food", 450, "2026-12-16", note = "tea"),
        tx("rest", 800, "2026-11-20"),
        tx("rest", 999, "2026-12-01", deleted = true),
        tx("fuel", 70_000, "2026-12-02", type = TransactionType.INCOME),
    )

    private fun ids(f: ExpenseFilter) = ExploreCalculator.filter(data, f, tree, config).map { it.amountMinor / 100 }

    @Test fun noFilterKeepsLiveExpensesNewestFirst() {
        assertThat(ids(ExpenseFilter.NONE)).containsExactly(450L, 5_000L, 3_500L, 1_200L, 800L).inOrder()
    }

    @Test fun pickingAGroupIncludesItsCategories() {
        assertThat(ids(ExpenseFilter(categoryIds = setOf(CategoryId("food"))))).containsExactly(450L, 3_500L, 1_200L, 800L)
        assertThat(ids(ExpenseFilter(categoryIds = setOf(CategoryId("rest"), CategoryId("fuel"))))).containsExactly(5_000L, 1_200L, 800L)
    }

    @Test fun amountRangeIsInclusive() {
        assertThat(ids(ExpenseFilter(minAmountMinor = 800_00, maxAmountMinor = 3_500_00))).containsExactly(3_500L, 1_200L, 800L)
    }

    @Test fun daysFollowTheConfiguredWeekend() {
        assertThat(ids(ExpenseFilter(days = DayFilter.WEEKENDS))).containsExactly(5_000L, 1_200L)
        assertThat(ids(ExpenseFilter(days = DayFilter.WEEKDAYS))).containsExactly(450L, 3_500L, 800L)
        val friSat = PeriodConfig(weekendDays = setOf(DayOfWeek.FRIDAY, DayOfWeek.SATURDAY))
        assertThat(
            ExploreCalculator.filter(data, ExpenseFilter(days = DayFilter.WEEKENDS), tree, friSat).map {
                it.amountMinor / 100
            },
        ).containsExactly(1_200L, 800L)
        assertThat(ids(ExpenseFilter(days = DayFilter.SPECIFIC, weekdays = setOf(DayOfWeek.MONDAY)))).containsExactly(3_500L)
        // Specific with no day picked means any day.
        assertThat(ids(ExpenseFilter(days = DayFilter.SPECIFIC))).hasSize(5)
    }

    @Test fun textSearchesNotesCategoriesGroupsAndAmounts() {
        assertThat(ids(ExpenseFilter(text = "BIRYANI"))).containsExactly(1_200L)
        assertThat(ids(ExpenseFilter(text = "restaur"))).containsExactly(1_200L, 800L)
        assertThat(ids(ExpenseFilter(text = "vehicle"))).containsExactly(5_000L)
        assertThat(ids(ExpenseFilter(text = "3,500"))).containsExactly(3_500L)
        assertThat(ids(ExpenseFilter(text = "  tea "))).containsExactly(450L)
    }

    @Test fun noteAndSourceFilters() {
        assertThat(ids(ExpenseFilter(hasNote = true))).containsExactly(450L, 1_200L)
        assertThat(ids(ExpenseFilter(hasNote = false))).containsExactly(5_000L, 3_500L, 800L)
        assertThat(ids(ExpenseFilter(sources = setOf(TransactionSource.QUICK_ADD)))).containsExactly(5_000L)
    }

    @Test fun activeCountIgnoresTextAndEmptySpecificDays() {
        assertThat(ExpenseFilter(text = "x").activeCount).isEqualTo(0)
        assertThat(ExpenseFilter(text = "x").isEmpty).isFalse()
        assertThat(ExpenseFilter(days = DayFilter.SPECIFIC).activeCount).isEqualTo(0)
        assertThat(
            ExpenseFilter(categoryIds = setOf(CategoryId("a")), minAmountMinor = 1, hasNote = true, sources = setOf(TransactionSource.APP)).activeCount,
        ).isEqualTo(4)
    }

    // ---- breakdown -------------------------------------------------------------------------

    @Test fun monthlyBreakdownWithStats() {
        val live = ExploreCalculator.filter(data, ExpenseFilter.NONE, tree, config)
        val b = ExploreCalculator.breakdown(live, r("2026-10-01", "2026-12-31"), Granularity.MONTH, config)
        assertThat(b.buckets.map { it.totalMinor / 100 }).containsExactly(0L, 800L, 10_150L).inOrder()
        assertThat(b.totalMinor).isEqualTo(10_950_00)
        assertThat(b.averageMinor).isEqualTo(3_650_00)
        assertThat(b.highest!!.range).isEqualTo(r("2026-12-01", "2026-12-31"))
        assertThat(b.lowest!!.range).isEqualTo(r("2026-10-01", "2026-10-31"))
        assertThat(b.buckets[2].count).isEqualTo(4)
    }

    @Test fun periodsStillToComeDoNotCountAsLow() {
        val today = d("2026-12-17")
        val live = ExploreCalculator.filter(data, ExpenseFilter.NONE, tree, config)
        // The rest of December is still to come: those days aren't shown or averaged.
        val days = ExploreCalculator.breakdown(live, r("2026-11-01", "2026-12-31"), Granularity.DAY, config, today)
        assertThat(days.buckets).hasSize(47)
        assertThat(days.buckets.last().range.start).isEqualTo(today)
        assertThat(days.averageMinor).isEqualTo(days.totalMinor / 47)
        assertThat(days.lowest!!.range.endInclusive).isLessThan(today)
        // December so far is smaller than November, but only finished months can be the lowest.
        val small = listOf(tx("rest", 800, "2026-11-20"), tx("rest", 100, "2026-12-02"))
        val months = ExploreCalculator.breakdown(small, r("2026-11-01", "2026-12-31"), Granularity.MONTH, config, today)
        assertThat(months.lowest!!.range).isEqualTo(r("2026-11-01", "2026-11-30"))
        assertThat(months.highest!!.range).isEqualTo(r("2026-11-01", "2026-11-30"))
        // Nor does December so far drag the monthly average down; a day average still counts today.
        assertThat(months.averageMinor).isEqualTo(800_00)
        assertThat(months.averageOfFinished).isTrue()
        assertThat(days.averageOfFinished).isFalse()
        // With no finished period yet, the unfinished one is all there is to average.
        val december = ExploreCalculator.breakdown(small, r("2026-12-01", "2026-12-31"), Granularity.MONTH, config, today)
        assertThat(december.averageMinor).isEqualTo(100_00)
        assertThat(december.averageOfFinished).isFalse()
        // A future-dated expense keeps its period.
        val ahead = ExploreCalculator.breakdown(live + tx("rest", 100, "2026-12-30"), r("2026-12-01", "2026-12-31"), Granularity.DAY, config, today)
        assertThat(ahead.buckets.last().range.start).isEqualTo(d("2026-12-30"))
        assertThat(ahead.buckets).hasSize(18)
    }

    @Test fun weekendBreakdownCoversWeekendDaysOnly() {
        val live = ExploreCalculator.filter(data, ExpenseFilter.NONE, tree, config)
        val b = ExploreCalculator.breakdown(live, r("2026-12-01", "2026-12-14"), Granularity.WEEKEND, config)
        assertThat(b.buckets.map { it.range }).containsExactly(r("2026-12-05", "2026-12-06"), r("2026-12-12", "2026-12-13")).inOrder()
        assertThat(b.buckets.map { it.totalMinor / 100 }).containsExactly(1_200L, 5_000L).inOrder()
    }

    @Test fun breakdownBucketsAlwaysAddUpToTheRangeTotal() = runTest {
        val dates = (0 until 800).map { d("2024-01-01").plusDays(it.toLong()) }
        checkAll(
            60,
            Arb.list(Arb.element(dates), 0..80),
            Arb.long(1L..50_000L),
            Arb.element(Granularity.entries.filter { it != Granularity.WEEKEND }),
            Arb.int(1..31),
            Arb.element(Month.entries),
        ) { picks, amount, g, monthStart, yearStart ->
            val cfg = PeriodConfig(monthStartDay = monthStart, yearStartMonth = yearStart)
            val txs = picks.map { tx("rest", amount, it.toString()) }
            val range = r("2024-02-10", "2025-11-20")
            val b = ExploreCalculator.breakdown(txs, range, g, cfg)
            assertThat(b.totalMinor).isEqualTo(txs.filter { it.localDate in range }.sumOf { it.amountMinor })
            assertThat(b.buckets.sumOf { it.count }).isEqualTo(txs.count { it.localDate in range })
        }
    }

    @Test fun drillDownGoesOneLevelFiner() {
        val (spec, view) = ExploreCalculator.drillDown(r("2026-12-01", "2026-12-31"), Granularity.MONTH, config)
        assertThat(spec).isEqualTo(RangeSpec.Period(Granularity.MONTH, d("2026-12-01")))
        assertThat(view).isEqualTo(ExploreView.DAY)
        // A clipped first bucket stays exactly as shown.
        val (clipped, _) = ExploreCalculator.drillDown(r("2026-12-10", "2026-12-31"), Granularity.MONTH, config)
        assertThat(clipped).isEqualTo(RangeSpec.Custom(r("2026-12-10", "2026-12-31")))
        assertThat(ExploreCalculator.drillDown(r("2026-01-01", "2026-12-31"), Granularity.YEAR, config).second).isEqualTo(ExploreView.MONTH)
        assertThat(ExploreCalculator.drillDown(r("2026-12-05", "2026-12-06"), Granularity.WEEKEND, config))
            .isEqualTo(RangeSpec.Custom(r("2026-12-05", "2026-12-06")) to ExploreView.LIST)
    }

    // ---- ranges ----------------------------------------------------------------------------

    private val today = d("2026-12-18")

    @Test fun periodsStepByOnePeriod() {
        val dec = RangeSpec.Period(Granularity.MONTH, d("2026-12-18"))
        assertThat(dec.resolve(today, config, null)).isEqualTo(r("2026-12-01", "2026-12-31"))
        assertThat(dec.step(-1, today, config).resolve(today, config, null)).isEqualTo(r("2026-11-01", "2026-11-30"))
        assertThat(dec.step(2, today, config).resolve(today, config, null)).isEqualTo(r("2027-02-01", "2027-02-28"))
        val payday = PeriodConfig(monthStartDay = 25)
        val p = RangeSpec.Period(Granularity.MONTH, d("2026-12-18"))
        assertThat(p.resolve(today, payday, null)).isEqualTo(r("2026-11-25", "2026-12-24"))
        assertThat(p.step(1, today, payday).resolve(today, payday, null)).isEqualTo(r("2026-12-25", "2027-01-24"))
    }

    @Test fun presetsStayRelativeUntilStepped() {
        val last30 = RangeSpec.Preset(RangePreset.LAST_30_DAYS)
        assertThat(last30.resolve(today, config, null)).isEqualTo(r("2026-11-19", "2026-12-18"))
        assertThat(last30.step(-1, today, config)).isEqualTo(RangeSpec.Custom(r("2026-10-20", "2026-11-18")))
        assertThat(RangeSpec.Preset(RangePreset.LAST_MONTH).step(-1, today, config)).isEqualTo(RangeSpec.Period(Granularity.MONTH, d("2026-10-01")))
        assertThat(RangeSpec.Preset(RangePreset.THIS_YEAR).concrete(today, config)).isEqualTo(RangeSpec.Period(Granularity.YEAR, d("2026-01-01")))
    }

    @Test fun customStepsByItsLength() {
        val c = RangeSpec.Custom(r("2026-12-01", "2026-12-10"))
        assertThat(c.step(1, today, config)).isEqualTo(RangeSpec.Custom(r("2026-12-11", "2026-12-20")))
    }

    @Test fun allTimeSpansTheDataAndToday() {
        assertThat(RangeSpec.AllTime.resolve(today, config, r("2022-03-01", "2026-12-16"))).isEqualTo(r("2022-03-01", "2026-12-18"))
        assertThat(RangeSpec.AllTime.resolve(today, config, null)).isEqualTo(DateRange.single(today))
        assertThat(RangeSpec.AllTime.canStep).isFalse()
    }

    @Test fun savingTheCurrentPeriodKeepsItRelative() {
        assertThat(RangeSpec.Period(Granularity.MONTH, d("2026-12-03")).relativeTo(today, config)).isEqualTo(RangeSpec.Preset(RangePreset.THIS_MONTH))
        assertThat(
            RangeSpec.Period(Granularity.MONTH, d("2026-11-03")).relativeTo(today, config),
        ).isEqualTo(RangeSpec.Period(Granularity.MONTH, d("2026-11-03")))
        assertThat(RangeSpec.Period(Granularity.YEAR, d("2026-01-01")).relativeTo(today, config)).isEqualTo(RangeSpec.Preset(RangePreset.THIS_YEAR))
    }

    // ---- CSV -------------------------------------------------------------------------------

    @Test fun csvIsChronologicalAndEscaped() {
        val rows = listOf(
            tx("rest", 1_200, "2026-12-05", note = "Biryani, \"large\"", hour = 21),
            tx("food", 450, "2026-12-01", note = "=SUM(A1)"),
        )
        val csv = ExpenseCsv.write(rows, tree)
        val lines = csv.split("\r\n")
        assertThat(lines[0]).isEqualTo("Date,Time,Amount,Currency,Category,Group,Note,Source")
        assertThat(lines[1]).isEqualTo("2026-12-01,12:00,450.00,PKR,Food & Drinks,,'=SUM(A1),App")
        assertThat(lines[2]).isEqualTo("2026-12-05,21:00,1200.00,PKR,Restaurants,Food & Drinks,\"Biryani, \"\"large\"\"\",App")
        assertThat(lines.last()).isEmpty()
        assertThat(ExpenseCsv.escape("line\nbreak")).isEqualTo("\"line\nbreak\"")
    }
}
