package app.rozbudget.core.testing

import app.rozbudget.core.domain.backup.cloud.BackupFrequency
import app.rozbudget.core.domain.backup.cloud.CloudBackupFile
import app.rozbudget.core.domain.backup.cloud.CloudBackupState
import app.rozbudget.core.domain.backup.cloud.CloudBackups
import app.rozbudget.core.domain.backup.cloud.ConnectOutcome
import app.rozbudget.core.domain.backup.cloud.RunOutcome
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/** In-memory [CloudBackups]: connect/run outcomes are set by the test. */
class FakeCloudBackups(initial: CloudBackupState = CloudBackupState()) : CloudBackups {
    override val state = MutableStateFlow(initial)
    var connectOutcome: ConnectOutcome = ConnectOutcome.Connected
    var runOutcome: RunOutcome = RunOutcome.Uploaded(1_000)
    var files: List<CloudBackupFile> = emptyList()
    var listError: Exception? = null
    val downloaded = mutableListOf<String>()
    var catchUps = 0

    override suspend fun connect(): ConnectOutcome = connectOutcome.also {
        if (it == ConnectOutcome.Connected) state.update { s -> s.copy(connected = true, needsConsent = false) }
    }

    override suspend fun disconnect() = state.update { it.copy(connected = false) }

    override suspend fun setFrequency(frequency: BackupFrequency) = state.update { it.copy(frequency = frequency) }

    override suspend fun backUpNow(): RunOutcome = runOutcome

    override suspend fun catchUpIfOverdue() {
        catchUps++
    }

    override suspend fun list(): List<CloudBackupFile> {
        listError?.let { throw it }
        return files
    }

    override suspend fun download(file: CloudBackupFile): String = "file:///cache/${file.name}".also { downloaded += file.id }
}
