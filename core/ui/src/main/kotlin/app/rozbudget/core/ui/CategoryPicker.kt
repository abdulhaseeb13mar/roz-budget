package app.rozbudget.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.rozbudget.core.designsystem.icon.RozBudgetIcon
import app.rozbudget.core.model.Category
import app.rozbudget.core.model.CategoryTree
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList

@Immutable
data class CategoryChoice(val id: String, val name: String, val groupName: String?, val iconKey: String, val colorKey: String)

@Immutable
data class PickerGroup(val group: CategoryChoice, val children: ImmutableList<CategoryChoice>)

object CategoryChoices {
    fun of(tree: CategoryTree, c: Category): CategoryChoice = CategoryChoice(c.id.value, c.name, tree.parentOf(c.id)?.name, c.iconKey, c.colorKey)

    /**
     * Picker groups in display order. [include] decides which categories appear; a group is listed
     * when it or any of its categories is included.
     */
    fun groups(tree: CategoryTree, include: (Category) -> Boolean = { it.isPickable }): ImmutableList<PickerGroup> = tree.groups
        .filter { include(it.group) || it.children.any(include) }
        .map { g ->
            PickerGroup(
                group = CategoryChoice(g.group.id.value, g.group.name, null, g.group.iconKey, g.group.colorKey),
                children = g.children.filter(include)
                    .map { CategoryChoice(it.id.value, it.name, g.group.name, it.iconKey, it.colorKey) }
                    .toImmutableList(),
            )
        }.toImmutableList()
}

/** Rows shown by the picker after search filtering: a group header (itself pickable) or a child. */
sealed interface PickerRow {
    val choice: CategoryChoice

    data class Group(override val choice: CategoryChoice) : PickerRow
    data class Child(override val choice: CategoryChoice) : PickerRow
}

/** Case-insensitive search over category and group names. A group match shows all its children. */
fun filterPicker(groups: List<PickerGroup>, query: String): List<PickerRow> {
    val q = query.trim().lowercase()
    return groups.flatMap { g ->
        val groupMatches = q.isEmpty() || g.group.name.lowercase().contains(q)
        val children = if (groupMatches) g.children else g.children.filter { it.name.lowercase().contains(q) }
        if (!groupMatches && children.isEmpty()) {
            emptyList()
        } else {
            listOf(PickerRow.Group(g.group)) + children.map { PickerRow.Child(it) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoryPickerSheet(
    groups: ImmutableList<PickerGroup>,
    selectedId: String?,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    title: String? = null,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val rows = remember(groups, query) { filterPicker(groups, query) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        modifier = modifier,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(Modifier.fillMaxHeight(0.9f)) {
            title?.let {
                Text(it, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp))
            }
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search categories") },
                leadingIcon = { RozBudgetIcon("search", contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            )
            LazyColumn(Modifier.fillMaxWidth()) {
                items(rows, key = { it.choice.id }) { row ->
                    when (row) {
                        is PickerRow.Group -> PickerItem(row.choice, selectedId, indent = 0.dp, bold = true, onPick)
                        is PickerRow.Child -> PickerItem(row.choice, selectedId, indent = 24.dp, bold = false, onPick)
                    }
                }
                if (rows.isEmpty()) {
                    item {
                        Text(
                            "No category matches \"$query\"",
                            modifier = Modifier.padding(24.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PickerItem(c: CategoryChoice, selectedId: String?, indent: Dp, bold: Boolean, onPick: (String) -> Unit) {
    val selected = c.id == selectedId
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable { onPick(c.id) }
            .background(if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(start = 16.dp + indent, end = 16.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        CategoryBadge(c.iconKey, c.colorKey, size = 32.dp)
        Text(
            c.name,
            style = if (bold) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f),
        )
        if (selected) RozBudgetIcon("check", contentDescription = "Selected", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
    }
}
