package app.rozbudget.feature.explore

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.rozbudget.core.designsystem.icon.RozBudgetIcon
import app.rozbudget.core.domain.di.ComputeDispatcher
import app.rozbudget.core.domain.ledger.LedgerWriter
import app.rozbudget.core.domain.repository.CategoryRepository
import app.rozbudget.core.domain.repository.SettingsRepository
import app.rozbudget.core.domain.repository.TransactionRepository
import app.rozbudget.core.domain.time.AppClock
import app.rozbudget.core.model.CategoryTree
import app.rozbudget.core.model.MoneyFormat
import app.rozbudget.core.model.Transaction
import app.rozbudget.core.model.TransactionId
import app.rozbudget.core.ui.AppMessages
import app.rozbudget.core.ui.DateLabels
import app.rozbudget.core.ui.EmptyState
import app.rozbudget.core.ui.SectionHeader
import app.rozbudget.core.ui.TransactionRow
import app.rozbudget.core.ui.TransactionRowModel
import app.rozbudget.core.ui.UserMessage
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableSet
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toImmutableSet
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

data class DeletedUiState(
    val loading: Boolean = true,
    val format: MoneyFormat = MoneyFormat(),
    /** Grouped by the day they were deleted, most recent first. */
    val days: ImmutableList<ExploreDay> = persistentListOf(),
    val count: Int = 0,
    val selection: ImmutableSet<String> = persistentSetOf(),
)

@HiltViewModel
class RecentlyDeletedViewModel @Inject constructor(
    settings: SettingsRepository,
    categories: CategoryRepository,
    transactions: TransactionRepository,
    private val writer: LedgerWriter,
    private val messages: AppMessages,
    private val clock: AppClock,

    @ComputeDispatcher private val compute: CoroutineDispatcher,
) : ViewModel() {

    private val selection = MutableStateFlow<Set<String>>(emptySet())
    private var ids: List<String> = emptyList()

    private val base = combine(settings.settings, categories.observeAll(), transactions.observeDeletedExpenses()) { s, cats, txs ->
        ids = txs.map { it.id.value }
        build(txs, CategoryTree(cats), clock.today(), clock.zone()).copy(format = s.moneyFormat)
    }.flowOn(compute)

    val state: StateFlow<DeletedUiState> = combine(base, selection) { s, sel ->
        s.copy(selection = sel.filter { it in ids }.toImmutableSet())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DeletedUiState())

    fun toggle(id: String) = selection.update { if (id in it) it - id else it + id }

    fun clearSelection() {
        selection.value = emptySet()
    }

    fun restoreSelected() = restore(state.value.selection.toList())

    fun restoreAll() = restore(ids)

    fun restoreOne(id: String) = restore(listOf(id))

    private fun restore(list: List<String>) {
        if (list.isEmpty()) return
        val txIds = list.map(::TransactionId)
        viewModelScope.launch {
            val n = writer.restoreAll(txIds)
            selection.value = emptySet()
            messages.post(UserMessage("Restored ${ExploreViewModel.expenses(n)}", "Undo") { writer.deleteAll(txIds) })
        }
    }

    internal companion object {
        /** Mid-sentence day: "today", "yesterday" or "Sat, 5 Dec". */
        fun spentOn(day: LocalDate, today: LocalDate): String = when (day) {
            today -> "today"
            today.minusDays(1) -> "yesterday"
            else -> DateLabels.day(day, today)
        }

        fun deletedLabel(day: LocalDate, today: LocalDate): String = when (day) {
            today -> "Deleted today"
            today.minusDays(1) -> "Deleted yesterday"
            else -> "Deleted on ${DateLabels.day(day, today)}"
        }

        fun build(deleted: List<Transaction>, tree: CategoryTree, today: LocalDate, zone: ZoneId): DeletedUiState {
            val days = deleted.groupBy { it.deletedAt!!.atZone(zone).toLocalDate() }
                .toSortedMap(compareByDescending { it })
                .map { (day, list) ->
                    ExploreDay(
                        key = day.toString(),
                        label = deletedLabel(day, today),
                        totalMinor = list.sumOf { it.amountMinor },
                        rows = list.map { tx ->
                            val base = ExploreViewModel.row(tx, tree)
                            TransactionRowModel(
                                id = base.id,
                                title = base.title,
                                subtitle = listOfNotNull(tx.note, "spent ${spentOn(tx.localDate, today)}").joinToString(" · "),
                                iconKey = base.iconKey,
                                colorKey = base.colorKey,
                                amountMinor = base.amountMinor,
                                timeLabel = "",
                            )
                        }.toImmutableList(),
                    )
                }
            return DeletedUiState(loading = false, days = days.toImmutableList(), count = deleted.size)
        }
    }
}

@Composable
fun RecentlyDeletedRoute(onBack: () -> Unit, modifier: Modifier = Modifier, viewModel: RecentlyDeletedViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    RecentlyDeletedScreen(
        state = state,
        onBack = onBack,
        onToggle = viewModel::toggle,
        onRestoreOne = viewModel::restoreOne,
        onRestoreSelected = viewModel::restoreSelected,
        onRestoreAll = viewModel::restoreAll,
        onClearSelection = viewModel::clearSelection,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecentlyDeletedScreen(
    state: DeletedUiState,
    onBack: () -> Unit,
    onToggle: (String) -> Unit,
    onRestoreOne: (String) -> Unit,
    onRestoreSelected: () -> Unit,
    onRestoreAll: () -> Unit,
    onClearSelection: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val selecting = state.selection.isNotEmpty()
    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(if (selecting) "${state.selection.size} selected" else "Recently deleted") },
                navigationIcon = {
                    if (selecting) {
                        IconButton(onClick = onClearSelection) { RozBudgetIcon("close", contentDescription = "Clear selection") }
                    } else {
                        IconButton(onClick = onBack) { RozBudgetIcon("arrow_back", contentDescription = "Back") }
                    }
                },
                actions = {
                    if (selecting) {
                        TextButton(onClick = onRestoreSelected) { Text("Restore") }
                    } else if (state.count > 1) {
                        TextButton(onClick = onRestoreAll) { Text("Restore all") }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = if (selecting) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.background,
                ),
            )
        },
    ) { padding ->
        if (!state.loading && state.count == 0) {
            EmptyState(
                icon = "restore_from_trash",
                title = "Nothing deleted",
                body = "Expenses you delete stay here, so you can bring them back.",
                modifier = Modifier.fillMaxSize().padding(padding),
            )
            return@Scaffold
        }
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(bottom = 32.dp)) {
            item(key = "hint") {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        "Tap an expense to restore it. Long-press to pick several.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            state.days.forEach { day ->
                item(key = "h-${day.key}") { SectionHeader(day.label) }
                items(day.rows, key = { it.id }) { row ->
                    TransactionRow(
                        model = row,
                        format = state.format,
                        onClick = { if (selecting) onToggle(row.id) else onRestoreOne(row.id) },
                        onLongClick = { onToggle(row.id) },
                        selected = row.id in state.selection,
                    )
                }
            }
        }
    }
}
