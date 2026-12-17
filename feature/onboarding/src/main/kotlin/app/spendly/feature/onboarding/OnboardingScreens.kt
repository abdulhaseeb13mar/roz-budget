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

private fun Int.grouped(): String = "%,d".format(java.util.Locale.ENGLISH, this)

/** Mime types a Wallet CSV may arrive with, depending on where it was saved. */
private val CSV_TYPES = arrayOf(
    "text/csv",
    "text/comma-separated-values",
    "text/plain",
    "text/*",
    "application/csv",
    "application/vnd.ms-excel",
    "application/octet-stream",
)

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
            ) { Text("Import from Wallet", fontWeight = FontWeight.Bold) }
        } else {
            // Restoring is the main path here; importing stays available but secondary.
            OutlinedButton(onClick = onImport, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                Text("Import from Wallet")
            }
        }
        OutlinedButton(onClick = onStartFresh, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
            Text("Start fresh")
        }
        Text(
            "You can import from Wallet later in Settings.",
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
        onPick = { picker.launch(CSV_TYPES) },
        onImport = viewModel::onImport,
        onUndo = viewModel::onUndo,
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
    onUndo: () -> Unit,
    onRetry: () -> Unit,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Import from Wallet") },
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
                    Text("In the Wallet app: Settings › Export › CSV. Then pick the exported file here.", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        "Nothing is written until you confirm. Importing the same or a newer export again only adds what's new.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    PrimaryButton("Choose file", onClick = onPick)
                }

                ImportUiState.Reading, ImportUiState.Importing -> Busy(if (state is ImportUiState.Reading) "Reading file…" else "Importing…")

                is ImportUiState.Preview -> Preview(state.model, onImport, onPick)

                is ImportUiState.Done -> Done(state, onUndo, onFinished)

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
    Fact("Times read as", m.timeZone)
    Fact("Records", "${m.rows.grouped()} · ${m.dateRange}")
    Fact("Expenses", "${m.expenses.grouped()} · ${m.expenseTotal}")
    if (m.hiddenIncome > 0) Fact("Income records", "${m.hiddenIncome} (stored, hidden: Spendly tracks expenses)")
    Fact("Categories", "${m.groups.size} groups, ${m.categoryCount} categories")
    if (m.alreadyPresent > 0) Fact("Already in Spendly", "${m.alreadyPresent.grouped()} (skipped) · ${m.newRows.grouped()} new")
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceContainer).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        m.groups.forEach { g ->
            Text(g.name, style = MaterialTheme.typography.titleSmall)
            Text(g.children, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    if (m.warningCount > 0) {
        Text(
            if (m.warningCount ==
                1
            ) {
                "1 row will be skipped"
            } else {
                "${m.warningCount.grouped()} rows will be skipped"
            },
            style = MaterialTheme.typography.titleSmall,
            color = SpendlyTheme.colors.warning,
        )
        m.warnings.forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
    }
    PrimaryButton(if (m.newRows > 0) "Import ${m.newRows.grouped()} records" else "Nothing new to import", enabled = m.newRows > 0, onClick = onImport)
    TextButton(onClick = onPick, modifier = Modifier.fillMaxWidth()) { Text("Choose a different file") }
}

@Composable
private fun Done(state: ImportUiState.Done, onUndo: () -> Unit, onFinished: () -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    val o = state.outcome
    if (state.undone) {
        Text("Import undone. Nothing from that file remains.", style = MaterialTheme.typography.titleMedium)
    } else {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SpendlyIcon(
                if (o.fullyVerified) "check_circle" else "warning",
                contentDescription = null,
                tint = if (o.fullyVerified) SpendlyTheme.colors.success else SpendlyTheme.colors.warning,
            )
            Text(
                if (o.fullyVerified) "  All ${o.total.grouped()} records verified" else "  ${o.verified.grouped()} of ${o.total.grouped()} records verified",
                style = MaterialTheme.typography.titleMedium,
            )
        }
        Fact("Added", "${o.inserted.grouped()} records, ${o.categoriesCreated} categories")
        if (o.alreadyPresent > 0) Fact("Already present", o.alreadyPresent.grouped())
        o.problems.take(10).forEach { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
    }
    PrimaryButton("Open Spendly", onClick = onFinished)
    if (!state.undone && o.inserted > 0) {
        TextButton(onClick = onUndo, modifier = Modifier.fillMaxWidth()) { Text("Undo this import") }
    }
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
