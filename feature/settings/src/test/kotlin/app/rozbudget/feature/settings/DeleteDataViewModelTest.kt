package app.rozbudget.feature.settings

import app.rozbudget.core.domain.backup.cloud.CloudBackupState
import app.rozbudget.core.domain.backup.cloud.RunOutcome
import app.rozbudget.core.testing.FakeCloudBackups
import app.rozbudget.core.testing.MainDispatcherRule
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test

class DeleteDataViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val cloud = FakeCloudBackups()
    private val eraser = FakeEraser()

    private fun TestScope.vm() = DeleteDataViewModel(cloud, FakeBackupService(), eraser).also { vm ->
        backgroundScope.launch { vm.state.collect {} }
    }

    @Test fun driveIsOfferedOnlyWhenConnected() = runTest(main.dispatcher) {
        val vm = vm()
        assertThat(vm.state.value.driveConnected).isFalse()
        cloud.state.value = CloudBackupState(connected = true)
        assertThat(vm.state.value.driveConnected).isTrue()
    }

    @Test fun aDriveBackupUnlocksDeleting() = runTest(main.dispatcher) {
        cloud.state.value = CloudBackupState(connected = true)
        val vm = vm()
        assertThat(vm.state.value.backedUp).isNull()

        vm.backUpToDrive()

        assertThat(vm.state.value.backedUp).isEqualTo("Backed up to Google Drive")
        assertThat(vm.state.value.busy).isNull()
    }

    @Test fun aFailedDriveBackupSaysSoAndKeepsDeletingLocked() = runTest(main.dispatcher) {
        cloud.state.value = CloudBackupState(connected = true)
        cloud.runOutcome = RunOutcome.Failed("No connection to Google Drive", retry = true)
        val vm = vm()

        vm.backUpToDrive()

        assertThat(vm.state.value.backedUp).isNull()
        assertThat(vm.state.value.error).isEqualTo("Drive backup failed: No connection to Google Drive. Save a backup file instead.")
    }

    @Test fun savingAFileOpensTheShareSheetAndUnlocksDeleting() = runTest(main.dispatcher) {
        val vm = vm()
        vm.saveFile()
        assertThat(vm.shareRequests.first().fileName).isEqualTo("rozbudget-backup.rozbudget")
        assertThat(vm.state.value.backedUp).startsWith("Backup file made: rozbudget-backup.rozbudget")
    }

    @Test fun deletingErases() = runTest(main.dispatcher) {
        val vm = vm()
        vm.deleteEverything()
        assertThat(eraser.erased).isTrue()
    }
}
