package app.rozbudget.core.datastore

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import app.rozbudget.core.domain.explore.DayFilter
import app.rozbudget.core.domain.explore.ExpenseFilter
import app.rozbudget.core.domain.explore.ExploreView
import app.rozbudget.core.domain.explore.RangeSpec
import app.rozbudget.core.domain.explore.SavedView
import app.rozbudget.core.domain.time.RangePreset
import app.rozbudget.core.model.CategoryId
import app.rozbudget.core.model.DateRange
import app.rozbudget.core.model.Granularity
import app.rozbudget.core.model.TransactionSource
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.time.DayOfWeek
import java.time.LocalDate

class SavedViewRepositoryTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun TestScope.store() = PreferenceDataStoreFactory.create(scope = backgroundScope, produceFile = { tmp.root.resolve("v.preferences_pb") })

    private val full = SavedView(
        id = "v1",
        name = "Food on weekends",
        range = RangeSpec.Preset(RangePreset.THIS_YEAR),
        view = ExploreView.MONTH,
        filter = ExpenseFilter(
            categoryIds = setOf(CategoryId("food"), CategoryId("cafe")),
            minAmountMinor = 100,
            maxAmountMinor = 500_000,
            days = DayFilter.SPECIFIC,
            weekdays = setOf(DayOfWeek.FRIDAY, DayOfWeek.SATURDAY),
            text = "biryani",
            hasNote = true,
            sources = setOf(TransactionSource.QUICK_ADD),
        ),
        pinned = true,
    )

    @Test fun everyRangeKindAndFilterRoundTrips() = runTest(UnconfinedTestDispatcher()) {
        val repo = PreferencesSavedViewRepository(store())
        val others = listOf(
            SavedView("v2", "Dec", RangeSpec.Period(Granularity.MONTH, LocalDate.of(2026, 12, 1)), ExploreView.DAY, ExpenseFilter.NONE, pinned = false),
            SavedView("v3", "Trip", RangeSpec.Custom(DateRange(LocalDate.of(2026, 7, 1), LocalDate.of(2026, 7, 14))), ExploreView.LIST, ExpenseFilter.NONE),
            SavedView("v4", "Everything", RangeSpec.AllTime, ExploreView.YEAR, ExpenseFilter.NONE),
        )
        (listOf(full) + others).forEach { repo.save(it) }
        assertThat(repo.views.first()).containsExactlyElementsIn(listOf(full) + others).inOrder()
    }

    @Test fun saveReplacesByIdAndDeleteRemoves() = runTest(UnconfinedTestDispatcher()) {
        val repo = PreferencesSavedViewRepository(store())
        repo.save(full)
        repo.save(full.copy(name = "Renamed", pinned = false))
        assertThat(repo.views.first().single().name).isEqualTo("Renamed")
        repo.delete("v1")
        assertThat(repo.views.first()).isEmpty()
    }

    @Test fun upsertAllUpdatesByIdAddsNewOnesAndKeepsTheRest() = runTest(UnconfinedTestDispatcher()) {
        val repo = PreferencesSavedViewRepository(store())
        val mine = SavedView("mine", "Mine", RangeSpec.AllTime, ExploreView.LIST, ExpenseFilter.NONE)
        repo.save(mine)
        repo.save(full)
        repo.upsertAll(listOf(full.copy(name = "From backup"), mine.copy(id = "new", name = "New")))
        assertThat(repo.views.first().map { it.id to it.name })
            .containsExactly("mine" to "Mine", "v1" to "From backup", "new" to "New").inOrder()
    }

    @Test fun anUnreadableEntryIsSkippedNotFatal() = runTest(UnconfinedTestDispatcher()) {
        val store = store()
        val good = PreferencesSavedViewRepository.encode(listOf(full)).removeSuffix("]")
        store.edit {
            it[PreferencesSavedViewRepository.KEY] =
                "$good,{\"id\":\"x\",\"name\":\"From the future\",\"range\":{\"kind\":\"lunar\"},\"view\":\"LIST\"}]"
        }
        val repo = PreferencesSavedViewRepository(store)
        assertThat(repo.views.first().map { it.id }).containsExactly("v1")
        store.edit { it[PreferencesSavedViewRepository.KEY] = "not json" }
        assertThat(repo.views.first()).isEmpty()
    }
}
