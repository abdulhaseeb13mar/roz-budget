package app.rozbudget.feature.settings

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.rozbudget.core.domain.backup.BackupService
import app.rozbudget.core.domain.backup.BackupSummary
import app.rozbudget.core.domain.backup.cloud.BackupFrequency
import app.rozbudget.core.domain.backup.cloud.BackupRun
import app.rozbudget.core.domain.backup.cloud.BackupSchedule
import app.rozbudget.core.domain.backup.cloud.CloudBackupFile
import app.rozbudget.core.domain.backup.cloud.CloudBackupState
import app.rozbudget.core.domain.backup.cloud.CloudBackups
import app.rozbudget.core.domain.backup.cloud.ConnectOutcome
import app.rozbudget.core.domain.backup.cloud.RunOutcome
import app.rozbudget.core.domain.time.AppClock
import app.rozbudget.core.ui.AppMessages
import app.rozbudget.core.ui.DateLabels
import app.rozbudget.core.ui.UserMessage
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.util.Locale
import javax.inject.Inject

@Immutable
data class HistoryRow(val time: String, val text: String, val failed: Boolean)

@Immutable
data class DriveFileRow(val file: CloudBackupFile, val title: String, val detail: String)

/** What the screen is doing; one thing at a time. */
enum class BackupBusy { CONNECTING, BACKING_UP, EXPORTING, DOWNLOADING }

@Immutable
data class BackupUiState(
    val connected: Boolean = false,
    val frequency: BackupFrequency = BackupFrequency.DEFAULT,
    /** "Last backup today, 9:30 am" */
    val headline: String = "",
    val detail: String? = null,
    /** Backups are failing or paused: shown in the error colour. */
    val problem: Boolean = false,
    val needsConsent: Boolean = false,
    val history: ImmutableList<HistoryRow> = persistentListOf(),
    val busy: BackupBusy? = null,
    /** "Kept 18 Dec 2026, 9:48 am · 1,610 records": data from before the last Replace. */
    val safetyCopy: String? = null,
)

sealed interface RestoreList {
    data object Loading : RestoreList
    data class Loaded(val rows: ImmutableList<DriveFileRow>) : RestoreList
    data class Failed(val message: String) : RestoreList
}

sealed interface BackupEvent {
    data class Share(val request: ShareRequest) : BackupEvent
    data class OpenImport(val uri: String?) : BackupEvent
    data object OpenUndo : BackupEvent

    /** Backups were just turned on: ask for notification permission (alerts when they fail). */
    data object AskNotifications : BackupEvent
}

@HiltViewModel
class BackupViewModel @Inject constructor(
    private val cloud: CloudBackups,
    private val backups: BackupService,
    private val clock: AppClock,
    private val messages: AppMessages,
) : ViewModel() {

    private val busy = MutableStateFlow<BackupBusy?>(null)
    private val safety = MutableStateFlow<BackupSummary?>(null)

    val state: StateFlow<BackupUiState> = combine(cloud.state, busy, safety) { s, b, copy ->
        describe(s, clock.instant(), clock.zone()).copy(busy = b, safetyCopy = copy?.let { safetyLabel(it, clock.instant(), clock.zone()) })
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BackupUiState())

    private val restore = MutableStateFlow<RestoreList?>(null)

    /** The Drive backups to choose from, while that list is open. */
    val restoreList: StateFlow<RestoreList?> = restore.asStateFlow()

    private val events = Channel<BackupEvent>(Channel.BUFFERED)
    val eventFlow: Flow<BackupEvent> = events.receiveAsFlow()

    init {
        refreshSafetyCopy()
    }

    fun refreshSafetyCopy() {
        viewModelScope.launch { safety.value = runCatching { backups.safetyCopy() }.getOrNull() }
    }

    fun connect() = whileBusy(BackupBusy.CONNECTING) {
        when (val outcome = cloud.connect()) {
            ConnectOutcome.Connected -> {
                events.send(BackupEvent.AskNotifications)
                messages.post(UserMessage("Google Drive connected"))
            }

            ConnectOutcome.Cancelled -> Unit

            is ConnectOutcome.Failed -> messages.post(UserMessage("Couldn't connect Google Drive: ${outcome.message}"))
        }
    }

    fun disconnect() {
        viewModelScope.launch {
            cloud.disconnect()
            messages.post(UserMessage("Drive backups are off. Backups already in Drive stay there."))
        }
    }

    fun setFrequency(frequency: BackupFrequency) {
        viewModelScope.launch { cloud.setFrequency(frequency) }
    }

    fun backUpNow() = whileBusy(BackupBusy.BACKING_UP) {
        val text = when (val outcome = cloud.backUpNow()) {
            is RunOutcome.Uploaded -> "Backed up to Google Drive"
            RunOutcome.Unchanged -> "Already backed up: nothing changed since the last backup"
            RunOutcome.Skipped -> "Nothing to back up yet"
            is RunOutcome.Failed -> "Backup failed: ${outcome.message}"
            RunOutcome.NeedsConsent -> "Google wants you to approve Drive access again: tap Reconnect"
        }
        messages.post(UserMessage(text))
    }

    fun openRestoreList() {
        restore.value = RestoreList.Loading
        viewModelScope.launch {
            restore.value = try {
                val now = clock.instant()
                RestoreList.Loaded(cloud.list().map { fileRow(it, now, clock.zone()) }.toImmutableList())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                RestoreList.Failed(e.message ?: "Couldn't reach Google Drive")
            }
        }
    }

    fun closeRestoreList() {
        restore.value = null
    }

    /** Downloads [file], then hands it to the import preview (Merge or Replace there). */
    fun restoreFrom(file: CloudBackupFile) {
        restore.value = null
        whileBusy(BackupBusy.DOWNLOADING) {
            try {
                events.send(BackupEvent.OpenImport(cloud.download(file)))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                messages.post(UserMessage("Couldn't download the backup: ${e.message}"))
            }
        }
    }

    fun importFile() {
        viewModelScope.launch { events.send(BackupEvent.OpenImport(null)) }
    }

    fun undoReplace() {
        viewModelScope.launch { events.send(BackupEvent.OpenUndo) }
    }

    fun exportFile() = whileBusy(BackupBusy.EXPORTING) {
        try {
            val exported = backups.exportForSharing()
            events.send(BackupEvent.Share(ShareRequest(exported.shareUri, exported.fileName, "${exported.summary.transactions} records")))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            messages.post(UserMessage("Couldn't create the backup: ${e.message}"))
        }
    }

    private fun whileBusy(what: BackupBusy, block: suspend () -> Unit) {
        if (busy.value != null) return
        busy.value = what
        viewModelScope.launch {
            try {
                block()
            } finally {
                busy.value = null
            }
        }
    }

    internal companion object {
        /** Headline and detail for the Drive status (docs/PLAN.md §10.4: last backup, next due, last error). */
        fun describe(s: CloudBackupState, now: Instant, zone: ZoneId): BackupUiState {
            val history = s.history.map { historyRow(it, now, zone) }.toImmutableList()
            val last = s.lastSuccessAt
            val headline = last?.let { "Last backup ${at(it, now, zone, inSentence = true)}" } ?: "No backup yet"
            val base = BackupUiState(connected = s.connected, frequency = s.frequency, headline = headline, history = history)
            val lastError = s.history.firstOrNull()?.takeIf { it.result == BackupRun.Result.FAILED }?.message
            return when {
                !s.connected -> base.copy(
                    headline = "Off",
                    detail = "Connect Google Drive to back up automatically. Roz Budget can see only the files it creates there.",
                )

                s.needsConsent -> base.copy(
                    needsConsent = true,
                    problem = true,
                    detail = "Paused: Google wants you to approve Drive access again. Tap Reconnect.",
                )

                s.failingSince != null -> base.copy(
                    problem = true,
                    detail = "Not working since ${at(s.failingSince!!, now, zone, inSentence = true)}" +
                        (lastError?.let { ": $it" } ?: "") + ". Roz Budget keeps trying.",
                )

                last == null -> base.copy(detail = "The first backup runs soon, when the phone is online.")

                else -> {
                    val next = BackupSchedule.nextDue(last, s.frequency, zone)
                    base.copy(
                        detail = if (next != null &&
                            next > now
                        ) {
                            "Next around ${at(next, now, zone, inSentence = true)}"
                        } else {
                            "Next as soon as the phone is online"
                        },
                    )
                }
            }
        }

        fun historyRow(run: BackupRun, now: Instant, zone: ZoneId) = HistoryRow(
            time = at(run.at, now, zone, inSentence = false),
            text = when (run.result) {
                BackupRun.Result.UPLOADED -> "Backed up" + (run.sizeBytes?.let { " · ${sizeLabel(it)}" } ?: "")
                BackupRun.Result.UNCHANGED -> "Checked: no changes"
                BackupRun.Result.FAILED -> run.message ?: "Failed"
            },
            failed = run.result == BackupRun.Result.FAILED,
        )

        fun fileRow(file: CloudBackupFile, now: Instant, zone: ZoneId) = DriveFileRow(
            file = file,
            title = at(file.createdAt, now, zone, inSentence = false),
            detail = listOfNotNull(file.records?.let { "${grouped(it)} records" }, file.sizeBytes?.let(::sizeLabel)).joinToString(" · "),
        )

        fun safetyLabel(s: BackupSummary, now: Instant, zone: ZoneId): String =
            "Kept ${at(s.createdAt, now, zone, inSentence = true)} · ${grouped(s.transactions)} records"

        /** "today, 9:30 pm" in a sentence; "Today, 9:30 pm" on its own. */
        fun at(instant: Instant, now: Instant, zone: ZoneId, inSentence: Boolean): String {
            val t = instant.atZone(zone)
            val day = DateLabels.day(t.toLocalDate(), now.atZone(zone).toLocalDate())
            val relative = day == "Today" || day == "Yesterday" || day == "Tomorrow"
            return "${if (inSentence && relative) day.lowercase(Locale.ENGLISH) else day}, ${DateLabels.time(t.toLocalTime())}"
        }

        fun sizeLabel(bytes: Long): String = when {
            bytes < 1_000 -> "$bytes bytes"
            bytes < 1_000_000 -> "${(bytes + 500) / 1_000} KB"
            else -> String.format(Locale.ENGLISH, "%.1f MB", bytes / 1_000_000.0)
        }

        private fun grouped(n: Int) = String.format(Locale.ENGLISH, "%,d", n)
    }
}
