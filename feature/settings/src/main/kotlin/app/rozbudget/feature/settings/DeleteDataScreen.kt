package app.rozbudget.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.rozbudget.core.designsystem.icon.RozBudgetIcon

@Composable
fun DeleteDataRoute(onBack: () -> Unit, viewModel: DeleteDataViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LaunchedEffect(viewModel) {
        viewModel.shareRequests.collect { context.shareFile(it.uri, it.fileName, "application/octet-stream", "Roz Budget backup · ${it.description}") }
    }
    DeleteDataScreen(
        state = state,
        onBack = onBack,
        onBackUpToDrive = viewModel::backUpToDrive,
        onSaveFile = viewModel::saveFile,
        onDelete = viewModel::deleteEverything,
    )
}

private enum class Confirm { WITH_BACKUP, WITHOUT_BACKUP }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeleteDataScreen(
    state: DeleteDataUiState,
    onBack: () -> Unit,
    onBackUpToDrive: () -> Unit,
    onSaveFile: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var confirm by rememberSaveable { mutableStateOf<Confirm?>(null) }
    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Delete all data") },
                navigationIcon = { IconButton(onClick = onBack) { RozBudgetIcon("arrow_back", contentDescription = "Back") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                "Every expense, category, saved view and setting is removed from this phone, and Google Drive backups stop. " +
                    "Roz Budget then closes, and opens next time as if just installed.",
                style = MaterialTheme.typography.bodyLarge,
            )
            Text(
                "Backups already in Google Drive and backup files you saved stay where they are.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Step(number = 1, title = "Keep a backup") {
                if (state.driveConnected) {
                    Button(onClick = onBackUpToDrive, enabled = state.busy == null, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                        Text(if (state.busy == DeleteBusy.BACKING_UP) "Backing up…" else "Back up to Google Drive")
                    }
                }
                OutlinedButton(onClick = onSaveFile, enabled = state.busy == null, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text(if (state.busy == DeleteBusy.EXPORTING) "Preparing…" else "Save a backup file")
                }
                val note = state.error ?: state.backedUp
                note?.let {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        RozBudgetIcon(
                            if (state.error != null) "error" else "check_circle",
                            contentDescription = null,
                            tint = if (state.error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            it,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (state.error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        )
                    }
                }
            }
            Step(number = 2, title = "Delete") {
                Button(
                    onClick = { confirm = Confirm.WITH_BACKUP },
                    enabled = state.backedUp != null && state.busy == null,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) { Text(if (state.busy == DeleteBusy.DELETING) "Deleting…" else "Delete all data") }
                if (state.backedUp == null) {
                    Text(
                        "Available once a backup is made.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TextButton(onClick = { confirm = Confirm.WITHOUT_BACKUP }, enabled = state.busy == null) {
                        Text("Delete without a backup", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }

    confirm?.let { which ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text(if (which == Confirm.WITHOUT_BACKUP) "Delete without a backup?" else "Delete all data now?") },
            text = {
                Text(
                    if (which == Confirm.WITHOUT_BACKUP) {
                        "Nothing on this phone can bring your data back afterwards. Roz Budget closes when it's done."
                    } else {
                        "Roz Budget closes when it's done. To get your data back later, import your backup."
                    },
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirm = null
                    onDelete()
                }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun Step(number: Int, title: String, content: @Composable () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("$number. $title", style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}
