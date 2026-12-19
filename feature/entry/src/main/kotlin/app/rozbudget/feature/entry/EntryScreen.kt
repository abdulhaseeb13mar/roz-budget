package app.rozbudget.feature.entry

import androidx.activity.compose.ReportDrawnWhen
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.rozbudget.core.designsystem.icon.RozBudgetIcon
import app.rozbudget.core.designsystem.theme.AmountStyles
import app.rozbudget.core.designsystem.theme.RozBudgetTheme
import app.rozbudget.core.domain.money.AmountKey
import app.rozbudget.core.domain.money.MoneyFormatter
import app.rozbudget.core.model.TransactionSource
import app.rozbudget.core.ui.CategoryBadge
import app.rozbudget.core.ui.CategoryPickerSheet
import app.rozbudget.core.ui.Keypad
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset

@Composable
fun EntryRoute(
    editId: String?,
    source: TransactionSource,
    onClose: () -> Unit,
    viewModel: EntryViewModel = hiltViewModel<EntryViewModel, EntryViewModel.Factory>(
        key = "entry-$editId",
        creationCallback = { it.create(editId, source) },
    ),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) {
        viewModel.effect.collect { if (it == EntryEffect.Close) onClose() }
    }
    // "Ready to type": categories and suggestions are in (Quick Add's time-to-full-display).
    ReportDrawnWhen { !state.loading }
    EntryScreen(
        state = state,
        actions = EntryActions(
            onClose = onClose,
            onKey = viewModel::onKey,
            onSave = viewModel::onSave,
            onCategory = viewModel::onCategory,
            onFrequentAmount = viewModel::onFrequentAmount,
            onToday = viewModel::onToday,
            onYesterday = viewModel::onYesterday,
            onDate = viewModel::onDate,
            onTime = viewModel::onTime,
            onNote = viewModel::onNote,
            onKeepAdding = viewModel::onKeepAdding,
            onUndoBanner = viewModel::onUndoBanner,
            onDelete = viewModel::onDelete,
        ),
    )
}

class EntryActions(
    val onClose: () -> Unit = {},
    val onKey: (AmountKey) -> Unit = {},
    val onSave: () -> Unit = {},
    val onCategory: (String) -> Unit = {},
    val onFrequentAmount: (Long) -> Unit = {},
    val onToday: () -> Unit = {},
    val onYesterday: () -> Unit = {},
    val onDate: (LocalDate) -> Unit = {},
    val onTime: (LocalTime) -> Unit = {},
    val onNote: (String) -> Unit = {},
    val onKeepAdding: (Boolean) -> Unit = {},
    val onUndoBanner: () -> Unit = {},
    val onDelete: () -> Unit = {},
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EntryScreen(state: EntryUiState, actions: EntryActions, modifier: Modifier = Modifier) {
    var showPicker by rememberSaveable { mutableStateOf(false) }
    var showDate by rememberSaveable { mutableStateOf(false) }
    var showTime by rememberSaveable { mutableStateOf(false) }
    var noteOpen by rememberSaveable { mutableStateOf(false) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = actions.onClose) { RozBudgetIcon("close", contentDescription = "Close") }
                },
                title = { Text(if (state.isEdit) "Edit expense" else "Add expense") },
                actions = {
                    if (state.isEdit) {
                        IconButton(onClick = { confirmDelete = true }) { RozBudgetIcon("delete", contentDescription = "Delete expense") }
                    } else {
                        FilterChip(
                            selected = state.keepAdding,
                            onClick = { actions.onKeepAdding(!state.keepAdding) },
                            label = { Text("Keep adding") },
                            leadingIcon = if (state.keepAdding) {
                                { RozBudgetIcon("check", contentDescription = null, modifier = Modifier.size(18.dp)) }
                            } else {
                                null
                            },
                            modifier = Modifier.padding(end = 8.dp),
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(top = padding.calculateTopPadding()).navigationBarsPadding().imePadding()) {
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                AnimatedVisibility(state.banner != null) {
                    state.banner?.let { Banner(it, actions.onUndoBanner) }
                }
                AmountDisplay(state)
                SelectedCategory(state) { showPicker = true }
                DateTimeRow(state, actions, onPickDate = { showDate = true }, onPickTime = { showTime = true })
                if (noteOpen || state.note.isNotEmpty()) {
                    OutlinedTextField(
                        value = state.note,
                        onValueChange = actions.onNote,
                        label = { Text("Note") },
                        singleLine = false,
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth().testTag("note"),
                    )
                } else {
                    TextButton(onClick = { noteOpen = true }) {
                        RozBudgetIcon("edit_note", contentDescription = null, modifier = Modifier.size(20.dp))
                        Text("  Add note")
                    }
                }
                Suggestions(state, actions.onCategory) { showPicker = true }
                if (state.frequentAmounts.isNotEmpty()) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            "Frequent",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.align(Alignment.CenterVertically),
                        )
                        state.frequentAmounts.forEach { amount ->
                            AssistChip(
                                onClick = { actions.onFrequentAmount(amount) },
                                label = { Text(MoneyFormatter.format(amount, state.format), style = AmountStyles.small) },
                            )
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
            }
            Keypad(
                layout = state.keypadLayout,
                decimalsEnabled = state.format.showDecimals,
                saveEnabled = state.canSave,
                saveLabel = if (state.isEdit) "Update" else "Save",
                onKey = actions.onKey,
                onSave = actions.onSave,
                modifier = Modifier.background(MaterialTheme.colorScheme.surfaceContainerLow),
            )
        }
    }

    if (showPicker) {
        CategoryPickerSheet(
            groups = state.pickerGroups,
            selectedId = state.selected?.id,
            onPick = {
                actions.onCategory(it)
                showPicker = false
            },
            onDismiss = { showPicker = false },
        )
    }
    if (showDate) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = state.date.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { showDate = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let {
                        actions.onDate(Instant.ofEpochMilli(it).atOffset(ZoneOffset.UTC).toLocalDate())
                    }
                    showDate = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { showDate = false }) { Text("Cancel") } },
        ) { DatePicker(state = pickerState) }
    }
    if (showTime) {
        val timeState = rememberTimePickerState(state.time.hour, state.time.minute, is24Hour = false)
        AlertDialog(
            onDismissRequest = { showTime = false },
            confirmButton = {
                TextButton(onClick = {
                    actions.onTime(LocalTime.of(timeState.hour, timeState.minute))
                    showTime = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { showTime = false }) { Text("Cancel") } },
            text = { TimePicker(state = timeState) },
        )
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete this expense?") },
            text = { Text("You can undo right after.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    actions.onDelete()
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun Banner(banner: SavedBanner, onUndo: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.secondaryContainer)
            .padding(start = 12.dp).semantics { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RozBudgetIcon("check_circle", contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
        Text(
            "  ${banner.text}  (${banner.count})",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        TextButton(onClick = onUndo) { Text("Undo") }
    }
}

@Composable
private fun AmountDisplay(state: EntryUiState) {
    Column(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        state.expressionDisplay?.let {
            Text(it, style = AmountStyles.large, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
        Text(
            state.amountDisplay,
            style = AmountStyles.entry,
            color = if (state.hasAmount) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.outline,
            textAlign = TextAlign.Center,
            maxLines = 1,
            modifier = Modifier.testTag("amount").semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
}

@Composable
private fun SelectedCategory(state: EntryUiState, onClick: () -> Unit) {
    val c = state.selected
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick)
            .background(MaterialTheme.colorScheme.surfaceContainer).padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (c != null) {
            CategoryBadge(c.iconKey, c.colorKey, size = 36.dp)
            Column(Modifier.weight(1f)) {
                Text(c.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                c.groupName?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        } else {
            Box(Modifier.size(36.dp), contentAlignment = Alignment.Center) {
                RozBudgetIcon("category", contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(
                "Choose a category",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
        }
        RozBudgetIcon("expand_more", contentDescription = "Change category", tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DateTimeRow(state: EntryUiState, actions: EntryActions, onPickDate: () -> Unit, onPickTime: () -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        FilterChip(selected = state.isToday, onClick = actions.onToday, label = { Text("Today") })
        FilterChip(selected = state.isYesterday, onClick = actions.onYesterday, label = { Text("Yesterday") })
        FilterChip(
            selected = !state.isToday && !state.isYesterday,
            onClick = onPickDate,
            label = { Text(if (!state.isToday && !state.isYesterday) state.dateLabel else "Pick date") },
            leadingIcon = { RozBudgetIcon("calendar_today", contentDescription = null, modifier = Modifier.size(18.dp)) },
        )
        AssistChip(
            onClick = onPickTime,
            label = { Text(state.timeLabel) },
            leadingIcon = { RozBudgetIcon("schedule", contentDescription = null, modifier = Modifier.size(18.dp)) },
        )
    }
    if (state.isFuture) {
        Text("This date is in the future", style = MaterialTheme.typography.bodySmall, color = RozBudgetTheme.colors.warning)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Suggestions(state: EntryUiState, onCategory: (String) -> Unit, onAll: () -> Unit) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Suggested",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onAll) { Text("All categories") }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(0.dp)) {
            state.suggestions.forEach { c ->
                FilterChip(
                    selected = c.id == state.selected?.id,
                    onClick = { onCategory(c.id) },
                    label = { Text(c.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    leadingIcon = {
                        RozBudgetIcon(c.iconKey, contentDescription = null, tint = RozBudgetTheme.colors.category(c.colorKey), modifier = Modifier.size(18.dp))
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = RozBudgetTheme.colors.brand,
                        selectedLabelColor = RozBudgetTheme.colors.onBrand,
                    ),
                )
            }
        }
    }
}
