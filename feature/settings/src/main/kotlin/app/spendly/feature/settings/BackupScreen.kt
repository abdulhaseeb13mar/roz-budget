package app.spendly.feature.settings

import android.Manifest
import android.content.ClipData
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.spendly.core.designsystem.icon.SpendlyIcon
import app.spendly.core.domain.backup.cloud.BackupFrequency
import app.spendly.core.domain.backup.cloud.CloudBackupFile
import app.spendly.core.ui.SectionHeader

@Composable
fun BackupRoute(onBack: () -> Unit, onImport: (uri: String?) -> Unit, onUndoReplace: () -> Unit, viewModel: BackupViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val restore by viewModel.restoreList.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { /* Settings shows status either way */ }
    LifecycleResumeEffect(Unit) {
        viewModel.refreshSafetyCopy() // an Undo elsewhere may have used it
        onPauseOrDispose { }
    }
    LaunchedEffect(viewModel) {
        viewModel.eventFlow.collect { event ->
            when (event) {
                is BackupEvent.Share -> {
                    val request = event.request
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = "application/octet-stream"
                        putExtra(Intent.EXTRA_STREAM, request.uri.toUri())
                        putExtra(Intent.EXTRA_SUBJECT, request.fileName)
                        putExtra(Intent.EXTRA_TEXT, "Spendly backup · ${request.description}")
                        clipData = ClipData.newRawUri(request.fileName, request.uri.toUri())
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(Intent.createChooser(send, "Save or send backup"))
                }

                is BackupEvent.OpenImport -> onImport(event.uri)

                BackupEvent.OpenUndo -> onUndoReplace()

                BackupEvent.AskNotifications -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                ) {
                    askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
        }
    }
    BackupScreen(
        state = state,
        restore = restore,
        actions = BackupActions(
            onBack = onBack,
            onConnect = viewModel::connect,
            onDisconnect = viewModel::disconnect,
            onFrequency = viewModel::setFrequency,
            onBackUpNow = viewModel::backUpNow,
            onOpenRestore = viewModel::openRestoreList,
            onCloseRestore = viewModel::closeRestoreList,
            onRestoreFrom = viewModel::restoreFrom,
            onExport = viewModel::exportFile,
            onImport = viewModel::importFile,
            onUndoReplace = viewModel::undoReplace,
            onOpenGoogleAccount = {
                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, GOOGLE_CONNECTIONS.toUri())) }
            },
        ),
    )
}

/** Where people remove an app's access to their Google account. */
private const val GOOGLE_CONNECTIONS = "https://myaccount.google.com/connections"

class BackupActions(
    val onBack: () -> Unit = {},
    val onConnect: () -> Unit = {},
    val onDisconnect: () -> Unit = {},
    val onFrequency: (BackupFrequency) -> Unit = {},
    val onBackUpNow: () -> Unit = {},
    val onOpenRestore: () -> Unit = {},
    val onCloseRestore: () -> Unit = {},
    val onRestoreFrom: (CloudBackupFile) -> Unit = {},
    val onExport: () -> Unit = {},
    val onImport: () -> Unit = {},
    val onUndoReplace: () -> Unit = {},
    val onOpenGoogleAccount: () -> Unit = {},
)

private enum class BackupDialog { FREQUENCY, DISCONNECT }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackupScreen(state: BackupUiState, actions: BackupActions, modifier: Modifier = Modifier, restore: RestoreList? = null) {
    var dialog by rememberSaveable { mutableStateOf<BackupDialog?>(null) }
    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Backup & restore") },
                navigationIcon = { IconButton(onClick = actions.onBack) { SpendlyIcon("arrow_back", contentDescription = "Back") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding)) {
            item { SectionHeader("Google Drive") }
            item { StatusCard(state, actions) }
            if (state.connected) {
                item { Item("schedule", "Automatic backups", state.frequency.label) { dialog = BackupDialog.FREQUENCY } }
                item {
                    Item(
                        "download",
                        "Restore from Google Drive",
                        if (state.busy == BackupBusy.DOWNLOADING) "Downloading…" else "Choose a backup, then merge it or put it in place of your data",
                        onClick = actions.onOpenRestore,
                    )
                }
                item { Item("cloud_off", "Disconnect", "Stop Drive backups on this phone") { dialog = BackupDialog.DISCONNECT } }
            }

            item { SectionHeader("Backup files") }
            item {
                Item(
                    "share",
                    "Export backup file",
                    if (state.busy == BackupBusy.EXPORTING) "Preparing…" else "Save or send a copy of all your data",
                    onClick = actions.onExport,
                )
            }
            item {
                Item(
                    "upload_file",
                    "Import a backup file",
                    "Merge a Spendly backup with your data, or put it in place of your data",
                    onClick = actions.onImport,
                )
            }
            state.safetyCopy?.let { copy ->
                item { Item("undo", "Put back your data from before the last Replace", copy, onClick = actions.onUndoReplace) }
            }

            if (state.connected && state.history.isNotEmpty()) {
                item { SectionHeader("Recent backups") }
                items(state.history) { row ->
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            row.time,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(0.42f),
                        )
                        Text(
                            row.text,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (row.failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(0.58f),
                        )
                    }
                }
            }
            item {
                Text(
                    "Drive keeps every backup from the last week, then one a week for 3 months, one a month for 2 years, and one a year after that." +
                        " Spendly sees only the files it creates in your Drive.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp),
                )
            }
        }
    }

    when (dialog) {
        BackupDialog.FREQUENCY -> ChoiceDialog("Back up automatically", BackupFrequency.entries, state.frequency, { it.label }, actions.onFrequency) {
            dialog =
                null
        }

        BackupDialog.DISCONNECT -> AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text("Turn off Drive backups?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Backups stop on this phone. Backups already in your Drive stay there, and you can connect again any time.")
                    Text(
                        "To remove Spendly's access from your Google account too, open your Google Account › Security › Your connections to third-party apps.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TextButton(onClick = actions.onOpenGoogleAccount, modifier = Modifier.padding(start = 0.dp)) { Text("Open Google Account") }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    actions.onDisconnect()
                    dialog = null
                }) { Text("Turn off") }
            },
            dismissButton = { TextButton(onClick = { dialog = null }) { Text("Cancel") } },
        )

        null -> Unit
    }

    restore?.let { RestoreDialog(it, actions) }
}

@Composable
private fun StatusCard(state: BackupUiState, actions: BackupActions) {
    val icon = when {
        !state.connected -> "cloud_off"
        state.problem -> "error"
        else -> "cloud_done"
    }
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SpendlyIcon(
                    icon,
                    contentDescription = null,
                    tint = if (state.problem) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(state.headline, style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
            }
            state.detail?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (state.problem) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            val (label, onClick) = when {
                !state.connected -> (if (state.busy == BackupBusy.CONNECTING) "Connecting…" else "Connect Google Drive") to actions.onConnect
                state.needsConsent -> (if (state.busy == BackupBusy.CONNECTING) "Connecting…" else "Reconnect") to actions.onConnect
                else -> (if (state.busy == BackupBusy.BACKING_UP) "Backing up…" else "Back up now") to actions.onBackUpNow
            }
            Button(onClick = onClick, enabled = state.busy == null, modifier = Modifier.padding(top = 4.dp)) { Text(label) }
        }
    }
}

@Composable
private fun RestoreDialog(restore: RestoreList, actions: BackupActions) {
    AlertDialog(
        onDismissRequest = actions.onCloseRestore,
        title = { Text("Restore from Google Drive") },
        text = {
            when (restore) {
                RestoreList.Loading -> Box(Modifier.fillMaxWidth().heightIn(min = 96.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(Modifier.size(32.dp))
                }

                is RestoreList.Failed -> Text(restore.message, color = MaterialTheme.colorScheme.error)

                is RestoreList.Loaded -> if (restore.rows.isEmpty()) {
                    Text("No Spendly backups in your Drive yet.")
                } else {
                    Column {
                        Text(
                            "Next you'll see what the backup holds, and choose to merge it or put it in place of your data.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 8.dp),
                        )
                        LazyColumn(Modifier.heightIn(max = 360.dp)) {
                            items(restore.rows, key = { it.file.id }) { row ->
                                Column(
                                    Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable { actions.onRestoreFrom(row.file) }.padding(vertical = 8.dp),
                                    verticalArrangement = Arrangement.Center,
                                ) {
                                    Text(row.title, style = MaterialTheme.typography.bodyLarge)
                                    if (row.detail.isNotEmpty()) {
                                        Text(row.detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (restore is RestoreList.Failed) TextButton(onClick = actions.onOpenRestore) { Text("Try again") }
        },
        dismissButton = { TextButton(onClick = actions.onCloseRestore) { Text("Cancel") } },
    )
}
