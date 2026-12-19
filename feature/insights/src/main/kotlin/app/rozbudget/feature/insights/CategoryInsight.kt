package app.rozbudget.feature.insights

import androidx.activity.compose.ReportDrawnWhen
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import app.rozbudget.core.domain.insights.InsightsEngine
import app.rozbudget.core.domain.money.MoneyFormatter
import app.rozbudget.core.domain.time.RangePreset
import app.rozbudget.core.model.CategoryId
import app.rozbudget.core.model.Granularity
import app.rozbudget.core.model.MoneyFormat
import app.rozbudget.core.ui.CategoryBadge
import app.rozbudget.core.ui.EmptyState
import app.rozbudget.core.ui.TransactionRow
import app.rozbudget.core.ui.TransactionRowModel
import app.rozbudget.core.ui.chart.ChartColumn
import app.rozbudget.core.ui.chart.ChartReadout
import app.rozbudget.core.ui.chart.ColumnChart
import app.rozbudget.core.ui.period.PeriodChips
import app.rozbudget.core.ui.period.PeriodHeader
import app.rozbudget.core.ui.period.PeriodLabels
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import java.util.Locale

@Immutable
data class CategoryInsightUiState(
    val loading: Boolean = true,
    val format: MoneyFormat = MoneyFormat(),
    val name: String = "",
    val parentName: String? = null,
    val iconKey: String = "category",
    val colorKey: String = "cat_slate",
    val title: String = "",
    val subtitle: String? = null,
    val spec: RangeSpec = RangeSpec.Preset(RangePreset.THIS_MONTH),
    val canStep: Boolean = true,
    val totalMinor: Long = 0,
    val count: Int = 0,
    val sharePercent: Int = 0,
    val averageTicketMinor: Long = 0,
    val perWeek: String = "",
    val change: ChangeUi? = null,
    /** Monthly totals of the last twelve months. */
    val trendLabels: ImmutableList<String> = persistentListOf(),
    val trendNames: ImmutableList<String> = persistentListOf(),
    val trend: ImmutableList<Long> = persistentListOf(),
    val trendPartial: Boolean = false,
    val children: ImmutableList<CategoryRowUi> = persistentListOf(),
    val expenses: ImmutableList<TransactionRowModel> = persistentListOf(),
)

/** One category or group over the shared period: figures, a year of months, its categories and expenses. */
@HiltViewModel(assistedFactory = CategoryInsightViewModel.Factory::class)
class CategoryInsightViewModel @AssistedInject constructor(
    @Assisted private val id: String,
    private val source: InsightsSource,
    @ComputeDispatcher computeDispatcher: CoroutineDispatcher,
) : ViewModel() {

    @AssistedFactory
    interface Factory {
        fun create(id: String): CategoryInsightViewModel
    }

    @Volatile private var latest: InsightsData? = null

    val state: StateFlow<CategoryInsightUiState> = source.data(viewModelScope)
        .onEach { latest = it }
        .map { present(it, CategoryId(id)) }
        .flowOn(computeDispatcher)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CategoryInsightUiState())

    fun previous() = source.step(-1, latest)

    fun next() = source.step(1, latest)

    fun setRange(spec: RangeSpec) = source.set(spec)

    internal companion object {
        fun present(d: InsightsData, id: CategoryId): CategoryInsightUiState {
            val detail = InsightsEngine.categoryDetail(d.index, d.expenses, d.frame, d.today, d.config, d.tree, id)
            val category = d.tree[id]
            val (title, subtitle) = PeriodLabels.title(d.spec, d.frame.range, d.today, d.config)
            val months = detail.trend
            return CategoryInsightUiState(
                loading = false,
                format = d.format,
                name = category?.name ?: "Unknown",
                parentName = d.tree.parentOf(id)?.name,
                iconKey = category?.iconKey ?: "category",
                colorKey = category?.colorKey ?: "cat_slate",
                title = title,
                subtitle = subtitle,
                spec = d.spec,
                canStep = d.spec.canStep,
                totalMinor = detail.totalMinor,
                count = detail.count,
                sharePercent = InsightsPresenter.percent(detail.share),
                averageTicketMinor = detail.averageTicketMinor,
                perWeek = "%.1f".format(Locale.ENGLISH, detail.perWeek).removeSuffix(".0"),
                change = detail.change?.ratio?.let { r ->
                    val running = d.frame.isRunning(d.today)
                    val base = detail.change!!.base
                    val label =
                        d.frame.granularity?.takeIf { !running }?.let { PeriodLabels.bucket(it, base, d.config) } ?: InsightsPresenter.shortSpan(base, d.today)
                    ChangeUi(InsightsPresenter.percent(r), r > 0, "vs $label")
                },
                trendLabels = months.buckets.map { PeriodLabels.bucket(Granularity.MONTH, it, d.config).substringBefore(" ") }.toImmutableList(),
                trendNames = months.buckets.map { PeriodLabels.bucket(Granularity.MONTH, it, d.config) }.toImmutableList(),
                trend = months.totals.toImmutableList(),
                trendPartial = months.lastIsPartial,
                children = detail.children.map { c ->
                    val child = d.tree[c.categoryId]
                    CategoryRowUi(
                        id = c.categoryId.value,
                        name = child?.name ?: "Unknown",
                        colorKey = child?.colorKey ?: "cat_slate",
                        totalMinor = c.totalMinor,
                        share = (c.totalMinor.toDouble() / detail.totalMinor.coerceAtLeast(1)).toFloat(),
                        count = c.count,
                        changePercent = c.change?.ratio?.let(InsightsPresenter::percent),
                        changeUp = (c.change?.ratio ?: 0.0) > 0,
                        spark = c.spark.toImmutableList(),
                    )
                }.toImmutableList(),
                expenses = detail.expenses.map { InsightsPresenter.row(it, d.tree, d.today) }.toImmutableList(),
            )
        }
    }
}

@Composable
fun CategoryInsightRoute(
    id: String,
    onBack: () -> Unit,
    onCategory: (String) -> Unit,
    onExpense: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: CategoryInsightViewModel = hiltViewModel<CategoryInsightViewModel, CategoryInsightViewModel.Factory>(
        key = "category-insight-$id",
        creationCallback = { it.create(id) },
    ),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    ReportDrawnWhen { !state.loading }
    CategoryInsightScreen(state, onBack, viewModel::previous, viewModel::next, viewModel::setRange, onCategory, onExpense, modifier)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoryInsightScreen(
    state: CategoryInsightUiState,
    onBack: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onRange: (RangeSpec) -> Unit,
    onCategory: (String) -> Unit,
    onExpense: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxSize()) {
        TopAppBar(
            navigationIcon = { IconButton(onClick = onBack) { RozBudgetIcon("arrow_back", contentDescription = "Back") } },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    CategoryBadge(state.iconKey, state.colorKey, size = 32.dp)
                    Column {
                        Text(state.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        state.parentName?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                }
            },
        )
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp)) {
            item(key = "range") { PeriodHeader(state.title, state.subtitle, state.canStep, onPrevious, onNext) }
            item(key = "presets") { PeriodChips(state.spec, onRange) }
            if (state.loading) return@LazyColumn
            item(key = "figures") { CategoryFigures(state) }
            if (state.trend.isNotEmpty()) item(key = "trend") { CategoryTrend(state) }
            if (state.children.isNotEmpty()) {
                item(key = "children") {
                    InsightCard("Categories") {
                        val keys = state.children.map { it.colorKey }
                        val colors = RozBudgetTheme.colors.let { x -> remember(x, keys) { x.distinctColors(keys) } }
                        state.children.forEachIndexed { i, row -> CategoryShareRow(row, colors[i], state.format) { onCategory(row.id) } }
                    }
                }
            }
            item(key = "expenses-title") {
                Text(
                    if (state.count == 0) "No expenses in this range" else "Expenses",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(start = 20.dp, top = 16.dp, bottom = 4.dp),
                )
            }
            if (state.count == 0) {
                item(key = "empty") { EmptyState(icon = "receipt_long", title = "Nothing here", body = "Try another range.") }
            }
            items(state.expenses, key = { it.id }, contentType = { "row" }) { row ->
                TransactionRow(model = row, format = state.format, onClick = { onExpense(row.id) })
            }
        }
    }
}

@Composable
private fun CategoryFigures(state: CategoryInsightUiState) {
    val f = state.format
    InsightCard("Overview") {
        Text(MoneyFormatter.format(state.totalMinor, f), style = AmountStyles.hero)
        Text(
            "${expenses(state.count)} · ${state.sharePercent}% of all spending",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        state.change?.let { c ->
            Text(
                "${if (c.up) "▲" else "▼"} ${c.percent}% ${c.label}",
                style = MaterialTheme.typography.bodyMedium,
                color = upColor(c.up),
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        if (state.count > 0) {
            Row(Modifier.fillMaxWidth().padding(top = 12.dp)) {
                Figure("Average expense", MoneyFormatter.format(state.averageTicketMinor, f), Modifier.weight(1f))
                Figure("Per week", "${state.perWeek} ${if (state.perWeek == "1") "time" else "times"}", Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun Figure(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun CategoryTrend(state: CategoryInsightUiState) {
    var selected by rememberSaveable(state.trend.size) { mutableStateOf<Int?>(null) }
    val color = RozBudgetTheme.colors.category(state.colorKey)
    InsightCard("Last 12 months") {
        val at = selected ?: state.trend.lastIndex
        val soFar = if (at == state.trend.lastIndex && state.trendPartial) " so far" else ""
        ChartReadout("${state.trendNames[at]}$soFar: ${MoneyFormatter.format(state.trend[at], state.format)}")
        ColumnChart(
            columns = state.trend.indices.map { i ->
                ChartColumn(
                    state.trendLabels[i],
                    persistentListOf(state.trend[i]),
                    partial =
                    i == state.trend.lastIndex && state.trendPartial,
                )
            }
                .toImmutableList(),
            colors = persistentListOf(color),
            description = "${state.name} by month, ${state.trendNames.first()} to ${state.trendNames.last()}.",
            format = { MoneyFormatter.formatCompact(it, state.format, withSymbol = false) },
            modifier = Modifier.fillMaxWidth().height(170.dp).padding(top = 8.dp),
            selected = selected,
            onSelect = { selected = it },
        )
    }
}
