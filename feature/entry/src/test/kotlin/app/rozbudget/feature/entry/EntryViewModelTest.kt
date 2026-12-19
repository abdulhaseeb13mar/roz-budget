package app.rozbudget.feature.entry

import androidx.lifecycle.SavedStateHandle
import app.rozbudget.core.domain.money.AmountKey
import app.rozbudget.core.domain.suggest.UsageSample
import app.rozbudget.core.domain.time.FixedClock
import app.rozbudget.core.model.CategoryId
import app.rozbudget.core.model.TransactionId
import app.rozbudget.core.model.TransactionSource
import app.rozbudget.core.testing.Build
import app.rozbudget.core.testing.FakeCategoryRepository
import app.rozbudget.core.testing.FakeLedger
import app.rozbudget.core.testing.FakeSettingsRepository
import app.rozbudget.core.testing.FakeUsageRepository
import app.rozbudget.core.testing.MainDispatcherRule
import app.rozbudget.core.ui.AppMessages
import app.rozbudget.core.ui.CategoryChoice
import app.rozbudget.core.ui.PickerGroup
import app.rozbudget.core.ui.UserMessage
import app.rozbudget.core.ui.filterPicker
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

class EntryViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val karachi = ZoneId.of("Asia/Karachi")

    // Thursday 17 Dec 2026, 13:05
    private val clock = FixedClock.at(LocalDateTime.of(2026, 12, 17, 13, 5), karachi)
    private val categories = FakeCategoryRepository(
        listOf(
            Build.category("food", name = "Food & Drinks"),
            Build.category("lunch", "food", "Office lunch", icon = "lunch_dining"),
            Build.category("home-food", "food", "Home food"),
            Build.category("vehicle", name = "Vehicle"),
            Build.category("parking", "vehicle", "Parking"),
            Build.category("fuel", "vehicle", "Fuel"),
            Build.category("old", "vehicle", "Old car").copy(archivedAt = java.time.Instant.EPOCH),
        ),
    )
    private val ledger = FakeLedger()
    private val messages = AppMessages()
    private val usage = FakeUsageRepository(
        buildList {
            // Weekday lunches around 1 pm, parking at Rs 30 most of the time.
            (1..10).forEach { add(UsageSample(CategoryId("lunch"), LocalDateTime.of(2026, 12, it, 13, 0), 40_000)) }
            (1..6).forEach { add(UsageSample(CategoryId("parking"), LocalDateTime.of(2026, 12, it, 9, 0), 3_000)) }
            (1..2).forEach { add(UsageSample(CategoryId("parking"), LocalDateTime.of(2026, 12, it, 18, 0), 5_000)) }
            add(UsageSample(CategoryId("fuel"), LocalDateTime.of(2026, 12, 3, 20, 0), 500_000))
        },
    )

    private fun TestScope.vm(editId: String? = null, saved: SavedStateHandle = SavedStateHandle(), appScope: CoroutineScope = backgroundScope) = EntryViewModel(
        editId, TransactionSource.APP, saved, FakeSettingsRepository(), categories, ledger, usage, ledger, messages, clock, appScope,
    )

    private fun EntryViewModel.type(text: String) = text.forEach {
        onKey(
            when (it) {
                '+' -> AmountKey.Plus
                '.' -> AmountKey.Decimal
                else -> AmountKey.Digit(it.digitToInt())
            },
        )
    }

    @Test fun saveNeedsAmountAndCategory() = runTest(main.dispatcher) {
        val vm = vm()
        assertThat(vm.state.value.canSave).isFalse()
        vm.type("450")
        assertThat(vm.state.value.amountDisplay).isEqualTo("Rs 450")
        assertThat(vm.state.value.canSave).isFalse()
        vm.onCategory("lunch")
        assertThat(vm.state.value.canSave).isTrue()
        vm.onKey(AmountKey.Clear)
        assertThat(vm.state.value.canSave).isFalse()
        vm.onSave()
        assertThat(ledger.drafts).isEmpty()
    }

    @Test fun saveWritesDraftClosesAndOffersUndo() = runTest(main.dispatcher) {
        val posted = mutableListOf<UserMessage>()
        val collector = launch { messages.messages.collect { posted += it } }
        val vm = vm()
        vm.type("450+120")
        assertThat(vm.state.value.expressionDisplay).isEqualTo("450 + 120")
        assertThat(vm.state.value.amountDisplay).isEqualTo("Rs 570")
        vm.onCategory("lunch")
        vm.onSave()
        assertThat(vm.effect.first()).isEqualTo(EntryEffect.Close)
        val draft = ledger.drafts.single()
        assertThat(draft.amountMinor).isEqualTo(57_000)
        assertThat(draft.categoryId).isEqualTo(CategoryId("lunch"))
        assertThat(draft.localDateTime).isEqualTo(LocalDateTime.of(2026, 12, 17, 13, 5))
        assertThat(draft.zone).isEqualTo(karachi)
        assertThat(draft.source).isEqualTo(TransactionSource.APP)
        assertThat(posted.single().text).isEqualTo("Saved Rs 570 · Office lunch")
        posted.single().onAction!!.invoke()
        assertThat(ledger.rows.value.values.single().isDeleted).isTrue()
        collector.cancel()
    }

    @Test fun yesterdayKeepsTheTimeOfDay() = runTest(main.dispatcher) {
        val vm = vm()
        vm.onYesterday()
        assertThat(vm.state.value.isYesterday).isTrue()
        vm.type("30")
        vm.onCategory("parking")
        vm.onSave()
        assertThat(ledger.drafts.single().localDateTime).isEqualTo(LocalDateTime.of(2026, 12, 16, 13, 5))
    }

    @Test fun pickedDateAndTimeAndFutureWarning() = runTest(main.dispatcher) {
        val vm = vm()
        vm.onDate(LocalDate.of(2026, 12, 20))
        assertThat(vm.state.value.isFuture).isTrue()
        assertThat(vm.state.value.dateLabel).isEqualTo("Sun, 20 Dec")
        vm.onTime(LocalTime.of(21, 30))
        assertThat(vm.state.value.timeLabel).isEqualTo("9:30 pm")
        vm.onDate(LocalDate.of(2026, 12, 17))
        assertThat(vm.state.value.isToday).isTrue()
    }

    @Test fun keepAddingClearsAmountAndCategoryButKeepsDate() = runTest(main.dispatcher) {
        val vm = vm()
        vm.onKeepAdding(true)
        vm.onYesterday()
        vm.type("30")
        vm.onCategory("parking")
        vm.onNote("mall")
        vm.onSave()
        val s = vm.state.value
        assertThat(s.amountText).isEmpty()
        assertThat(s.selected).isNull()
        assertThat(s.note).isEmpty()
        assertThat(s.isYesterday).isTrue()
        assertThat(s.banner!!.text).isEqualTo("Saved Rs 30 · Parking")
        assertThat(s.banner!!.count).isEqualTo(1)
        vm.type("500")
        vm.onCategory("fuel")
        vm.onSave()
        assertThat(vm.state.value.banner!!.count).isEqualTo(2)
        assertThat(ledger.drafts).hasSize(2)
        vm.onUndoBanner()
        assertThat(ledger.rows.value.values.count { it.isDeleted }).isEqualTo(1)
        assertThat(vm.state.value.banner).isNull()
    }

    @Test fun draftSurvivesProcessDeath() = runTest(main.dispatcher) {
        val saved = SavedStateHandle()
        val first = vm(saved = saved)
        first.type("1250")
        first.onCategory("fuel")
        first.onYesterday()
        first.onNote("full tank")
        val restored = vm(saved = saved)
        val s = restored.state.value
        assertThat(s.amountDisplay).isEqualTo("Rs 1,250")
        assertThat(s.selected!!.name).isEqualTo("Fuel")
        assertThat(s.isYesterday).isTrue()
        assertThat(s.note).isEqualTo("full tank")
    }

    @Test fun suggestionsFollowTimeOfDayAndExcludeArchived() = runTest(main.dispatcher) {
        val s = vm().state.value
        assertThat(s.suggestions.first().name).isEqualTo("Office lunch")
        assertThat(s.suggestions.map { it.name }).doesNotContain("Old car")
        assertThat(s.suggestions.size).isAtMost(8)
        assertThat(s.pickerGroups.flatMap { it.children }.map { it.name }).doesNotContain("Old car")
    }

    @Test fun suggestionsFallBackToCategoriesWithoutHistory() = runTest(main.dispatcher) {
        usage.samples = emptyList()
        val s = vm().state.value
        assertThat(s.suggestions).isNotEmpty()
        assertThat(s.suggestions.all { it.groupName != null }).isTrue()
    }

    @Test fun frequentAmountsForSelectedCategory() = runTest(main.dispatcher) {
        val vm = vm()
        assertThat(vm.state.value.frequentAmounts).isEmpty()
        vm.onCategory("parking")
        assertThat(vm.state.value.frequentAmounts).containsExactly(3_000L, 5_000L).inOrder()
        vm.onFrequentAmount(3_000)
        assertThat(vm.state.value.amountDisplay).isEqualTo("Rs 30")
    }

    @Test fun editPrefillsKeepsOffsetAndArchivedCategory() = runTest(main.dispatcher) {
        // Recorded in Dubai (+04:00) with a category that has since been archived.
        ledger.put(
            Build.expense("e1", "old", 2_000, LocalDateTime.of(2026, 12, 10, 23, 30), note = "oil", offsetMin = 240)
                .copy(id = TransactionId("e1")),
        )
        val vm = vm(editId = "e1")
        val s = vm.state.value
        assertThat(s.isEdit).isTrue()
        assertThat(s.amountDisplay).isEqualTo("Rs 2,000")
        assertThat(s.selected!!.name).isEqualTo("Old car")
        assertThat(s.note).isEqualTo("oil")
        assertThat(s.dateLabel).isEqualTo("Thu, 10 Dec")
        assertThat(s.timeLabel).isEqualTo("11:30 pm")
        assertThat(s.pickerGroups.flatMap { it.children }.map { it.name }).contains("Old car")
        vm.type("5")
        vm.onSave()
        val draft = ledger.drafts.single()
        assertThat(draft.amountMinor).isEqualTo(2_000_500)
        assertThat(draft.zone).isEqualTo(ZoneOffset.ofHours(4))
        assertThat(draft.localDateTime).isEqualTo(LocalDateTime.of(2026, 12, 10, 23, 30))
    }

    @Test fun deleteInEditModeOffersUndo() = runTest(main.dispatcher) {
        val posted = mutableListOf<UserMessage>()
        val collector = launch { messages.messages.collect { posted += it } }
        ledger.put(Build.expense("e2", "fuel", 500, LocalDateTime.of(2026, 12, 15, 9, 0)).copy(id = TransactionId("e2")))
        val vm = vm(editId = "e2")
        vm.onDelete()
        assertThat(ledger.rows.value.getValue(TransactionId("e2")).isDeleted).isTrue()
        assertThat(posted.single().text).isEqualTo("Deleted Rs 500 · Fuel")
        posted.single().onAction!!.invoke()
        assertThat(ledger.rows.value.getValue(TransactionId("e2")).isDeleted).isFalse()
        collector.cancel()
    }

    @Test fun editingAMissingExpenseCloses() = runTest(main.dispatcher) {
        val vm = vm(editId = "nope")
        assertThat(vm.effect.first()).isEqualTo(EntryEffect.Close)
    }

    @Test fun searchFilter() {
        val groups = listOf(
            PickerGroup(
                CategoryChoice("v", "Vehicle", null, "x", "c"),
                kotlinx.collections.immutable.persistentListOf(
                    CategoryChoice("p", "Parking", "Vehicle", "x", "c"),
                    CategoryChoice("f", "Fuel", "Vehicle", "x", "c"),
                ),
            ),
        )
        assertThat(filterPicker(groups, "park").map { it.choice.name }).containsExactly("Vehicle", "Parking").inOrder()
        assertThat(filterPicker(groups, "VEHIC").map { it.choice.name }).containsExactly("Vehicle", "Parking", "Fuel").inOrder()
        assertThat(filterPicker(groups, "zzz")).isEmpty()
    }
}
