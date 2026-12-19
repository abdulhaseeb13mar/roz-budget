package app.rozbudget.feature.explore

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.rozbudget.core.domain.di.ComputeDispatcher
import app.rozbudget.core.domain.explore.ExpenseCsv
import app.rozbudget.core.domain.explore.ExpenseFilter
import app.rozbudget.core.domain.explore.ExploreCalculator
import app.rozbudget.core.domain.explore.ExploreView
import app.rozbudget.core.domain.explore.PeriodSelection
import app.rozbudget.core.domain.explore.RangeSpec
import app.rozbudget.core.domain.explore.SavedView
import app.rozbudget.core.domain.explore.SavedViewRepository
import app.rozbudget.core.domain.export.ShareableFiles
import app.rozbudget.core.domain.ledger.LedgerWriter
import app.rozbudget.core.domain.repository.CategoryRepository
import app.rozbudget.core.domain.repository.SettingsRepository
import app.rozbudget.core.domain.repository.TransactionRepository
import app.rozbudget.core.domain.time.AppClock
import app.rozbudget.core.domain.time.RangePreset
import app.rozbudget.core.model.Category
import app.rozbudget.core.model.CategoryId
import app.rozbudget.core.model.CategoryTree
import app.rozbudget.core.model.DateRange
import app.rozbudget.core.model.Granularity
import app.rozbudget.core.model.MoneyFormat
import app.rozbudget.core.model.PeriodConfig
import app.rozbudget.core.model.Transaction
import app.rozbudget.core.model.TransactionId
import app.rozbudget.core.model.UserSettings
import app.rozbudget.core.ui.AppMessages
import app.rozbudget.core.ui.CategoryChoices
import app.rozbudget.core.ui.DateLabels
import app.rozbudget.core.ui.PickerGroup
import app.rozbudget.core.ui.TransactionRowModel
import app.rozbudget.core.ui.UserMessage
import app.rozbudget.core.ui.period.PeriodLabels
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableSet
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toImmutableSet
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.UUID
import javax.inject.Inject

@Immutable
data class ExploreDay(val key: String, val label: String, val totalMinor: Long, val rows: ImmutableList<TransactionRowModel>)

/** One bar of a period view, newest first. */
@Immutable
data class BarRow(val key: String, val label: String, val totalMinor: Long, val count: Int, val fraction: Float, val start: LocalDate, val end: LocalDate)

@Immutable
data class BreakdownUi(
    /** "month", "weekend", … */
    val per: String,
    val averageMinor: Long,
    /** The average leaves out the unfinished current period ("per finished month"). */
    val averageOfFinished: Boolean = false,
    val highest: String?,
    val highestMinor: Long,
    val lowest: String?,
    val lowestMinor: Long,
    val rows: ImmutableList<BarRow>,
)

@Immutable
data class SavedViewChip(val id: String, val name: String, val pinned: Boolean)

data class ExploreUiState(
    val loading: Boolean = true,
    val format: MoneyFormat = MoneyFormat(),
    val title: String = "",
    val subtitle: String? = null,
    val spec: RangeSpec = RangeSpec.Preset(RangePreset.THIS_MONTH),
    val canStep: Boolean = true,
    val view: ExploreView = ExploreView.LIST,
    val filter: ExpenseFilter = ExpenseFilter.NONE,
    val totalMinor: Long = 0,
    val count: Int = 0,
    val perDayMinor: Long = 0,
    val days: ImmutableList<ExploreDay> = persistentListOf(),
    val breakdown: BreakdownUi? = null,
    val savedViews: ImmutableList<SavedViewChip> = persistentListOf(),
    val selection: ImmutableSet<String> = persistentSetOf(),
    /** Every visible category (archived included) for the category filter. */
    val filterGroups: ImmutableList<PickerGroup> = persistentListOf(),
    /** Pickable categories, for moving selected expenses. */
    val moveGroups: ImmutableList<PickerGroup> = persistentListOf(),
) {
    val selecting: Boolean get() = selection.isNotEmpty()
    val isEmpty: Boolean get() = !loading && count == 0
}

sealed interface ExploreEffect {
    data class ShareCsv(val uri: String, val fileName: String, val count: Int) : ExploreEffect
}

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
@HiltViewModel
class ExploreViewModel @Inject constructor(
    private val settings: SettingsRepository,
    private val categories: CategoryRepository,
    private val transactions: TransactionRepository,
    private val savedViews: SavedViewRepository,
    private val writer: LedgerWriter,
    private val messages: AppMessages,
    private val files: ShareableFiles,
    private val clock: AppClock,
    private val period: PeriodSelection,

    @ComputeDispatcher private val computeDispatcher: CoroutineDispatcher,
) : ViewModel() {

    private val spec = period.range
    private val view = MutableStateFlow(ExploreView.LIST)
    private val filter = MutableStateFlow(ExpenseFilter.NONE)
    private val selection = MutableStateFlow<Set<String>>(emptySet())
    private val searchText = MutableStateFlow("")

    /** The search field's text, immediately (the results follow after a short pause). */
    val query: StateFlow<String> = searchText.asStateFlow()

    private val effects = Channel<ExploreEffect>(Channel.BUFFERED)
    val effect: Flow<ExploreEffect> = effects.receiveAsFlow()

    private data class Inputs(val settings: UserSettings, val spec: RangeSpec, val view: ExploreView, val filter: ExpenseFilter)

    /** Everything derived from the data; selection and saved views are layered on top. */
    private class Computed(val state: ExploreUiState, val filtered: List<Transaction>, val range: DateRange, val tree: CategoryTree)

    private val computed: Flow<Computed> = combine(
        settings.settings,
        spec,
        view,
        filter,
        searchText.debounce { if (it.isEmpty()) 0L else SEARCH_DEBOUNCE_MS },
    ) { s, sp, v, f, q -> Inputs(s, sp, v, f.copy(text = q)) }
        .flatMapLatest { input ->
            val today = clock.today()
            val queryRange = if (input.spec == RangeSpec.AllTime) EVERYTHING else input.spec.resolve(today, input.settings.periodConfig, null)
            combine(transactions.observeExpenses(queryRange), categories.observeAll()) { txs, cats -> compute(input, today, txs, cats) }
        }
        .flowOn(computeDispatcher)

    private val latest = MutableStateFlow<Computed?>(null)

    val state: StateFlow<ExploreUiState> = combine(computed, selection, savedViews.views) { c, sel, views ->
        latest.value = c
        val visible = c.filtered.mapTo(HashSet()) { it.id.value }
        c.state.copy(
            selection = sel.filter { it in visible }.toImmutableSet(),
            savedViews = views.map { SavedViewChip(it.id, it.name, it.pinned) }.toImmutableList(),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ExploreUiState())

    // ---- range, view, filters --------------------------------------------------------------

    fun previous() = step(-1)
    fun next() = step(1)

    private fun step(steps: Int) = period.update { if (it.canStep) it.step(steps, clock.today(), config) else it }

    /** The period settings of the latest computation (stepping and drill-down use them). */
    @Volatile private var config = PeriodConfig()

    fun setRange(value: RangeSpec) = period.set(value)

    fun setPreset(preset: RangePreset) = period.set(RangeSpec.Preset(preset))

    fun setAllTime() = period.set(RangeSpec.AllTime)

    fun setCustom(start: LocalDate, end: LocalDate) = period.set(RangeSpec.Custom(DateRange(minOf(start, end), maxOf(start, end))))

    fun setView(value: ExploreView) {
        view.value = value
    }

    fun setFilter(value: ExpenseFilter) {
        filter.value = value.copy(text = "")
    }

    fun clearFilters() {
        filter.value = ExpenseFilter.NONE
        searchText.value = ""
    }

    fun search(text: String) {
        searchText.value = text.take(MAX_QUERY)
    }

    /** Tapping a bar: its period becomes the range, one level finer. */
    fun drillDown(row: BarRow) {
        val g = state.value.view.granularity ?: return
        val (s, v) = ExploreCalculator.drillDown(DateRange(row.start, row.end), g, config)
        period.set(s)
        view.value = v
    }

    // ---- selection and bulk edits ----------------------------------------------------------

    fun toggleSelection(id: String) = selection.update { if (id in it) it - id else it + id }

    fun selectAll() {
        selection.value = latest.value?.filtered?.mapTo(HashSet()) { it.id.value }.orEmpty()
    }

    fun clearSelection() {
        selection.value = emptySet()
    }

    fun moveSelected(categoryId: String) {
        val ids = state.value.selection.map(::TransactionId)
        if (ids.isEmpty()) return
        viewModelScope.launch {
            val target = categories.get(CategoryId(categoryId))?.name.orEmpty()
            val moves = writer.recategorize(ids, CategoryId(categoryId))
            selection.value = emptySet()
            messages.post(UserMessage("Moved ${expenses(moves.size)} to $target", "Undo") { writer.undoRecategorize(moves) })
        }
    }

    fun deleteSelected() {
        val ids = state.value.selection.map(::TransactionId)
        if (ids.isEmpty()) return
        viewModelScope.launch {
            val deleted = writer.deleteAll(ids)
            selection.value = emptySet()
            messages.post(UserMessage("Deleted ${expenses(deleted)}", "Undo") { writer.restoreAll(ids) })
        }
    }

    // ---- saved views -----------------------------------------------------------------------

    fun saveView(name: String) {
        val clean = name.trim().take(MAX_VIEW_NAME)
        if (clean.isEmpty()) return
        val current = state.value
        viewModelScope.launch {
            savedViews.save(
                SavedView(
                    id = UUID.randomUUID().toString(),
                    name = clean,
                    range = current.spec.relativeTo(clock.today(), config),
                    view = current.view,
                    filter = filter.value.copy(text = searchText.value),
                    pinned = true,
                ),
            )
            messages.post(UserMessage("Saved \"$clean\". It's pinned at the top of Explore."))
        }
    }

    fun applyView(id: String) {
        viewModelScope.launch {
            val saved = savedViews.views.first().firstOrNull { it.id == id } ?: return@launch
            period.set(saved.range)
            view.value = saved.view
            filter.value = saved.filter.copy(text = "")
            searchText.value = saved.filter.text
            selection.value = emptySet()
        }
    }

    fun togglePin(id: String) {
        viewModelScope.launch {
            val saved = savedViews.views.first().firstOrNull { it.id == id } ?: return@launch
            savedViews.save(saved.copy(pinned = !saved.pinned))
        }
    }

    fun deleteView(id: String) {
        viewModelScope.launch {
            val saved = savedViews.views.first().firstOrNull { it.id == id } ?: return@launch
            savedViews.delete(id)
            messages.post(UserMessage("Deleted \"${saved.name}\"", "Undo") { savedViews.save(saved) })
        }
    }

    // ---- export ----------------------------------------------------------------------------

    fun exportCsv() {
        val c = latest.value ?: return
        viewModelScope.launch {
            try {
                val text = ExpenseCsv.write(c.filtered, c.tree)
                val name = "rozbudget-expenses-${c.range.start}_to_${c.range.endInclusive}.csv"
                val uri = files.writeText(name, text, withBom = true)
                effects.send(ExploreEffect.ShareCsv(uri, name, c.filtered.size))
            } catch (e: Exception) {
                messages.post(UserMessage("Couldn't create the file: ${e.message}"))
            }
        }
    }

    // ---- computation -----------------------------------------------------------------------

    private fun compute(input: Inputs, today: LocalDate, txs: List<Transaction>, cats: List<Category>): Computed {
        config = input.settings.periodConfig
        val tree = CategoryTree(cats)
        val bounds = txs.takeIf { it.isNotEmpty() }?.let { list -> DateRange(list.minOf { it.localDate }, list.maxOf { it.localDate }) }
        val range = input.spec.resolve(today, config, bounds)
        val filtered = ExploreCalculator.filter(txs.filter { it.localDate in range }, input.filter, tree, config)
        val total = filtered.sumOf { it.amountMinor }
        // Per day counts days so far in a range that includes today.
        val days = if (today in range) DateRange(range.start, today).dayCount else range.dayCount
        val (title, subtitle) = PeriodLabels.title(input.spec, range, today, config)
        val visible = cats.filter { !it.isDeleted && it.mergedIntoId == null }
        val visibleTree = CategoryTree(visible)
        val state = ExploreUiState(
            loading = false,
            format = input.settings.moneyFormat,
            title = title,
            subtitle = subtitle,
            spec = input.spec,
            canStep = input.spec.canStep,
            view = input.view,
            filter = input.filter,
            totalMinor = total,
            count = filtered.size,
            perDayMinor = if (days > 0) total / days else 0,
            days = if (input.view == ExploreView.LIST) daySections(filtered, tree, today) else persistentListOf(),
            breakdown = input.view.granularity?.let { g -> breakdown(filtered, range, g, input.settings, today) },
            filterGroups = CategoryChoices.groups(visibleTree) { true },
            moveGroups = CategoryChoices.groups(visibleTree),
        )
        return Computed(state, filtered, range, tree)
    }

    private fun breakdown(filtered: List<Transaction>, range: DateRange, g: Granularity, s: UserSettings, today: LocalDate): BreakdownUi {
        val b = ExploreCalculator.breakdown(filtered, range, g, s.periodConfig, today)
        val max = b.maxMinor.coerceAtLeast(1)
        val rows = b.buckets.asReversed().map { p ->
            BarRow(
                key = p.range.start.toString(),
                label = PeriodLabels.bucket(g, p.range, s.periodConfig),
                totalMinor = p.totalMinor,
                count = p.count,
                fraction = p.totalMinor.toFloat() / max,
                start = p.range.start,
                end = p.range.endInclusive,
            )
        }
        return BreakdownUi(
            per = PeriodLabels.per(g),
            averageMinor = b.averageMinor,
            averageOfFinished = b.averageOfFinished,
            highest = b.highest?.let { PeriodLabels.bucket(g, it.range, s.periodConfig) },
            highestMinor = b.highest?.totalMinor ?: 0,
            lowest = b.lowest?.takeIf { b.buckets.size > 1 }?.let { PeriodLabels.bucket(g, it.range, s.periodConfig) },
            lowestMinor = b.lowest?.totalMinor ?: 0,
            rows = rows.toImmutableList(),
        )
    }

    internal companion object {
        const val SEARCH_DEBOUNCE_MS = 150L
        const val MAX_QUERY = 60
        const val MAX_VIEW_NAME = 40
        val EVERYTHING = DateRange(LocalDate.of(1970, 1, 1), LocalDate.of(9999, 12, 31))

        fun expenses(n: Int) = if (n == 1) "1 expense" else "${"%,d".format(java.util.Locale.ENGLISH, n)} expenses"

        fun daySections(filtered: List<Transaction>, tree: CategoryTree, today: LocalDate): ImmutableList<ExploreDay> = filtered
            .groupBy { it.localDate }
            .toSortedMap(compareByDescending { it })
            .map { (date, list) ->
                ExploreDay(
                    key = date.toString(),
                    label = DateLabels.day(date, today),
                    totalMinor = list.sumOf { it.amountMinor },
                    rows = list.map { row(it, tree) }.toImmutableList(),
                )
            }.toImmutableList()

        fun row(tx: Transaction, tree: CategoryTree): TransactionRowModel {
            val category = tree.resolve(tx.categoryId)
            return TransactionRowModel(
                id = tx.id.value,
                title = category?.name ?: "Unknown",
                subtitle = tx.note ?: category?.let { tree.parentOf(it.id)?.name },
                iconKey = category?.iconKey ?: "category",
                colorKey = category?.colorKey ?: "cat_slate",
                amountMinor = tx.amountMinor,
                timeLabel = DateLabels.time(tx.localDateTime.toLocalTime()),
            )
        }
    }
}
