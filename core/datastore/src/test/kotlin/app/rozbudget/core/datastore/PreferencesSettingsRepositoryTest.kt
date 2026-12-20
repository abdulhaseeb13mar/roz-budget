package app.rozbudget.core.datastore

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import app.rozbudget.core.domain.money.HomeRegion
import app.rozbudget.core.model.DigitGrouping
import app.rozbudget.core.model.KeypadLayout
import app.rozbudget.core.model.MoneyFormat
import app.rozbudget.core.model.StartScreen
import app.rozbudget.core.model.ThemeMode
import app.rozbudget.core.model.UserSettings
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.time.DayOfWeek
import java.time.Month

class PreferencesSettingsRepositoryTest {
    @get:Rule val tmp = TemporaryFolder()

    private var regionLookups = 0

    private fun TestScope.repo(name: String = "s", countries: List<String> = listOf("PK")) = PreferenceDataStoreFactory.create(
        scope = backgroundScope.let { it },
        produceFile = { tmp.root.resolve("$name.preferences_pb") },
    ).let {
        PreferencesSettingsRepository(
            it,
            HomeRegion {
                regionLookups++
                countries
            },
        ) to it
    }

    @Test fun defaultsWhenEmpty() = runTest(UnconfinedTestDispatcher()) {
        val (repo, _) = repo()
        assertThat(repo.settings.first()).isEqualTo(UserSettings())
    }

    @Test fun roundTripsEveryField() = runTest(UnconfinedTestDispatcher()) {
        val (repo, _) = repo()
        val custom = UserSettings(
            themeMode = ThemeMode.DARK,
            moneyFormat = UserSettings().moneyFormat.copy(showDecimals = true, grouping = DigitGrouping.SOUTH_ASIAN, symbol = "₨"),
            periodConfig = UserSettings().periodConfig.copy(
                weekStart = DayOfWeek.SUNDAY,
                weekendDays = setOf(DayOfWeek.FRIDAY, DayOfWeek.SATURDAY),
                monthStartDay = 25,
                yearStartMonth = Month.JULY,
            ),
            keypadLayout = KeypadLayout.CALCULATOR,
            openAppOn = StartScreen.ADD_EXPENSE,
            onboardingCompleted = true,
        )
        repo.update { custom }
        assertThat(repo.settings.first()).isEqualTo(custom)
        repo.update { it.copy(themeMode = ThemeMode.LIGHT) }
        assertThat(repo.settings.first()).isEqualTo(custom.copy(themeMode = ThemeMode.LIGHT))
    }

    @Test fun badValuesFallBackFieldByField() = runTest(UnconfinedTestDispatcher()) {
        val (repo, store) = repo()
        store.edit {
            it[PreferencesSettingsRepository.THEME] = "PURPLE"
            it[PreferencesSettingsRepository.MONTH_START] = 45
            it[PreferencesSettingsRepository.WEEKEND] = setOf("SATURDAY", "FUNDAY")
            it[PreferencesSettingsRepository.KEYPAD] = KeypadLayout.CALCULATOR.name
        }
        val s = repo.settings.first()
        assertThat(s.themeMode).isEqualTo(ThemeMode.SYSTEM)
        assertThat(s.periodConfig.monthStartDay).isEqualTo(1)
        assertThat(s.periodConfig.weekendDays).containsExactly(DayOfWeek.SATURDAY)
        assertThat(s.keypadLayout).isEqualTo(KeypadLayout.CALCULATOR)
    }

    @Test fun freshInstallStartsInTheRegionsCurrency() = runTest(UnconfinedTestDispatcher()) {
        val (repo, _) = repo(countries = listOf("US"))
        assertThat(repo.settings.first().moneyFormat).isEqualTo(MoneyFormat("USD", "$", showDecimals = true, grouping = DigitGrouping.WESTERN))
        val (japan, _) = repo("jp", countries = listOf("JP", "US"))
        assertThat(japan.settings.first().moneyFormat.currencyCode).isEqualTo("JPY")
    }

    @Test fun theFirstWriteSavesTheRegionsCurrency() = runTest(UnconfinedTestDispatcher()) {
        val (repo, store) = repo(countries = listOf("IN"))
        repo.update { it.copy(onboardingCompleted = true) }
        assertThat(store.data.first()[PreferencesSettingsRepository.CURRENCY]).isEqualTo("INR")
        assertThat(repo.settings.first().moneyFormat).isEqualTo(MoneyFormat("INR", "₹", showDecimals = false, grouping = DigitGrouping.SOUTH_ASIAN))
    }

    @Test fun anInstallFromBeforeT79KeepsRupees() = runTest(UnconfinedTestDispatcher()) {
        // Onboarded, but no currency saved: an older install. Its money must not move to the region's.
        val (repo, store) = repo(countries = listOf("US"))
        store.edit { it[PreferencesSettingsRepository.ONBOARDED] = true }
        assertThat(repo.settings.first().moneyFormat).isEqualTo(MoneyFormat())
        assertThat(regionLookups).isEqualTo(0)
    }

    @Test fun aSavedCurrencyWinsAndTheRegionIsNeverAsked() = runTest(UnconfinedTestDispatcher()) {
        val (repo, store) = repo(countries = listOf("US"))
        store.edit {
            it[PreferencesSettingsRepository.CURRENCY] = "EUR"
            it[PreferencesSettingsRepository.SYMBOL] = "€"
        }
        assertThat(repo.settings.first().moneyFormat.currencyCode).isEqualTo("EUR")
        assertThat(repo.settings.first().moneyFormat.symbol).isEqualTo("€")
        assertThat(regionLookups).isEqualTo(0)
    }

    @Test fun theRegionIsAskedOnce() = runTest(UnconfinedTestDispatcher()) {
        val (repo, _) = repo(countries = listOf("DE"))
        repeat(3) { repo.settings.first() }
        repo.update { it.copy(themeMode = ThemeMode.DARK) }
        assertThat(repo.settings.first().moneyFormat.symbol).isEqualTo("€")
        assertThat(regionLookups).isEqualTo(1)
    }
}
