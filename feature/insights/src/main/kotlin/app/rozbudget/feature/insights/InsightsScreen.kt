package app.rozbudget.feature.insights

import androidx.activity.compose.ReportDrawnWhen
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.rozbudget.core.designsystem.icon.RozBudgetIcon
import app.rozbudget.core.domain.explore.RangeSpec
import app.rozbudget.core.domain.insights.CategoryLevel
import app.rozbudget.core.model.Granularity
import app.rozbudget.core.ui.EmptyState
import app.rozbudget.core.ui.EndOpenTraceWhen
import app.rozbudget.core.ui.OpenTrace
import app.rozbudget.core.ui.period.PeriodChips
import app.rozbudget.core.ui.period.PeriodHeader
import kotlinx.coroutines.launch

@Composable
fun InsightsRoute(
    contentPadding: PaddingValues,
    onCategory: (String) -> Unit,
    onExpense: (String) -> Unit,
    onCompare: () -> Unit,
    onYears: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: InsightsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    ReportDrawnWhen { !state.loading }
    EndOpenTraceWhen(OpenTrace.INSIGHTS, ready = !state.loading)
    InsightsScreen(
        state = state,
        contentPadding = contentPadding,
        actions = InsightsActions(
            onPrevious = viewModel::previous,
            onNext = viewModel::next,
            onRange = viewModel::setRange,
            onLevel = viewModel::setLevel,
            onTrend = viewModel::setTrend,
            onStacked = viewModel::setStacked,
            onCategory = onCategory,
            onExpense = onExpense,
            onCompare = onCompare,
            onYears = onYears,
        ),
        modifier = modifier,
    )
}

class InsightsActions(
    val onPrevious: () -> Unit = {},
    val onNext: () -> Unit = {},
    val onRange: (RangeSpec) -> Unit = {},
    val onLevel: (CategoryLevel) -> Unit = {},
    val onTrend: (Granularity) -> Unit = {},
    val onStacked: (Boolean) -> Unit = {},
    val onCategory: (String) -> Unit = {},
    val onExpense: (String) -> Unit = {},
    val onCompare: () -> Unit = {},
    val onYears: () -> Unit = {},
)

/** The sections present in [state], in screen order. */
internal fun sectionsOf(state: InsightsUiState): List<InsightsSection> = buildList {
    if (state.overview != null) add(InsightsSection.OVERVIEW)
    if (state.highlights.isNotEmpty()) add(InsightsSection.HIGHLIGHTS)
    if (state.pace != null) add(InsightsSection.PACE)
    if (state.categories != null) add(InsightsSection.CATEGORIES)
    if (state.trend != null) add(InsightsSection.TREND)
    if (state.patterns != null) add(InsightsSection.PATTERNS)
    if (state.top.isNotEmpty()) add(InsightsSection.TOP)
}

private const val HEADER_ITEMS = 2

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InsightsScreen(state: InsightsUiState, contentPadding: PaddingValues, actions: InsightsActions, modifier: Modifier = Modifier) {
    val list = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val sections = sectionsOf(state)
    val open: (HighlightTarget) -> Unit = { target ->
        when (target) {
            is HighlightTarget.Category -> actions.onCategory(target.id)

            is HighlightTarget.Expense -> actions.onExpense(target.id)

            is HighlightTarget.Section -> sections.indexOf(target.section).takeIf { it >= 0 }?.let { i ->
                scope.launch { list.animateScrollToItem(HEADER_ITEMS + i) }
            }
        }
    }
    Column(modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text("Insights") },
            actions = {
                IconButton(onClick = actions.onCompare) { RozBudgetIcon("compare_arrows", contentDescription = "Compare two periods") }
                IconButton(onClick = actions.onYears) { RozBudgetIcon("table_chart", contentDescription = "Months by year") }
            },
        )
        LazyColumn(
            state = list,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding() + 96.dp),
        ) {
            item(key = "range", contentType = "range") { PeriodHeader(state.title, state.subtitle, state.canStep, actions.onPrevious, actions.onNext) }
            item(key = "presets", contentType = "chips") { PeriodChips(state.spec, actions.onRange) }
            if (state.isEmpty) {
                item(key = "empty", contentType = "empty") {
                    EmptyState(icon = "insights", title = "Nothing to look at here", body = "Insights appear once this range has expenses. Try another range.")
                }
            }
            sections.forEach { section ->
                item(key = section.name, contentType = section.name) {
                    when (section) {
                        InsightsSection.OVERVIEW -> state.overview?.let { OverviewCard(it, state.format) }
                        InsightsSection.HIGHLIGHTS -> HighlightsCard(state.highlights, open)
                        InsightsSection.PACE -> state.pace?.let { PaceCard(it, state.format) }
                        InsightsSection.CATEGORIES -> state.categories?.let { CategoriesCard(it, state.format, actions.onLevel, actions.onCategory) }
                        InsightsSection.TREND -> state.trend?.let { TrendCard(it, state.format, actions.onTrend, actions.onStacked) }
                        InsightsSection.PATTERNS -> state.patterns?.let { PatternsCard(it, state.format) }
                        InsightsSection.TOP -> TopExpensesCard(state.top, state.format, actions.onExpense)
                    }
                }
            }
        }
    }
}
