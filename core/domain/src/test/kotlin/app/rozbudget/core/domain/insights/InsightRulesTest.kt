package app.rozbudget.core.domain.insights

import app.rozbudget.core.model.Category
import app.rozbudget.core.model.CategoryId
import app.rozbudget.core.model.CategoryTree
import app.rozbudget.core.model.DailyCategoryTotal
import app.rozbudget.core.model.DateRange
import app.rozbudget.core.model.Granularity
import app.rozbudget.core.model.PeriodConfig
import app.rozbudget.core.model.Transaction
import app.rozbudget.core.model.TransactionId
import app.rozbudget.core.model.TransactionSource
import app.rozbudget.core.model.TransactionType
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** Each rule's thresholds, on both sides of the line, with made-up figures. "Today" is Thursday 17 Dec 2026. */
class InsightRulesTest {
    private val config = PeriodConfig()
    private val today = d("2026-12-17")
    private val t0 = Instant.parse("2026-01-01T00:00:00Z")

    private fun d(s: String) = LocalDate.parse(s)
    private fun r(a: String, b: String) = DateRange(d(a), d(b))
    private fun rs(rupees: Long) = rupees * 100

    private fun cat(id: String, parent: String? = null) =
        Category(CategoryId(id), parent?.let(::CategoryId), id, "category", "cat_lime", 0, createdAt = t0, updatedAt = t0)

    private val tree = CategoryTree(listOf(cat("home"), cat("rent", "home"), cat("food"), cat("groc", "food"), cat("rest", "food"), cat("subs"), cat("elec")))

    private val december = PeriodFrame(r("2026-12-01", "2026-12-31"), Granularity.MONTH)
    private val november = PeriodFrame(r("2026-11-01", "2026-11-30"), Granularity.MONTH)

    private fun rows(range: DateRange, category: String, rupees: Long, on: (LocalDate) -> Boolean = { true }) =
        range.days().filter(on).map { DailyCategoryTotal(it, CategoryId(category), rs(rupees), 1) }.toList()

    private fun row(date: String, category: String, rupees: Long) = DailyCategoryTotal(d(date), CategoryId(category), rs(rupees), 1)

    private fun household(groceriesInDecember: Long = 1_000, restaurants: Boolean = true): List<DailyCategoryTotal> {
        val year = r("2026-01-01", "2026-11-30")
        val dec = r("2026-12-01", "2026-12-17")
        return rows(r("2026-01-01", "2026-12-17"), "rent", 30_000) { it.dayOfMonth == 1 } +
            rows(year, "groc", 1_000) + rows(dec, "groc", groceriesInDecember) +
            (if (restaurants) rows(r("2026-01-01", "2026-12-17"), "rest", 2_000) { it.dayOfWeek == DayOfWeek.SATURDAY } else emptyList())
    }

    private var n = 0
    private fun tx(category: String, rupees: Long, date: String, note: String? = null) = Transaction(
        TransactionId("t${n++}"), TransactionType.EXPENSE, rs(rupees), "PKR", CategoryId(category), d(date).atTime(12, 0).toInstant(ZoneOffset.ofHours(5)), 300,
        d(date), note, TransactionSource.APP, createdAt = t0, updatedAt = t0,
    )

    // ---- movers ---------------------------------------------------------------------------

    @Test fun moversCompareTheSameDaysOfTheLastSixMonths() {
        val index = DailyIndex.of(household(groceriesInDecember = 400) + row("2026-12-10", "rest", 5_100))
        val movers = InsightRules.movers(index, december, today, config)
        // Restaurants on days 1–17: Saturdays 5 and 12 plus the dinner, against 2, 2, 3, 2, 3 and 2 Saturdays (Jun–Nov).
        val rest = movers.first()
        assertThat(rest.categoryId.value).isEqualTo("rest")
        assertThat(rest.currentMinor).isEqualTo(rs(9_100))
        assertThat(rest.averageMinor).isEqualTo(466_667)
        assertThat(rest.periods).isEqualTo(6)
        assertThat(rest.range).isEqualTo(r("2026-12-01", "2026-12-17"))
        // Groceries fell from 17,000 to 6,800 over the same days.
        val groc = movers.last()
        assertThat(groc.categoryId.value).isEqualTo("groc")
        assertThat(groc.ratio).isWithin(1e-9).of(-0.6)
        assertThat(movers).hasSize(2)
    }

    /** Six finished months with [x] and [y] on the 1st, then November with [xNow] and [yNow]. */
    private fun moverIndex(xNow: Long, yNow: Long) = DailyIndex.of(
        listOf("05", "06", "07", "08", "09", "10").flatMap { m ->
            listOf(row("2026-$m-01", "x", 100_000), row("2026-$m-01", "y", 10_000), row("2026-$m-01", "z", 10_000))
        } +
            listOf(row("2026-11-01", "x", xNow), row("2026-11-01", "y", yNow), row("2026-11-01", "z", 10_000)),
    )

    @Test fun moversNeedAThirtyPercentChange() {
        assertThat(InsightRules.movers(moverIndex(129_000, 10_000), november, today, config)).isEmpty()
        assertThat(InsightRules.movers(moverIndex(130_000, 10_000), november, today, config).map { it.categoryId.value }).containsExactly("x")
    }

    @Test fun moversNeedFivePercentOfAUsualPeriod() {
        // A usual November is 120,000, so a change under 6,000 is too small to mention, whatever its ratio.
        assertThat(InsightRules.movers(moverIndex(100_000, 15_999), november, today, config)).isEmpty()
        assertThat(InsightRules.movers(moverIndex(100_000, 16_000), november, today, config).map { it.categoryId.value }).containsExactly("y")
    }

    @Test fun moversWaitForAWeekAndThreeEarlierPeriods() {
        val index = DailyIndex.of(household() + row("2026-12-02", "rest", 20_000))
        assertThat(InsightRules.movers(index, december, d("2026-12-06"), config)).isEmpty()
        assertThat(InsightRules.movers(index, december, d("2026-12-07"), config)).isNotEmpty()
        val young = DailyIndex.of(household().filter { it.date >= d("2026-10-01") } + row("2026-12-02", "rest", 20_000))
        assertThat(InsightRules.movers(young, december, today, config)).isEmpty()
    }

    // ---- unusual --------------------------------------------------------------------------

    private val gadgets = (1..10).map { tx("elec", it * 1_000L, "2026-0${(it % 9) + 1}-15") }

    @Test fun unusualIsThreeTimesTheTypicalLargeExpense() {
        // The year before: 1,000 to 10,000, so the 90th percentile is 9,000.
        val at = tx("elec", 27_000, "2026-12-10")
        // A day later, the 27,000 is part of its history (the 90th percentile becomes 10,000).
        val below = tx("elec", 26_999, "2026-12-11")
        val found = InsightRules.unusual(gadgets + below + at, december, today)
        assertThat(found.map { it.expense.id }).containsExactly(at.id)
        assertThat(found.single().typicalLargeMinor).isEqualTo(rs(9_000))
        assertThat(found.single().multiple).isWithin(1e-9).of(3.0)
    }

    @Test fun unusualNeedsEightEarlierExpensesAndIgnoresRegularBigOnes() {
        val big = tx("elec", 48_000, "2026-12-10")
        assertThat(InsightRules.unusual(gadgets.take(7) + big, december, today)).isEmpty()
        assertThat(InsightRules.unusual(gadgets.take(8) + big, december, today)).hasSize(1)
        val rents = (1..11).map { tx("rent", 30_000, "2026-%02d-01".format(it)) } + tx("rent", 30_000, "2026-12-01")
        assertThat(InsightRules.unusual(rents, december, today)).isEmpty()
    }

    @Test fun unusualWorksWhenEveryEarlierAmountIsTheSame() {
        val same = (1..9).map { tx("subs", 1_000, "2026-0$it-03") }
        assertThat(InsightRules.unusual(same + tx("subs", 5_000, "2026-12-03"), december, today).single().multiple).isWithin(1e-9).of(5.0)
    }

    @Test fun percentileIsNearestRank() {
        val values = (1L..10L).toList()
        assertThat(InsightRules.percentile(values, 0.9)).isEqualTo(9)
        assertThat(InsightRules.percentile(values, 0.5)).isEqualTo(5)
        assertThat(InsightRules.percentile(listOf(7L), 0.9)).isEqualTo(7)
    }

    // ---- recurring ------------------------------------------------------------------------

    @Test fun monthlyPaymentsWithTheSameNoteAreRecurring() {
        val streaming = listOf("2026-08-05", "2026-09-05", "2026-10-06", "2026-11-05", "2026-12-05").map { tx("subs", 1_500, it, note = "Streaming ") }
        val other = listOf(tx("subs", 900, "2026-09-20"), tx("subs", 2_200, "2026-11-11"))
        val found = InsightRules.recurring(streaming + other, december, today)
        val one = found.single()
        assertThat(one.note).isEqualTo("Streaming")
        assertThat(one.monthlyMinor).isEqualTo(rs(1_500))
        assertThat(one.months).isEqualTo(5)
        assertThat(one.last).isEqualTo(d("2026-12-05"))
    }

    @Test fun recurringAllowsFifteenPercentAndNeedsARecentPayment() {
        fun series(second: Long, dates: List<String> = listOf("2026-10-01", "2026-11-01", "2026-12-01")) =
            dates.mapIndexed { i, date -> tx("subs", if (i == 1) second else 1_000, date) }
        assertThat(InsightRules.recurring(series(1_150), december, today)).hasSize(1)
        assertThat(InsightRules.recurring(series(1_151), december, today)).isEmpty()
        // Stopped: the last payment was more than 40 days ago.
        assertThat(InsightRules.recurring(series(1_000, listOf("2026-08-01", "2026-09-01", "2026-10-01")), december, today)).isEmpty()
        // Only for a period that includes today.
        assertThat(InsightRules.recurring(series(1_000), november, today)).isEmpty()
    }

    @Test fun frequentSpendingIsNotRecurring() {
        // Daily groceries and weekly dinners contain month-spaced runs, but they are not one payment a month.
        val daily = (0L until 150L).map { tx("groc", 1_000 + (it % 3) * 50, LocalDate.parse("2026-07-20").plusDays(it).toString()) }
        val weekly = (0L until 20L).map { tx("rest", 2_400, LocalDate.parse("2026-08-01").plusWeeks(it).toString()) }
        assertThat(InsightRules.recurring(daily + weekly, december, today)).isEmpty()
        // One stray expense in the same category still leaves a monthly payment visible.
        val bill = listOf("2026-09-10", "2026-10-10", "2026-11-10", "2026-12-10").map { tx("subs", 2_000, it) } + tx("subs", 300, "2026-10-22")
        assertThat(InsightRules.recurring(bill, december, today).single().monthlyMinor).isEqualTo(rs(2_000))
        assertThat(InsightRules.recurring(bill + tx("subs", 300, "2026-11-22"), december, today)).isEmpty()
    }

    // ---- period shape ---------------------------------------------------------------------

    private fun weekly(weekend: Long) = DailyIndex.of(
        rows(r("2026-11-01", "2026-12-17"), "groc", 1_000) { it.dayOfWeek.value < 6 } +
            rows(r("2026-11-01", "2026-12-17"), "groc", weekend) { it.dayOfWeek.value >= 6 },
    )

    @Test fun weekendHeavyWhenAWeekendDayIsOneAndAHalfWeekdays() {
        assertThat(InsightRules.weekendHeavy(weekly(1_499), december, today, config)).isNull()
        val heavy = InsightRules.weekendHeavy(weekly(1_500), december, today, config)!!
        assertThat(heavy.ratio).isWithin(1e-9).of(1.5)
        // 4 weekend days at 1,500 against 13 weekdays at 1,000.
        assertThat(heavy.share).isWithin(1e-9).of(6_000.0 / 19_000)
        assertThat(InsightRules.weekendHeavy(weekly(3_000), december, d("2026-12-13"), config)).isNull()
    }

    @Test fun noSpendDaysFromThree() {
        fun index(gaps: Set<Int>) = DailyIndex.of(rows(r("2026-11-01", "2026-12-16"), "groc", 500) { !(it.monthValue == 12 && it.dayOfMonth in gaps) })
        assertThat(InsightRules.noSpend(index(setOf(3, 9)), december, today, config)).isNull()
        val found = InsightRules.noSpend(index(setOf(3, 4, 9)), december, today, config)!!
        assertThat(found.days).isEqualTo(3)
        assertThat(found.longest).isEqualTo(r("2026-12-03", "2026-12-04"))
    }

    @Test fun paceWarnsFifteenPercentFromTheUsualMonth() {
        // A usual month is 30,000 rent and 30,500 groceries; earlier months added 13,500 after the 17th.
        fun index(extra: Long) = DailyIndex.of(household(restaurants = false) + row("2026-12-02", "groc", extra))
        assertThat(InsightRules.pace(index(9_000), december, today, config)).isNull()
        val warning = InsightRules.pace(index(10_000), december, today, config)!!
        assertThat(warning.projectedMinor).isEqualTo(rs(70_500))
        assertThat(warning.usualMinor).isEqualTo(rs(60_500))
        assertThat(InsightRules.pace(index(10_000), december, d("2026-12-04"), config)).isNull()
    }

    @Test fun concentrationFromHalfThePeriod() {
        val index = DailyIndex.of(household() + row("2026-12-10", "rest", 5_100))
        val found = InsightRules.concentration(index, december, tree)!!
        assertThat(found.categoryId.value).isEqualTo("home")
        assertThat(found.share).isWithin(1e-9).of(30_000.0 / 56_100)
        // November: food took 38,000 of 68,000.
        assertThat(InsightRules.concentration(index, november, tree)!!.categoryId.value).isEqualTo("food")
        fun spread(home: Long) = DailyIndex.of(
            listOf(
                row("2026-11-03", "rent", home),
                row("2026-11-04", "groc", 30_000),
                row(
                    "2026-11-05",
                    "subs",
                    100_000 - 30_000 - home,
                ),
            ),
        )
        assertThat(InsightRules.concentration(spread(49_999), november, tree)).isNull()
        assertThat(InsightRules.concentration(spread(50_000), november, tree)!!.share).isWithin(1e-9).of(0.5)
    }

    // ---- all together ---------------------------------------------------------------------

    @Test fun evaluateRanksAndCapsTheCards() {
        val index = DailyIndex.of(household() + row("2026-12-10", "elec", 48_000) + row("2026-12-02", "groc", 10_000))
        val txs = gadgets + tx("elec", 48_000, "2026-12-10")
        val cards = InsightRules.evaluate(index, txs, december, today, config, tree)
        assertThat(cards.size).isAtMost(InsightThresholds.MAX_CARDS)
        assertThat(cards.map { it.score }).isInOrder(Comparator.reverseOrder<Double>())
        assertThat(cards.filterIsInstance<Insight.Unusual>()).hasSize(1)
        assertThat(cards.filterIsInstance<Insight.PaceWarning>()).hasSize(1)
    }
}
