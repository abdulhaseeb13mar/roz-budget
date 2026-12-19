package app.rozbudget.feature.categories

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.rozbudget.core.domain.di.ComputeDispatcher
import app.rozbudget.core.domain.repository.CategoryRepository
import app.rozbudget.core.domain.repository.SettingsRepository
import app.rozbudget.core.domain.repository.SummaryRepository
import app.rozbudget.core.domain.time.AppClock
import app.rozbudget.core.domain.time.PeriodMath
import app.rozbudget.core.model.Category
import app.rozbudget.core.model.CategoryTotal
import app.rozbudget.core.model.CategoryTree
import app.rozbudget.core.model.DateRange
import app.rozbudget.core.model.Granularity
import app.rozbudget.core.model.MoneyFormat
import app.rozbudget.core.model.PeriodConfig
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate
import javax.inject.Inject

enum class UsagePeriod(val label: String) {
    THIS_MONTH("This month"),
    THIS_YEAR("This year"),
    ALL_TIME("All time"),
    ;

    fun range(today: LocalDate, config: PeriodConfig): DateRange = when (this) {
        THIS_MONTH -> PeriodMath.periodOf(today, Granularity.MONTH, config)
        THIS_YEAR -> PeriodMath.periodOf(today, Granularity.YEAR, config)
        ALL_TIME -> DateRange(LocalDate.of(1970, 1, 1), LocalDate.of(9999, 12, 31))
    }
}

@Immutable
data class CategoryItem(
    val id: String,
    val name: String,
    val iconKey: String,
    val colorKey: String,
    val isGroup: Boolean,
    val archived: Boolean,
    val count: Int,
    val totalMinor: Long,
)

/** A group with its categories. [count] and [totalMinor] include the categories. */
@Immutable
data class GroupSection(val group: CategoryItem, val children: ImmutableList<CategoryItem>, val count: Int, val totalMinor: Long)

data class CategoriesUiState(
    val loading: Boolean = true,
    val format: MoneyFormat = MoneyFormat(),
    val period: UsagePeriod = UsagePeriod.ALL_TIME,
    val sections: ImmutableList<GroupSection> = persistentListOf(),
) {
    val categoryCount: Int get() = sections.sumOf { 1 + it.children.size }
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class CategoriesViewModel @Inject constructor(
    settings: SettingsRepository,
    categories: CategoryRepository,
    summaries: SummaryRepository,
    clock: AppClock,
    @ComputeDispatcher compute: CoroutineDispatcher,
) : ViewModel() {

    private val period = MutableStateFlow(UsagePeriod.ALL_TIME)

    val state: StateFlow<CategoriesUiState> = combine(settings.settings, period) { s, p -> s to p }
        .flatMapLatest { (s, p) ->
            val range = p.range(clock.today(), s.periodConfig)
            combine(categories.observeAll(), summaries.observeByCategory(range)) { cats, totals ->
                build(cats, totals).copy(format = s.moneyFormat, period = p)
            }
        }
        .flowOn(compute)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CategoriesUiState())

    fun setPeriod(value: UsagePeriod) {
        period.value = value
    }

    internal companion object {
        /** Visible categories (not merged, not deleted) in display order, with their usage. */
        fun build(categories: List<Category>, totals: List<CategoryTotal>): CategoriesUiState {
            val visible = categories.filter { !it.isDeleted && it.mergedIntoId == null }
            val tree = CategoryTree(visible)
            val usage = totals.associateBy { it.categoryId }
            fun item(c: Category) = CategoryItem(
                id = c.id.value,
                name = c.name,
                iconKey = c.iconKey,
                colorKey = c.colorKey,
                isGroup = c.isGroup,
                archived = c.isArchived,
                count = usage[c.id]?.count ?: 0,
                totalMinor = usage[c.id]?.totalMinor ?: 0,
            )
            val sections = tree.groups.map { g ->
                val group = item(g.group)
                val children = g.children.map(::item)
                GroupSection(
                    group = group,
                    children = children.toImmutableList(),
                    count = group.count + children.sumOf { it.count },
                    totalMinor = group.totalMinor + children.sumOf { it.totalMinor },
                )
            }
            return CategoriesUiState(loading = false, sections = sections.toImmutableList())
        }
    }
}
