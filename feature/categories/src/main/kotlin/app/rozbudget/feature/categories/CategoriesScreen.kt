package app.rozbudget.feature.categories

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.rozbudget.core.designsystem.icon.RozBudgetIcon
import app.rozbudget.core.domain.money.MoneyFormatter
import app.rozbudget.core.model.MoneyFormat
import app.rozbudget.core.ui.CategoryBadge

@Composable
fun CategoriesRoute(
    onBack: () -> Unit,
    onEdit: (id: String) -> Unit,
    onNew: (parentId: String?) -> Unit,
    onReorder: (parentId: String?) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: CategoriesViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    CategoriesScreen(
        state = state,
        actions = CategoriesActions(
            onBack = onBack,
            onEdit = onEdit,
            onNew = onNew,
            onReorder = onReorder,
            onPeriod = viewModel::setPeriod,
        ),
        modifier = modifier,
    )
}

class CategoriesActions(
    val onBack: () -> Unit = {},
    val onEdit: (String) -> Unit = {},
    val onNew: (String?) -> Unit = {},
    val onReorder: (String?) -> Unit = {},
    val onPeriod: (UsagePeriod) -> Unit = {},
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoriesScreen(state: CategoriesUiState, actions: CategoriesActions, modifier: Modifier = Modifier) {
    var menu by remember { mutableStateOf(false) }
    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Categories") },
                navigationIcon = { IconButton(onClick = actions.onBack) { RozBudgetIcon("arrow_back", contentDescription = "Back") } },
                actions = {
                    IconButton(onClick = { actions.onNew(null) }) { RozBudgetIcon("add", contentDescription = "New group") }
                    Box {
                        IconButton(onClick = { menu = true }) { RozBudgetIcon("more_vert", contentDescription = "More options") }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(
                                text = { Text("Reorder groups") },
                                leadingIcon = { RozBudgetIcon("swap_vert", contentDescription = null) },
                                onClick = {
                                    menu = false
                                    actions.onReorder(null)
                                },
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "period") { PeriodChips(state.period, actions.onPeriod) }
            items(state.sections, key = { it.group.id }) { section ->
                GroupCard(section, state.format, actions)
            }
            if (!state.loading) {
                item(key = "footer") {
                    Text(
                        "${state.categoryCount} categories. Tap one to rename it, change its icon or colour, move, archive, merge or delete it.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun PeriodChips(selected: UsagePeriod, onSelect: (UsagePeriod) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        UsagePeriod.entries.forEach { p ->
            FilterChip(selected = p == selected, onClick = { onSelect(p) }, label = { Text(p.label) })
        }
    }
}

@Composable
private fun GroupCard(section: GroupSection, format: MoneyFormat, actions: CategoriesActions) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column {
            CategoryRow(
                item = section.group,
                usage = usageLabel(section.count, section.totalMinor, format),
                badge = 40.dp,
                indent = 0.dp,
                bold = true,
                onClick = { actions.onEdit(section.group.id) },
            )
            section.children.forEach { child ->
                HorizontalDivider(Modifier.padding(start = 72.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                CategoryRow(
                    item = child,
                    usage = usageLabel(child.count, child.totalMinor, format),
                    badge = 32.dp,
                    indent = 16.dp,
                    bold = false,
                    onClick = { actions.onEdit(child.id) },
                )
            }
            HorizontalDivider(Modifier.padding(start = 72.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { actions.onNew(section.group.id) }
                    .padding(start = 32.dp, end = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                RozBudgetIcon("add", contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                Spacer(Modifier.size(4.dp))
                Text("Add category", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

@Composable
private fun CategoryRow(item: CategoryItem, usage: String, badge: Dp, indent: Dp, bold: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(onClick = onClick)
            .semantics(mergeDescendants = true) {}
            .padding(start = 16.dp + indent, end = 16.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.alpha(if (item.archived) 0.45f else 1f)) { CategoryBadge(item.iconKey, item.colorKey, size = badge) }
        Column(Modifier.weight(1f)) {
            Text(
                item.name,
                style = if (bold) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = if (item.archived) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            )
            Text(
                if (item.archived) "Archived · $usage" else usage,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        RozBudgetIcon("chevron_right", contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
    }
}

internal fun usageLabel(count: Int, totalMinor: Long, format: MoneyFormat): String = when (count) {
    0 -> "No expenses"
    1 -> "1 expense · ${MoneyFormatter.format(totalMinor, format)}"
    else -> "$count expenses · ${MoneyFormatter.format(totalMinor, format)}"
}
