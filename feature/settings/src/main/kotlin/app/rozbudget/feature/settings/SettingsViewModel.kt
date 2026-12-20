package app.rozbudget.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.rozbudget.core.domain.AppInfo
import app.rozbudget.core.domain.backup.cloud.CloudBackupState
import app.rozbudget.core.domain.backup.cloud.CloudBackups
import app.rozbudget.core.domain.diagnostics.CrashLog
import app.rozbudget.core.domain.diagnostics.SharedFile
import app.rozbudget.core.domain.money.Currencies
import app.rozbudget.core.domain.repository.SettingsRepository
import app.rozbudget.core.domain.repository.SummaryRepository
import app.rozbudget.core.domain.repository.TransactionRepository
import app.rozbudget.core.domain.time.AppClock
import app.rozbudget.core.model.DigitGrouping
import app.rozbudget.core.model.KeypadLayout
import app.rozbudget.core.model.StartScreen
import app.rozbudget.core.model.ThemeMode
import app.rozbudget.core.model.UserSettings
import app.rozbudget.core.ui.AppMessages
import app.rozbudget.core.ui.UserMessage
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.Month
import javax.inject.Inject

data class ShareRequest(val uri: String, val fileName: String, val description: String)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val repository: SettingsRepository,
    private val summaries: SummaryRepository,
    private val transactions: TransactionRepository,
    private val messages: AppMessages,
    cloud: CloudBackups,
    private val clock: AppClock,
    private val crashLog: CrashLog,
    val appInfo: AppInfo,
) : ViewModel() {

    val settings: StateFlow<UserSettings?> = repository.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** The Backup & restore row's summary: Drive status at a glance. */
    val backupSummary: StateFlow<String?> = cloud.state
        .map { backupSummary(it, clock) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val crashes = MutableStateFlow(0)

    /** Crashes recorded on this phone (T18). */
    val crashCount: StateFlow<Int> = crashes.asStateFlow()

    private val files = Channel<SharedFile>(Channel.BUFFERED)

    /** One-shot: open the share sheet for the crash log. */
    val shareRequests: Flow<SharedFile> = files.receiveAsFlow()

    fun refreshCrashCount() {
        viewModelScope.launch { crashes.value = runCatching { crashLog.count() }.getOrDefault(0) }
    }

    fun shareCrashLog() {
        viewModelScope.launch {
            val file = runCatching { crashLog.export() }.getOrNull()
            if (file != null) files.send(file) else messages.post(UserMessage("No crashes recorded"))
        }
    }

    fun noEmailApp() = messages.post(UserMessage("No email app on this phone. Write to ${Feedback.ADDRESS}"))

    fun clearCrashLog() {
        viewModelScope.launch {
            crashLog.clear()
            crashes.value = 0
            messages.post(UserMessage("Crash log deleted"))
        }
    }

    private val checking = MutableStateFlow(false)
    val healthCheckRunning: StateFlow<Boolean> = checking.asStateFlow()

    fun setTheme(mode: ThemeMode) = edit { it.copy(themeMode = mode) }
    fun setKeypad(layout: KeypadLayout) = edit { it.copy(keypadLayout = layout) }
    fun setOpenOn(screen: StartScreen) = edit { it.copy(openAppOn = screen) }
    fun setCurrency(code: String) = edit { it.copy(moneyFormat = Currencies.switchTo(it.moneyFormat, code)) }
    fun setSymbol(symbol: String) {
        val clean = symbol.trim().take(MAX_SYMBOL)
        if (clean.isNotEmpty()) edit { it.copy(moneyFormat = it.moneyFormat.copy(symbol = clean)) }
    }
    fun setDecimals(show: Boolean) = edit { it.copy(moneyFormat = it.moneyFormat.copy(showDecimals = show)) }
    fun setGrouping(grouping: DigitGrouping) = edit { it.copy(moneyFormat = it.moneyFormat.copy(grouping = grouping)) }
    fun setWeekStart(day: DayOfWeek) = edit { it.copy(periodConfig = it.periodConfig.copy(weekStart = day)) }
    fun setWeekendDays(days: Set<DayOfWeek>) = edit { it.copy(periodConfig = it.periodConfig.copy(weekendDays = days)) }
    fun setMonthStartDay(day: Int) {
        if (day in 1..31) edit { it.copy(periodConfig = it.periodConfig.copy(monthStartDay = day)) }
    }
    fun setYearStartMonth(month: Month) = edit { it.copy(periodConfig = it.periodConfig.copy(yearStartMonth = month)) }

    /** Recomputes the summary table from raw rows and reports what it found. */
    fun runHealthCheck() {
        if (checking.value) return
        checking.value = true
        viewModelScope.launch {
            try {
                val healthy = summaries.verify()
                if (healthy) {
                    val count = transactions.countAll()
                    messages.post(UserMessage("All good: summaries match all $count records"))
                } else {
                    summaries.rebuild()
                    val fixed = summaries.verify()
                    messages.post(UserMessage(if (fixed) "Summaries were out of date and have been rebuilt" else "Rebuild failed; please export your data"))
                }
            } finally {
                checking.value = false
            }
        }
    }

    private fun edit(transform: (UserSettings) -> UserSettings) {
        viewModelScope.launch { repository.update(transform) }
    }

    internal companion object {
        const val MAX_SYMBOL = 4

        fun backupSummary(s: CloudBackupState, clock: AppClock): String = when {
            !s.connected -> "Google Drive is off · backup files"

            s.needsConsent || s.failingSince != null -> "Google Drive · not working, tap to see why"

            else -> s.lastSuccessAt?.let { "Google Drive · last backup ${BackupViewModel.at(it, clock.instant(), clock.zone(), inSentence = true)}" }
                ?: "Google Drive · first backup coming up"
        }
    }
}
