package app.rozbudget.feature.insights

import androidx.activity.compose.ReportDrawnWhen
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.rozbudget.core.designsystem.icon.RozBudgetIcon
import app.rozbudget.core.designsystem.theme.AmountStyles
import app.rozbudget.core.designsystem.theme.RozBudgetTheme
import app.rozbudget.core.designsystem.theme.distinctColors
import app.rozbudget.core.domain.di.ComputeDispatcher
import app.rozbudget.core.domain.explore.RangeSpec
import app.rozbudget.core.domain.insights.CategoryLevel
import app.rozbudget.core.domain.insights.InsightsEngine
import app.rozbudget.core.domain.insights.firstDays
import app.rozbudget.core.domain.money.MoneyFormatter
import app.rozbudget.core.domain.time.RangePreset
import app.rozbudget.core.model.DateRange
import app.rozbudget.core.model.MoneyFormat
import app.rozbudget.core.ui.period.DateRangeDialog
import app.rozbudget.core.ui.period.PeriodChips
import app.rozbudget.core.ui.period.PeriodHeader
import app.rozbudget.core.ui.period.PeriodLabels
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import java.time.LocalDate
import javax.inject.Inject
import kotlin.math.abs

enum class CompareBase { PREVIOUS, LAST_YEAR, CUSTOM }

data class CompareOptions(val base: CompareBase = CompareBase.PREVIOUS, val custom: DateRange? = null, val level: CategoryLevel = CategoryLevel.GROUP)

@Immutable
data class CompareRowUi(val id: String, val name: String, val colorKey: String, val currentMinor: Long, val baseMinor: Long) {
    val deltaMinor: Long get() = currentMinor - baseMinor
}

@Immutable
data class CompareUiState(
    val loading: Boolean = true,
    val format: MoneyFormat = MoneyFormat(),
    val title: String = "",
    val subtitle: String? = null,
    val spec: RangeSpec = RangeSpec.Preset(RangePreset.THIS_MONTH),
    val canStep: Boolean = true,
    val base: CompareBase = CompareBase.PREVIOUS,
    val level: CategoryLevel = CategoryLevel.GROUP,
    val currentLabel: String = "",
    val baseLabel: String = "",
    /** The current range is still running, so both sides cover the same number of days. */
    val sameDays: Boolean = false,
    val currentMinor: Long = 0,
    val baseMinor: Long = 0,
    val currentCount: Int = 0,
    val baseCount: Int = 0,
    /** Set when the records start after the base range begins: it says how much of it they cover. */
    val baseNote: String? = null,
    /** The base range ends before the first record, so there is nothing to compare against. */
    val baseMissing: Boolean = false,
    val rows: ImmutableList<CompareRowUi> = persistentListOf(),
)

/** The shared period against the previous one, the same one a year earlier, or any range. */
@HiltViewModel
class CompareViewModel @Inject constructor(private val source: InsightsSource, @ComputeDispatcher computeDispatcher: CoroutineDispatcher) : ViewModel() {
    private val options = MutableStateFlow(CompareOptions())

    @Volatile private var latest: InsightsData? = null

    val state: StateFlow<CompareUiState> = combine(source.data(viewModelScope), options) { d, o ->
        latest = d
        present(d, o)
    }.flowOn(computeDispatcher).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CompareUiState())

    fun previous() = source.step(-1, latest)

    fun next() = source.step(1, latest)

    fun setRange(spec: RangeSpec) = source.set(spec)

    fun setBase(base: CompareBase) = options.update { it.copy(base = base) }

    fun setCustom(start: LocalDate, end: LocalDate) = options.update {
        it.copy(base = CompareBase.CUSTOM, custom = DateRange(minOf(start, end), maxOf(start, end)))
    }

    fun setLevel(level: CategoryLevel) = options.update { it.copy(level = level) }

    internal companion object {
        fun present(d: InsightsData, o: CompareOptions): CompareUiState {
            val running = d.frame.isRunning(d.today)
            val soFar = d.frame.toDate(d.today) ?: d.frame.range
            val current = if (running) soFar else d.frame.range
            fun like(r: DateRange) = if (running) r.firstDays(soFar.dayCount) else r
            val base = when (o.base) {
                CompareBase.PREVIOUS -> like(d.frame.previous(d.config))
                CompareBase.LAST_YEAR -> like(d.frame.lastYear(d.config))
                CompareBase.CUSTOM -> o.custom ?: like(d.frame.previous(d.config))
            }
            val c = InsightsEngine.compare(d.index, current, base, d.tree, o.level)
            val (title, subtitle) = PeriodLabels.title(d.spec, d.frame.range, d.today, d.config)
            // A range before the first record is unknown, not a range with no spending.
            val first = d.index.bounds?.start
            val missing = first != null && base.endInclusive.isBefore(first)
            val note = when {
                first == null || d.index.covers(base) -> null
                missing -> "Nothing recorded before ${InsightsPresenter.longDate(first)}, so there is nothing to compare against."
                else -> "Records start on ${InsightsPresenter.longDate(first)}, partway through ${InsightsPresenter.shortSpan(base, d.today)}."
            }
            return CompareUiState(
                loading = false,
                format = d.format,
                title = title,
                subtitle = subtitle,
                spec = d.spec,
                canStep = d.spec.canStep,
                base = o.base,
                level = o.level,
                currentLabel = InsightsPresenter.shortSpan(current, d.today),
                baseLabel = InsightsPresenter.shortSpan(base, d.today),
                sameDays = running && o.base != CompareBase.CUSTOM,
                currentMinor = c.currentMinor,
                baseMinor = c.baseMinor,
                currentCount = c.currentCount,
                baseCount = c.baseCount,
                baseNote = note,
                baseMissing = missing,
                rows = if (missing) {
                    persistentListOf()
                } else {
                    c.rows.map { r ->
                        val category = d.tree[r.categoryId]
                        CompareRowUi(r.categoryId.value, category?.name ?: "Unknown", category?.colorKey ?: "cat_slate", r.currentMinor, r.baseMinor)
                    }.toImmutableList()
                },
            )
        }
    }
}

@Composable
fun CompareRoute(onBack: () -> Unit, modifier: Modifier = Modifier, viewModel: CompareViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    ReportDrawnWhen { !state.loading }
    CompareScreen(
        state = state,
        actions = CompareActions(
            viewModel::previous,
            viewModel::next,
            viewModel::setRange,
            viewModel::setBase,
            viewModel::setCustom,
            viewModel::setLevel,
            onBack,
        ),
        modifier = modifier,
    )
}

class CompareActions(
    val onPrevious: () -> Unit = {},
    val onNext: () -> Unit = {},
    val onRange: (RangeSpec) -> Unit = {},
    val onBase: (CompareBase) -> Unit = {},
    val onCustom: (LocalDate, LocalDate) -> Unit = { _, _ -> },
    val onLevel: (CategoryLevel) -> Unit = {},
    val onBack: () -> Unit = {},
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CompareScreen(state: CompareUiState, actions: CompareActions, modifier: Modifier = Modifier) {
    var picking by rememberSaveable { mutableStateOf(false) }
    // Picked in order of size, as the Insights donut does, so a category keeps its colour across screens.
    val base = MaterialTheme.colorScheme.outline
    val colors = RozBudgetTheme.colors.let { x ->
        remember(x, state.rows, base) {
            val bySize = state.rows.sortedByDescending { it.currentMinor }
            bySize.map { it.id }.zip(x.distinctColors(bySize.map { it.colorKey }, listOf(base))).toMap()
        }
    }
    Column(modifier.fillMaxSize()) {
        TopAppBar(
            navigationIcon = { IconButton(onClick = actions.onBack) { RozBudgetIcon("arrow_back", contentDescription = "Back") } },
            title = { Text("Compare") },
        )
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp)) {
            item(key = "range") { PeriodHeader(state.title, state.subtitle, state.canStep, actions.onPrevious, actions.onNext) }
            item(key = "presets") { PeriodChips(state.spec, actions.onRange) }
            item(key = "base") {
                Text(
                    "Against",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 20.dp, top = 8.dp),
                )
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        FilterChip(selected = state.base == CompareBase.PREVIOUS, onClick = {
                            actions.onBase(CompareBase.PREVIOUS)
                        }, label = { Text("Previous period") })
                    }
                    item {
                        FilterChip(selected = state.base == CompareBase.LAST_YEAR, onClick = {
                            actions.onBase(CompareBase.LAST_YEAR)
                        }, label = { Text("A year earlier") })
                    }
                    item { FilterChip(selected = state.base == CompareBase.CUSTOM, onClick = { picking = true }, label = { Text("Pick dates…") }) }
                }
            }
            if (state.loading) return@LazyColumn
            item(key = "totals") { CompareTotals(state) }
            if (!state.baseMissing) {
                item(key = "level") {
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                        listOf(CategoryLevel.GROUP to "Groups", CategoryLevel.CATEGORY to "Categories").forEachIndexed { i, (level, label) ->
                            SegmentedButton(selected = state.level == level, onClick = {
                                actions.onLevel(level)
                            }, shape = SegmentedButtonDefaults.itemShape(i, 2)) { Text(label) }
                        }
                    }
                }
            }
            val max = state.rows.maxOfOrNull { maxOf(it.currentMinor, it.baseMinor) } ?: 0L
            items(state.rows, key = { it.id }) { row -> CompareRow(row, max, colors[row.id] ?: base, state.format) }
        }
    }
    if (picking) {
        DateRangeDialog(onPick = { a, b ->
            actions.onCustom(a, b)
            picking = false
        }, onDismiss = { picking = false })
    }
}

@Composable
private fun CompareTotals(state: CompareUiState) {
    val f = state.format
    InsightCard(if (state.sameDays) "Same number of days" else "Totals") {
        Row(Modifier.fillMaxWidth()) {
            Side(state.currentLabel, state.currentMinor, state.currentCount, f, MaterialTheme.colorScheme.primary, Modifier.weight(1f))
            Side(state.baseLabel, state.baseMinor, state.baseCount, f, MaterialTheme.colorScheme.outline, Modifier.weight(1f), unknown = state.baseMissing)
        }
        state.baseNote?.let {
            Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 12.dp))
        }
        val delta = state.currentMinor - state.baseMinor
        if (!state.baseMissing && state.baseMinor > 0 && delta != 0L) {
            val up = delta > 0
            val percent = InsightsPresenter.percent(delta.toDouble() / state.baseMinor)
            Text(
                "${if (up) "▲" else "▼"} $percent%, ${MoneyFormatter.format(abs(delta), f)} ${if (up) "more" else "less"}",
                style = MaterialTheme.typography.bodyLarge,
                color = upColor(up),
                modifier = Modifier.padding(top = 12.dp),
            )
        }
    }
}

@Composable
private fun Side(label: String, minor: Long, count: Int, format: MoneyFormat, color: Color, modifier: Modifier = Modifier, unknown: Boolean = false) {
    Column(modifier.semantics(mergeDescendants = true) {}) {
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Box(Modifier.height(10.dp).fillMaxWidth(0.08f).clip(RoundedCornerShape(3.dp)).background(color))
            Text(
                " $label",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(if (unknown) "–" else MoneyFormatter.format(minor, format), style = AmountStyles.large)
        Text(if (unknown) "No records" else expenses(count), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun CompareRow(row: CompareRowUi, max: Long, color: Color, format: MoneyFormat) {
    val up = row.deltaMinor > 0
    val delta = when {
        row.deltaMinor == 0L -> "no change"
        row.baseMinor == 0L -> "new"
        else -> "${if (up) "+" else "−"}${MoneyFormatter.format(abs(row.deltaMinor), format)}"
    }
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp).clearAndSetSemantics {
            contentDescription =
                "${row.name}: ${MoneyFormatter.format(row.currentMinor, format)} against ${MoneyFormatter.format(row.baseMinor, format)}, $delta"
        },
    ) {
        Row {
            Text(row.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                delta,
                style = MaterialTheme.typography.bodyMedium,
                color = if (row.deltaMinor ==
                    0L
                ) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    upColor(up)
                },
            )
        }
        Spacer(Modifier.height(4.dp))
        Bar(row.currentMinor, max, color, MoneyFormatter.formatCompact(row.currentMinor, format))
        Spacer(Modifier.height(2.dp))
        Bar(row.baseMinor, max, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f), MoneyFormatter.formatCompact(row.baseMinor, format))
    }
}

@Composable
private fun Bar(value: Long, max: Long, color: Color, label: String) {
    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
        Box(Modifier.weight(1f).height(10.dp)) {
            val fraction = if (max > 0) (value.toFloat() / max).coerceIn(0f, 1f) else 0f
            if (fraction > 0f) Box(Modifier.fillMaxWidth(fraction).fillMaxHeight().clip(RoundedCornerShape(3.dp)).background(color))
        }
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 8.dp))
    }
}
