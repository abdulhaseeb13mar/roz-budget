package app.rozbudget.feature.categories

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.rozbudget.core.designsystem.icon.RozBudgetIcon
import app.rozbudget.core.designsystem.icon.Symbols
import app.rozbudget.core.designsystem.theme.RozBudgetTheme
import app.rozbudget.core.ui.CategoryBadge
import app.rozbudget.core.ui.CategoryChoice
import app.rozbudget.core.ui.CategoryPickerSheet
import app.rozbudget.core.ui.SectionHeader

@Composable
fun CategoryEditRoute(
    id: String?,
    parentId: String?,
    onClose: () -> Unit,
    onReorder: (parentId: String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: CategoryEditViewModel = hiltViewModel<CategoryEditViewModel, CategoryEditViewModel.Factory>(
        key = "category-edit-$id-$parentId",
        creationCallback = { it.create(id, parentId) },
    ),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) {
        viewModel.effect.collect { if (it == CategoryEditEffect.Close) onClose() }
    }
    CategoryEditScreen(
        state = state,
        actions = CategoryEditActions(
            onClose = onClose,
            onName = viewModel::onName,
            onIcon = viewModel::onIcon,
            onColor = viewModel::onColor,
            onParent = viewModel::onParent,
            onSave = viewModel::onSave,
            onToggleArchive = viewModel::onToggleArchive,
            onDelete = viewModel::onDelete,
            onMerge = viewModel::onMerge,
            onDismissRefusal = viewModel::dismissRefusal,
            onReorder = { id?.let(onReorder) },
        ),
        modifier = modifier,
    )
}

class CategoryEditActions(
    val onClose: () -> Unit = {},
    val onName: (String) -> Unit = {},
    val onIcon: (String) -> Unit = {},
    val onColor: (String) -> Unit = {},
    val onParent: (String?) -> Unit = {},
    val onSave: () -> Unit = {},
    val onToggleArchive: () -> Unit = {},
    val onDelete: () -> Unit = {},
    val onMerge: (String) -> Unit = {},
    val onDismissRefusal: () -> Unit = {},
    val onReorder: () -> Unit = {},
)

private enum class EditDialog { PARENT, MERGE_PICK }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoryEditScreen(state: CategoryEditUiState, actions: CategoryEditActions, modifier: Modifier = Modifier) {
    var dialog by rememberSaveable { mutableStateOf<EditDialog?>(null) }
    var mergeTarget by remember { mutableStateOf<CategoryChoice?>(null) }
    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(state.title) },
                navigationIcon = { IconButton(onClick = actions.onClose) { RozBudgetIcon("close", contentDescription = "Close") } },
                actions = { TextButton(onClick = actions.onSave, enabled = state.canSave) { Text("Save") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        if (state.loading) return@Scaffold
        Column(
            Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(bottom = 32.dp),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                CategoryBadge(state.iconKey, state.colorKey, size = 56.dp)
                OutlinedTextField(
                    value = state.name,
                    onValueChange = actions.onName,
                    label = { Text("Name") },
                    singleLine = true,
                    isError = state.error != null,
                    supportingText = state.error?.let { { Text(it) } },
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.weight(1f),
                )
            }

            ParentRow(state) { dialog = EditDialog.PARENT }

            SectionHeader("Colour")
            ColorSwatches(state.colorKey, actions.onColor)

            SectionHeader("Icon")
            IconPicker(state.iconKey, state.colorKey, actions.onIcon)

            if (!state.isNew) {
                SectionHeader("Manage")
                if (state.isGroup && state.childCount >= 2) {
                    ManageRow("swap_vert", "Reorder categories", "Change the order inside this group", onClick = actions.onReorder)
                }
                ManageRow(
                    icon = if (state.archived) "unarchive" else "archive",
                    title = if (state.archived) "Unarchive" else "Archive",
                    summary = if (state.archived) "Show it in the picker again" else "Hide it from the picker. Its history stays in your totals.",
                    onClick = actions.onToggleArchive,
                )
                if (state.mergeTargets.isNotEmpty()) {
                    ManageRow(
                        "merge",
                        "Merge into another category",
                        "Move all its expenses there and retire this one",
                    ) { dialog = EditDialog.MERGE_PICK }
                }
                ManageRow("delete", "Delete", "Only when it has no expenses", danger = true, onClick = actions.onDelete)
            }
        }
    }

    when (dialog) {
        EditDialog.PARENT -> ParentDialog(state, onPick = {
            actions.onParent(it)
            dialog = null
        }) { dialog = null }

        EditDialog.MERGE_PICK -> CategoryPickerSheet(
            groups = state.mergeTargets,
            selectedId = null,
            title = "Merge \"${state.name}\" into…",
            onPick = { id ->
                mergeTarget = state.mergeTargets.flatMap { listOf(it.group) + it.children }.firstOrNull { it.id == id }
                dialog = null
            },
            onDismiss = { dialog = null },
        )

        null -> Unit
    }

    mergeTarget?.let { target ->
        MergeConfirmDialog(state, target, onConfirm = {
            mergeTarget = null
            actions.onMerge(target.id)
        }) { mergeTarget = null }
    }

    state.deleteRefusal?.let { reason ->
        AlertDialog(
            onDismissRequest = actions.onDismissRefusal,
            title = { Text("Can't delete ${state.name}") },
            text = { Text(reason) },
            confirmButton = { TextButton(onClick = actions.onDismissRefusal) { Text("OK") } },
            dismissButton = if (!state.archived && state.childCount == 0) {
                {
                    TextButton(onClick = {
                        actions.onDismissRefusal()
                        actions.onToggleArchive()
                    }) { Text("Archive") }
                }
            } else {
                null
            },
        )
    }
}

@Composable
private fun ParentRow(state: CategoryEditUiState, onClick: () -> Unit) {
    val enabled = state.canChangeParent
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        RozBudgetIcon("category", contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Column(Modifier.weight(1f)) {
            Text("Group", style = MaterialTheme.typography.bodyLarge)
            Text(
                when {
                    !enabled -> "This is a group. Groups with categories stay at the top."
                    state.parentName != null -> state.parentName
                    else -> "None. This is a group."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (enabled) RozBudgetIcon("expand_more", contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColorSwatches(selected: String, onPick: (String) -> Unit) {
    val colors = RozBudgetTheme.colors
    FlowRow(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        colors.categoryKeys.forEach { key ->
            val isSelected = key == selected
            Box(
                Modifier.size(44.dp).clip(CircleShape).background(colors.category(key))
                    .selectable(selected = isSelected, role = Role.RadioButton) { onPick(key) }
                    .semantics { contentDescription = colorName(key) },
                contentAlignment = Alignment.Center,
            ) {
                if (isSelected) RozBudgetIcon("check", contentDescription = null, tint = Color.White)
            }
        }
    }
}

private fun colorName(key: String) = key.removePrefix("cat_").replaceFirstChar { it.uppercase() }

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun IconPicker(selected: String, colorKey: String, onPick: (String) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val sections = remember(query) { filterIcons(query) }
    val tint = RozBudgetTheme.colors.category(colorKey)
    OutlinedTextField(
        value = query,
        onValueChange = { query = it },
        placeholder = { Text("Search icons") },
        leadingIcon = { RozBudgetIcon("search", contentDescription = null) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
    )
    sections.forEach { (title, keys) ->
        Text(
            title,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 6.dp),
        )
        FlowRow(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            keys.forEach { key ->
                val isSelected = key == selected
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isSelected) tint.copy(alpha = 0.18f) else Color.Transparent,
                    border = if (isSelected) BorderStroke(2.dp, tint) else null,
                    modifier = Modifier.size(48.dp).clip(RoundedCornerShape(12.dp))
                        .selectable(selected = isSelected, role = Role.RadioButton) { onPick(key) },
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        RozBudgetIcon(
                            key,
                            contentDescription = key.replace('_', ' '),
                            tint = if (isSelected) tint else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
    if (sections.isEmpty()) {
        Text(
            "No icon matches \"$query\"",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(24.dp),
        )
    }
}

/** Picker sections filtered by a search over icon names ("local_cafe" matches "cafe"). */
internal fun filterIcons(query: String): List<Pair<String, List<String>>> {
    val q = query.trim().lowercase().replace(' ', '_')
    if (q.isEmpty()) return Symbols.pickerSections
    return Symbols.pickerSections.mapNotNull { (title, keys) ->
        val hits = if (title.lowercase().contains(query.trim().lowercase())) keys else keys.filter { it.contains(q) }
        if (hits.isEmpty()) null else title to hits
    }
}

@Composable
private fun ManageRow(icon: String, title: String, summary: String, danger: Boolean = false, onClick: () -> Unit) {
    val color = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        RozBudgetIcon(icon, contentDescription = null, tint = if (danger) color else MaterialTheme.colorScheme.onSurfaceVariant)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = color)
            Text(summary, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun ParentDialog(state: CategoryEditUiState, onPick: (String?) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Group") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                state.parentOptions.forEach { option ->
                    val selected = option.id == state.parentId
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 52.dp)
                            .selectable(selected = selected, role = Role.RadioButton) { onPick(option.id) },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        RadioButton(selected = selected, onClick = null)
                        if (option.id != null) CategoryBadge(option.iconKey, option.colorKey, size = 28.dp)
                        Text(option.name, modifier = Modifier.weight(1f))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}

@Composable
private fun MergeConfirmDialog(state: CategoryEditUiState, target: CategoryChoice, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val name = state.name.trim()
    val expenses = when (state.expenseCount) {
        0 -> "It has no expenses."
        1 -> "Its 1 expense moves to ${target.name}."
        else -> "Its ${state.expenseCount} expenses move to ${target.name}."
    }
    val children = when {
        state.childCount == 0 -> ""
        state.childCount == 1 -> " Its category joins ${target.name}; one with the same name is merged."
        else -> " Its ${state.childCount} categories join ${target.name}; ones with the same name are merged."
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Merge $name into ${target.name}?") },
        text = {
            Text(
                "$expenses$children $name is then retired, and anything imported later that mentions it lands in ${target.name}. " +
                    "You can undo right after.",
            )
        },
        confirmButton = { TextButton(onClick = onConfirm) { Text("Merge") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
