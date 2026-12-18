package app.spendly.feature.settings

import app.spendly.core.domain.AppInfo
import app.spendly.core.domain.backup.BackupImportOutcome
import app.spendly.core.domain.backup.BackupImportPreview
import app.spendly.core.domain.backup.BackupService
import app.spendly.core.domain.backup.BackupSummary
import app.spendly.core.domain.backup.ExportedBackup
import app.spendly.core.domain.backup.RestoreOutcome
import app.spendly.core.domain.repository.SummaryRepository
import app.spendly.core.model.CategoryTotal
import app.spendly.core.model.DailyCategoryTotal
import app.spendly.core.model.DateRange
import app.spendly.core.model.DigitGrouping
import app.spendly.core.model.ThemeMode
import app.spendly.core.testing.FakeLedger
import app.spendly.core.testing.FakeSettingsRepository
import app.spendly.core.testing.MainDispatcherRule
import app.spendly.core.ui.AppMessages
import app.spendly.core.ui.UserMessage
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import java.time.DayOfWeek
import java.time.Instant
import java.time.Month

class SettingsViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private class FakeSummaries(var healthy: Boolean) : SummaryRepository {
        var rebuilds = 0
        override fun observeDaily(range: DateRange): Flow<List<DailyCategoryTotal>> = emptyFlow()
        override suspend fun daily(range: DateRange): List<DailyCategoryTotal> = emptyList()
        override fun observeByCategory(range: DateRange): Flow<List<CategoryTotal>> = emptyFlow()
        override suspend fun rebuild(): Int {
            rebuilds++
            healthy = true
            return 0
        }
        override suspend fun verify(): Boolean = healthy
    }

    private val repo = FakeSettingsRepository()
    private val messages = AppMessages()
    private class FakeBackups : BackupService {
        override suspend fun exportForSharing() =
            ExportedBackup("content://x/spendly-backup.spendly", "spendly-backup.spendly", 10, BackupSummary(Instant.EPOCH, "0.1.0", 3, 42))
        override suspend fun previousInstallSnapshot(): BackupSummary? = null
        override suspend fun restorePreviousInstall(): RestoreOutcome = error("unused")
        override suspend fun inspectFile(uri: String): BackupImportPreview = error("unused")
        override suspend fun importFile(preview: BackupImportPreview, replace: Boolean): BackupImportOutcome = error("unused")
        override suspend fun safetyCopy(): BackupSummary? = null
        override suspend fun undoReplace(): BackupImportOutcome = error("unused")
    }

    private fun vm(summaries: SummaryRepository = FakeSummaries(true)) =
        SettingsViewModel(repo, summaries, FakeLedger(), messages, FakeBackups(), AppInfo("0.1.0", 1, true, "app.spendly.dev"))

    @Test fun exportOpensShareSheetOnce() = runTest(main.dispatcher) {
        val vm = vm()
        vm.exportBackup()
        val request = vm.shareRequests.first()
        assertThat(request.fileName).isEqualTo("spendly-backup.spendly")
        assertThat(request.description).isEqualTo("42 records")
        assertThat(vm.exportRunning.value).isFalse()
    }

    @Test fun editsAreValidatedAndPersisted() = runTest(main.dispatcher) {
        val vm = vm()
        vm.setTheme(ThemeMode.DARK)
        vm.setGrouping(DigitGrouping.SOUTH_ASIAN)
        vm.setSymbol("  ₨  ")
        vm.setSymbol("   ") // ignored
        vm.setMonthStartDay(25)
        vm.setMonthStartDay(40) // ignored
        vm.setWeekendDays(setOf(DayOfWeek.FRIDAY))
        vm.setYearStartMonth(Month.JULY)
        val s = repo.state.value
        assertThat(s.themeMode).isEqualTo(ThemeMode.DARK)
        assertThat(s.moneyFormat.grouping).isEqualTo(DigitGrouping.SOUTH_ASIAN)
        assertThat(s.moneyFormat.symbol).isEqualTo("₨")
        assertThat(s.periodConfig.monthStartDay).isEqualTo(25)
        assertThat(s.periodConfig.weekendDays).containsExactly(DayOfWeek.FRIDAY)
        assertThat(s.periodConfig.yearStartMonth).isEqualTo(Month.JULY)
    }

    @Test fun healthCheckRebuildsWhenOutOfDate() = runTest(main.dispatcher) {
        val posted = mutableListOf<UserMessage>()
        val job = launch { messages.messages.collect { posted += it } }
        val summaries = FakeSummaries(healthy = false)
        vm(summaries).runHealthCheck()
        assertThat(summaries.rebuilds).isEqualTo(1)
        assertThat(posted.single().text).contains("rebuilt")
        vm(summaries).runHealthCheck()
        assertThat(posted.last().text).startsWith("All good")
        job.cancel()
    }
}
