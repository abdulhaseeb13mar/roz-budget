package app.rozbudget.feature.insights

import androidx.activity.compose.ReportDrawnWhen
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.rozbudget.core.designsystem.icon.RozBudgetIcon
import app.rozbudget.core.domain.di.ComputeDispatcher
import app.rozbudget.core.domain.explore.RangeSpec
import app.rozbudget.core.domain.insights.InsightsEngine
import app.rozbudget.core.domain.money.MoneyFormatter
import app.rozbudget.core.domain.time.PeriodMath
import app.rozbudget.core.model.Granularity
import app.rozbudget.core.model.MoneyFormat
import app.rozbudget.core.ui.EmptyState
import app.rozbudget.core.ui.period.PeriodLabels
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import javax.inject.Inject

/** One month of one year: its total (null outside the data), the first day of its period, and whether it is still running. */
@Immutable
data class YearCell(val start: LocalDate, val totalMinor: Long?, val running: Boolean = false)

@Immutable
data class YearColumnUi(val label: String, val cells: ImmutableList<YearCell>, val totalMinor: Long)

@Immutable
data class YearTableUiState(
    val loading: Boolean = true,
    val format: MoneyFormat = MoneyFormat(),
    val months: ImmutableList<String> = persistentListOf(),
    val years: ImmutableList<YearColumnUi> = persistentListOf(),
    /** Lowest and highest finished month: the ends of the heat scale. */
    val minMinor: Long = 0,
    val maxMinor: Long = 0,
)

@HiltViewModel
class YearTableViewModel @Inject constructor(private val source: InsightsSource, @ComputeDispatcher computeDispatcher: CoroutineDispatcher) : ViewModel() {

    val state: StateFlow<YearTableUiState> = source.data(viewModelScope)
        .map(::present)
        .flowOn(computeDispatcher)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), YearTableUiState())

    /** Shows one month on Insights. */
    fun open(cell: YearCell) = source.set(RangeSpec.Period(Granularity.MONTH, cell.start))

    internal companion object {
        fun present(d: InsightsData): YearTableUiState {
            val m = InsightsEngine.yearMatrix(d.index, d.today, d.config) ?: return YearTableUiState(loading = false, format = d.format)
            val years = m.years.map { y ->
                YearColumnUi(
                    label = PeriodLabels.bucket(Granularity.YEAR, y.range, d.config),
                    cells = y.months.mapIndexed { i, total ->
                        val month = PeriodMath.shift(y.range.start, Granularity.MONTH, i, d.config)
                        YearCell(month.start, total, running = d.today in month && d.today.isBefore(month.endInclusive))
                    }.toImmutableList(),
                    totalMinor = y.totalMinor,
                )
            }
            val finished = years.flatMap { y -> y.cells.filter { !it.running }.mapNotNull { it.totalMinor } }
            return YearTableUiState(
                loading = false,
                format = d.format,
                months = m.months.map { it.getDisplayName(TextStyle.SHORT, Locale.ENGLISH) }.toImmutableList(),
                years = years.toImmutableList(),
                minMinor = finished.minOrNull() ?: 0,
                maxMinor = finished.maxOrNull() ?: 0,
            )
        }
    }
}

@Composable
fun YearTableRoute(onBack: () -> Unit, onMonth: () -> Unit, modifier: Modifier = Modifier, viewModel: YearTableViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    ReportDrawnWhen { !state.loading }
    YearTableScreen(state, onBack, onCell = {
        viewModel.open(it)
        onMonth()
    }, modifier = modifier)
}

private val CELL_WIDTH = 76.dp
private val CELL_HEIGHT = 40.dp
private val LABEL_WIDTH = 52.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun YearTableScreen(state: YearTableUiState, onBack: () -> Unit, onCell: (YearCell) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxSize()) {
        TopAppBar(
            navigationIcon = { IconButton(onClick = onBack) { RozBudgetIcon("arrow_back", contentDescription = "Back") } },
            title = { Text("Months by year") },
        )
        if (state.loading) return@Column
        if (state.years.isEmpty()) {
            EmptyState(icon = "table_chart", title = "No expenses yet", body = "The table fills in as you add expenses.")
            return@Column
        }
        val across = rememberScrollState()
        // Start at the latest year.
        LaunchedEffect(state.years.size) { across.scrollTo(across.maxValue) }
        Row(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp)) {
            Column {
                HeaderCell("", LABEL_WIDTH)
                state.months.forEach { LabelCell(it) }
                LabelCell("Total", bold = true)
            }
            Row(Modifier.horizontalScroll(across)) {
                state.years.forEach { year ->
                    Column {
                        HeaderCell(year.label, CELL_WIDTH)
                        year.cells.forEachIndexed { i, cell ->
                            MonthCell(cell, "${state.months[i]} ${year.label}", state.minMinor, state.maxMinor, state.format, onCell)
                        }
                        TotalCell(year.totalMinor, state.format)
                    }
                }
            }
        }
        Text(
            "Shading runs from the lowest to the highest finished month; the outlined month is still running. Tap a month to see it on Insights.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
        )
    }
}

@Composable
private fun HeaderCell(text: String, width: androidx.compose.ui.unit.Dp) {
    Box(Modifier.size(width, CELL_HEIGHT), contentAlignment = Alignment.Center) {
        Text(text, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun LabelCell(text: String, bold: Boolean = false) {
    Box(Modifier.size(LABEL_WIDTH, CELL_HEIGHT), contentAlignment = Alignment.CenterStart) {
        Text(
            text,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (bold) FontWeight.SemiBold else null,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun MonthCell(cell: YearCell, name: String, min: Long, max: Long, format: MoneyFormat, onCell: (YearCell) -> Unit) {
    val total = cell.totalMinor
    val heat = MaterialTheme.colorScheme.primary
    val surface = MaterialTheme.colorScheme.surface
    // Capped at 0.45 so the theme's own text keeps 4.5:1 on every cell in both themes: one ink
    // colour reads calmer than one that flips as the values cross a threshold.
    val alpha = when {
        total == null || cell.running -> 0f
        max <= min -> 0.25f
        else -> 0.06f + 0.39f * ((total - min).toFloat() / (max - min)).coerceIn(0f, 1f)
    }
    val fill = Color(
        red = heat.red * alpha + surface.red * (1 - alpha),
        green = heat.green * alpha + surface.green * (1 - alpha),
        blue = heat.blue * alpha + surface.blue * (1 - alpha),
    )
    val ink = MaterialTheme.colorScheme.onSurface
    Box(
        Modifier.size(CELL_WIDTH, CELL_HEIGHT).padding(2.dp).clip(RoundedCornerShape(6.dp))
            .then(if (cell.running) Modifier.border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(6.dp)) else Modifier)
            .then(if (total != null) Modifier.background(fill).clickable { onCell(cell) } else Modifier)
            .semantics(mergeDescendants = true) {
                contentDescription = when {
                    total == null -> "$name: no data"
                    cell.running -> "$name so far: ${MoneyFormatter.format(total, format)}"
                    else -> "$name: ${MoneyFormatter.format(total, format)}"
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            total?.let { MoneyFormatter.formatCompact(it, format, withSymbol = false) } ?: "–",
            style = MaterialTheme.typography.labelLarge,
            color = if (total == null) MaterialTheme.colorScheme.onSurfaceVariant else ink,
            modifier = Modifier.clearAndSetSemantics {},
        )
    }
}

@Composable
private fun TotalCell(total: Long, format: MoneyFormat) {
    Box(Modifier.size(CELL_WIDTH, CELL_HEIGHT), contentAlignment = Alignment.Center) {
        Text(MoneyFormatter.formatCompact(total, format, withSymbol = false), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
    }
}
