package app.rozbudget.feature.categories

import app.rozbudget.core.domain.repository.CategoryError
import app.rozbudget.core.domain.time.FixedClock
import app.rozbudget.core.model.CategoryId
import app.rozbudget.core.testing.Build
import app.rozbudget.core.testing.FakeCategoryRepository
import app.rozbudget.core.testing.FakeCategoryWriter
import app.rozbudget.core.testing.FakeLedger
import app.rozbudget.core.testing.FakeSettingsRepository
import app.rozbudget.core.testing.FakeSummaryRepository
import app.rozbudget.core.testing.MainDispatcherRule
import app.rozbudget.core.ui.AppMessages
import app.rozbudget.core.ui.UserMessage
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import java.time.Instant
import java.time.LocalDateTime

class CategoriesViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val clock = FixedClock.at(LocalDateTime.of(2026, 12, 18, 12, 0))
    private val repo = FakeCategoryRepository(
        listOf(
            Build.category("food", name = "Food & Drinks").copy(sortOrder = 0),
            Build.category("rest", "food", "Restaurants").copy(sortOrder = 0),
            Build.category("cafe", "food", "Cafe").copy(sortOrder = 1),
            Build.category("car", name = "Vehicle").copy(sortOrder = 1),
            Build.category("fuel", "car", "Fuel"),
            Build.category("old", "car", "Old").copy(mergedIntoId = CategoryId("fuel")),
            Build.category("gone", "car", "Gone").copy(deletedAt = Instant.EPOCH),
            Build.category("park", "car", "Parking").copy(archivedAt = Instant.EPOCH, sortOrder = 2),
        ),
    )
    private val ledger = FakeLedger().apply {
        put(Build.expense("t1", "rest", 1_000, LocalDateTime.of(2026, 12, 5, 13, 0)))
        put(Build.expense("t2", "rest", 500, LocalDateTime.of(2026, 3, 5, 13, 0)))
        put(Build.expense("t3", "food", 200, LocalDateTime.of(2025, 6, 1, 13, 0)))
        put(Build.expense("t4", "fuel", 3_000, LocalDateTime.of(2026, 12, 1, 9, 0)))
    }
    private val summaries = FakeSummaryRepository(ledger)
    private val messages = AppMessages()
    private val writer = FakeCategoryWriter(repo)

    private fun list() = CategoriesViewModel(FakeSettingsRepository(), repo, summaries, clock, main.dispatcher)

    @Test fun showsVisibleCategoriesInOrderWithGroupTotals() = runTest(main.dispatcher) {
        val vm = list()
        val s = vm.state.first { !it.loading }
        assertThat(s.sections.map { it.group.name }).containsExactly("Food & Drinks", "Vehicle").inOrder()
        val food = s.sections[0]
        assertThat(food.children.map { it.name }).containsExactly("Restaurants", "Cafe").inOrder()
        assertThat(food.count).isEqualTo(3)
        assertThat(food.totalMinor).isEqualTo(170_000)
        val vehicle = s.sections[1]
        // Merged and deleted categories are hidden; archived ones stay, flagged.
        assertThat(vehicle.children.map { it.name }).containsExactly("Fuel", "Parking").inOrder()
        assertThat(vehicle.children.single { it.name == "Parking" }.archived).isTrue()
        assertThat(s.categoryCount).isEqualTo(6)
    }

    @Test fun thePeriodNarrowsTheUsage() = runTest(main.dispatcher) {
        val vm = list()
        vm.setPeriod(UsagePeriod.THIS_MONTH)
        val s = vm.state.first { !it.loading && it.period == UsagePeriod.THIS_MONTH }
        assertThat(s.sections[0].totalMinor).isEqualTo(100_000)
        assertThat(s.sections[0].children.single { it.name == "Restaurants" }.count).isEqualTo(1)
        vm.setPeriod(UsagePeriod.THIS_YEAR)
        val y = vm.state.first { it.period == UsagePeriod.THIS_YEAR }
        assertThat(y.sections[0].totalMinor).isEqualTo(150_000)
    }

    @Test fun usageLabelsReadNaturally() {
        val f = app.rozbudget.core.model.MoneyFormat()
        assertThat(usageLabel(0, 0, f)).isEqualTo("No expenses")
        assertThat(usageLabel(1, 45_000, f)).isEqualTo("1 expense · Rs 450")
        assertThat(usageLabel(12, 1_250_000, f)).isEqualTo("12 expenses · Rs 12,500")
    }

    // ---- editor ----------------------------------------------------------------------------

    private fun editor(id: String?, parent: String? = null) = CategoryEditViewModel(id, parent, repo, summaries, writer, messages)

    private fun collectMessages(scope: kotlinx.coroutines.CoroutineScope): MutableList<UserMessage> {
        val list = mutableListOf<UserMessage>()
        scope.launch { messages.messages.collect { list += it } }
        return list
    }

    @Test fun aNewCategoryStartsInsideItsGroupAndSaves() = runTest(main.dispatcher) {
        val posted = collectMessages(backgroundScope)
        val vm = editor(null, parent = "car")
        val closed = mutableListOf<CategoryEditEffect>()
        backgroundScope.launch { vm.effect.collect { closed += it } }
        val s = vm.state.first { !it.loading }
        assertThat(s.title).isEqualTo("New category")
        assertThat(s.parentName).isEqualTo("Vehicle")
        assertThat(s.canSave).isFalse()
        vm.onName("Tolls")
        vm.onIcon("toll")
        vm.onSave()
        assertThat(writer.calls).containsExactly("create:Tolls:car")
        assertThat(closed).containsExactly(CategoryEditEffect.Close)
        assertThat(posted.single().text).isEqualTo("Added Tolls")
    }

    @Test fun savingAMovedCategoryOffersUndo() = runTest(main.dispatcher) {
        val posted = collectMessages(backgroundScope)
        val vm = editor("cafe")
        vm.state.first { !it.loading }
        vm.onName("Coffee")
        vm.onParent("car")
        vm.onSave()
        assertThat(writer.calls).containsExactly("edit:cafe:Coffee:category:cat_lime", "move:cafe:car").inOrder()
        val message = posted.single()
        assertThat(message.text).isEqualTo("Moved Coffee to Vehicle")
        message.onAction!!.invoke()
        assertThat(writer.calls.last()).isEqualTo("undo:cafe")
    }

    @Test fun aDuplicateNameShowsOnTheScreen() = runTest(main.dispatcher) {
        val vm = editor("cafe")
        vm.state.first { !it.loading }
        writer.failNext = CategoryError.DuplicateName("Restaurants")
        vm.onName("Restaurants")
        vm.onSave()
        assertThat(vm.state.first { it.error != null }.error).isEqualTo("\"Restaurants\" already exists here")
        vm.onName("Restaurant")
        assertThat(vm.state.value.error).isNull()
    }

    @Test fun deleteInUseIsExplainedNotCrashed() = runTest(main.dispatcher) {
        val vm = editor("rest")
        vm.state.first { !it.loading }
        writer.failNext = CategoryError.InUse(2)
        vm.onDelete()
        assertThat(vm.state.first { it.deleteRefusal != null }.deleteRefusal).contains("It has 2 expenses")
        vm.dismissRefusal()
        assertThat(vm.state.value.deleteRefusal).isNull()
    }

    @Test fun mergeTargetsLeaveOutItselfItsCategoriesAndArchivedOnes() = runTest(main.dispatcher) {
        val cafe = editor("cafe").state.first { !it.loading }
        val ids = cafe.mergeTargets.flatMap { listOf(it.group) + it.children }.map { it.id }
        assertThat(ids).containsExactly("food", "rest", "car", "fuel")
        // A group with categories can only merge into another group.
        val food = editor("food").state.first { !it.loading }
        assertThat(food.childCount).isEqualTo(2)
        assertThat(food.canChangeParent).isFalse()
        assertThat(food.mergeTargets.map { it.group.id }).containsExactly("car")
        assertThat(food.mergeTargets.single().children).isEmpty()
    }

    @Test fun mergeAndArchivePostUndo() = runTest(main.dispatcher) {
        val posted = collectMessages(backgroundScope)
        val vm = editor("cafe")
        vm.state.first { !it.loading }
        vm.onToggleArchive()
        assertThat(posted.last().text).isEqualTo("Archived Cafe. Its history stays in your totals.")
        posted.last().onAction!!.invoke()
        assertThat(writer.calls.takeLast(2)).containsExactly("archive:cafe", "unarchive:cafe").inOrder()
        vm.onMerge("rest")
        assertThat(posted.last().text).isEqualTo("Merged Cafe into Restaurants · 3 records moved")
        posted.last().onAction!!.invoke()
        assertThat(writer.calls.last()).isEqualTo("undo:cafe")
    }

    // ---- reorder ---------------------------------------------------------------------------

    @Test fun reorderSavesTheNewOrderOnDone() = runTest(main.dispatcher) {
        val vm = CategoryReorderViewModel("food", repo, writer)
        val closed = mutableListOf<Unit>()
        backgroundScope.launch { vm.closed.collect { closed += it } }
        assertThat(vm.state.first { !it.loading }.items.map { it.name }).containsExactly("Restaurants", "Cafe").inOrder()
        vm.move(1, 0)
        vm.move(5, 0) // out of range: ignored
        vm.done()
        assertThat(writer.calls).containsExactly("reorder:food:cafe,rest")
        assertThat(closed).hasSize(1)
    }

    @Test fun reorderWithoutChangesWritesNothing() = runTest(main.dispatcher) {
        val vm = CategoryReorderViewModel(null, repo, writer)
        assertThat(vm.state.first { !it.loading }.title).isEqualTo("Groups")
        vm.done()
        assertThat(writer.calls).isEmpty()
    }

    @Test fun iconSearchMatchesNamesAndSections() {
        assertThat(filterIcons("cafe").flatMap { it.second }).contains("local_cafe")
        assertThat(filterIcons("transport").single().first).isEqualTo("Transport")
        assertThat(filterIcons("zzz")).isEmpty()
        assertThat(filterIcons("")).isNotEmpty()
    }
}
