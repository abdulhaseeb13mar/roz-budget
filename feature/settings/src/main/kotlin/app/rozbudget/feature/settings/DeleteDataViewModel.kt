package app.rozbudget.feature.settings

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.rozbudget.core.domain.backup.BackupService
import app.rozbudget.core.domain.backup.cloud.CloudBackups
import app.rozbudget.core.domain.backup.cloud.RunOutcome
import app.rozbudget.core.domain.diagnostics.DataEraser
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class DeleteBusy { BACKING_UP, EXPORTING, DELETING }

@Immutable
data class DeleteDataUiState(
    val driveConnected: Boolean = false,
    /** What was done to keep a copy, e.g. "Backed up to Google Drive". Deleting is offered once set. */
    val backedUp: String? = null,
    val error: String? = null,
    val busy: DeleteBusy? = null,
)

/** "Delete all data" (P4-05): keep a backup first (Drive or a file), then erase everything. */
@HiltViewModel
class DeleteDataViewModel @Inject constructor(private val cloud: CloudBackups, private val backups: BackupService, private val eraser: DataEraser) :
    ViewModel() {

    private val local = MutableStateFlow(DeleteDataUiState())

    val state: StateFlow<DeleteDataUiState> = combine(cloud.state, local) { c, l -> l.copy(driveConnected = c.connected) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DeleteDataUiState())

    private val shares = Channel<ShareRequest>(Channel.BUFFERED)
    val shareRequests: Flow<ShareRequest> = shares.receiveAsFlow()

    fun backUpToDrive() = run(DeleteBusy.BACKING_UP) {
        when (val outcome = cloud.backUpNow()) {
            is RunOutcome.Uploaded, RunOutcome.Unchanged -> done("Backed up to Google Drive")
            RunOutcome.Skipped -> done("Nothing to back up: Roz Budget has no expenses")
            is RunOutcome.Failed -> fail("Drive backup failed: ${outcome.message}. Save a backup file instead.")
            RunOutcome.NeedsConsent -> fail("Google wants you to approve Drive access again. Save a backup file instead.")
        }
    }

    fun saveFile() = run(DeleteBusy.EXPORTING) {
        val exported = backups.exportForSharing()
        shares.send(ShareRequest(exported.shareUri, exported.fileName, "${exported.summary.transactions} records"))
        done("Backup file made: ${exported.fileName}. Save it from the share sheet before deleting.")
    }

    /** Ends the app when it works (Android clears its storage). */
    fun deleteEverything() = run(DeleteBusy.DELETING) { eraser.eraseEverything() }

    private fun done(text: String) = local.value.let { local.value = it.copy(backedUp = text, error = null) }

    private fun fail(text: String) = local.value.let { local.value = it.copy(error = text) }

    private fun run(what: DeleteBusy, block: suspend () -> Unit) {
        if (local.value.busy != null) return
        local.value = local.value.copy(busy = what, error = null)
        viewModelScope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                fail(e.message ?: "Something went wrong")
            } finally {
                local.value = local.value.copy(busy = null)
            }
        }
    }
}
