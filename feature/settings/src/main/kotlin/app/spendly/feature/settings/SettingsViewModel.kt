package app.spendly.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.spendly.core.domain.AppInfo
import app.spendly.core.domain.backup.BackupService
import app.spendly.core.domain.repository.SettingsRepository
import app.spendly.core.domain.repository.SummaryRepository
import app.spendly.core.domain.repository.TransactionRepository
import app.spendly.core.model.DigitGrouping
import app.spendly.core.model.KeypadLayout
import app.spendly.core.model.StartScreen
import app.spendly.core.model.ThemeMode
import app.spendly.core.model.UserSettings
import app.spendly.core.ui.AppMessages
import app.spendly.core.ui.UserMessage
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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
    private val backups: BackupService,
    val appInfo: AppInfo,
) : ViewModel() {

    val settings: StateFlow<UserSettings?> = repository.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val shares = Channel<ShareRequest>(Channel.BUFFERED)

    /** One-shot: open the share sheet for an exported backup. */
    val shareRequests: Flow<ShareRequest> = shares.receiveAsFlow()

    private val exporting = MutableStateFlow(false)
    val exportRunning: StateFlow<Boolean> = exporting.asStateFlow()

    fun exportBackup() {
        if (exporting.value) return
        exporting.value = true
        viewModelScope.launch {
            try {
                val exported = backups.exportForSharing()
                shares.send(ShareRequest(exported.shareUri, exported.fileName, "${exported.summary.transactions} records"))
            } catch (e: Exception) {
                messages.post(UserMessage("Couldn't create the backup: ${e.message}"))
            } finally {
                exporting.value = false
            }
        }
    }

    private val checking = MutableStateFlow(false)
    val healthCheckRunning: StateFlow<Boolean> = checking.asStateFlow()

    fun setTheme(mode: ThemeMode) = edit { it.copy(themeMode = mode) }
    fun setKeypad(layout: KeypadLayout) = edit { it.copy(keypadLayout = layout) }
    fun setOpenOn(screen: StartScreen) = edit { it.copy(openAppOn = screen) }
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

    private companion object {
        const val MAX_SYMBOL = 4
    }
}
