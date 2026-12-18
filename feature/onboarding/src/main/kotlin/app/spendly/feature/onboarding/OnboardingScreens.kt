package app.spendly.feature.onboarding

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.spendly.core.designsystem.icon.SpendlyIcon
import app.spendly.core.designsystem.theme.SpendlyTheme
import app.spendly.core.domain.backup.BackupImportOutcome
import app.spendly.core.domain.backup.ImportMode

private fun Int.grouped(): String = "%,d".format(java.util.Locale.ENGLISH, this)

private const val IMPORT_EXISTING = "Import existing Spendly data"

/** Backups have their own extension, which pickers don't know: let any file be chosen and check its content. */
private val BACKUP_TYPES = arrayOf("*/*")

@Composable
fun WelcomeRoute(onImport: () -> Unit, onStarted: () -> Unit, viewModel: WelcomeViewModel = hiltViewModel()) {
    val offer by viewModel.deviceBackup.collectAsStateWithLifecycle()
    WelcomeScreen(
        offer = offer,
        onImport = onImport,
        onStartFresh = { viewModel.startFresh(onStarted) },
        onRestore = { viewModel.restore(onStarted) },
    )
}

@Composable
fun WelcomeScreen(
    onImport: () -> Unit,
    onStartFresh: () -> Unit,
    modifier: Modifier = Modifier,
    offer: DeviceBackupOffer = DeviceBackupOffer.None,
    onRestore: () -> Unit = {},
) {
    Column(
        modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).systemBarsPadding().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Spacer(Modifier.weight(1f))
        Box(
            Modifier.size(72.dp).clip(RoundedCornerShape(20.dp)).background(SpendlyTheme.colors.brand),
            contentAlignment = Alignment.Center,
        ) {
            SpendlyIcon("account_balance_wallet", contentDescription = null, tint = SpendlyTheme.colors.onBrand, modifier = Modifier.size(40.dp))
        }
        Text("Welcome to Spendly", style = MaterialTheme.typography.headlineMedium)
        Text(
            "Fast expense capture and clear answers about where your money goes. Everything stays on this phone.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.weight(1f))
        when (offer) {
            DeviceBackupOffer.None -> Unit
            is DeviceBackupOffer.Available, is DeviceBackupOffer.Failed, DeviceBackupOffer.Restoring -> RestoreCard(offer, onRestore)
        }
        if (offer == DeviceBackupOffer.None) {
            Button(
                onClick = onImport,
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                colors = ButtonDefaults.buttonColors(containerColor = SpendlyTheme.colors.brand, contentColor = SpendlyTheme.colors.onBrand),
            ) { Text(IMPORT_EXISTING, fontWeight = FontWeight.Bold) }
        } else {
            // Restoring is the main path here; importing stays available but secondary.
            OutlinedButton(onClick = onImport, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                Text(IMPORT_EXISTING)
            }
        }
        OutlinedButton(onClick = onStartFresh, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
            Text("Start fresh")
        }
        Text(
            "You can import Spendly data later in Settings.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun RestoreCard(offer: DeviceBackupOffer, onRestore: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.secondaryContainer).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SpendlyIcon("cloud_done", contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text("  Welcome back", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSecondaryContainer)
        }
        when (offer) {
            is DeviceBackupOffer.Available -> Text(
                "Android kept a copy of your Spendly data. ${offer.description}.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
            )

            is DeviceBackupOffer.Failed -> Text(offer.message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)

            else -> Unit
        }
        if (offer == DeviceBackupOffer.Restoring) {
            Busy("Restoring…")
        } else if (offer is DeviceBackupOffer.Available) {
            PrimaryButton("Restore my data", onClick = onRestore)
        }
    }
}

@Composable
fun ImportRoute(onBack: () -> Unit, onFinished: () -> Unit, viewModel: ImportViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.onFilePicked(uri.toString())
    }
    ImportScreen(
        state = state,
        onBack = onBack,
        onPick = { picker.launch(BACKUP_TYPES) },
        onImport = viewModel::onImport,
        onRetry = viewModel::reset,
        onFinished = onFinished,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImportScreen(
    state: ImportUiState,
    onBack: () -> Unit,
    onPick: () -> Unit,
    onImport: () -> Unit,
    onRetry: () -> Unit,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Import Spendly data") },
                navigationIcon = {
                    if (state !is ImportUiState.Importing) {
                        IconButton(onClick = onBack) { SpendlyIcon("arrow_back", contentDescription = "Back") }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when (state) {
                ImportUiState.Idle -> {
                    Text("Choose a Spendly backup file (.spendly), made with Export backup file in Settings.", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        "Nothing changes until you confirm. Your data is kept: the file adds what's new, the newer edit of a record wins, and importing the same file again changes nothing.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    PrimaryButton("Choose file", onClick = onPick)
                }

                ImportUiState.Reading, ImportUiState.Importing -> Busy(if (state is ImportUiState.Reading) "Reading file…" else "Importing…")

                is ImportUiState.Preview -> Preview(state.model, onImport, onPick)

                is ImportUiState.Done -> Done(state.outcome, onFinished)

                is ImportUiState.Failed -> {
                    Text(state.message, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.error)
                    PrimaryButton("Choose another file") {
                        onRetry()
                        onPick()
                    }
                }
            }
        }
    }
}

@Composable
private fun Busy(label: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 32.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        CircularProgressIndicator(Modifier.size(28.dp))
        Text("  $label", style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun Preview(m: PreviewModel, onImport: () -> Unit, onPick: () -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    Fact("File", m.fileName)
    Fact("Backup made", m.madeOn)
    Fact("Records", "${m.records.grouped()} · ${m.dateRange}")
    Fact("Expenses", "${m.expenses.grouped()} · ${m.expenseTotal}")
    if (m.hiddenIncome > 0) Fact("Income records", "${m.hiddenIncome.grouped()} (kept, hidden: Spendly tracks expenses)")
    Fact("Categories", "${m.groups.size} groups, ${m.categoryCount} categories")
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceContainer).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        m.groups.forEach { g ->
            Text(g.name, style = MaterialTheme.typography.titleSmall)
            Text(g.children, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    if (m.merging) {
        Fact("Merging with your data", mergeSummary(m))
    }
    PrimaryButton(
        when {
            !m.merging -> "Import ${m.records.grouped()} records"
            m.changes > 0 -> "Import ${m.changes.grouped()} ${if (m.changes == 1) "change" else "changes"}"
            else -> "Already up to date"
        },
        enabled = !m.merging || m.changes > 0,
        onClick = onImport,
    )
    TextButton(onClick = onPick, modifier = Modifier.fillMaxWidth()) { Text("Choose a different file") }
}

private fun mergeSummary(m: PreviewModel): String = buildList {
    add("${m.newRecords.grouped()} new")
    if (m.updatedRecords > 0) add("${m.updatedRecords.grouped()} updated by newer edits")
    add("${m.unchangedRecords.grouped()} already here")
    if (m.newCategories > 0) add("${m.newCategories} new ${if (m.newCategories == 1) "category" else "categories"}")
}.joinToString(" · ")

@Composable
private fun Done(o: BackupImportOutcome, onFinished: () -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        SpendlyIcon(
            if (o.fullyVerified) "check_circle" else "warning",
            contentDescription = null,
            tint = if (o.fullyVerified) SpendlyTheme.colors.success else SpendlyTheme.colors.warning,
        )
        Text(
            if (o.fullyVerified) "  All ${o.records.grouped()} records verified" else "  ${o.verified.grouped()} of ${o.records.grouped()} records verified",
            style = MaterialTheme.typography.titleMedium,
        )
    }
    if (o.mode == ImportMode.RESTORE) {
        Fact("Imported", "${o.inserted.grouped()} records, ${o.categoriesAdded} categories")
    } else {
        Fact("Added", "${o.inserted.grouped()} records${if (o.categoriesAdded > 0) ", ${o.categoriesAdded} categories" else ""}")
        if (o.updated > 0) Fact("Updated by newer edits", o.updated.grouped())
        Fact("Already here", o.unchanged.grouped())
    }
    if (!o.summariesVerified) {
        Text(
            "Some totals didn't match and were rebuilt. If anything looks wrong, run Data health check in Settings.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
        )
    }
    PrimaryButton("Open Spendly", onClick = onFinished)
}

@Composable
private fun Fact(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun PrimaryButton(label: String, enabled: Boolean = true, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.padding(top = 4.dp).fillMaxWidth().heightIn(min = 56.dp),
        colors = ButtonDefaults.buttonColors(containerColor = SpendlyTheme.colors.brand, contentColor = SpendlyTheme.colors.onBrand),
    ) { Text(label, fontWeight = FontWeight.Bold) }
}
