package app.rozbudget.feature.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.rozbudget.core.domain.backup.BackupService
import app.rozbudget.core.domain.category.CategorySeeder
import app.rozbudget.core.domain.money.Currencies
import app.rozbudget.core.domain.repository.SettingsRepository
import app.rozbudget.core.model.MoneyFormat
import app.rozbudget.core.ui.AppMessages
import app.rozbudget.core.ui.UserMessage
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject

sealed interface DeviceBackupOffer {
    data object None : DeviceBackupOffer
    data class Available(val description: String) : DeviceBackupOffer
    data object Restoring : DeviceBackupOffer
    data class Failed(val message: String) : DeviceBackupOffer
}

@HiltViewModel
class WelcomeViewModel @Inject constructor(
    private val backups: BackupService,
    private val seeder: CategorySeeder,
    private val settings: SettingsRepository,
    private val messages: AppMessages,
) : ViewModel() {

    private val offer = MutableStateFlow<DeviceBackupOffer>(DeviceBackupOffer.None)
    val deviceBackup: StateFlow<DeviceBackupOffer> = offer.asStateFlow()

    /** The currency a fresh start uses: the phone's region until the user changes it. */
    val money: StateFlow<MoneyFormat?> = settings.settings.map { it.moneyFormat }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun setCurrency(code: String) {
        viewModelScope.launch { settings.update { it.copy(moneyFormat = Currencies.switchTo(it.moneyFormat, code)) } }
    }

    init {
        viewModelScope.launch {
            val summary = runCatching { backups.previousInstallSnapshot() }.getOrNull() ?: return@launch
            val date = summary.createdAt.atZone(ZoneId.systemDefault()).format(DATE)
            offer.value = DeviceBackupOffer.Available("Backup from $date · ${"%,d".format(summary.transactions)} records")
        }
    }

    fun restore(onDone: () -> Unit) {
        if (offer.value !is DeviceBackupOffer.Available && offer.value !is DeviceBackupOffer.Failed) return
        offer.value = DeviceBackupOffer.Restoring
        viewModelScope.launch {
            try {
                val outcome = backups.restorePreviousInstall()
                val health = if (outcome.summariesVerified) "" else " (run Data health check in Settings)"
                messages.post(UserMessage("Restored ${"%,d".format(outcome.transactions)} records$health"))
                onDone()
            } catch (e: Exception) {
                offer.value = DeviceBackupOffer.Failed(e.message ?: "Restore failed. Nothing was changed.")
            }
        }
    }

    /** "Start fresh": starter categories, then straight into the app. */
    fun startFresh(onDone: () -> Unit) {
        viewModelScope.launch {
            seeder.seedDefaultsIfEmpty()
            settings.update { it.copy(onboardingCompleted = true) }
            onDone()
        }
    }

    private companion object {
        val DATE: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM yyyy, h:mm a", Locale.ENGLISH)
    }
}
