package app.rozbudget.feature.settings

import app.rozbudget.core.domain.backup.BackupSummary
import app.rozbudget.core.domain.backup.cloud.BackupFrequency
import app.rozbudget.core.domain.backup.cloud.BackupRun
import app.rozbudget.core.domain.backup.cloud.CloudBackupFile
import app.rozbudget.core.domain.backup.cloud.CloudBackupState
import app.rozbudget.core.domain.backup.cloud.ConnectOutcome
import app.rozbudget.core.domain.backup.cloud.RunOutcome
import app.rozbudget.core.domain.time.FixedClock
import app.rozbudget.core.testing.FakeCloudBackups
import app.rozbudget.core.testing.MainDispatcherRule
import app.rozbudget.core.ui.AppMessages
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import java.time.Duration
import java.time.LocalDateTime
import java.time.ZoneId

class BackupViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val zone = ZoneId.of("Asia/Karachi")
    private val clock = FixedClock.at(LocalDateTime.of(2026, 12, 18, 21, 0), zone)
    private val now = clock.instant()
    private val cloud = FakeCloudBackups()
    private val backups = FakeBackupService()
    private val messages = AppMessages()

    private val posted = mutableListOf<String>()

    private fun TestScope.vm(): BackupViewModel {
        backgroundScope.launch { messages.messages.collect { posted += it.text } }
        return BackupViewModel(cloud, backups, clock, messages)
    }

    private fun describe(s: CloudBackupState) = BackupViewModel.describe(s, now, zone)

    // ---- Status (§10.4: last backup, next due, last error) ----

    @Test fun offExplainsWhatConnectingDoes() {
        val ui = describe(CloudBackupState())
        assertThat(ui.connected).isFalse()
        assertThat(ui.headline).isEqualTo("Off")
        assertThat(ui.detail).contains("only the files it creates")
    }

    @Test fun showsLastAndNextBackup() {
        val ui = describe(CloudBackupState(connected = true, lastSuccessAt = now - Duration.ofHours(3)))
        assertThat(ui.headline).isEqualTo("Last backup today, 6:00 pm")
        assertThat(ui.detail).isEqualTo("Next around tomorrow, 6:00 am")
        assertThat(ui.problem).isFalse()
    }

    @Test fun anOverdueBackupWaitsForTheNetwork() {
        val ui = describe(CloudBackupState(connected = true, lastSuccessAt = now - Duration.ofDays(2)))
        assertThat(ui.headline).isEqualTo("Last backup Wed, 16 Dec, 9:00 pm")
        assertThat(ui.detail).isEqualTo("Next as soon as the phone is online")
    }

    @Test fun failuresShowSinceWhenAndTheLastError() {
        val since = now - Duration.ofHours(30)
        val ui = describe(
            CloudBackupState(
                connected = true,
                lastSuccessAt = since - Duration.ofHours(1),
                failingSince = since,
                history = listOf(BackupRun(now, BackupRun.Result.FAILED, message = "No connection to Google Drive")),
            ),
        )
        assertThat(ui.problem).isTrue()
        assertThat(ui.detail).isEqualTo("Not working since yesterday, 3:00 pm: No connection to Google Drive. Roz Budget keeps trying.")
        assertThat(ui.history.single().failed).isTrue()
    }

    @Test fun consentNeededAsksToReconnect() {
        val ui = describe(CloudBackupState(connected = true, needsConsent = true, failingSince = now))
        assertThat(ui.needsConsent).isTrue()
        assertThat(ui.problem).isTrue()
        assertThat(ui.detail).contains("Reconnect")
    }

    @Test fun historyAndFileLabels() {
        assertThat(BackupViewModel.historyRow(BackupRun(now, BackupRun.Result.UPLOADED, 245_300), now, zone))
            .isEqualTo(HistoryRow("Today, 9:00 pm", "Backed up · 245 KB", failed = false))
        assertThat(BackupViewModel.historyRow(BackupRun(now - Duration.ofDays(1), BackupRun.Result.UNCHANGED), now, zone).text)
            .isEqualTo("Checked: no changes")
        val file = CloudBackupFile("f", "rozbudget-backup-x.rozbudget", now - Duration.ofDays(400), 1_250_000, records = 1_234)
        val row = BackupViewModel.fileRow(file, now, zone)
        assertThat(row.title).isEqualTo("Thu, 13 Nov 2025, 9:00 pm")
        assertThat(row.detail).isEqualTo("1,234 records · 1.3 MB")
        assertThat(BackupViewModel.sizeLabel(999)).isEqualTo("999 bytes")
    }

    // ---- Actions ----

    @Test fun connectingAsksForNotificationsAndConfirms() = runTest(main.dispatcher) {
        val vm = vm()
        backgroundScope.launch { vm.state.collect {} }

        vm.connect()

        assertThat(vm.eventFlow.first()).isEqualTo(BackupEvent.AskNotifications)
        assertThat(vm.state.value.connected).isTrue()
        assertThat(posted).containsExactly("Google Drive connected")
        assertThat(vm.state.value.busy).isNull()
    }

    @Test fun cancellingConsentChangesNothing() = runTest(main.dispatcher) {
        cloud.connectOutcome = ConnectOutcome.Cancelled
        val vm = vm()
        backgroundScope.launch { vm.state.collect {} }

        vm.connect()

        assertThat(vm.state.value.connected).isFalse()
        assertThat(posted).isEmpty()
    }

    @Test fun backUpNowReportsTheOutcome() = runTest(main.dispatcher) {
        val vm = vm()
        vm.backUpNow()
        assertThat(posted.last()).isEqualTo("Backed up to Google Drive")
        cloud.runOutcome = RunOutcome.Unchanged
        vm.backUpNow()
        assertThat(posted.last()).contains("nothing changed")
        cloud.runOutcome = RunOutcome.Failed("Your Google Drive is full", retry = false)
        vm.backUpNow()
        assertThat(posted.last()).isEqualTo("Backup failed: Your Google Drive is full")
    }

    @Test fun restoringDownloadsTheChosenBackupAndOpensThePreview() = runTest(main.dispatcher) {
        val file = CloudBackupFile("f1", "rozbudget-backup-a.rozbudget", now, 2_000, 12)
        cloud.files = listOf(file)
        val vm = vm()

        vm.openRestoreList()
        val list = vm.restoreList.value as RestoreList.Loaded
        assertThat(list.rows.single().detail).isEqualTo("12 records · 2 KB")

        vm.restoreFrom(file)
        assertThat(vm.restoreList.value).isNull()
        assertThat(vm.eventFlow.first()).isEqualTo(BackupEvent.OpenImport("file:///cache/rozbudget-backup-a.rozbudget"))
        assertThat(cloud.downloaded).containsExactly("f1")
    }

    @Test fun aDriveErrorShowsInTheList() = runTest(main.dispatcher) {
        cloud.listError = IllegalStateException("Google Drive is busy")
        val vm = vm()
        vm.openRestoreList()
        assertThat(vm.restoreList.value).isEqualTo(RestoreList.Failed("Google Drive is busy"))
    }

    @Test fun exportOpensTheShareSheet() = runTest(main.dispatcher) {
        val vm = vm()
        vm.exportFile()
        val share = vm.eventFlow.first() as BackupEvent.Share
        assertThat(share.request.fileName).isEqualTo("rozbudget-backup.rozbudget")
        assertThat(share.request.description).isEqualTo("42 records")
    }

    @Test fun theUndoRowAppearsOnlyWithASafetyCopy() = runTest(main.dispatcher) {
        val vm = vm()
        backgroundScope.launch { vm.state.collect {} }
        assertThat(vm.state.value.safetyCopy).isNull()

        backups.safety = BackupSummary(now - Duration.ofMinutes(5), "0.4.0", 40, 1_610)
        vm.refreshSafetyCopy()
        assertThat(vm.state.value.safetyCopy).isEqualTo("Kept today, 8:55 pm · 1,610 records")
    }

    @Test fun frequencyChangesGoToDrive() = runTest(main.dispatcher) {
        val vm = vm()
        vm.setFrequency(BackupFrequency.WEEKLY)
        assertThat(cloud.state.value.frequency).isEqualTo(BackupFrequency.WEEKLY)
    }
}
