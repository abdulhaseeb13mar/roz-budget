package app.rozbudget.feature.settings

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
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.rozbudget.core.designsystem.icon.RozBudgetIcon
import app.rozbudget.core.domain.AppInfo
import app.rozbudget.core.domain.money.Currencies
import app.rozbudget.core.domain.money.MoneyFormatter
import app.rozbudget.core.model.DigitGrouping
import app.rozbudget.core.model.KeypadLayout
import app.rozbudget.core.model.StartScreen
import app.rozbudget.core.model.ThemeMode
import app.rozbudget.core.model.UserSettings
import app.rozbudget.core.ui.CurrencyPickerSheet
import app.rozbudget.core.ui.SectionHeader
import java.time.DayOfWeek
import java.time.Month
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun SettingsRoute(
    onBack: () -> Unit,
    onBackup: () -> Unit,
    onDeleteAll: () -> Unit,
    onLicences: () -> Unit,
    onCategories: () -> Unit,
    onRecentlyDeleted: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val checking by viewModel.healthCheckRunning.collectAsStateWithLifecycle()
    val backup by viewModel.backupSummary.collectAsStateWithLifecycle()
    val crashes by viewModel.crashCount.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LifecycleResumeEffect(Unit) {
        viewModel.refreshCrashCount()
        onPauseOrDispose { }
    }
    LaunchedEffect(viewModel) {
        viewModel.shareRequests.collect { context.shareFile(it.uri, it.fileName, it.mimeType, "Roz Budget crash log") }
    }
    settings?.let {
        SettingsScreen(
            settings = it,
            appInfo = viewModel.appInfo,
            healthCheckRunning = checking,
            backupSummary = backup,
            crashCount = crashes,
            actions = SettingsActions(
                onBack = onBack,
                onTheme = viewModel::setTheme,
                onKeypad = viewModel::setKeypad,
                onCurrency = viewModel::setCurrency,
                onSymbol = viewModel::setSymbol,
                onDecimals = viewModel::setDecimals,
                onGrouping = viewModel::setGrouping,
                onWeekStart = viewModel::setWeekStart,
                onWeekendDays = viewModel::setWeekendDays,
                onMonthStart = viewModel::setMonthStartDay,
                onYearStart = viewModel::setYearStartMonth,
                onBackup = onBackup,
                onDeleteAll = onDeleteAll,
                onLicences = onLicences,
                onFeedback = { if (!context.sendFeedback(viewModel.appInfo)) viewModel.noEmailApp() },
                onShareCrashLog = viewModel::shareCrashLog,
                onClearCrashLog = viewModel::clearCrashLog,
                onCategories = onCategories,
                onRecentlyDeleted = onRecentlyDeleted,
                onOpenOn = viewModel::setOpenOn,
                onHealthCheck = viewModel::runHealthCheck,
            ),
        )
    }
}

class SettingsActions(
    val onBack: () -> Unit = {},
    val onTheme: (ThemeMode) -> Unit = {},
    val onKeypad: (KeypadLayout) -> Unit = {},
    val onCurrency: (String) -> Unit = {},
    val onSymbol: (String) -> Unit = {},
    val onDecimals: (Boolean) -> Unit = {},
    val onGrouping: (DigitGrouping) -> Unit = {},
    val onWeekStart: (DayOfWeek) -> Unit = {},
    val onWeekendDays: (Set<DayOfWeek>) -> Unit = {},
    val onMonthStart: (Int) -> Unit = {},
    val onYearStart: (Month) -> Unit = {},
    val onBackup: () -> Unit = {},
    val onDeleteAll: () -> Unit = {},
    val onLicences: () -> Unit = {},
    val onFeedback: () -> Unit = {},
    val onShareCrashLog: () -> Unit = {},
    val onClearCrashLog: () -> Unit = {},
    val onCategories: () -> Unit = {},
    val onRecentlyDeleted: () -> Unit = {},
    val onOpenOn: (StartScreen) -> Unit = {},
    val onHealthCheck: () -> Unit = {},
)

private enum class Dialog { CRASH_LOG, THEME, OPEN_ON, KEYPAD, CURRENCY, SYMBOL, GROUPING, WEEK_START, WEEKEND, MONTH_START, YEAR_START }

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
    backupSummary: String? = null,
    crashCount: Int = 0,
) {
    var dialog by rememberSaveable { mutableStateOf<Dialog?>(null) }
    val config = settings.periodConfig
    val money = settings.moneyFormat
    val currencyName = Currencies.displayName(money.currencyCode, LocalLocale.current.platformLocale)
    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = { IconButton(onClick = actions.onBack) { RozBudgetIcon("arrow_back", contentDescription = "Back") } },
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
            item { Item("payments", "Currency", "$currencyName (${money.currencyCode})") { dialog = Dialog.CURRENCY } }
            item { Item("sell", "Currency symbol", money.symbol) { dialog = Dialog.SYMBOL } }
            item { Item("percent", "Digit grouping", money.grouping.label()) { dialog = Dialog.GROUPING } }
            item {
                SwitchItem(
                    "notes",
                    "Show decimals",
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
            item { Item("cloud_upload", "Backup & restore", backupSummary ?: "Google Drive and backup files", onClick = actions.onBackup) }
            item {
                Item("health_and_safety", "Data health check", if (healthCheckRunning) "Checking…" else "Verify that all totals match your records") {
                    actions.onHealthCheck()
                }
            }
            item { Item("delete", "Delete all data", "Keep a backup, then remove everything from this phone", onClick = actions.onDeleteAll) }

            item { SectionHeader("About") }
            item {
                Item(
                    "info",
                    "Roz Budget ${appInfo.versionName}",
                    if (appInfo.isDebug) "Development build · ${appInfo.applicationId}" else "Your data stays on this phone",
                    onClick = null,
                )
            }
            item { Item("mail", "Send feedback", "Questions, ideas or problems: ${Feedback.ADDRESS}", onClick = actions.onFeedback) }
            item { Item("gavel", "Open-source licences", "The libraries Roz Budget is built with", onClick = actions.onLicences) }
            item {
                Item(
                    "receipt_long",
                    "Crash log",
                    when (crashCount) {
                        0 -> "No crashes recorded"
                        1 -> "1 crash recorded on this phone"
                        else -> "$crashCount crashes recorded on this phone"
                    },
                ) { dialog = Dialog.CRASH_LOG }
            }
        }
    }

    when (dialog) {
        Dialog.CRASH_LOG -> AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text("Crash log") },
            text = {
                Text(
                    if (crashCount == 0) {
                        "No crashes recorded. If Roz Budget ever crashes, the details are kept here on this phone."
                    } else {
                        "Roz Budget keeps crash details on this phone only; nothing is sent anywhere. Share the log if you want to report a problem."
                    },
                )
            },
            confirmButton = {
                if (crashCount > 0) {
                    TextButton(onClick = {
                        dialog = null
                        actions.onShareCrashLog()
                    }) { Text("Share") }
                } else {
                    TextButton(onClick = { dialog = null }) { Text("Close") }
                }
            },
            dismissButton = {
                if (crashCount > 0) {
                    TextButton(onClick = {
                        dialog = null
                        actions.onClearCrashLog()
                    }) { Text("Delete log") }
                }
            },
        )

        Dialog.THEME -> ChoiceDialog("Theme", ThemeMode.entries, settings.themeMode, { it.label() }, actions.onTheme) { dialog = null }

        Dialog.OPEN_ON -> ChoiceDialog("Open the app on", StartScreen.entries, settings.openAppOn, { it.label() }, actions.onOpenOn) { dialog = null }

        Dialog.KEYPAD -> ChoiceDialog("Keypad layout", KeypadLayout.entries, settings.keypadLayout, { it.label() }, actions.onKeypad) { dialog = null }

        Dialog.GROUPING -> ChoiceDialog("Digit grouping", DigitGrouping.entries, money.grouping, { it.label() }, actions.onGrouping) { dialog = null }

        Dialog.WEEK_START -> ChoiceDialog("Week starts on", DayOfWeek.entries, config.weekStart, { it.label() }, actions.onWeekStart) { dialog = null }

        Dialog.YEAR_START -> ChoiceDialog("Year starts in", Month.entries, config.yearStartMonth, { it.label() }, actions.onYearStart) { dialog = null }

        Dialog.WEEKEND -> WeekendDialog(config.weekendDays, actions.onWeekendDays) { dialog = null }

        Dialog.CURRENCY -> CurrencyPickerSheet(current = money.currencyCode, onPick = actions.onCurrency, onDismiss = { dialog = null })

        Dialog.SYMBOL -> TextDialog("Currency symbol", money.symbol, numeric = false, actions.onSymbol) { dialog = null }

        Dialog.MONTH_START -> TextDialog("Month starts on day (1–31)", config.monthStartDay.toString(), numeric = true, { v ->
            v.toIntOrNull()?.let(actions.onMonthStart)
        }) { dialog = null }

        null -> Unit
    }
}

@Composable
internal fun Item(icon: String, title: String, summary: String?, onClick: (() -> Unit)?) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp)
            .let { if (onClick != null) it.clickable(onClick = onClick) else it }
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        RozBudgetIcon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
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
        RozBudgetIcon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(summary, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
internal fun <T> ChoiceDialog(title: String, options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit, onDismiss: () -> Unit) {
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
