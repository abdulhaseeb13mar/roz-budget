package app.spendly.feature.explore

import android.content.ClipData
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.spendly.core.designsystem.icon.SpendlyIcon
import app.spendly.core.designsystem.theme.AmountStyles
import app.spendly.core.designsystem.theme.SpendlyTheme
import app.spendly.core.domain.explore.ExpenseFilter
import app.spendly.core.domain.explore.ExploreView
import app.spendly.core.domain.explore.RangeSpec
import app.spendly.core.domain.money.MoneyFormatter
import app.spendly.core.domain.time.RangePreset
import app.spendly.core.ui.AmountText
import app.spendly.core.ui.CategoryPickerSheet
import app.spendly.core.ui.EmptyState
import app.spendly.core.ui.SectionHeader
import app.spendly.core.ui.TransactionRow
import java.time.LocalDate

@Composable
fun ExploreRoute(
    contentPadding: PaddingValues,
    onEditExpense: (String) -> Unit,
    onRecentlyDeleted: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ExploreViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val query by viewModel.query.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LaunchedEffect(viewModel) {
        viewModel.effect.collect { effect ->
            when (effect) {
                is ExploreEffect.ShareCsv -> {
                    val uri = effect.uri.toUri()
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = "text/csv"
                        putExtra(Intent.EXTRA_STREAM, uri)
                        putExtra(Intent.EXTRA_SUBJECT, effect.fileName)
                        clipData = ClipData.newRawUri(effect.fileName, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(Intent.createChooser(send, "Export ${ExploreViewModel.expenses(effect.count)}"))
                }
            }
        }
    }
    ExploreScreen(
        state = state,
        query = query,
        contentPadding = contentPadding,
        actions = ExploreActions(
            onPrevious = viewModel::previous,
            onNext = viewModel::next,
            onPreset = viewModel::setPreset,
            onAllTime = viewModel::setAllTime,
            onCustom = viewModel::setCustom,
            onView = viewModel::setView,
            onFilter = viewModel::setFilter,
            onClearFilters = viewModel::clearFilters,
            onSearch = viewModel::search,
            onBar = viewModel::drillDown,
            onExpense = { id -> if (state.selecting) viewModel.toggleSelection(id) else onEditExpense(id) },
            onSelect = viewModel::toggleSelection,
            onSelectAll = viewModel::selectAll,
            onClearSelection = viewModel::clearSelection,
            onMoveSelected = viewModel::moveSelected,
            onDeleteSelected = viewModel::deleteSelected,
            onSaveView = viewModel::saveView,
            onApplyView = viewModel::applyView,
            onTogglePin = viewModel::togglePin,
            onDeleteView = viewModel::deleteView,
            onExport = viewModel::exportCsv,
            onRecentlyDeleted = onRecentlyDeleted,
        ),
        modifier = modifier,
    )
}

class ExploreActions(
    val onPrevious: () -> Unit = {},
    val onNext: () -> Unit = {},
    val onPreset: (RangePreset) -> Unit = {},
    val onAllTime: () -> Unit = {},
    val onCustom: (LocalDate, LocalDate) -> Unit = { _, _ -> },
    val onView: (ExploreView) -> Unit = {},
    val onFilter: (ExpenseFilter) -> Unit = {},
    val onClearFilters: () -> Unit = {},
    val onSearch: (String) -> Unit = {},
    val onBar: (BarRow) -> Unit = {},
    val onExpense: (String) -> Unit = {},
    val onSelect: (String) -> Unit = {},
    val onSelectAll: () -> Unit = {},
    val onClearSelection: () -> Unit = {},
    val onMoveSelected: (String) -> Unit = {},
    val onDeleteSelected: () -> Unit = {},
    val onSaveView: (String) -> Unit = {},
    val onApplyView: (String) -> Unit = {},
    val onTogglePin: (String) -> Unit = {},
    val onDeleteView: (String) -> Unit = {},
    val onExport: () -> Unit = {},
    val onRecentlyDeleted: () -> Unit = {},
)

internal enum class ExploreDialog { FILTERS, CUSTOM_RANGE, MORE_RANGES, SAVE_VIEW, SAVED_VIEWS, MOVE }

private val quickPresets = listOf(RangePreset.THIS_MONTH, RangePreset.LAST_MONTH, RangePreset.THIS_YEAR, RangePreset.LAST_YEAR, RangePreset.LAST_30_DAYS)

@Composable
fun ExploreScreen(
    state: ExploreUiState,
    query: String,
    contentPadding: PaddingValues,
    actions: ExploreActions,
    modifier: Modifier = Modifier,
    initialSearchOpen: Boolean = false,
) {
    var dialog by rememberSaveable { mutableStateOf<ExploreDialog?>(null) }
    var searching by rememberSaveable { mutableStateOf(initialSearchOpen || query.isNotEmpty()) }
    // Opening search puts the cursor in the field; reopening with text keeps the list in view.
    var focusSearch by remember { mutableStateOf(false) }
    val searchFocus = remember { FocusRequester() }
    LaunchedEffect(focusSearch) {
        if (focusSearch) {
            searchFocus.requestFocus()
            focusSearch = false
        }
    }
    Column(modifier.fillMaxSize()) {
        if (state.selecting) {
            SelectionBar(state, actions, onMove = { dialog = ExploreDialog.MOVE })
        } else {
            ExploreTopBar(
                hasViews = state.savedViews.isNotEmpty(),
                onSearch = {
                    searching = !searching
                    focusSearch = searching
                },
                onDialog = { dialog = it },
                actions = actions,
            )
        }
        if (searching && !state.selecting) {
            OutlinedTextField(
                value = query,
                onValueChange = actions.onSearch,
                placeholder = { Text("Search notes, categories or amounts") },
                leadingIcon = { SpendlyIcon("search", contentDescription = null) },
                trailingIcon = {
                    IconButton(onClick = {
                        actions.onSearch("")
                        searching = false
                    }) { SpendlyIcon("close", contentDescription = "Close search") }
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).focusRequester(searchFocus),
            )
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding() + 96.dp),
        ) {
            val pinned = state.savedViews.filter { it.pinned }
            if (pinned.isNotEmpty()) {
                item(key = "pinned", contentType = "chips") { PinnedViews(pinned, actions.onApplyView) }
            }
            item(key = "range", contentType = "range") { RangeHeader(state, actions) { dialog = ExploreDialog.FILTERS } }
            item(key = "presets", contentType = "chips") {
                PresetChips(state.spec, actions, onCustom = { dialog = ExploreDialog.CUSTOM_RANGE }, onMore = { dialog = ExploreDialog.MORE_RANGES })
            }
            item(key = "summary", contentType = "summary") { SummaryStrip(state, actions.onClearFilters) }
            item(key = "views", contentType = "chips") { ViewChips(state.view, actions.onView) }
            when {
                state.isEmpty -> item(key = "empty", contentType = "empty") {
                    EmptyState(
                        icon = "query_stats",
                        title = "No expenses here",
                        body = if (state.filter.isEmpty) "Try another range." else "Nothing matches these filters in this range.",
                    )
                }

                state.view == ExploreView.LIST -> state.days.forEach { day ->
                    item(key = "h-${day.key}", contentType = "header") {
                        SectionHeader(day.label, trailing = { AmountText(day.totalMinor, state.format, style = AmountStyles.small) })
                    }
                    items(day.rows, key = { it.id }, contentType = { "row" }) { row ->
                        TransactionRow(
                            model = row,
                            format = state.format,
                            onClick = { actions.onExpense(row.id) },
                            onLongClick = { actions.onSelect(row.id) },
                            selected = row.id in state.selection,
                        )
                    }
                }

                else -> state.breakdown?.let { b ->
                    item(key = "stats", contentType = "stats") { BreakdownStats(b, state) }
                    items(b.rows, key = { it.key }, contentType = { "bar" }) { bar -> BarItem(bar, state, actions.onBar) }
                }
            }
        }
    }

    ExploreDialogs(dialog, state, actions) { dialog = it }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ExploreTopBar(hasViews: Boolean, onSearch: () -> Unit, onDialog: (ExploreDialog) -> Unit, actions: ExploreActions) {
    var menu by rememberSaveable { mutableStateOf(false) }
    TopAppBar(
        title = { Text("Explore") },
        actions = {
            IconButton(onClick = onSearch) { SpendlyIcon("search", contentDescription = "Search") }
            Box {
                IconButton(onClick = { menu = true }) { SpendlyIcon("more_vert", contentDescription = "More options") }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    MenuItem("bookmark_add", "Save this view") {
                        menu = false
                        onDialog(ExploreDialog.SAVE_VIEW)
                    }
                    if (hasViews) {
                        MenuItem("bookmark", "Saved views") {
                            menu = false
                            onDialog(ExploreDialog.SAVED_VIEWS)
                        }
                    }
                    MenuItem("ios_share", "Export as CSV") {
                        menu = false
                        actions.onExport()
                    }
                    MenuItem("restore_from_trash", "Recently deleted") {
                        menu = false
                        actions.onRecentlyDeleted()
                    }
                }
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
    )
}

@Composable
private fun MenuItem(icon: String, text: String, onClick: () -> Unit) {
    DropdownMenuItem(text = { Text(text) }, leadingIcon = { SpendlyIcon(icon, contentDescription = null) }, onClick = onClick)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SelectionBar(state: ExploreUiState, actions: ExploreActions, onMove: () -> Unit) {
    TopAppBar(
        title = { Text("${state.selection.size} selected") },
        navigationIcon = { IconButton(onClick = actions.onClearSelection) { SpendlyIcon("close", contentDescription = "Clear selection") } },
        actions = {
            if (state.selection.size < state.count) {
                IconButton(onClick = actions.onSelectAll) { SpendlyIcon("select_all", contentDescription = "Select all ${state.count}") }
            }
            IconButton(onClick = onMove) { SpendlyIcon("category", contentDescription = "Change category") }
            IconButton(onClick = actions.onDeleteSelected) { SpendlyIcon("delete", contentDescription = "Delete selected") }
        },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
    )
}

@Composable
private fun PinnedViews(pinned: List<SavedViewChip>, onApply: (String) -> Unit) {
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(pinned, key = { it.id }) { v ->
            FilterChip(
                selected = false,
                onClick = { onApply(v.id) },
                label = { Text(v.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                leadingIcon = { SpendlyIcon("push_pin", contentDescription = null, modifier = Modifier.size(18.dp)) },
            )
        }
    }
}

@Composable
private fun RangeHeader(state: ExploreUiState, actions: ExploreActions, onFilters: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(start = 4.dp, end = 12.dp, top = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = actions.onPrevious, enabled = state.canStep) { SpendlyIcon("chevron_left", contentDescription = "Previous period") }
        Column(Modifier.weight(1f).semantics(mergeDescendants = true) { heading() }, horizontalAlignment = Alignment.CenterHorizontally) {
            Text(state.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            state.subtitle?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
        }
        IconButton(onClick = actions.onNext, enabled = state.canStep) { SpendlyIcon("chevron_right", contentDescription = "Next period") }
        val active = state.filter.activeCount
        BadgedBox(badge = { if (active > 0) Badge { Text("$active") } }) {
            IconButton(onClick = onFilters) {
                SpendlyIcon("tune", contentDescription = if (active > 0) "Filters, $active on" else "Filters")
            }
        }
    }
}

@Composable
private fun PresetChips(spec: RangeSpec, actions: ExploreActions, onCustom: () -> Unit, onMore: () -> Unit) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(quickPresets, key = { it.name }) { p ->
            FilterChip(selected = spec == RangeSpec.Preset(p), onClick = { actions.onPreset(p) }, label = { Text(ExploreLabels.presetName(p)) })
        }
        item(key = "all") { FilterChip(selected = spec == RangeSpec.AllTime, onClick = actions.onAllTime, label = { Text("All time") }) }
        item(key = "custom") { FilterChip(selected = spec is RangeSpec.Custom, onClick = onCustom, label = { Text("Custom…") }) }
        item(key = "more") { FilterChip(selected = false, onClick = onMore, label = { Text("More…") }) }
    }
}

@Composable
private fun SummaryStrip(state: ExploreUiState, onClearFilters: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
        AmountText(state.totalMinor, state.format, style = AmountStyles.large)
        val perDay = MoneyFormatter.format(state.perDayMinor, state.format)
        Text(
            "${ExploreViewModel.expenses(state.count)} · $perDay/day",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (!state.filter.isEmpty) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Filtered",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onClearFilters) { Text("Clear filters") }
            }
        }
    }
}

@Composable
private fun ViewChips(selected: ExploreView, onView: (ExploreView) -> Unit) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(ExploreView.entries, key = { it.name }) { v ->
            FilterChip(selected = v == selected, onClick = { onView(v) }, label = { Text(viewName(v)) })
        }
    }
}

internal fun viewName(v: ExploreView) = when (v) {
    ExploreView.LIST -> "List"
    ExploreView.DAY -> "Day"
    ExploreView.WEEK -> "Week"
    ExploreView.WEEKEND -> "Weekend"
    ExploreView.MONTH -> "Month"
    ExploreView.QUARTER -> "Quarter"
    ExploreView.YEAR -> "Year"
}

@Composable
private fun BreakdownStats(b: BreakdownUi, state: ExploreUiState) {
    val f = state.format
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            val per = if (b.averageOfFinished) "finished ${b.per}" else b.per
            Text("Average ${MoneyFormatter.format(b.averageMinor, f)} per $per", style = MaterialTheme.typography.titleSmall)
            b.highest?.let {
                Text(
                    "Highest: $it · ${MoneyFormatter.format(b.highestMinor, f)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            b.lowest?.let {
                Text(
                    "Lowest: $it · ${MoneyFormatter.format(b.lowestMinor, f)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun BarItem(bar: BarRow, state: ExploreUiState, onBar: (BarRow) -> Unit) {
    val amount = MoneyFormatter.format(bar.totalMinor, state.format)
    Column(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable { onBar(bar) }
            .semantics(mergeDescendants = true) { contentDescription = "${bar.label}, $amount, ${ExploreViewModel.expenses(bar.count)}" }
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(bar.label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            AmountText(bar.totalMinor, state.format, style = AmountStyles.small)
        }
        Box(
            Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
        ) {
            if (bar.fraction > 0f) {
                Box(
                    Modifier.fillMaxWidth(bar.fraction.coerceIn(0.02f, 1f)).fillMaxHeight()
                        .clip(RoundedCornerShape(5.dp)).background(SpendlyTheme.colors.brand),
                )
            }
        }
    }
}

@Composable
private fun ExploreDialogs(dialog: ExploreDialog?, state: ExploreUiState, actions: ExploreActions, onDialog: (ExploreDialog?) -> Unit) {
    when (dialog) {
        ExploreDialog.FILTERS -> FiltersSheet(state.filter, state.filterGroups, onApply = {
            actions.onFilter(it)
            onDialog(null)
        }) { onDialog(null) }

        ExploreDialog.CUSTOM_RANGE -> CustomRangeDialog(onPick = { a, b ->
            actions.onCustom(a, b)
            onDialog(null)
        }) { onDialog(null) }

        ExploreDialog.MORE_RANGES -> MoreRangesDialog(onPick = {
            actions.onPreset(it)
            onDialog(null)
        }) { onDialog(null) }

        ExploreDialog.SAVE_VIEW -> SaveViewDialog(onSave = {
            actions.onSaveView(it)
            onDialog(null)
        }) { onDialog(null) }

        ExploreDialog.SAVED_VIEWS -> SavedViewsDialog(state.savedViews, actions, onApplied = { onDialog(null) }) { onDialog(null) }

        ExploreDialog.MOVE -> CategoryPickerSheet(
            groups = state.moveGroups,
            selectedId = null,
            title = "Move ${ExploreViewModel.expenses(state.selection.size)} to…",
            onPick = {
                actions.onMoveSelected(it)
                onDialog(null)
            },
            onDismiss = { onDialog(null) },
        )

        null -> Unit
    }
}
