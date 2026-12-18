package app.spendly.feature.settings

import app.spendly.core.domain.AppInfo
import app.spendly.core.domain.backup.cloud.CloudBackupState
import app.spendly.core.domain.repository.SummaryRepository
import app.spendly.core.domain.time.FixedClock
import app.spendly.core.model.CategoryTotal
import app.spendly.core.model.DailyCategoryTotal
import app.spendly.core.model.DateRange
import app.spendly.core.model.DigitGrouping
import app.spendly.core.model.ThemeMode
import app.spendly.core.testing.FakeCloudBackups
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
import java.time.LocalDateTime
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
    private val cloud = FakeCloudBackups()
    private val clock = FixedClock.at(LocalDateTime.of(2026, 12, 18, 21, 0))
    private val crashLog = FakeCrashLog()

    private fun vm(summaries: SummaryRepository = FakeSummaries(true)) =
        SettingsViewModel(repo, summaries, FakeLedger(), messages, cloud, clock, crashLog, AppInfo("0.1.0", 1, true, "app.spendly.dev"))

    @Test fun backupRowSummarisesDrive() = runTest(main.dispatcher) {
        val vm = vm()
        backgroundScope.launch { vm.backupSummary.collect {} }
        assertThat(vm.backupSummary.value).isEqualTo("Google Drive is off · backup files")

        cloud.state.value = CloudBackupState(connected = true)
        assertThat(vm.backupSummary.value).isEqualTo("Google Drive · first backup coming up")

        cloud.state.value = CloudBackupState(connected = true, lastSuccessAt = clock.instant().minusSeconds(3_600))
        assertThat(vm.backupSummary.value).isEqualTo("Google Drive · last backup today, 8:00 pm")

        cloud.state.value = cloud.state.value.copy(failingSince = clock.instant())
        assertThat(vm.backupSummary.value).isEqualTo("Google Drive · not working, tap to see why")
    }

    @Test fun crashLogIsCountedSharedAndCleared() = runTest(main.dispatcher) {
        crashLog.crashes = 2
        val vm = vm()
        vm.refreshCrashCount()
        assertThat(vm.crashCount.value).isEqualTo(2)

        vm.shareCrashLog()
        assertThat(vm.shareRequests.first().fileName).isEqualTo("spendly-crash-log.txt")

        vm.clearCrashLog()
        assertThat(vm.crashCount.value).isEqualTo(0)
        assertThat(crashLog.crashes).isEqualTo(0)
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
