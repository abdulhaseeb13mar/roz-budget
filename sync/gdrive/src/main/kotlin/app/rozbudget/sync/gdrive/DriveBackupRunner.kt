package app.rozbudget.sync.gdrive

import app.rozbudget.core.domain.backup.BackupService
import app.rozbudget.core.domain.backup.cloud.BackupRetention
import app.rozbudget.core.domain.backup.cloud.BackupRun
import app.rozbudget.core.domain.backup.cloud.BackupSchedule
import app.rozbudget.core.domain.backup.cloud.BackupTrigger
import app.rozbudget.core.domain.backup.cloud.CloudBackupFile
import app.rozbudget.core.domain.backup.cloud.CloudBackupState
import app.rozbudget.core.domain.backup.cloud.CloudBackupStore
import app.rozbudget.core.domain.backup.cloud.RunOutcome
import app.rozbudget.core.domain.time.AppClock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.IOException
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/** The Drive folder backups go to. Builds other than the real app use their own, so they never touch its backups. */
data class DriveFolderName(val value: String)

/** User-visible alerts about backups (notifications in the app). */
interface BackupAlerts {
    fun needsConsent()
    fun failing(since: Instant, message: String)
    fun clear()
}

/**
 * One automatic or manual backup (docs/PLAN.md §10.4): checks the schedule, skips unchanged data,
 * uploads, prunes old backups, and records the outcome. Runs never overlap.
 */
@Singleton
class DriveBackupRunner @Inject constructor(
    private val backups: BackupService,
    private val remote: DriveRemote,
    private val store: CloudBackupStore,
    private val clock: AppClock,
    private val folder: DriveFolderName,
    private val alerts: BackupAlerts,
) {
    private val mutex = Mutex()

    suspend fun run(trigger: BackupTrigger): RunOutcome = mutex.withLock {
        val state = store.state.first()
        if (!state.connected) return RunOutcome.Skipped
        val now = clock.instant()
        if (trigger != BackupTrigger.MANUAL && !BackupSchedule.isDue(state.lastSuccessAt, state.frequency, now, clock.zone())) {
            return RunOutcome.Skipped
        }
        val outcome = attempt(trigger, state)
        record(outcome, now)
        outcome
    }

    private suspend fun attempt(trigger: BackupTrigger, state: CloudBackupState): RunOutcome = try {
        val backup = backups.createBackup()
        val unchanged = backup.fingerprint == state.lastUploadedSha
        when {
            // An empty Roz Budget (a new phone about to restore) has nothing worth keeping, and its
            // backup would become the newest in Drive.
            backup.summary.transactions == 0 -> RunOutcome.Skipped

            // Scheduled checks trust the last upload and stay off the network.
            unchanged && trigger != BackupTrigger.MANUAL -> RunOutcome.Unchanged

            else -> {
                val folderId = remote.ensureFolder(folder.value)
                // "Back up now" makes sure the backup really is in Drive (the user may have deleted it).
                if (unchanged && remote.list(folderId).any { it.appProperties?.get(PROP_SHA) == backup.fingerprint }) {
                    RunOutcome.Unchanged
                } else {
                    val properties = mapOf(PROP_APP to APP_TAG, PROP_SHA to backup.fingerprint, PROP_RECORDS to backup.summary.transactions.toString())
                    val file = remote.upload(folderId, backup.fileName, backup.bytes, properties)
                    store.update { it.copy(lastUploadedSha = backup.fingerprint) }
                    prune(folderId)
                    RunOutcome.Uploaded(file.bytes ?: backup.bytes.size.toLong())
                }
            }
        }
    } catch (e: CancellationException) {
        throw e
    } catch (_: NeedsConsentException) {
        RunOutcome.NeedsConsent
    } catch (e: DriveHttpException) {
        failure(e)
    } catch (_: IOException) {
        RunOutcome.Failed("No connection to Google Drive", retry = true)
    } catch (e: Exception) {
        RunOutcome.Failed(e.message ?: "Backup failed", retry = false)
    }

    private fun failure(e: DriveHttpException): RunOutcome.Failed = when {
        e.message?.contains("storageQuotaExceeded") == true -> RunOutcome.Failed("Your Google Drive is full", retry = false)

        e.code == 429 || e.code == 408 || e.code >= 500 -> RunOutcome.Failed("Google Drive is busy; trying again later", retry = true)

        e.code == 403 -> RunOutcome.Failed("Google Drive refused the backup (${e.code})", retry = true)

        // rate limits use 403 too
        else -> RunOutcome.Failed("Google Drive refused the backup (${e.code})", retry = false)
    }

    /** Deletes backups retention no longer needs. Only Roz Budget's own backups count; a failure here never fails the backup. */
    private suspend fun prune(folderId: String) {
        try {
            val ours = remote.list(folderId).mapNotNull { it.toBackupFile() }
            BackupRetention.toDelete(ours, clock.instant(), clock.zone()).forEach { remote.delete(it) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Tried again after the next upload.
        }
    }

    private suspend fun record(outcome: RunOutcome, now: Instant) {
        var alert: (() -> Unit)? = null
        store.update { s ->
            when (outcome) {
                is RunOutcome.Uploaded -> {
                    alert = alerts::clear
                    s.copy(
                        lastSuccessAt = now,
                        failingSince = null,
                        needsConsent = false,
                        history = s.history.with(BackupRun(now, BackupRun.Result.UPLOADED, outcome.sizeBytes)),
                    )
                }

                RunOutcome.Unchanged -> {
                    alert = alerts::clear
                    s.copy(lastSuccessAt = now, failingSince = null, needsConsent = false, history = s.history.with(BackupRun(now, BackupRun.Result.UNCHANGED)))
                }

                is RunOutcome.Failed -> {
                    val since = s.failingSince ?: now
                    if (BackupSchedule.shouldAlert(since, s.frequency, now)) alert = { alerts.failing(since, outcome.message) }
                    s.copy(failingSince = since, history = s.history.with(BackupRun(now, BackupRun.Result.FAILED, message = outcome.message)))
                }

                RunOutcome.NeedsConsent -> {
                    alert = alerts::needsConsent
                    val message = "Google needs you to approve Drive access again"
                    s.copy(
                        failingSince = s.failingSince ?: now,
                        needsConsent = true,
                        history = s.history.with(BackupRun(now, BackupRun.Result.FAILED, message = message)),
                    )
                }

                RunOutcome.Skipped -> s
            }
        }
        alert?.invoke()
    }

    /** Newest first; a run of "no changes" checks collapses into its latest. */
    private fun List<BackupRun>.with(run: BackupRun): List<BackupRun> {
        val rest = if (run.result == BackupRun.Result.UNCHANGED && firstOrNull()?.result == BackupRun.Result.UNCHANGED) drop(1) else this
        return (listOf(run) + rest).take(CloudBackupState.HISTORY)
    }

    companion object {
        const val PROP_APP = "app"
        const val PROP_SHA = "sha256"
        const val PROP_RECORDS = "records"
        const val APP_TAG = "rozbudget"
        private val NAME = Regex("""^rozbudget-backup-.+\.rozbudget$""")

        /** Roz Budget's own backups only: right name and tag. Anything else in the folder is left alone. */
        fun DriveFile.toBackupFile(): CloudBackupFile? {
            if (!NAME.matches(name) || appProperties?.get(PROP_APP) != APP_TAG) return null
            val created = createdTime?.let { runCatching { Instant.parse(it) }.getOrNull() } ?: return null
            return CloudBackupFile(id, name, created, bytes, appProperties[PROP_RECORDS]?.toIntOrNull())
        }
    }
}
