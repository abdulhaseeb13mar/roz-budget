package app.rozbudget.feature.explore

import app.rozbudget.core.domain.explore.DayFilter
import app.rozbudget.core.domain.explore.ExpenseFilter
import app.rozbudget.core.domain.explore.ExploreView
import app.rozbudget.core.domain.explore.PeriodSelection
import app.rozbudget.core.domain.explore.RangeSpec
import app.rozbudget.core.domain.time.FixedClock
import app.rozbudget.core.domain.time.RangePreset
import app.rozbudget.core.model.CategoryId
import app.rozbudget.core.model.Granularity
import app.rozbudget.core.model.TransactionId
import app.rozbudget.core.testing.Build
import app.rozbudget.core.testing.FakeCategoryRepository
import app.rozbudget.core.testing.FakeLedger
import app.rozbudget.core.testing.FakeSavedViewRepository
import app.rozbudget.core.testing.FakeSettingsRepository
import app.rozbudget.core.testing.FakeShareableFiles
import app.rozbudget.core.testing.MainDispatcherRule
import app.rozbudget.core.ui.AppMessages
import app.rozbudget.core.ui.UserMessage
import app.rozbudget.core.ui.period.PeriodLabels
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime

class ExploreViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val clock = FixedClock.at(LocalDateTime.of(2026, 12, 18, 12, 0))
    private val categories = FakeCategoryRepository(
        listOf(
            Build.category("food", name = "Food & Drinks"),
            Build.category("rest", "food", "Restaurants"),
            Build.category("car", name = "Vehicle"),
            Build.category("fuel", "car", "Fuel"),
        ),
    )
    private val ledger = FakeLedger().apply {
        put(Build.expense("d1", "rest", 1_200, LocalDateTime.of(2026, 12, 5, 20, 0), note = "Biryani")) // Sat
        put(Build.expense("d2", "fuel", 5_000, LocalDateTime.of(2026, 12, 7, 9, 0))) // Mon
        put(Build.expense("d3", "rest", 600, LocalDateTime.of(2026, 12, 7, 13, 0)))
        put(Build.expense("n1", "fuel", 4_000, LocalDateTime.of(2026, 11, 20, 9, 0)))
        put(Build.expense("o1", "rest", 900, LocalDateTime.of(2026, 10, 2, 13, 0)))
        put(Build.expense("x1", "rest", 999, LocalDateTime.of(2026, 12, 9, 13, 0)).copy(deletedAt = Instant.EPOCH))
    }
    private val views = FakeSavedViewRepository()
    private val files = FakeShareableFiles()
    private val messages = AppMessages()

    private val period = PeriodSelection()
    private fun vm() = ExploreViewModel(FakeSettingsRepository(), categories, ledger, views, ledger, messages, files, clock, period, main.dispatcher)

    private fun posted(scope: kotlinx.coroutines.CoroutineScope): MutableList<UserMessage> {
        val list = mutableListOf<UserMessage>()
        scope.launch { messages.messages.collect { list += it } }
        return list
    }

    @Test fun opensOnThisMonthAsAList() = runTest(main.dispatcher) {
        val s = vm().state.first { !it.loading }
        assertThat(s.title).isEqualTo("December 2026")
        assertThat(s.subtitle).isEqualTo("This month")
        assertThat(s.count).isEqualTo(3)
        assertThat(s.totalMinor).isEqualTo(6_800_00)
        assertThat(s.perDayMinor).isEqualTo(6_800_00 / 18) // 1–18 Dec so far
        assertThat(s.days.map { it.label }).containsExactly("Mon, 7 Dec", "Sat, 5 Dec").inOrder()
        assertThat(s.days[0].totalMinor).isEqualTo(5_600_00)
        assertThat(s.days[0].rows.map { it.id }).containsExactly("d3", "d2").inOrder()
    }

    @Test fun arrowsStepThroughMonths() = runTest(main.dispatcher) {
        val vm = vm()
        vm.state.first { !it.loading }
        vm.previous()
        val nov = vm.state.first { it.title == "November 2026" }
        assertThat(nov.subtitle).isNull()
        assertThat(nov.totalMinor).isEqualTo(4_000_00)
        assertThat(nov.spec).isEqualTo(RangeSpec.Period(Granularity.MONTH, LocalDate.of(2026, 11, 1)))
        vm.next()
        vm.next()
        assertThat(vm.state.first { it.title == "January 2027" }.count).isEqualTo(0)
    }

    @Test fun allTimeSpansTheData() = runTest(main.dispatcher) {
        val vm = vm()
        vm.setAllTime()
        val s = vm.state.first { it.spec == RangeSpec.AllTime && !it.loading }
        assertThat(s.title).isEqualTo("All time")
        assertThat(s.subtitle).isEqualTo("2 Oct – 18 Dec 2026")
        assertThat(s.count).isEqualTo(5)
        assertThat(s.canStep).isFalse()
    }

    @Test fun monthViewShowsBarsAndDrillsIntoDays() = runTest(main.dispatcher) {
        val vm = vm()
        vm.setPreset(RangePreset.THIS_YEAR)
        vm.setView(ExploreView.MONTH)
        val s = vm.state.first { it.view == ExploreView.MONTH && it.breakdown != null && it.title == "2026" }
        val b = s.breakdown!!
        assertThat(b.rows).hasSize(12)
        assertThat(b.rows.first().label).isEqualTo("Dec 2026")
        assertThat(b.rows.first().fraction).isEqualTo(1f)
        assertThat(b.highest).isEqualTo("Dec 2026")
        // December is still running: the average is over the 11 finished months.
        assertThat(b.averageMinor).isEqualTo((4_000_00L + 900_00) / 11)
        assertThat(b.averageOfFinished).isTrue()
        vm.drillDown(b.rows[1]) // November
        val nov = vm.state.first { it.view == ExploreView.DAY && it.title == "November 2026" }
        assertThat(nov.breakdown!!.rows).hasSize(30)
        assertThat(nov.breakdown!!.rows.single { it.totalMinor > 0 }.label).isEqualTo("Fri, 20 Nov")
    }

    @Test fun filtersAndSearchNarrowTheList() = runTest(main.dispatcher) {
        val vm = vm()
        vm.state.first { !it.loading }
        vm.setFilter(ExpenseFilter(categoryIds = setOf(CategoryId("food"))))
        assertThat(vm.state.first { it.filter.activeCount == 1 }.count).isEqualTo(2)
        vm.setFilter(ExpenseFilter(days = DayFilter.WEEKENDS))
        assertThat(vm.state.first { it.filter.days == DayFilter.WEEKENDS }.count).isEqualTo(1)
        vm.clearFilters()
        vm.search("biryani")
        assertThat(vm.query.value).isEqualTo("biryani")
        val searched = vm.state.first { it.filter.text == "biryani" }
        assertThat(searched.count).isEqualTo(1)
        assertThat(searched.filter.isEmpty).isFalse()
    }

    @Test fun bulkMoveAndDeleteWithUndo() = runTest(main.dispatcher) {
        val msgs = posted(backgroundScope)
        val vm = vm()
        vm.state.first { !it.loading }
        vm.toggleSelection("d1")
        vm.toggleSelection("d3")
        assertThat(vm.state.first { it.selection.size == 2 }.selecting).isTrue()
        vm.moveSelected("fuel")
        assertThat(msgs.last().text).isEqualTo("Moved 2 expenses to Fuel")
        assertThat(ledger.rows.value.getValue(TransactionId("d1")).categoryId).isEqualTo(CategoryId("fuel"))
        assertThat(vm.state.first { it.selection.isEmpty() }.selecting).isFalse()
        msgs.last().onAction!!.invoke()
        assertThat(ledger.rows.value.getValue(TransactionId("d1")).categoryId).isEqualTo(CategoryId("rest"))

        vm.selectAll()
        assertThat(vm.state.first { it.selection.size == 3 }.selection).containsExactly("d1", "d2", "d3")
        vm.deleteSelected()
        assertThat(msgs.last().text).isEqualTo("Deleted 3 expenses")
        assertThat(vm.state.first { it.count == 0 && it.selection.isEmpty() }.isEmpty).isTrue()
        msgs.last().onAction!!.invoke()
        assertThat(vm.state.first { it.count == 3 }.count).isEqualTo(3)
    }

    @Test fun savedViewsRememberRangeViewAndFiltersRelatively() = runTest(main.dispatcher) {
        val vm = vm()
        vm.state.first { !it.loading }
        vm.setView(ExploreView.WEEKEND)
        vm.setFilter(ExpenseFilter(categoryIds = setOf(CategoryId("food"))))
        vm.search("biryani")
        vm.state.first { it.filter.text == "biryani" }
        vm.saveView("  Food weekends  ")
        val saved = views.state.first { it.isNotEmpty() }.single()
        assertThat(saved.name).isEqualTo("Food weekends")
        assertThat(saved.range).isEqualTo(RangeSpec.Preset(RangePreset.THIS_MONTH))
        assertThat(saved.view).isEqualTo(ExploreView.WEEKEND)
        assertThat(saved.filter.text).isEqualTo("biryani")
        assertThat(vm.state.first { it.savedViews.isNotEmpty() }.savedViews.single().pinned).isTrue()

        vm.clearFilters()
        vm.setView(ExploreView.LIST)
        vm.previous()
        vm.applyView(saved.id)
        val applied = vm.state.first { it.view == ExploreView.WEEKEND && it.filter.text == "biryani" }
        assertThat(applied.spec).isEqualTo(RangeSpec.Preset(RangePreset.THIS_MONTH))
        assertThat(applied.filter.categoryIds).containsExactly(CategoryId("food"))
        vm.togglePin(saved.id)
        assertThat(views.state.first { it.single().pinned.not() }.single().pinned).isFalse()
        vm.deleteView(saved.id)
        assertThat(views.state.first { it.isEmpty() }).isEmpty()
    }

    @Test fun exportWritesTheFilteredListAsCsv() = runTest(main.dispatcher) {
        val vm = vm()
        val effects = mutableListOf<ExploreEffect>()
        backgroundScope.launch { vm.effect.collect { effects += it } }
        vm.state.first { !it.loading }
        vm.setFilter(ExpenseFilter(categoryIds = setOf(CategoryId("rest"))))
        vm.state.first { it.count == 2 }
        vm.exportCsv()
        val share = effects.single()
        assertThat(
            share,
        ).isEqualTo(
            ExploreEffect.ShareCsv("content://test/rozbudget-expenses-2026-12-01_to_2026-12-31.csv", "rozbudget-expenses-2026-12-01_to_2026-12-31.csv", 2),
        )
        val (_, text, bom) = files.written.single()
        assertThat(bom).isTrue()
        assertThat(text.lines().filter { it.isNotBlank() }).hasSize(3)
        assertThat(text).contains("2026-12-05,20:00,1200.00,PKR,Restaurants,Food & Drinks,Biryani,App")
    }

    // ---- recently deleted ------------------------------------------------------------------

    @Test fun recentlyDeletedListsAndRestoresWithUndo() = runTest(main.dispatcher) {
        val msgs = posted(backgroundScope)
        val vm = RecentlyDeletedViewModel(FakeSettingsRepository(), categories, ledger, ledger, messages, clock, main.dispatcher)
        val s = vm.state.first { !it.loading }
        assertThat(s.count).isEqualTo(1)
        assertThat(s.days.single().label).isEqualTo("Deleted on Thu, 1 Jan 1970")
        assertThat(s.days.single().rows.single().subtitle).isEqualTo("spent Wed, 9 Dec")
        vm.restoreAll()
        assertThat(msgs.last().text).isEqualTo("Restored 1 expense")
        assertThat(vm.state.first { it.count == 0 }.days).isEmpty()
        msgs.last().onAction!!.invoke()
        assertThat(vm.state.first { it.count == 1 }.count).isEqualTo(1)
    }

    @Test fun deletedLabelsReadNaturally() {
        val today = LocalDate.of(2026, 12, 18)
        assertThat(RecentlyDeletedViewModel.deletedLabel(today, today)).isEqualTo("Deleted today")
        assertThat(RecentlyDeletedViewModel.deletedLabel(today.minusDays(1), today)).isEqualTo("Deleted yesterday")
        assertThat(RecentlyDeletedViewModel.deletedLabel(LocalDate.of(2026, 12, 3), today)).isEqualTo("Deleted on Thu, 3 Dec")
        assertThat(RecentlyDeletedViewModel.spentOn(today.minusDays(1), today)).isEqualTo("yesterday")
        assertThat(ExploreViewModel.expenses(1_046)).isEqualTo("1,046 expenses")
        assertThat(ExploreViewModel.expenses(1)).isEqualTo("1 expense")
    }

    @Test fun labelsForFiscalAndPaydayPeriods() {
        val fiscal = app.rozbudget.core.model.PeriodConfig(yearStartMonth = java.time.Month.JULY)
        val r = app.rozbudget.core.model.DateRange(LocalDate.of(2026, 7, 1), LocalDate.of(2027, 6, 30))
        assertThat(PeriodLabels.bucket(Granularity.YEAR, r, fiscal)).isEqualTo("2026–27")
        assertThat(PeriodLabels.bucket(Granularity.QUARTER, app.rozbudget.core.model.DateRange(LocalDate.of(2026, 10, 1), LocalDate.of(2026, 12, 31)), fiscal))
            .isEqualTo("Oct – Dec 2026")
        assertThat(
            PeriodLabels.bucket(
                Granularity.QUARTER,
                app.rozbudget.core.model.DateRange(LocalDate.of(2026, 10, 1), LocalDate.of(2026, 12, 31)),
                app.rozbudget.core.model.PeriodConfig(),
            ),
        )
            .isEqualTo("Q4 2026")
        val payday = app.rozbudget.core.model.PeriodConfig(monthStartDay = 25)
        val (title, sub) = PeriodLabels.title(
            RangeSpec.Period(Granularity.MONTH, LocalDate.of(2026, 12, 18)),
            app.rozbudget.core.model.DateRange(LocalDate.of(2026, 11, 25), LocalDate.of(2026, 12, 24)),
            LocalDate.of(2026, 12, 18),
            payday,
        )
        assertThat(title).isEqualTo("November 2026")
        assertThat(sub).isEqualTo("25 Nov – 24 Dec 2026")
        assertThat(
            PeriodLabels.span(app.rozbudget.core.model.DateRange(LocalDate.of(2022, 3, 1), LocalDate.of(2026, 12, 18))),
        ).isEqualTo("1 Mar 2022 – 18 Dec 2026")
        assertThat(parseAmount("1,250.5")).isEqualTo(125_050)
        assertThat(parseAmount("abc")).isNull()
        assertThat(amountText(125_000)).isEqualTo("1250")
    }
}
