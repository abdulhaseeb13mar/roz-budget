package app.spendly.feature.explore

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.spendly.core.designsystem.icon.SpendlyIcon
import app.spendly.core.domain.explore.DayFilter
import app.spendly.core.domain.explore.ExpenseCsv
import app.spendly.core.domain.explore.ExpenseFilter
import app.spendly.core.domain.time.RangePreset
import app.spendly.core.model.CategoryId
import app.spendly.core.model.TransactionSource
import app.spendly.core.ui.CategoryBadge
import app.spendly.core.ui.PickerGroup
import app.spendly.core.ui.SectionHeader
import kotlinx.collections.immutable.ImmutableList
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.TextStyle
import java.util.Locale

/** Parses a rupee amount typed by the user ("1,250" or "99.5") into paisa; blank or invalid → null. */
internal fun parseAmount(text: String): Long? = text.replace(",", "").trim().takeIf { it.isNotEmpty() }
    ?.toBigDecimalOrNull()?.takeIf { it.signum() >= 0 }?.movePointRight(2)?.toLong()

internal fun amountText(minor: Long?): String = minor?.let { java.math.BigDecimal.valueOf(it, 2).stripTrailingZeros().toPlainString() }.orEmpty()

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun FiltersSheet(current: ExpenseFilter, groups: ImmutableList<PickerGroup>, onApply: (ExpenseFilter) -> Unit, onDismiss: () -> Unit) {
    var draft by remember { mutableStateOf(current) }
    var min by rememberSaveable { mutableStateOf(amountText(current.minAmountMinor)) }
    var max by rememberSaveable { mutableStateOf(amountText(current.maxAmountMinor)) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxHeight(0.92f)) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                Text("Filters", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 16.dp))

                SectionHeader("Days")
                FlowRow(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        DayFilter.ALL to "Any day",
                        DayFilter.WEEKDAYS to "Weekdays",
                        DayFilter.WEEKENDS to "Weekends",
                        DayFilter.SPECIFIC to "Pick days",
                    ).forEach { (d, label) ->
                        FilterChip(selected = draft.days == d, onClick = { draft = draft.copy(days = d) }, label = { Text(label) })
                    }
                }
                if (draft.days == DayFilter.SPECIFIC) {
                    FlowRow(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        DayOfWeek.entries.forEach { day ->
                            val on = day in draft.weekdays
                            FilterChip(
                                selected = on,
                                onClick = { draft = draft.copy(weekdays = if (on) draft.weekdays - day else draft.weekdays + day) },
                                label = { Text(day.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)) },
                            )
                        }
                    }
                }

                SectionHeader("Amount")
                Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = min,
                        onValueChange = { min = it.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(14) },
                        label = { Text("At least") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = max,
                        onValueChange = { max = it.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(14) },
                        label = { Text("At most") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f),
                    )
                }

                SectionHeader("Note")
                FlowRow(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(null to "Any", true to "With a note", false to "Without a note").forEach { (v, label) ->
                        FilterChip(selected = draft.hasNote == v, onClick = { draft = draft.copy(hasNote = v) }, label = { Text(label) })
                    }
                }

                SectionHeader("Added from")
                FlowRow(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TransactionSource.entries.forEach { s ->
                        val on = s in draft.sources
                        FilterChip(
                            selected = on,
                            onClick = { draft = draft.copy(sources = if (on) draft.sources - s else draft.sources + s) },
                            label = { Text(ExpenseCsv.sourceLabel(s)) },
                        )
                    }
                }

                SectionHeader("Categories")
                CategoryChecklist(groups, draft.categoryIds) { draft = draft.copy(categoryIds = it) }
            }
            Row(
                Modifier.fillMaxWidth().padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedButton(onClick = {
                    draft = ExpenseFilter.NONE
                    min = ""
                    max = ""
                }, modifier = Modifier.weight(1f)) { Text("Reset") }
                Button(onClick = {
                    var lo = parseAmount(min)
                    var hi = parseAmount(max)
                    if (lo != null && hi != null && lo > hi) lo = hi.also { hi = lo }
                    onApply(draft.copy(minAmountMinor = lo, maxAmountMinor = hi))
                }, modifier = Modifier.weight(1f)) { Text("Show results") }
            }
        }
    }
}

/** Groups with their categories; ticking a group covers its categories. */
@Composable
private fun CategoryChecklist(groups: ImmutableList<PickerGroup>, selected: Set<CategoryId>, onChange: (Set<CategoryId>) -> Unit) {
    groups.forEach { g ->
        val groupId = CategoryId(g.group.id)
        val groupOn = groupId in selected
        CheckRow(g.group.name, g.group.iconKey, g.group.colorKey, checked = groupOn, enabled = true, indent = false) {
            onChange(if (groupOn) selected - groupId else selected + groupId - g.children.map { c -> CategoryId(c.id) }.toSet())
        }
        g.children.forEach { c ->
            val id = CategoryId(c.id)
            CheckRow(c.name, c.iconKey, c.colorKey, checked = groupOn || id in selected, enabled = !groupOn, indent = true) {
                onChange(if (id in selected) selected - id else selected + id)
            }
        }
    }
}

@Composable
private fun CheckRow(name: String, icon: String, color: String, checked: Boolean, enabled: Boolean, indent: Boolean, onToggle: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .toggleable(value = checked, enabled = enabled, role = Role.Checkbox) { onToggle() }
            .padding(start = if (indent) 40.dp else 16.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Checkbox(checked = checked, onCheckedChange = null, enabled = enabled)
        CategoryBadge(icon, color, size = 28.dp)
        Text(name, style = if (indent) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CustomRangeDialog(onPick: (LocalDate, LocalDate) -> Unit, onDismiss: () -> Unit) {
    val state = rememberDateRangePickerState()
    fun day(ms: Long?) = ms?.let { Instant.ofEpochMilli(it).atOffset(ZoneOffset.UTC).toLocalDate() }
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            val start = day(state.selectedStartDateMillis)
            val end = day(state.selectedEndDateMillis) ?: start
            TextButton(onClick = { if (start != null && end != null) onPick(start, end) }, enabled = start != null) { Text("Show") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    ) {
        DateRangePicker(state = state, modifier = Modifier.weight(1f), showModeToggle = true)
    }
}

@Composable
internal fun MoreRangesDialog(onPick: (RangePreset) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Range") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                RangePreset.entries.forEach { p ->
                    TextButton(onClick = { onPick(p) }, modifier = Modifier.fillMaxWidth()) {
                        Text(ExploreLabels.presetName(p), modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}

@Composable
internal fun SaveViewDialog(onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Save this view") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Keeps the range, view and filters. It's pinned at the top of Explore.", style = MaterialTheme.typography.bodyMedium)
                OutlinedTextField(value = name, onValueChange = { name = it.take(40) }, label = { Text("Name") }, singleLine = true)
            }
        },
        confirmButton = { TextButton(onClick = { onSave(name) }, enabled = name.isNotBlank()) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
internal fun SavedViewsDialog(views: ImmutableList<SavedViewChip>, actions: ExploreActions, onApplied: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Saved views") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                views.forEach { v ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = {
                            actions.onApplyView(v.id)
                            onApplied()
                        }, modifier = Modifier.weight(1f)) { Text(v.name, modifier = Modifier.fillMaxWidth()) }
                        IconButton(onClick = { actions.onTogglePin(v.id) }) {
                            SpendlyIcon(
                                "push_pin",
                                contentDescription = if (v.pinned) "Unpin ${v.name}" else "Pin ${v.name}",
                                filled = v.pinned,
                                tint = if (v.pinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(onClick = { actions.onDeleteView(v.id) }) { SpendlyIcon("delete", contentDescription = "Delete ${v.name}") }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}
