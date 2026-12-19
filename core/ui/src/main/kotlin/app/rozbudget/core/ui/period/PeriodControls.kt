package app.rozbudget.core.ui.period

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.rozbudget.core.designsystem.icon.RozBudgetIcon
import app.rozbudget.core.domain.explore.RangeSpec
import app.rozbudget.core.domain.time.RangePreset
import app.rozbudget.core.model.DateRange
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

private val quickPresets = listOf(RangePreset.THIS_MONTH, RangePreset.LAST_MONTH, RangePreset.THIS_YEAR, RangePreset.LAST_YEAR, RangePreset.LAST_30_DAYS)

/** The range title between previous and next buttons, with room for actions on the right. */
@Composable
fun PeriodHeader(
    title: String,
    subtitle: String?,
    canStep: Boolean,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
    trailing: @Composable () -> Unit = {},
) {
    Row(modifier.fillMaxWidth().padding(start = 4.dp, end = 12.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onPrevious, enabled = canStep) { RozBudgetIcon("chevron_left", contentDescription = "Previous period") }
        Column(Modifier.weight(1f).semantics(mergeDescendants = true) { heading() }, horizontalAlignment = Alignment.CenterHorizontally) {
            Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            subtitle?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1) }
        }
        IconButton(onClick = onNext, enabled = canStep) { RozBudgetIcon("chevron_right", contentDescription = "Next period") }
        trailing()
    }
}

private enum class RangeDialog { CUSTOM, MORE }

/** Quick ranges, All time, a custom range and the full list; picking one calls [onChange]. */
@Composable
fun PeriodChips(spec: RangeSpec, onChange: (RangeSpec) -> Unit, modifier: Modifier = Modifier) {
    var dialog by rememberSaveable { mutableStateOf<RangeDialog?>(null) }
    LazyRow(
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(quickPresets, key = { it.name }) { p ->
            FilterChip(selected = spec == RangeSpec.Preset(p), onClick = { onChange(RangeSpec.Preset(p)) }, label = { Text(PeriodLabels.presetName(p)) })
        }
        item(key = "all") { FilterChip(selected = spec == RangeSpec.AllTime, onClick = { onChange(RangeSpec.AllTime) }, label = { Text("All time") }) }
        item(key = "custom") { FilterChip(selected = spec is RangeSpec.Custom, onClick = { dialog = RangeDialog.CUSTOM }, label = { Text("Custom…") }) }
        item(key = "more") { FilterChip(selected = false, onClick = { dialog = RangeDialog.MORE }, label = { Text("More…") }) }
    }
    when (dialog) {
        RangeDialog.CUSTOM -> DateRangeDialog(
            onPick = { a, b ->
                onChange(RangeSpec.Custom(DateRange(minOf(a, b), maxOf(a, b))))
                dialog = null
            },
            onDismiss = { dialog = null },
        )

        RangeDialog.MORE -> MoreRangesDialog(onPick = {
            onChange(RangeSpec.Preset(it))
            dialog = null
        }) { dialog = null }

        null -> Unit
    }
}

/** Picks a start and end date (the end may be left out for a single day). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateRangeDialog(onPick: (LocalDate, LocalDate) -> Unit, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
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
        DateRangePicker(state = state, modifier = modifier.weight(1f), showModeToggle = true)
    }
}

@Composable
private fun MoreRangesDialog(onPick: (RangePreset) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Range") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                RangePreset.entries.forEach { p ->
                    TextButton(onClick = { onPick(p) }, modifier = Modifier.fillMaxWidth()) {
                        Text(PeriodLabels.presetName(p), modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}
