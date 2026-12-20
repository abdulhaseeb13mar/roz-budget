package app.rozbudget.feature.onboarding

import app.rozbudget.core.domain.backup.BackupException
import app.rozbudget.core.domain.backup.BackupImportOutcome
import app.rozbudget.core.domain.backup.BackupImportPreview
import app.rozbudget.core.domain.backup.BackupService
import app.rozbudget.core.domain.backup.BackupSummary
import app.rozbudget.core.domain.backup.ExportedBackup
import app.rozbudget.core.domain.backup.RestoreOutcome
import app.rozbudget.core.domain.category.CategorySeeder
import app.rozbudget.core.testing.FakeSettingsRepository
import app.rozbudget.core.testing.MainDispatcherRule
import app.rozbudget.core.ui.AppMessages
import app.rozbudget.core.ui.UserMessage
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import java.time.Instant

class WelcomeViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private class FakeBackups(val summary: BackupSummary?, val fail: Boolean = false) : BackupService {
        var restores = 0
        override suspend fun exportForSharing(): ExportedBackup = error("unused")
        override suspend fun createBackup(): app.rozbudget.core.domain.backup.CreatedBackup = error("unused")
        override suspend fun previousInstallSnapshot() = summary
        override suspend fun restorePreviousInstall(): RestoreOutcome {
            restores++
            if (fail) throw BackupException("This backup is damaged (checksum mismatch)")
            return RestoreOutcome(60, 3_912, summariesVerified = true)
        }
        override suspend fun inspectFile(uri: String): BackupImportPreview = error("unused")
        override suspend fun importFile(preview: BackupImportPreview, replace: Boolean): BackupImportOutcome = error("unused")
        override suspend fun safetyCopy(): BackupSummary? = null
        override suspend fun undoReplace(): BackupImportOutcome = error("unused")
    }

    private class FakeSeeder : CategorySeeder {
        var calls = 0
        override suspend fun seedDefaultsIfEmpty(): Int {
            calls++
            return 47
        }
    }

    private val settings = FakeSettingsRepository()
    private val messages = AppMessages()
    private val summary = BackupSummary(Instant.parse("2026-12-17T10:00:00Z"), "0.1.0", 60, 3_912)

    @Test fun noSnapshotNoOffer() = runTest(main.dispatcher) {
        val vm = WelcomeViewModel(FakeBackups(null), FakeSeeder(), settings, messages)
        assertThat(vm.deviceBackup.value).isEqualTo(DeviceBackupOffer.None)
    }

    @Test fun offersAndRestores() = runTest(main.dispatcher) {
        val posted = mutableListOf<UserMessage>()
        val job = launch { messages.messages.collect { posted += it } }
        val backups = FakeBackups(summary)
        val vm = WelcomeViewModel(backups, FakeSeeder(), settings, messages)
        val offer = vm.deviceBackup.value as DeviceBackupOffer.Available
        assertThat(offer.description).contains("3,912 records")
        var done = false
        vm.restore { done = true }
        assertThat(done).isTrue()
        assertThat(backups.restores).isEqualTo(1)
        assertThat(posted.single().text).isEqualTo("Restored 3,912 records")
        job.cancel()
    }

    @Test fun failedRestoreExplainsAndAllowsRetry() = runTest(main.dispatcher) {
        val backups = FakeBackups(summary, fail = true)
        val vm = WelcomeViewModel(backups, FakeSeeder(), settings, messages)
        var done = false
        vm.restore { done = true }
        assertThat(done).isFalse()
        assertThat((vm.deviceBackup.value as DeviceBackupOffer.Failed).message).contains("checksum")
        vm.restore { done = true }
        assertThat(backups.restores).isEqualTo(2)
    }

    @Test fun startFreshSeedsAndCompletesOnboarding() = runTest(main.dispatcher) {
        val seeder = FakeSeeder()
        var done = false
        WelcomeViewModel(FakeBackups(null), seeder, settings, messages).startFresh { done = true }
        assertThat(seeder.calls).isEqualTo(1)
        assertThat(done).isTrue()
        assertThat(settings.state.value.onboardingCompleted).isTrue()
    }

    @Test fun showsTheCurrencyAndChangesIt() = runTest(main.dispatcher) {
        val vm = WelcomeViewModel(FakeBackups(null), FakeSeeder(), settings, messages)
        assertThat(vm.money.value?.currencyCode).isEqualTo("PKR")
        vm.setCurrency("EUR")
        assertThat(vm.money.value?.currencyCode).isEqualTo("EUR")
        assertThat(vm.money.value?.symbol).isEqualTo("€")
        assertThat(vm.money.value?.showDecimals).isTrue()
        vm.startFresh {}
        assertThat(settings.state.value.moneyFormat.currencyCode).isEqualTo("EUR")
        assertThat(settings.state.value.onboardingCompleted).isTrue()
    }
}
