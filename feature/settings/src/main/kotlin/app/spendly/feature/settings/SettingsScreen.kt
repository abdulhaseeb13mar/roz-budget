package app.spendly.feature.settings

import android.content.ClipData
import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.spendly.core.designsystem.icon.SpendlyIcon
import app.spendly.core.domain.AppInfo
import app.spendly.core.domain.money.MoneyFormatter
import app.spendly.core.model.DigitGrouping
import app.spendly.core.model.KeypadLayout
import app.spendly.core.model.StartScreen
import app.spendly.core.model.ThemeMode
import app.spendly.core.model.UserSettings
import app.spendly.core.ui.SectionHeader
import java.time.DayOfWeek
import java.time.Month
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun SettingsRoute(
    onBack: () -> Unit,
    onImportData: () -> Unit,
    onCategories: () -> Unit,
    onRecentlyDeleted: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val checking by viewModel.healthCheckRunning.collectAsStateWithLifecycle()
    val exporting by viewModel.exportRunning.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LaunchedEffect(viewModel) {
        viewModel.shareRequests.collect { request ->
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
    }
    settings?.let {
        SettingsScreen(
            settings = it,
            appInfo = viewModel.appInfo,
            healthCheckRunning = checking,
            exportRunning = exporting,
            actions = SettingsActions(
                onBack = onBack,
                onTheme = viewModel::setTheme,
                onKeypad = viewModel::setKeypad,
                onSymbol = viewModel::setSymbol,
                onDecimals = viewModel::setDecimals,
                onGrouping = viewModel::setGrouping,
                onWeekStart = viewModel::setWeekStart,
                onWeekendDays = viewModel::setWeekendDays,
                onMonthStart = viewModel::setMonthStartDay,
                onYearStart = viewModel::setYearStartMonth,
                onImportData = onImportData,
                onCategories = onCategories,
                onRecentlyDeleted = onRecentlyDeleted,
                onOpenOn = viewModel::setOpenOn,
                onBackupExport = viewModel::exportBackup,
                onHealthCheck = viewModel::runHealthCheck,
            ),
        )
    }
}

class SettingsActions(
    val onBack: () -> Unit = {},
    val onTheme: (ThemeMode) -> Unit = {},
    val onKeypad: (KeypadLayout) -> Unit = {},
    val onSymbol: (String) -> Unit = {},
    val onDecimals: (Boolean) -> Unit = {},
    val onGrouping: (DigitGrouping) -> Unit = {},
    val onWeekStart: (DayOfWeek) -> Unit = {},
    val onWeekendDays: (Set<DayOfWeek>) -> Unit = {},
    val onMonthStart: (Int) -> Unit = {},
    val onYearStart: (Month) -> Unit = {},
    val onImportData: () -> Unit = {},
    val onCategories: () -> Unit = {},
    val onRecentlyDeleted: () -> Unit = {},
    val onOpenOn: (StartScreen) -> Unit = {},
    val onBackupExport: () -> Unit = {},
    val onHealthCheck: () -> Unit = {},
)

private enum class Dialog { THEME, OPEN_ON, KEYPAD, SYMBOL, GROUPING, WEEK_START, WEEKEND, MONTH_START, YEAR_START }

private fun DayOfWeek.label() = getDisplayName(TextStyle.FULL, Locale.ENGLISH)
private fun Month.label() = getDisplayName(TextStyle.FULL, Locale.ENGLISH)
private fun ThemeMode.label() = when (this) {
    ThemeMode.SYSTEM -> "System default"
    ThemeMode.LIGHT -> "Light"
    ThemeMode.DARK -> "Dark"
}
private fun StartScreen.label() = when (this) {
    StartScreen.HOME -> "Home"
    StartScreen.ADD_EXPENSE -> "Add expense"
}
private fun KeypadLayout.label() = when (this) {
    KeypadLayout.PHONE -> "Phone (1 2 3 on top)"
    KeypadLayout.CALCULATOR -> "Calculator (7 8 9 on top)"
}
private fun DigitGrouping.label() = when (this) {
    DigitGrouping.WESTERN -> "1,250,000"
    DigitGrouping.SOUTH_ASIAN -> "12,50,000"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settings: UserSettings,
    appInfo: AppInfo,
    healthCheckRunning: Boolean,
    actions: SettingsActions,
    modifier: Modifier = Modifier,
    exportRunning: Boolean = false,
) {
    var dialog by rememberSaveable { mutableStateOf<Dialog?>(null) }
    val config = settings.periodConfig
    val money = settings.moneyFormat
    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = { IconButton(onClick = actions.onBack) { SpendlyIcon("arrow_back", contentDescription = "Back") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding)) {
            item { SectionHeader("Appearance") }
            item { Item("dark_mode", "Theme", settings.themeMode.label()) { dialog = Dialog.THEME } }
            item { Item("home", "Open the app on", settings.openAppOn.label()) { dialog = Dialog.OPEN_ON } }
            item { Item("keyboard", "Keypad layout", settings.keypadLayout.label()) { dialog = Dialog.KEYPAD } }

            item { SectionHeader("Money") }
            item { Item("payments", "Currency symbol", money.symbol) { dialog = Dialog.SYMBOL } }
            item { Item("percent", "Digit grouping", money.grouping.label()) { dialog = Dialog.GROUPING } }
            item {
                SwitchItem(
                    "notes",
                    "Show paisa (decimals)",
                    MoneyFormatter.format(125_050, money.copy(showDecimals = true)),
                    money.showDecimals,
                    actions.onDecimals,
                )
            }

            item { SectionHeader("Calendar") }
            item { Item("calendar_today", "Week starts on", config.weekStart.label()) { dialog = Dialog.WEEK_START } }
            item {
                Item("today", "Weekend days", DayOfWeek.entries.filter { it in config.weekendDays }.joinToString { it.label().take(3) }.ifEmpty { "None" }) {
                    dialog = Dialog.WEEKEND
                }
            }
            item {
                Item(
                    "calendar_month",
                    "Month starts on day",
                    if (config.monthStartDay ==
                        1
                    ) {
                        "1 (calendar month)"
                    } else {
                        "${config.monthStartDay} (e.g. payday)"
                    },
                ) {
                    dialog = Dialog.MONTH_START
                }
            }
            item { Item("history", "Year starts in", config.yearStartMonth.label()) { dialog = Dialog.YEAR_START } }

            item { SectionHeader("Organize") }
            item { Item("category", "Categories", "Rename, reorder, archive and merge", onClick = actions.onCategories) }
            item { Item("restore_from_trash", "Recently deleted", "Bring back expenses you deleted", onClick = actions.onRecentlyDeleted) }

            item { SectionHeader("Data") }
            item {
                Item(
                    "upload_file",
                    "Import existing Spendly data",
                    "From a Spendly backup file. Merges with your data; safe to repeat.",
                    onClick = actions.onImportData,
                )
            }
            item {
                Item(
                    "share",
                    "Export backup file",
                    if (exportRunning) "Preparing…" else "Save or send a copy of all your data",
                    onClick = actions.onBackupExport,
                )
            }
            item {
                Item("health_and_safety", "Data health check", if (healthCheckRunning) "Checking…" else "Verify that all totals match your records") {
                    actions.onHealthCheck()
                }
            }

            item { SectionHeader("About") }
            item {
                Item(
                    "info",
                    "Spendly ${appInfo.versionName}",
                    if (appInfo.isDebug) "Development build · ${appInfo.applicationId}" else "Your data stays on this phone",
                    onClick = null,
                )
            }
        }
    }

    when (dialog) {
        Dialog.THEME -> ChoiceDialog("Theme", ThemeMode.entries, settings.themeMode, { it.label() }, actions.onTheme) { dialog = null }

        Dialog.OPEN_ON -> ChoiceDialog("Open the app on", StartScreen.entries, settings.openAppOn, { it.label() }, actions.onOpenOn) { dialog = null }

        Dialog.KEYPAD -> ChoiceDialog("Keypad layout", KeypadLayout.entries, settings.keypadLayout, { it.label() }, actions.onKeypad) { dialog = null }

        Dialog.GROUPING -> ChoiceDialog("Digit grouping", DigitGrouping.entries, money.grouping, { it.label() }, actions.onGrouping) { dialog = null }

        Dialog.WEEK_START -> ChoiceDialog("Week starts on", DayOfWeek.entries, config.weekStart, { it.label() }, actions.onWeekStart) { dialog = null }

        Dialog.YEAR_START -> ChoiceDialog("Year starts in", Month.entries, config.yearStartMonth, { it.label() }, actions.onYearStart) { dialog = null }

        Dialog.WEEKEND -> WeekendDialog(config.weekendDays, actions.onWeekendDays) { dialog = null }

        Dialog.SYMBOL -> TextDialog("Currency symbol", money.symbol, numeric = false, actions.onSymbol) { dialog = null }

        Dialog.MONTH_START -> TextDialog("Month starts on day (1–31)", config.monthStartDay.toString(), numeric = true, { v ->
            v.toIntOrNull()?.let(actions.onMonthStart)
        }) { dialog = null }

        null -> Unit
    }
}

@Composable
private fun Item(icon: String, title: String, summary: String?, onClick: (() -> Unit)?) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp)
            .let { if (onClick != null) it.clickable(onClick = onClick) else it }
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        SpendlyIcon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            summary?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}

@Composable
private fun SwitchItem(icon: String, title: String, summary: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        SpendlyIcon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(summary, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun <T> ChoiceDialog(title: String, options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                options.forEach { option ->
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            .selectable(selected = option == selected, role = Role.RadioButton) {
                                onSelect(option)
                                onDismiss()
                            },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = option == selected, onClick = null)
                        Text(label(option), modifier = Modifier.padding(start = 12.dp))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}

@Composable
private fun WeekendDialog(current: Set<DayOfWeek>, onSave: (Set<DayOfWeek>) -> Unit, onDismiss: () -> Unit) {
    var chosen by remember { mutableStateOf(current) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Weekend days") },
        text = {
            Column {
                DayOfWeek.entries.forEach { day ->
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(day in chosen, role = Role.Checkbox) {
                            chosen = if (it) chosen + day else chosen - day
                        },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = day in chosen, onCheckedChange = null)
                        Text(day.label(), modifier = Modifier.padding(start = 12.dp))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSave(chosen)
                onDismiss()
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun TextDialog(title: String, initial: String, numeric: Boolean, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var value by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = value,
                onValueChange = { v -> value = if (numeric) v.filter(Char::isDigit).take(2) else v.take(4) },
                singleLine = true,
                keyboardOptions = if (numeric) {
                    androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number)
                } else {
                    androidx.compose.foundation.text.KeyboardOptions.Default
                },
            )
        },
        confirmButton = {
            TextButton(onClick = {
                onSave(value)
                onDismiss()
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
