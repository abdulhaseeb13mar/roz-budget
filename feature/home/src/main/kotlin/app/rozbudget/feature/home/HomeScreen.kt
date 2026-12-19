package app.rozbudget.feature.home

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.rozbudget.core.designsystem.icon.RozBudgetIcon
import app.rozbudget.core.designsystem.theme.AmountStyles
import app.rozbudget.core.designsystem.theme.RozBudgetTheme
import app.rozbudget.core.domain.money.MoneyFormatter
import app.rozbudget.core.ui.AmountText
import app.rozbudget.core.ui.EmptyState
import app.rozbudget.core.ui.PeriodSwitcher
import app.rozbudget.core.ui.SectionHeader
import app.rozbudget.core.ui.TransactionRow
import app.rozbudget.core.ui.TransactionRowModel

@Composable
fun HomeRoute(contentPadding: PaddingValues, onOpenSettings: () -> Unit, onEditExpense: (String) -> Unit, viewModel: HomeViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    // "Fully drawn" = this month's data is on screen; startup benchmarks measure TTFD from it.
    ReportDrawnWhen { !state.loading }
    HomeScreen(
        state = state,
        contentPadding = contentPadding,
        onOpenSettings = onOpenSettings,
        onEditExpense = onEditExpense,
        onDelete = viewModel::delete,
        onPrevious = viewModel::previousPeriod,
        onNext = viewModel::nextPeriod,
        onCurrent = viewModel::currentPeriod,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    state: HomeUiState,
    contentPadding: PaddingValues,
    onOpenSettings: () -> Unit,
    onEditExpense: (String) -> Unit,
    onDelete: (String) -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onCurrent: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text("Roz Budget") },
            actions = {
                IconButton(onClick = onOpenSettings) { RozBudgetIcon("settings", contentDescription = "Settings") }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
        )
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            // Extra bottom space so the last row can scroll above the FAB.
            contentPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding() + 96.dp),
        ) {
            item(key = "summary", contentType = "summary") {
                Summary(state, onPrevious, onNext, onCurrent)
            }
            if (state.isEmpty) {
                item(key = "empty", contentType = "empty") {
                    EmptyState(
                        icon = "receipt_long",
                        title = if (state.isCurrentPeriod) "Nothing spent yet this month" else "No expenses in ${state.periodLabel}",
                        body = if (state.isCurrentPeriod) "Tap + to add an expense. It takes two taps." else "Use the arrows to look at other months.",
                    )
                }
            }
            state.days.forEach { day ->
                item(key = "h-${day.key}", contentType = "header") {
                    SectionHeader(day.label, trailing = { AmountText(day.totalMinor, state.format, style = AmountStyles.small) })
                }
                items(day.rows, key = { it.id }, contentType = { "row" }) { row ->
                    SwipeToDeleteRow(row, state, onEditExpense, onDelete)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeToDeleteRow(row: TransactionRowModel, state: HomeUiState, onEditExpense: (String) -> Unit, onDelete: (String) -> Unit) {
    val dismissState = rememberSwipeToDismissBoxState()
    SwipeToDismissBox(
        state = dismissState,
        enableDismissFromStartToEnd = false,
        onDismiss = { if (it == SwipeToDismissBoxValue.EndToStart) onDelete(row.id) },
        backgroundContent = {
            Box(
                Modifier.fillMaxSize().background(MaterialTheme.colorScheme.errorContainer).padding(horizontal = 24.dp),
                contentAlignment = Alignment.CenterEnd,
            ) {
                RozBudgetIcon("delete", contentDescription = "Delete", tint = MaterialTheme.colorScheme.onErrorContainer)
            }
        },
    ) {
        Box(Modifier.background(MaterialTheme.colorScheme.background)) {
            TransactionRow(row, state.format, onClick = { onEditExpense(row.id) })
        }
    }
}

@Composable
private fun Summary(state: HomeUiState, onPrevious: () -> Unit, onNext: () -> Unit, onCurrent: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        PeriodSwitcher(
            label = state.periodLabel,
            onPrevious = onPrevious,
            onNext = onNext,
            nextEnabled = state.canGoNext,
            onLabelClick = if (state.isCurrentPeriod) null else onCurrent,
            modifier = Modifier.padding(start = 0.dp),
        )
        AmountText(
            state.totalMinor,
            state.format,
            style = AmountStyles.hero,
            modifier = Modifier.padding(horizontal = 8.dp).semantics {
                contentDescription = "Spent ${MoneyFormatter.format(state.totalMinor, state.format)} in ${state.periodLabel}"
            },
        )
        val details = buildList {
            state.comparison?.let { add(it) }
        }
        Row(Modifier.padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            details.forEach { c ->
                val color = if (c.up) MaterialTheme.colorScheme.error else RozBudgetTheme.colors.success
                RozBudgetIcon(if (c.up) "trending_up" else "trending_down", contentDescription = null, tint = color, modifier = Modifier.size(18.dp))
                Text(" ${c.percent}% ${c.label}", style = MaterialTheme.typography.bodyMedium, color = color)
                Text("  ·  ", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(
                "${MoneyFormatter.format(state.perDayMinor, state.format)}/day",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (state.shares.isNotEmpty()) {
            ShareBar(state)
        }
        if (state.todayMinor != null && state.weekMinor != null) {
            Text(
                "Today ${MoneyFormatter.format(state.todayMinor, state.format)}  ·  This week ${MoneyFormatter.format(state.weekMinor, state.format)}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            )
        }
    }
}

/** Stacked bar of the period's top category groups, with a compact legend. */
@Composable
private fun ShareBar(state: HomeUiState) {
    val colors = RozBudgetTheme.colors
    Column(Modifier.padding(horizontal = 8.dp, vertical = 8.dp)) {
        Row(
            Modifier.fillMaxWidth().height(12.dp).clip(RoundedCornerShape(6.dp)),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            state.shares.forEach { s ->
                Box(Modifier.weight(s.share.coerceAtLeast(0.01f)).fillMaxHeight().background(colors.category(s.colorKey)))
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            state.shares.take(3).forEach { s ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(colors.category(s.colorKey)))
                    Text(
                        " ${s.name} ${(s.share * 100).toInt()}%",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
