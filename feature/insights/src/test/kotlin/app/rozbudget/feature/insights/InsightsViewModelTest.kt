package app.rozbudget.feature.insights

import app.rozbudget.core.domain.explore.PeriodSelection
import app.rozbudget.core.domain.explore.RangeSpec
import app.rozbudget.core.domain.insights.CategoryLevel
import app.rozbudget.core.model.Granularity
import app.rozbudget.core.testing.FakeCategoryRepository
import app.rozbudget.core.testing.FakeLedger
import app.rozbudget.core.testing.FakeSettingsRepository
import app.rozbudget.core.testing.FakeSummaryRepository
import app.rozbudget.core.testing.MainDispatcherRule
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate

class InsightsViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val f = InsightsFixture
    private val ledger = FakeLedger().apply { f.expenses.forEach(::put) }
    private val period = PeriodSelection()
    private fun source() = InsightsSource(
        FakeSettingsRepository(),
        period,
        FakeSummaryRepository(ledger),
        ledger,
        FakeCategoryRepository(f.categories),
        f.clock,
        main.dispatcher,
    )

    @Test fun opensOnThisMonthAndStepsTheSharedPeriod() = runTest(main.dispatcher) {
        val vm = InsightsViewModel(source(), main.dispatcher)
        val dec = vm.state.first { !it.loading }
        assertThat(dec.title).isEqualTo("December 2026")
        assertThat(dec.overview!!.totalMinor).isEqualTo(f.total("2026-12-01", "2026-12-17"))
        assertThat(dec.highlights.map { it.key }).contains("unusual-big")

        vm.previous()
        val nov = vm.state.first { it.title == "November 2026" }
        assertThat(nov.overview!!.totalMinor).isEqualTo(f.total("2026-11-01", "2026-11-30"))
        // Explore reads the same selection.
        assertThat(period.range.value).isEqualTo(RangeSpec.Period(Granularity.MONTH, LocalDate.of(2026, 11, 1)))
    }

    @Test fun optionsChangeTheCardsNotThePeriod() = runTest(main.dispatcher) {
        val vm = InsightsViewModel(source(), main.dispatcher)
        vm.state.first { !it.loading }
        vm.setLevel(CategoryLevel.CATEGORY)
        vm.setTrend(Granularity.WEEK)
        vm.setStacked(false)
        val s = vm.state.first { it.categories?.level == CategoryLevel.CATEGORY && it.trend?.granularity == Granularity.WEEK && it.trend?.stacked == false }
        assertThat(s.categories!!.rows.map { it.name }).contains("Groceries")
        assertThat(s.trend!!.labels).hasSize(12)
        assertThat(s.title).isEqualTo("December 2026")
    }

    @Test fun allTimeShowsEverythingAndCannotStep() = runTest(main.dispatcher) {
        val vm = InsightsViewModel(source(), main.dispatcher)
        vm.setRange(RangeSpec.AllTime)
        val s = vm.state.first { it.spec == RangeSpec.AllTime && !it.loading }
        assertThat(s.canStep).isFalse()
        assertThat(s.overview!!.totalMinor).isEqualTo(f.total("2026-01-01", "2026-12-17"))
        assertThat(s.pace).isNull()
    }

    @Test fun categoryDetailShowsAGroupWithItsCategories() = runTest(main.dispatcher) {
        val vm = CategoryInsightViewModel("food", source(), main.dispatcher)
        val s = vm.state.first { !it.loading }
        assertThat(s.name).isEqualTo("Food")
        assertThat(s.totalMinor).isEqualTo(
            f.expenses.filter {
                it.categoryId.value in setOf("groc", "rest") && it.localDate >= LocalDate.of(2026, 12, 1)
            }.sumOf { it.amountMinor },
        )
        assertThat(s.children.map { it.name }).containsExactly("Groceries", "Restaurants").inOrder()
        assertThat(s.expenses.first().title).isEqualTo("Groceries")
        assertThat(s.trend).hasSize(12)
        assertThat(s.change!!.label).isEqualTo("vs 1 – 17 Nov")
    }

    @Test fun compareUsesTheSameDaysAndCanLookAYearBack() = runTest(main.dispatcher) {
        val vm = CompareViewModel(source(), main.dispatcher)
        val s = vm.state.first { !it.loading }
        assertThat(s.sameDays).isTrue()
        assertThat(s.currentLabel).isEqualTo("1 – 17 Dec")
        assertThat(s.baseLabel).isEqualTo("1 – 17 Nov")
        assertThat(s.baseMinor).isEqualTo(f.total("2026-11-01", "2026-11-17"))
        assertThat(s.rows.first().name).isEqualTo("Gadgets")

        assertThat(s.baseNote).isNull()

        // The records start on 1 Jan 2026: a year earlier is unknown, not empty.
        vm.setBase(CompareBase.LAST_YEAR)
        val lastYear = vm.state.first { it.base == CompareBase.LAST_YEAR }
        assertThat(lastYear.baseMissing).isTrue()
        assertThat(lastYear.baseNote).isEqualTo("Nothing recorded before 1 Jan 2026, so there is nothing to compare against.")
        assertThat(lastYear.rows).isEmpty()

        // A range that starts before the records is only partly known.
        vm.setCustom(LocalDate.of(2025, 12, 15), LocalDate.of(2026, 1, 14))
        val partial = vm.state.first { it.base == CompareBase.CUSTOM }
        assertThat(partial.baseMissing).isFalse()
        assertThat(partial.baseNote).isEqualTo("Records start on 1 Jan 2026, partway through 15 Dec 2025 – 14 Jan 2026.")
        assertThat(partial.rows).isNotEmpty()

        vm.setCustom(LocalDate.of(2026, 3, 31), LocalDate.of(2026, 3, 1))
        val custom = vm.state.first { it.base == CompareBase.CUSTOM }
        assertThat(custom.baseLabel).isEqualTo("1 – 31 Mar")
        assertThat(custom.baseMinor).isEqualTo(f.total("2026-03-01", "2026-03-31"))
        assertThat(custom.sameDays).isFalse()
    }

    @Test fun yearTableOpensAMonthOnInsights() = runTest(main.dispatcher) {
        val vm = YearTableViewModel(source(), main.dispatcher)
        val s = vm.state.first { !it.loading }
        assertThat(s.months.first()).isEqualTo("Jan")
        val year = s.years.single()
        assertThat(year.label).isEqualTo("2026")
        assertThat(year.cells[10].totalMinor).isEqualTo(f.total("2026-11-01", "2026-11-30"))
        assertThat(year.totalMinor).isEqualTo(f.total("2026-01-01", "2026-12-17"))
        // December is still running, so the heat scale spans January to November only.
        assertThat(year.cells.map { it.running }).containsExactlyElementsIn(List(11) { false } + true).inOrder()
        val finished = year.cells.take(11).map { it.totalMinor!! }
        assertThat(s.minMinor to s.maxMinor).isEqualTo(finished.min() to finished.max())
        vm.open(year.cells[10])
        assertThat(period.range.value).isEqualTo(RangeSpec.Period(Granularity.MONTH, LocalDate.of(2026, 11, 1)))
    }
}
