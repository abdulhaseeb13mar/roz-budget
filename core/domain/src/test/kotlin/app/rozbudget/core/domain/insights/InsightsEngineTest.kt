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
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.Month
import java.time.ZoneOffset

/**
 * A made-up household: rent Rs 30,000 on the 1st, groceries Rs 1,000 every day and a Rs 2,000
 * restaurant meal every Saturday, from 1 Jan 2026 to "today", Thursday 17 Dec 2026.
 */
class InsightsEngineTest {
    private val config = PeriodConfig()
    private val today = d("2026-12-17")
    private val t0 = Instant.parse("2026-01-01T00:00:00Z")

    private fun d(s: String) = LocalDate.parse(s)
    private fun r(a: String, b: String) = DateRange(d(a), d(b))
    private fun rs(rupees: Long) = rupees * 100

    private fun cat(id: String, parent: String? = null) =
        Category(CategoryId(id), parent?.let(::CategoryId), id, "category", "cat_lime", 0, createdAt = t0, updatedAt = t0)

    private val tree = CategoryTree(listOf(cat("home"), cat("rent", "home"), cat("food"), cat("groc", "food"), cat("rest", "food")))

    private fun rows(range: DateRange, category: String, rupees: Long, on: (LocalDate) -> Boolean = { true }) =
        range.days().filter(on).map { DailyCategoryTotal(it, CategoryId(category), rs(rupees), 1) }.toList()

    private fun household(from: String = "2026-01-01", restaurants: Boolean = true): List<DailyCategoryTotal> {
        val span = r(from, "2026-12-17")
        return rows(span, "rent", 30_000) { it.dayOfMonth == 1 } +
            rows(span, "groc", 1_000) +
            (if (restaurants) rows(span, "rest", 2_000) { it.dayOfWeek == DayOfWeek.SATURDAY } else emptyList())
    }

    /** The household plus one Rs 5,100 dinner on Thursday 10 December. */
    private val rich = DailyIndex.of(household() + DailyCategoryTotal(d("2026-12-10"), CategoryId("rest"), rs(5_100), 1))
    private val simple = DailyIndex.of(household(restaurants = false))
    private val december = PeriodFrame(r("2026-12-01", "2026-12-31"), Granularity.MONTH)

    private var n = 0
    private fun tx(category: String, rupees: Long, date: String, hour: Int = 12) = LocalDateTime.of(d(date), LocalTime.of(hour, 0)).let { at ->
        Transaction(
            TransactionId("t${n++}"), TransactionType.EXPENSE, rs(rupees), "PKR", CategoryId(category), at.toInstant(ZoneOffset.ofHours(5)), 300,
            d(date), null, TransactionSource.APP, createdAt = t0, updatedAt = t0,
        )
    }

    // ---- index and frames ----------------------------------------------------------------

    @Test fun indexSumsAnyRangeAndTreatsMissingDaysAsZero() {
        // January: rent + 31 days of groceries + 5 Saturdays.
        assertThat(rich.total(r("2026-01-01", "2026-01-31"))).isEqualTo(rs(30_000 + 31_000 + 10_000))
        assertThat(rich.count(r("2026-01-01", "2026-01-31"))).isEqualTo(1 + 31 + 5)
        assertThat(rich.total(r("2025-06-01", "2025-12-31"))).isEqualTo(0)
        assertThat(rich.total(r("2025-12-31", "2026-01-01"))).isEqualTo(rs(31_000))
        assertThat(rich.total(r("2027-01-01", "2027-02-01"))).isEqualTo(0)
        assertThat(rich.bounds).isEqualTo(r("2026-01-01", "2026-12-17"))
        assertThat(rich.covers(r("2026-01-01", "2026-01-31"))).isTrue()
        assertThat(rich.covers(r("2025-12-01", "2025-12-31"))).isFalse()
        assertThat(rich.rowsIn(r("2026-12-10", "2026-12-10")).map { it.categoryId.value }).containsExactly("groc", "rest")
        assertThat(DailyIndex.of(emptyList()).total(r("2026-01-01", "2026-12-31"))).isEqualTo(0)
    }

    @Test fun framesStepByTheirPeriodOrTheirLength() {
        assertThat(december.previous(config)).isEqualTo(r("2026-11-01", "2026-11-30"))
        assertThat(december.lastYear(config)).isEqualTo(r("2025-12-01", "2025-12-31"))
        val payday = PeriodConfig(monthStartDay = 25)
        assertThat(PeriodFrame(r("2026-11-25", "2026-12-24"), Granularity.MONTH).previous(payday)).isEqualTo(r("2026-10-25", "2026-11-24"))
        val custom = PeriodFrame(r("2026-12-01", "2026-12-10"), null)
        assertThat(custom.back(2, config)).isEqualTo(r("2026-11-11", "2026-11-20"))
        assertThat(custom.lastYear(config)).isEqualTo(r("2025-12-01", "2025-12-10"))
        assertThat(december.toDate(today)).isEqualTo(r("2026-12-01", "2026-12-17"))
        assertThat(december.isRunning(today)).isTrue()
        assertThat(december.isRunning(d("2026-12-31"))).isFalse()
        assertThat(december.toDate(d("2026-11-30"))).isNull()
    }

    // ---- overview ------------------------------------------------------------------------

    @Test fun aRunningMonthIsComparedWithTheSameDaysOfTheLast() {
        val o = InsightsEngine.overview(rich, december, today, config)
        // 1–17 Dec: rent, 17 days of groceries, Saturdays 5 and 12, the Rs 5,100 dinner.
        assertThat(o.totalMinor).isEqualTo(rs(30_000 + 17_000 + 4_000 + 5_100))
        assertThat(o.daysSoFar).isEqualTo(17)
        assertThat(o.perDayMinor).isEqualTo(rs(56_100) / 17)
        // 1–17 Nov: rent, 17 days of groceries, Saturdays 7 and 14.
        assertThat(o.vsPrevious!!.base).isEqualTo(r("2026-11-01", "2026-11-17"))
        assertThat(o.vsPrevious!!.baseMinor).isEqualTo(rs(51_000))
        assertThat(o.vsPrevious!!.ratio).isWithin(1e-9).of(0.1)
        // Nothing was recorded a year earlier.
        assertThat(o.vsLastYear).isNull()
    }

    @Test fun aFinishedMonthIsComparedWhole() {
        val november = PeriodFrame(r("2026-11-01", "2026-11-30"), Granularity.MONTH)
        val o = InsightsEngine.overview(rich, november, today, config)
        assertThat(o.totalMinor).isEqualTo(rs(30_000 + 30_000 + 8_000))
        assertThat(o.vsPrevious!!.base).isEqualTo(r("2026-10-01", "2026-10-31"))
        assertThat(o.vsPrevious!!.baseMinor).isEqualTo(rs(30_000 + 31_000 + 10_000))
        assertThat(o.projection).isNull()
    }

    @Test fun projectionAddsWhatEarlierMonthsUsuallySpentAfterThisDay() {
        val p = InsightsEngine.overview(simple, december, today, config).projection!!
        assertThat(p.fromHistory).isTrue()
        assertThat(p.soFarMinor).isEqualTo(rs(47_000))
        // June–November spent 13, 14, 14, 13, 14 and 13 days of groceries after the 17th.
        assertThat(p.projectedMinor).isEqualTo(rs(47_000 + 13_500))
        assertThat(p.usualMonthMinor).isEqualTo(rs(30_000 + 30_500))
    }

    @Test fun withoutHistoryTheProjectionExtendsThePaceOrWaitsForAWeek() {
        val shortHistory = DailyIndex.of(household(from = "2026-11-01", restaurants = false))
        val p = InsightsEngine.overview(shortHistory, december, today, config).projection!!
        assertThat(p.fromHistory).isFalse()
        assertThat(p.projectedMinor).isEqualTo(rs(47_000) * 31 / 17)
        val early = InsightsEngine.overview(shortHistory, december, d("2026-12-05"), config)
        assertThat(early.projection).isNull()
    }

    // ---- pace ----------------------------------------------------------------------------

    @Test fun paceIsCumulativeAgainstLastMonthAndTheSixMonthAverage() {
        val pace = InsightsEngine.pace(simple, december, today, config)!!
        assertThat(pace.length).isEqualTo(31)
        assertThat(pace.current).hasSize(17)
        assertThat(pace.current.first()).isEqualTo(rs(31_000))
        assertThat(pace.current.last()).isEqualTo(rs(47_000))
        assertThat(pace.previous).hasSize(30)
        assertThat(pace.previous!!.last()).isEqualTo(rs(60_000))
        assertThat(pace.averageOf).isEqualTo(HISTORY_MONTHS)
        assertThat(pace.average!![0]).isEqualTo(rs(31_000))
        // Day 30: every month has reached 60,000. Day 31: only the three 31-day months add another 1,000.
        assertThat(pace.average!![29]).isEqualTo(rs(60_000))
        assertThat(pace.average!![30]).isEqualTo(rs(60_500))
        assertThat(InsightsEngine.pace(simple, PeriodFrame(DateRange.single(today), Granularity.DAY), today, config)).isNull()
    }

    // ---- categories ----------------------------------------------------------------------

    @Test fun groupsShowShareChangeAndHistory() {
        val groups = InsightsEngine.categories(rich, december, today, config, tree, CategoryLevel.GROUP)
        assertThat(groups.map { it.categoryId.value }).containsExactly("home", "food").inOrder()
        assertThat(groups.sumOf { it.share }).isWithin(1e-9).of(1.0)
        val food = groups.single { it.categoryId.value == "food" }
        assertThat(food.totalMinor).isEqualTo(rs(17_000 + 4_000 + 5_100))
        // Against 1–17 Nov: 17,000 groceries + 4,000 restaurants.
        assertThat(food.change!!.ratio).isWithin(1e-9).of(26_100.0 / 21_000 - 1)
        assertThat(food.spark).hasSize(HISTORY_MONTHS)
        assertThat(food.spark.last()).isEqualTo(food.totalMinor)
        // July: 31 days of groceries and 4 Saturdays.
        assertThat(food.spark.first()).isEqualTo(rs(31_000 + 8_000))

        val categories = InsightsEngine.categories(rich, december, today, config, tree, CategoryLevel.CATEGORY)
        assertThat(categories.map { it.categoryId.value }).containsExactly("rent", "groc", "rest").inOrder()
    }

    @Test fun aCategoryNewThisPeriodHasNoChange() {
        val index = DailyIndex.of(household() + DailyCategoryTotal(d("2026-12-03"), CategoryId("gift"), rs(900), 1))
        val gift = InsightsEngine.categories(index, december, today, config, tree, CategoryLevel.CATEGORY).single { it.categoryId.value == "gift" }
        assertThat(gift.change).isNull()
    }

    // ---- trend ---------------------------------------------------------------------------

    @Test fun trendStacksTheLargestGroupsAndAveragesThreePeriods() {
        val trend = InsightsEngine.trend(rich, today, Granularity.MONTH, 14, today, config, tree, stackTop = 1)
        // Nothing before January, so 12 months rather than 14.
        assertThat(trend.buckets).hasSize(12)
        assertThat(trend.buckets.first()).isEqualTo(r("2026-01-01", "2026-01-31"))
        assertThat(trend.lastIsPartial).isTrue()
        assertThat(trend.stacks.map { it.categoryId?.value }).containsExactly("food", null).inOrder()
        trend.totals.indices.forEach { i -> assertThat(trend.stacks.sumOf { it.totals[i] }).isEqualTo(trend.totals[i]) }
        assertThat(trend.rolling.take(2)).containsExactly(null, null)
        assertThat(trend.rolling[2]).isEqualTo(Math.round(trend.totals.take(3).average()))
        // December is still running: its yardstick is September to November.
        assertThat(trend.rolling.last()).isEqualTo(Math.round(trend.totals.subList(8, 11).average()))
    }

    // ---- patterns ------------------------------------------------------------------------

    @Test fun patternsSplitWeekdaysWeekendsAndHours() {
        val txs = listOf(tx("groc", 1_000, "2026-12-14", hour = 9), tx("rest", 2_000, "2026-12-12", hour = 20), tx("rest", 700, "2026-11-30", hour = 20))
        val p = InsightsEngine.patterns(rich, txs, december, today, config)!!
        assertThat(p.weekdayAverage.first().first).isEqualTo(DayOfWeek.MONDAY)
        assertThat(p.weekdayAverage.toMap()[DayOfWeek.SATURDAY]).isEqualTo(rs(3_000))
        assertThat(p.weekdayAverage.toMap()[DayOfWeek.SUNDAY]).isEqualTo(rs(1_000))
        // 5, 6, 12 and 13 December are weekend days: 4,000 groceries + 4,000 restaurants.
        assertThat(p.weekendShare).isWithin(1e-9).of(8_000.0 / 56_100)
        assertThat(p.weekendDayShare).isWithin(1e-9).of(4.0 / 17)
        assertThat(p.weekendPerDayMinor).isEqualTo(rs(2_000))
        assertThat(p.calendar).hasSize(17)
        assertThat(p.byHour[9]).isEqualTo(rs(1_000))
        assertThat(p.byHour[20]).isEqualTo(rs(2_000))
        assertThat(p.noSpendDays).isEqualTo(0)
    }

    @Test fun noSpendDaysCountFinishedDaysOnly() {
        val sparse = DailyIndex.of(
            rows(r("2026-12-01", "2026-12-16"), "groc", 500) { it.dayOfMonth !in setOf(3, 4, 5, 9) },
        )
        val p = InsightsEngine.patterns(sparse, emptyList(), december, today, config)!!
        // 3, 4, 5 and 9 December; today (the 17th, nothing yet) isn't over.
        assertThat(p.noSpendDays).isEqualTo(4)
        assertThat(p.longestNoSpend).isEqualTo(r("2026-12-03", "2026-12-05"))
    }

    @Test fun topExpensesAreTheLargestInTheRange() {
        val txs = listOf(tx("rest", 5_100, "2026-12-10"), tx("rent", 30_000, "2026-12-01"), tx("rent", 30_000, "2026-11-01"), tx("groc", 1_000, "2026-12-02"))
        assertThat(InsightsEngine.top(txs, december.range, 2).map { it.amountMinor }).containsExactly(rs(30_000), rs(5_100)).inOrder()
    }

    // ---- tables --------------------------------------------------------------------------

    @Test fun yearMatrixFollowsAFiscalYearAndLeavesGapsOutsideTheData() {
        val fiscal = PeriodConfig(yearStartMonth = Month.JULY)
        val m = InsightsEngine.yearMatrix(simple, today, fiscal)!!
        assertThat(m.months.first()).isEqualTo(Month.JULY)
        assertThat(m.years.map { it.range }).containsExactly(r("2025-07-01", "2026-06-30"), r("2026-07-01", "2027-06-30")).inOrder()
        val first = m.years[0].months
        assertThat(first.take(6).all { it == null }).isTrue()
        assertThat(first[6]).isEqualTo(rs(30_000 + 31_000)) // January 2026
        val second = m.years[1].months
        assertThat(second[5]).isEqualTo(rs(47_000)) // December so far
        assertThat(second.drop(6).all { it == null }).isTrue()
        assertThat(m.years[1].totalMinor).isEqualTo(simple.total(r("2026-07-01", "2026-12-17")))
    }

    @Test fun compareListsTheBiggestDifferencesFirst() {
        val c = InsightsEngine.compare(rich, december.range, r("2026-11-01", "2026-11-30"), tree, CategoryLevel.CATEGORY)
        assertThat(c.currentMinor).isEqualTo(rs(56_100))
        assertThat(c.baseMinor).isEqualTo(rs(68_000))
        // Groceries -13,000 (17 vs 30 days), restaurants +1,100 (4,000 + 5,100 vs 8,000), rent unchanged.
        assertThat(c.rows.map { it.categoryId.value to it.deltaMinor })
            .containsExactly("groc" to rs(-13_000), "rest" to rs(1_100), "rent" to 0L).inOrder()
    }

    // ---- category detail -----------------------------------------------------------------

    @Test fun categoryDetailCoversItsChildrenTicketsAndFrequency() {
        val txs = listOf(tx("rest", 2_000, "2026-12-05"), tx("rest", 5_100, "2026-12-10"), tx("groc", 1_000, "2026-12-11"), tx("rent", 30_000, "2026-12-01"))
        val detail = InsightsEngine.categoryDetail(rich, txs, december, today, config, tree, CategoryId("food"))
        assertThat(detail.totalMinor).isEqualTo(rs(26_100))
        assertThat(detail.count).isEqualTo(17 + 2 + 1)
        assertThat(detail.averageTicketMinor).isEqualTo(rs(26_100) / 20)
        assertThat(detail.perWeek).isWithin(1e-9).of(20 * 7.0 / 17)
        assertThat(detail.share).isWithin(1e-9).of(26_100.0 / 56_100)
        assertThat(detail.children.map { it.categoryId.value }).containsExactly("groc", "rest").inOrder()
        assertThat(detail.expenses.map { it.categoryId.value }).containsExactly("groc", "rest", "rest").inOrder()
        assertThat(detail.trend.buckets).hasSize(12)
        assertThat(detail.trend.stacks).isEmpty()
    }

    private companion object {
        const val HISTORY_MONTHS = 6
    }
}
