package app.rozbudget.sync.gdrive

import app.rozbudget.core.domain.backup.BackupImportOutcome
import app.rozbudget.core.domain.backup.BackupImportPreview
import app.rozbudget.core.domain.backup.BackupService
import app.rozbudget.core.domain.backup.BackupSummary
import app.rozbudget.core.domain.backup.CreatedBackup
import app.rozbudget.core.domain.backup.ExportedBackup
import app.rozbudget.core.domain.backup.RestoreOutcome
import app.rozbudget.core.domain.backup.cloud.BackupFrequency
import app.rozbudget.core.domain.backup.cloud.BackupRun
import app.rozbudget.core.domain.backup.cloud.BackupTrigger
import app.rozbudget.core.domain.backup.cloud.CloudBackupState
import app.rozbudget.core.domain.backup.cloud.CloudBackupStore
import app.rozbudget.core.domain.backup.cloud.RunOutcome
import app.rozbudget.core.domain.time.FixedClock
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.io.IOException
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

class DriveBackupRunnerTest {
    private val zone = ZoneId.of("Asia/Karachi")
    private val clock = FixedClock.at(LocalDateTime.of(2026, 12, 18, 9, 0), zone)

    private class Store(initial: CloudBackupState) : CloudBackupStore {
        override val state = MutableStateFlow(initial)
        override suspend fun update(transform: (CloudBackupState) -> CloudBackupState) = state.update(transform)
    }

    private class Remote : DriveRemote {
        val files = mutableListOf<DriveFile>()
        var uploads = 0
        var calls = 0
        var failWith: Exception? = null
        val deleted = mutableListOf<String>()
        var now: () -> Instant = { Instant.EPOCH }

        private fun call() {
            calls++
            failWith?.let { throw it }
        }

        override suspend fun findFolder(name: String) = "folder".also { call() }
        override suspend fun ensureFolder(name: String) = "folder".also { call() }
        override suspend fun upload(folderId: String, name: String, bytes: ByteArray, properties: Map<String, String>): DriveFile {
            call()
            uploads++
            return DriveFile("id-$uploads", name, bytes.size.toString(), now().toString(), appProperties = properties).also { files += it }
        }
        override suspend fun list(folderId: String): List<DriveFile> = files.toList().also { call() }
        override suspend fun download(fileId: String) = ByteArray(0).also { call() }
        override suspend fun delete(fileId: String) {
            call()
            deleted += fileId
            files.removeAll { it.id == fileId }
        }
    }

    private class Backups : BackupService {
        var fingerprint = "sha-1"
        var stamp = 0
        var records = 42
        override suspend fun createBackup() =
            CreatedBackup(ByteArray(100), "rozbudget-backup-${++stamp}.rozbudget", fingerprint, BackupSummary(Instant.EPOCH, "1.0", 5, records))
        override suspend fun exportForSharing(): ExportedBackup = error("unused")
        override suspend fun previousInstallSnapshot(): BackupSummary? = null
        override suspend fun restorePreviousInstall(): RestoreOutcome = error("unused")
        override suspend fun inspectFile(uri: String): BackupImportPreview = error("unused")
        override suspend fun importFile(preview: BackupImportPreview, replace: Boolean): BackupImportOutcome = error("unused")
        override suspend fun safetyCopy(): BackupSummary? = null
        override suspend fun undoReplace(): BackupImportOutcome = error("unused")
    }

    private class Alerts : BackupAlerts {
        val log = mutableListOf<String>()
        override fun needsConsent() {
            log += "consent"
        }
        override fun failing(since: Instant, message: String) {
            log += "failing: $message"
        }
        override fun clear() {
            log += "clear"
        }
    }

    private val remote = Remote().also { r -> r.now = { clock.instant() } }
    private val backups = Backups()
    private val alerts = Alerts()

    private fun runner(state: CloudBackupState = CloudBackupState(connected = true)): Pair<DriveBackupRunner, Store> {
        val store = Store(state)
        return DriveBackupRunner(backups, remote, store, clock, DriveFolderName("Roz Budget Backups"), alerts) to store
    }

    private fun later(hours: Long) {
        clock.fixedInstant = clock.fixedInstant + Duration.ofHours(hours)
    }

    @Test fun nothingHappensUntilDriveIsConnected() = runTest {
        val (runner, _) = runner(CloudBackupState(connected = false))
        assertThat(runner.run(BackupTrigger.MANUAL)).isEqualTo(RunOutcome.Skipped)
        assertThat(remote.calls).isEqualTo(0)
    }

    @Test fun anEmptyRozBudgetIsNeverUploaded() = runTest {
        val (runner, store) = runner()
        backups.records = 0

        assertThat(runner.run(BackupTrigger.MANUAL)).isEqualTo(RunOutcome.Skipped)
        assertThat(runner.run(BackupTrigger.CATCH_UP)).isEqualTo(RunOutcome.Skipped)
        assertThat(remote.calls).isEqualTo(0)
        assertThat(store.state.value.history).isEmpty()
    }

    @Test fun theFirstBackupUploadsAndIsRecorded() = runTest {
        val (runner, store) = runner()

        val outcome = runner.run(BackupTrigger.SCHEDULED)

        assertThat(outcome).isEqualTo(RunOutcome.Uploaded(100))
        val uploaded = remote.files.single()
        assertThat(uploaded.appProperties).containsExactly("app", "rozbudget", "sha256", "sha-1", "records", "42")
        val s = store.state.value
        assertThat(s.lastSuccessAt).isEqualTo(clock.instant())
        assertThat(s.lastUploadedSha).isEqualTo("sha-1")
        assertThat(s.history.single().result).isEqualTo(BackupRun.Result.UPLOADED)
        assertThat(alerts.log).containsExactly("clear")
    }

    @Test fun unchangedDataIsNotUploadedAgainAndStaysOffTheNetwork() = runTest {
        val (runner, store) = runner()
        runner.run(BackupTrigger.SCHEDULED)
        val calls = remote.calls

        later(12)
        assertThat(runner.run(BackupTrigger.SCHEDULED)).isEqualTo(RunOutcome.Unchanged)
        later(12)
        assertThat(runner.run(BackupTrigger.SCHEDULED)).isEqualTo(RunOutcome.Unchanged)

        assertThat(remote.calls).isEqualTo(calls)
        assertThat(remote.uploads).isEqualTo(1)
        // Two "no changes" checks collapse into the latest.
        assertThat(store.state.value.history.map { it.result }).containsExactly(BackupRun.Result.UNCHANGED, BackupRun.Result.UPLOADED).inOrder()
        assertThat(store.state.value.lastSuccessAt).isEqualTo(clock.instant())
    }

    @Test fun changedDataIsUploaded() = runTest {
        val (runner, _) = runner()
        runner.run(BackupTrigger.SCHEDULED)
        later(12)
        backups.fingerprint = "sha-2"

        assertThat(runner.run(BackupTrigger.SCHEDULED)).isInstanceOf(RunOutcome.Uploaded::class.java)
        assertThat(remote.uploads).isEqualTo(2)
    }

    @Test fun aScheduledCheckBeforeItIsDueDoesNothing() = runTest {
        val (runner, _) = runner()
        runner.run(BackupTrigger.SCHEDULED)
        backups.fingerprint = "sha-2"
        later(9) // twice a day: due after 10 h at the earliest

        assertThat(runner.run(BackupTrigger.SCHEDULED)).isEqualTo(RunOutcome.Skipped)
        assertThat(runner.run(BackupTrigger.CATCH_UP)).isEqualTo(RunOutcome.Skipped)
        assertThat(runner.run(BackupTrigger.MANUAL)).isInstanceOf(RunOutcome.Uploaded::class.java)
    }

    @Test fun backUpNowChecksTheBackupIsReallyInDrive() = runTest {
        val (runner, _) = runner()
        runner.run(BackupTrigger.SCHEDULED)

        assertThat(runner.run(BackupTrigger.MANUAL)).isEqualTo(RunOutcome.Unchanged)
        remote.files.clear() // deleted in Drive by the user
        assertThat(runner.run(BackupTrigger.MANUAL)).isInstanceOf(RunOutcome.Uploaded::class.java)
        assertThat(remote.uploads).isEqualTo(2)
    }

    @Test fun noConnectionIsRetriedAndAlertsOnlyAfterTwiceTheInterval() = runTest {
        val (runner, store) = runner()
        remote.failWith = IOException("offline")

        assertThat(runner.run(BackupTrigger.SCHEDULED)).isEqualTo(RunOutcome.Failed("No connection to Google Drive", retry = true))
        val since = store.state.value.failingSince
        assertThat(since).isEqualTo(clock.instant())
        assertThat(alerts.log).isEmpty()

        later(24)
        runner.run(BackupTrigger.SCHEDULED)
        assertThat(alerts.log).isEmpty() // exactly twice the interval: not yet
        later(1)
        runner.run(BackupTrigger.SCHEDULED)
        assertThat(alerts.log).containsExactly("failing: No connection to Google Drive")
        assertThat(store.state.value.failingSince).isEqualTo(since)

        remote.failWith = null
        later(12)
        runner.run(BackupTrigger.SCHEDULED)
        assertThat(store.state.value.failingSince).isNull()
        assertThat(alerts.log.last()).isEqualTo("clear")
    }

    @Test fun googleWantingConsentStopsAndAsksTheUser() = runTest {
        val (runner, store) = runner()
        remote.failWith = NeedsConsentException()

        assertThat(runner.run(BackupTrigger.SCHEDULED)).isEqualTo(RunOutcome.NeedsConsent)

        assertThat(store.state.value.needsConsent).isTrue()
        assertThat(store.state.value.history.single().message).contains("approve")
        assertThat(alerts.log).containsExactly("consent")
    }

    @Test fun aFullDriveSaysSoAndIsNotRetried() = runTest {
        val (runner, _) = runner()
        remote.failWith = DriveHttpException(403, "Drive call failed: 403 storageQuotaExceeded")

        assertThat(runner.run(BackupTrigger.SCHEDULED)).isEqualTo(RunOutcome.Failed("Your Google Drive is full", retry = false))
    }

    @Test fun driveBeingBusyIsRetried() = runTest {
        val (runner, _) = runner()
        remote.failWith = DriveHttpException(503, "Drive call failed: 503 backendError")

        assertThat((runner.run(BackupTrigger.SCHEDULED) as RunOutcome.Failed).retry).isTrue()
    }

    @Test fun retentionPrunesOnlyRozBudgetsOwnBackups() = runTest {
        val (runner, _) = runner(CloudBackupState(connected = true, frequency = BackupFrequency.DAILY))
        val old = clock.instant() - Duration.ofDays(400)
        fun ours(id: String, at: Instant) = DriveFile(id, "rozbudget-backup-$id.rozbudget", "10", at.toString(), appProperties = mapOf("app" to "rozbudget"))
        remote.files += ours("jan-a", old)
        remote.files += ours("jan-b", old + Duration.ofDays(1)) // same month as jan-a, newer: kept
        remote.files += DriveFile("notes", "my notes.txt", "10", old.toString()) // not a backup
        remote.files += DriveFile("copy", "rozbudget-backup-copy.rozbudget", "10", old.toString()) // no tag: a copy the user made

        runner.run(BackupTrigger.SCHEDULED)

        assertThat(remote.deleted).containsExactly("jan-a")
        assertThat(remote.files.map { it.id }).containsAtLeast("jan-b", "notes", "copy")
    }
}
