package app.rozbudget.feature.onboarding

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.rozbudget.core.designsystem.icon.RozBudgetIcon
import app.rozbudget.core.designsystem.theme.RozBudgetTheme
import app.rozbudget.core.domain.backup.BackupImportOutcome
import app.rozbudget.core.domain.backup.ImportMode
import app.rozbudget.core.model.MoneyFormat
import app.rozbudget.core.ui.CurrencyPickerSheet
import app.rozbudget.core.ui.currencyLabel

private fun Int.grouped(): String = "%,d".format(java.util.Locale.ENGLISH, this)

private const val IMPORT_EXISTING = "Import existing Roz Budget data"

/** Backups have their own extension, which pickers don't know: let any file be chosen and check its content. */
private val BACKUP_TYPES = arrayOf("*/*")

@Composable
fun WelcomeRoute(onImport: () -> Unit, onStarted: () -> Unit, onDriveRestore: () -> Unit = {}, viewModel: WelcomeViewModel = hiltViewModel()) {
    val offer by viewModel.deviceBackup.collectAsStateWithLifecycle()
    val money by viewModel.money.collectAsStateWithLifecycle()
    var picking by rememberSaveable { mutableStateOf(false) }
    WelcomeScreen(
        offer = offer,
        money = money,
        onImport = onImport,
        onDriveRestore = onDriveRestore,
        onStartFresh = { viewModel.startFresh(onStarted) },
        onRestore = { viewModel.restore(onStarted) },
        onChangeCurrency = { picking = true },
    )
    if (picking) CurrencyPickerSheet(current = money?.currencyCode, onPick = viewModel::setCurrency, onDismiss = { picking = false })
}

@Composable
fun WelcomeScreen(
    onImport: () -> Unit,
    onStartFresh: () -> Unit,
    modifier: Modifier = Modifier,
    offer: DeviceBackupOffer = DeviceBackupOffer.None,
    money: MoneyFormat? = null,
    onRestore: () -> Unit = {},
    onDriveRestore: () -> Unit = {},
    onChangeCurrency: () -> Unit = {},
) {
    Column(
        modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).systemBarsPadding().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Spacer(Modifier.weight(1f))
        Box(
            Modifier.size(72.dp).clip(RoundedCornerShape(20.dp)).background(RozBudgetTheme.colors.brand),
            contentAlignment = Alignment.Center,
        ) {
            RozBudgetIcon("account_balance_wallet", contentDescription = null, tint = RozBudgetTheme.colors.onBrand, modifier = Modifier.size(40.dp))
        }
        Text("Welcome to Roz Budget", style = MaterialTheme.typography.headlineMedium)
        Text(
            "Fast expense capture and clear answers about where your money goes. Everything stays on this phone.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (money != null && offer != DeviceBackupOffer.Restoring) CurrencyRow(money, onChangeCurrency)
        Spacer(Modifier.weight(1f))
        when (offer) {
            DeviceBackupOffer.None -> Unit
            is DeviceBackupOffer.Available, is DeviceBackupOffer.Failed, DeviceBackupOffer.Restoring -> RestoreCard(offer, onRestore)
        }
        if (offer == DeviceBackupOffer.None) {
            Button(
                onClick = onImport,
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                colors = ButtonDefaults.buttonColors(containerColor = RozBudgetTheme.colors.brand, contentColor = RozBudgetTheme.colors.onBrand),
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
        TextButton(onClick = onDriveRestore, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Text("Restore from Google Drive")
        }
        Text(
            "You can import Roz Budget data later in Settings.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center,
        )
    }
}

/** The currency a fresh start will use, from the phone's region (T79). A restored backup brings its own. */
@Composable
private fun CurrencyRow(money: MoneyFormat, onChange: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
            .clickable(onClickLabel = "Change currency", role = Role.Button, onClick = onChange)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .heightIn(min = 56.dp)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        RozBudgetIcon("payments", contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Column(Modifier.weight(1f)) {
            Text("Currency", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(currencyLabel(money.currencyCode, money.symbol, LocalLocale.current.platformLocale), style = MaterialTheme.typography.bodyLarge)
        }
        Text("Change", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun RestoreCard(offer: DeviceBackupOffer, onRestore: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.secondaryContainer).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            RozBudgetIcon("cloud_done", contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text("  Welcome back", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSecondaryContainer)
        }
        when (offer) {
            is DeviceBackupOffer.Available -> Text(
                "Android kept a copy of your Roz Budget data. ${offer.description}.",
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
fun ImportRoute(onBack: () -> Unit, onFinished: () -> Unit, uri: String? = null, undo: Boolean = false, viewModel: ImportViewModel = hiltViewModel()) {
    LaunchedEffect(viewModel) { viewModel.start(uri, undo) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.onFilePicked(uri.toString())
    }
    ImportScreen(
        state = state,
        onBack = onBack,
        onPick = { picker.launch(BACKUP_TYPES) },
        onReplaceChosen = viewModel::onReplaceChosen,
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
    onReplaceChosen: (Boolean) -> Unit,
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
                title = { Text("Import Roz Budget data") },
                navigationIcon = {
                    if (state !is ImportUiState.Importing) {
                        IconButton(onClick = onBack) { RozBudgetIcon("arrow_back", contentDescription = "Back") }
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
                    Text(
                        "Choose a Roz Budget backup file (.rozbudget), made with Export backup file in Settings › Backup & restore.",
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Text(
                        "Nothing changes until you confirm. By default your data is kept: the file adds what's new, the newer edit of a record wins, and importing the same file again changes nothing.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    PrimaryButton("Choose file", onClick = onPick)
                }

                ImportUiState.Reading, ImportUiState.Importing -> Busy(if (state is ImportUiState.Reading) "Reading file…" else "Importing…")

                is ImportUiState.Preview -> Preview(state.model, state.replace, onReplaceChosen, onImport, onPick)

                is ImportUiState.Done -> Done(state.outcome, state.undone, onUndo, onFinished)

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
private fun Preview(m: PreviewModel, replace: Boolean, onReplaceChosen: (Boolean) -> Unit, onImport: () -> Unit, onPick: () -> Unit) =
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        var confirming by rememberSaveable { mutableStateOf(false) }
        Fact("File", m.fileName)
        Fact("Backup made", m.madeOn)
        Fact("Records", "${m.records.grouped()} · ${m.dateRange}")
        Fact("Expenses", "${m.expenses.grouped()} · ${m.expenseTotal}")
        if (m.hiddenIncome > 0) Fact("Income records", "${m.hiddenIncome.grouped()} (kept, hidden: Roz Budget tracks expenses)")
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
            Text("You already have data", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
            Choice(
                title = "Merge (recommended)",
                body = mergeSummary(m),
                selected = !replace,
                onClick = { onReplaceChosen(false) },
            )
            Choice(
                title = "Replace",
                body = "Your ${m.currentExpenses.grouped()} ${plural(m.currentExpenses, "expense")} here make way for the file's " +
                    "${m.expenses.grouped()}. A copy of your current data is kept, so you can undo.",
                selected = replace,
                onClick = { onReplaceChosen(true) },
            )
        }
        PrimaryButton(
            when {
                !m.merging -> "Import ${m.records.grouped()} records"
                replace -> "Replace with this backup"
                m.changes > 0 -> "Import ${m.changes.grouped()} ${plural(m.changes, "change")}"
                else -> "Already up to date"
            },
            enabled = !m.merging || replace || m.changes > 0,
            onClick = { if (m.merging && replace) confirming = true else onImport() },
        )
        TextButton(onClick = onPick, modifier = Modifier.fillMaxWidth()) { Text("Choose a different file") }
        if (confirming) {
            AlertDialog(
                onDismissRequest = { confirming = false },
                title = { Text("Replace your data?") },
                text = {
                    Text(
                        "The ${m.currentExpenses.grouped()} ${plural(m.currentExpenses, "expense")} on this phone, your categories and settings are " +
                            "replaced by the backup's. A copy of them is kept: Undo on the next screen, or later in Settings › Backup & restore, puts them back.",
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        confirming = false
                        onImport()
                    }) { Text("Replace") }
                },
                dismissButton = { TextButton(onClick = { confirming = false }) { Text("Cancel") } },
            )
        }
    }

@Composable
private fun Choice(title: String, body: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainer)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        RadioButton(selected = selected, onClick = null, modifier = Modifier.padding(horizontal = 8.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private fun plural(n: Int, word: String) = if (n == 1) word else "${word}s"

private fun mergeSummary(m: PreviewModel): String = buildList {
    add("${m.newRecords.grouped()} new")
    if (m.updatedRecords > 0) add("${m.updatedRecords.grouped()} updated by newer edits")
    add("${m.unchangedRecords.grouped()} already here")
    if (m.newCategories > 0) add("${m.newCategories} new ${if (m.newCategories == 1) "category" else "categories"}")
}.joinToString(" · ")

@Composable
private fun Done(o: BackupImportOutcome, undone: Boolean, onUndo: () -> Unit, onFinished: () -> Unit) =
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            RozBudgetIcon(
                if (o.fullyVerified) "check_circle" else "warning",
                contentDescription = null,
                tint = if (o.fullyVerified) RozBudgetTheme.colors.success else RozBudgetTheme.colors.warning,
            )
            val records = o.records.grouped()
            Text(
                if (o.fullyVerified) "  All $records records verified" else "  ${o.verified.grouped()} of $records records verified",
                style = MaterialTheme.typography.titleMedium,
            )
        }
        OutcomeFacts(o, undone)
        if (!o.summariesVerified) {
            Text(
                "Some totals didn't match and were rebuilt. If anything looks wrong, run Data health check in Settings.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
        PrimaryButton("Open Roz Budget", onClick = onFinished)
        if (o.mode == ImportMode.REPLACE && !undone) {
            OutlinedButton(onClick = onUndo, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                Text("Undo: put my previous data back")
            }
        }
    }

/** What the import did, in a few facts. */
@Composable
private fun OutcomeFacts(o: BackupImportOutcome, undone: Boolean) {
    val records = "${o.inserted.grouped()} records"
    val categories = "${o.categoriesAdded} categories"
    if (undone) {
        Fact("Your earlier data is back", "$records, $categories, and your settings")
        return
    }
    when (o.mode) {
        ImportMode.RESTORE -> Fact("Imported", "$records, $categories")

        ImportMode.REPLACE -> {
            Fact("Replaced with", "$records, $categories")
            Text(
                "Your previous data is kept as a copy. Undo puts it back, now or later in Settings › Backup & restore.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        ImportMode.MERGE -> {
            Fact("Added", if (o.categoriesAdded > 0) "$records, $categories" else records)
            if (o.updated > 0) Fact("Updated by newer edits", o.updated.grouped())
            Fact("Already here", o.unchanged.grouped())
        }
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
        colors = ButtonDefaults.buttonColors(containerColor = RozBudgetTheme.colors.brand, contentColor = RozBudgetTheme.colors.onBrand),
    ) { Text(label, fontWeight = FontWeight.Bold) }
}
