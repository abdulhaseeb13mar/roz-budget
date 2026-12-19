package app.rozbudget.sync.gdrive

import android.content.Context
import android.net.Uri
import app.rozbudget.core.domain.backup.cloud.BackupFrequency
import app.rozbudget.core.domain.backup.cloud.BackupSchedule
import app.rozbudget.core.domain.backup.cloud.BackupTrigger
import app.rozbudget.core.domain.backup.cloud.CloudBackupFile
import app.rozbudget.core.domain.backup.cloud.CloudBackupState
import app.rozbudget.core.domain.backup.cloud.CloudBackupStore
import app.rozbudget.core.domain.backup.cloud.CloudBackups
import app.rozbudget.core.domain.backup.cloud.ConnectOutcome
import app.rozbudget.core.domain.backup.cloud.RunOutcome
import app.rozbudget.core.domain.di.ApplicationScope
import app.rozbudget.core.domain.ledger.ChangeReason
import app.rozbudget.core.domain.ledger.LedgerChangeListener
import app.rozbudget.core.domain.time.AppClock
import app.rozbudget.sync.gdrive.DriveBackupRunner.Companion.toBackupFile
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Provider
import javax.inject.Singleton

/** [CloudBackups] on Google Drive. Nothing here reads or stores who the Google account is. */
@Singleton
class GoogleDriveBackups @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val authorizer: DriveAuthorizer,
    private val consent: DriveConsent,
    private val remote: DriveRemote,
    private val runner: DriveBackupRunner,
    private val scheduler: DriveBackupScheduler,
    private val store: CloudBackupStore,
    private val clock: AppClock,
    private val folder: DriveFolderName,
    @param:ApplicationScope private val scope: CoroutineScope,
) : CloudBackups {

    override val state: Flow<CloudBackupState> = store.state

    override suspend fun connect(): ConnectOutcome = try {
        when (val access = authorizer.authorize()) {
            is DriveAccess.Granted -> granted()

            is DriveAccess.NeedsConsent -> {
                val data = consent.request(access.consent)
                if (data == null) {
                    ConnectOutcome.Cancelled
                } else {
                    authorizer.accessFromConsent(data) // throws when Google gave no token
                    granted()
                }
            }
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        ConnectOutcome.Failed(e.message ?: "Couldn't connect to Google Drive")
    }

    /** Access is there: turn backups on and make the first one soon. */
    private suspend fun granted(): ConnectOutcome {
        var frequency = CloudBackupState().frequency
        store.update {
            frequency = it.frequency
            // A fresh upload after (re)connecting: the last one may have gone with the old connection.
            it.copy(connected = true, needsConsent = false, lastUploadedSha = null)
        }
        scheduler.schedule(frequency, replace = true)
        scheduler.catchUp()
        return ConnectOutcome.Connected
    }

    override suspend fun disconnect() {
        scheduler.cancel()
        store.update { it.copy(connected = false, needsConsent = false, failingSince = null) }
        runCatching { authorizer.silentToken()?.let { authorizer.clearToken(it) } }
    }

    override suspend fun setFrequency(frequency: BackupFrequency) {
        var connected = false
        store.update {
            connected = it.connected
            it.copy(frequency = frequency)
        }
        if (connected) scheduler.schedule(frequency, replace = true)
    }

    /** Runs in the app's scope, so leaving the screen doesn't cancel an upload halfway. */
    override suspend fun backUpNow(): RunOutcome = scope.async { runner.run(BackupTrigger.MANUAL) }.await()

    override suspend fun catchUpIfOverdue() {
        val s = store.state.first()
        if (!s.connected || s.needsConsent) return
        scheduler.schedule(s.frequency, replace = false) // re-arms a schedule WorkManager lost
        if (BackupSchedule.isOverdue(s.lastSuccessAt, s.frequency, clock.instant(), clock.zone())) scheduler.catchUp()
    }

    override suspend fun list(): List<CloudBackupFile> {
        val folderId = remote.findFolder(folder.value) ?: return emptyList()
        return remote.list(folderId).mapNotNull { it.toBackupFile() }.sortedByDescending { it.createdAt }
    }

    override suspend fun download(file: CloudBackupFile): String {
        val bytes = remote.download(file.id)
        return withContext(Dispatchers.IO) {
            val dir = File(context.cacheDir, DOWNLOADS).apply { mkdirs() }
            dir.listFiles()?.forEach { it.delete() } // only the latest download is kept
            val local = File(dir, file.name.replace(Regex("[^A-Za-z0-9._-]"), "_")).apply { writeBytes(bytes) }
            Uri.fromFile(local).toString()
        }
    }

    private companion object {
        const val DOWNLOADS = "drive-downloads"
    }
}

/**
 * After a change to the data, schedules a catch-up when the last backup is overdue (T52): the
 * periodic job can sit behind Battery Saver for hours. Cheap: one settings read, off the main thread.
 */
class CatchUpOnChange @Inject constructor(private val backups: Provider<CloudBackups>, @param:ApplicationScope private val scope: CoroutineScope) :
    LedgerChangeListener {
    override fun onLedgerChanged(reason: ChangeReason) {
        scope.launch(Dispatchers.IO) { runCatching { backups.get().catchUpIfOverdue() } }
    }
}
