package app.rozbudget.feature.categories

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.rozbudget.core.designsystem.icon.RozBudgetIcon
import app.rozbudget.core.ui.CategoryBadge
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

@Composable
fun CategoryReorderRoute(
    parentId: String?,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: CategoryReorderViewModel = hiltViewModel<CategoryReorderViewModel, CategoryReorderViewModel.Factory>(
        key = "category-reorder-$parentId",
        creationCallback = { it.create(parentId) },
    ),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) { viewModel.closed.collect { onClose() } }
    CategoryReorderScreen(state, onMove = viewModel::move, onDone = viewModel::done, onClose = onClose, modifier = modifier)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoryReorderScreen(state: ReorderUiState, onMove: (Int, Int) -> Unit, onDone: () -> Unit, onClose: () -> Unit, modifier: Modifier = Modifier) {
    val haptics = LocalHapticFeedback.current
    val listState = rememberLazyListState()
    val items by rememberUpdatedState(state.items)
    val reorderState = rememberReorderableLazyListState(listState) { from, to ->
        // Match by key: the hint row above the items shifts list positions by one.
        val fromIndex = items.indexOfFirst { it.id == from.key }
        val toIndex = items.indexOfFirst { it.id == to.key }
        if (fromIndex >= 0 && toIndex >= 0) {
            onMove(fromIndex, toIndex)
            haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
        }
    }
    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(if (state.title == "Groups") "Reorder groups" else "Reorder ${state.title}") },
                navigationIcon = { IconButton(onClick = onClose) { RozBudgetIcon("close", contentDescription = "Cancel") } },
                actions = { TextButton(onClick = onDone, enabled = !state.loading) { Text("Done") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(key = "hint") {
                Text(
                    "Drag the handle to change the order. This order is used in the picker and lists.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
            }
            itemsIndexed(state.items, key = { _, it -> it.id }) { index, item ->
                ReorderableItem(reorderState, key = item.id) { dragging ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (dragging) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surfaceContainerLow,
                        shadowElevation = if (dragging) 6.dp else 0.dp,
                        modifier = Modifier.fillMaxWidth().semantics {
                            customActions = listOfNotNull(
                                if (index > 0) CustomAccessibilityAction("Move up") { onMove(index, index - 1).let { true } } else null,
                                if (index < state.items.lastIndex) CustomAccessibilityAction("Move down") { onMove(index, index + 1).let { true } } else null,
                            )
                        },
                    ) {
                        Row(
                            Modifier.heightIn(min = 56.dp).padding(start = 16.dp, end = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            CategoryBadge(item.iconKey, item.colorKey, size = 32.dp)
                            Text(item.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                            IconButton(
                                onClick = {},
                                modifier = Modifier.draggableHandle(
                                    onDragStarted = { haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate) },
                                    onDragStopped = { haptics.performHapticFeedback(HapticFeedbackType.GestureEnd) },
                                ),
                            ) {
                                RozBudgetIcon("drag_indicator", contentDescription = "Drag to reorder ${item.name}")
                            }
                        }
                    }
                }
            }
        }
    }
}
