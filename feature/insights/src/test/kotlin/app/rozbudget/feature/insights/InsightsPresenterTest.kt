package app.rozbudget.feature.insights

import app.rozbudget.core.domain.explore.RangeSpec
import app.rozbudget.core.domain.insights.CategoryLevel
import app.rozbudget.core.domain.insights.Insight
import app.rozbudget.core.model.CategoryId
import app.rozbudget.core.model.DateRange
import app.rozbudget.core.model.Granularity
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.time.LocalDate

class InsightsPresenterTest {
    private val f = InsightsFixture
    private fun d(s: String) = LocalDate.parse(s)

    @Test fun thisMonthComparesTheSameDaysAndProjects() {
        val s = InsightsPresenter.present(f.data(), InsightsOptions())
        assertThat(s.title).isEqualTo("December 2026")
        assertThat(s.subtitle).isEqualTo("This month")
        val o = s.overview!!
        assertThat(o.totalMinor).isEqualTo(f.total("2026-12-01", "2026-12-17"))
        assertThat(o.perDayMinor).isEqualTo(f.total("2026-12-01", "2026-12-17") / 17)
        assertThat(o.vsPrevious!!.label).isEqualTo("vs 1 – 17 Nov")
        val ratio = f.total("2026-12-01", "2026-12-17").toDouble() / f.total("2026-11-01", "2026-11-17") - 1
        assertThat(o.vsPrevious!!.percent).isEqualTo(InsightsPresenter.percent(ratio))
        assertThat(o.vsPrevious!!.up).isTrue()
        // Nothing a year earlier.
        assertThat(o.vsLastYear).isNull()
        assertThat(o.projectedMinor).isNotNull()
        assertThat(o.usualMinor).isNotNull()
    }

    @Test fun aFinishedMonthIsComparedByName() {
        val s = InsightsPresenter.present(f.data(RangeSpec.Period(Granularity.MONTH, d("2026-11-01"))), InsightsOptions())
        assertThat(s.title).isEqualTo("November 2026")
        assertThat(s.overview!!.vsPrevious!!.label).isEqualTo("vs Oct 2026")
        assertThat(s.overview!!.projectedMinor).isNull()
        assertThat(s.pace!!.current).hasSize(30)
    }

    @Test fun highlightsPointAtTheirEvidence() {
        val s = InsightsPresenter.present(f.data(), InsightsOptions())
        val byKey = s.highlights.associateBy { it.key }
        val unusual = byKey.getValue("unusual-big")
        assertThat(unusual.title).isEqualTo("Unusual: Rs 48,000 in Gadgets")
        assertThat(unusual.body).endsWith("your typical large expense · Thu, 10 Dec")
        assertThat(unusual.target).isEqualTo(HighlightTarget.Expense("big"))
        val streaming = byKey.getValue("recurring-subs-Streaming")
        assertThat(streaming.title).isEqualTo("Recurring: Streaming")
        assertThat(streaming.body).isEqualTo("About Rs 1,500 a month for 7 months in Subscriptions · last on Sat, 5 Dec")
        assertThat(streaming.target).isEqualTo(HighlightTarget.Category("subs"))
        assertThat(byKey.getValue("no-spend").title).isEqualTo("3 no-spend days")
        assertThat(byKey.getValue("no-spend").body).isEqualTo("Longest run: 2 days, 3 – 4 Dec")
        assertThat(byKey.getValue("no-spend").target).isEqualTo(HighlightTarget.Section(InsightsSection.PATTERNS))
    }

    @Test fun moverTextSaysSoFarWhileThePeriodRuns() {
        val running = f.data()
        val mover = Insight.Mover(CategoryId("rest"), 9_100_00, 4_667_00, 6, DateRange(d("2026-12-01"), d("2026-12-17")), score = 1.0)
        val h = InsightsPresenter.highlight(mover, running)
        assertThat(h.title).isEqualTo("Restaurants +95% vs usual")
        assertThat(h.body).isEqualTo("Rs 9,100 so far, usually Rs 4,667 by this day (6-month average)")
        assertThat(h.tone).isEqualTo(Tone.WORSE)
        val finished = f.data(RangeSpec.Period(Granularity.MONTH, d("2026-11-01")))
        val drop = mover.copy(currentMinor = 2_000_00)
        val h2 = InsightsPresenter.highlight(drop, finished)
        assertThat(h2.title).isEqualTo("Restaurants −57% vs usual")
        assertThat(h2.body).isEqualTo("Rs 2,000, usually Rs 4,667 (6-month average)")
        assertThat(h2.tone).isEqualTo(Tone.BETTER)
        val custom = f.data(RangeSpec.Custom(DateRange(d("2026-12-01"), d("2026-12-10"))))
        assertThat(InsightsPresenter.highlight(mover.copy(periods = 4), custom).body).isEqualTo("Rs 9,100, usually Rs 4,667 (average of 4 earlier ranges)")
    }

    @Test fun paceWeekendAndConcentrationTexts() {
        val data = f.data()
        val pace = InsightsPresenter.highlight(Insight.PaceWarning(70_500_00, 60_500_00, 1.0), data)
        assertThat(pace.title).isEqualTo("On pace for Rs 70,500")
        assertThat(pace.body).isEqualTo("17% above a usual month (Rs 60,500)")
        val weekend = InsightsPresenter.highlight(Insight.WeekendHeavy(0.38, 1_600_00, 1_000_00, 1.0), data)
        assertThat(weekend.title).isEqualTo("Weekends: 38% of the spending")
        assertThat(weekend.body).isEqualTo("Rs 1,600 per weekend day vs Rs 1,000 per weekday")
        val share = InsightsPresenter.highlight(Insight.Concentration(CategoryId("home"), 0.54, 30_000_00, 0.54), data)
        assertThat(share.title).isEqualTo("Home: 54% of the spending")
        assertThat(share.target).isEqualTo(HighlightTarget.Category("home"))
    }

    @Test fun categoriesByGroupOrCategory() {
        val groups = InsightsPresenter.categories(f.data(), CategoryLevel.GROUP)
        assertThat(groups.rows.map { it.name }).containsExactly("Gadgets", "Home", "Food", "Leisure").inOrder()
        assertThat(groups.rows.sumOf { it.totalMinor }).isEqualTo(groups.totalMinor)
        assertThat(groups.rows.first().spark).hasSize(6)
        val cats = InsightsPresenter.categories(f.data(), CategoryLevel.CATEGORY)
        assertThat(cats.rows.map { it.name }).containsAtLeast("Rent", "Groceries", "Restaurants", "Subscriptions")
    }

    @Test fun trendLabelsAndStacks() {
        val t = InsightsPresenter.trend(f.data(), InsightsOptions())
        assertThat(t.labels).containsExactly("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec").inOrder()
        assertThat(t.names.last()).isEqualTo("Dec 2026")
        assertThat(t.lastIsPartial).isTrue()
        assertThat(t.stacks.size).isAtMost(6)
        t.totals.indices.forEach { i -> assertThat(t.stacks.sumOf { it.totals[i] }).isEqualTo(t.totals[i]) }
        val quarters = InsightsPresenter.trend(f.data(), InsightsOptions(trend = Granularity.QUARTER, stacked = false))
        assertThat(quarters.labels).containsExactly("Q1 ’26", "Q2 ’26", "Q3 ’26", "Q4 ’26").inOrder()
        assertThat(quarters.stacks).isEmpty()
    }

    @Test fun patternsAndTopExpenses() {
        val s = InsightsPresenter.present(f.data(), InsightsOptions())
        val p = s.patterns!!
        assertThat(p.calendar).hasSize(17)
        assertThat(p.noSpendDays).isEqualTo(3)
        assertThat(p.hours[19]).isGreaterThan(0)
        assertThat(s.top.first().id).isEqualTo("big")
        assertThat(s.top.first().timeLabel).isEqualTo("Thu, 10 Dec")
        assertThat(sectionsOf(s)).containsExactly(
            InsightsSection.OVERVIEW,
            InsightsSection.HIGHLIGHTS,
            InsightsSection.PACE,
            InsightsSection.CATEGORIES,
            InsightsSection.TREND,
            InsightsSection.PATTERNS,
            InsightsSection.TOP,
        ).inOrder()
    }

    @Test fun aRangeWithoutExpensesIsEmpty() {
        val s = InsightsPresenter.present(f.data(RangeSpec.Period(Granularity.MONTH, d("2025-06-01"))), InsightsOptions())
        assertThat(s.isEmpty).isTrue()
        assertThat(sectionsOf(s)).isEmpty()
    }

    @Test fun formatting() {
        assertThat(InsightsPresenter.multiple(4.06)).isEqualTo("4.1×")
        assertThat(InsightsPresenter.multiple(12.4)).isEqualTo("12×")
        assertThat(InsightsPresenter.shortSpan(DateRange(d("2026-11-01"), d("2026-11-17")), f.today)).isEqualTo("1 – 17 Nov")
        assertThat(InsightsPresenter.shortSpan(DateRange(d("2025-12-01"), d("2025-12-17")), f.today)).isEqualTo("1 – 17 Dec 2025")
        assertThat(hourLabel(0)).isEqualTo("12 am")
        assertThat(hourLabel(13)).isEqualTo("1 pm")
        assertThat(expenses(1_234)).isEqualTo("1,234 expenses")
    }
}
