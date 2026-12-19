package app.rozbudget.core.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import app.rozbudget.core.domain.repository.SettingsRepository
import app.rozbudget.core.model.KeypadLayout
import app.rozbudget.core.model.MoneyFormat
import app.rozbudget.core.model.PeriodConfig
import app.rozbudget.core.model.StartScreen
import app.rozbudget.core.model.UserSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.io.IOException
import java.time.DayOfWeek
import java.time.Month
import javax.inject.Inject
import javax.inject.Singleton

/**
 * User settings in a Preferences DataStore. Unknown or corrupt values fall back to defaults
 * field by field, so one bad key never resets everything.
 */
@Singleton
class PreferencesSettingsRepository @Inject constructor(private val store: DataStore<Preferences>) : SettingsRepository {

    override val settings: Flow<UserSettings> = store.data
        .catch { if (it is IOException) emit(androidx.datastore.preferences.core.emptyPreferences()) else throw it }
        .map(::read)
        .distinctUntilChanged()

    override suspend fun update(transform: (UserSettings) -> UserSettings) {
        store.edit { prefs ->
            val updated = transform(read(prefs))
            write(prefs, updated)
        }
    }

    internal companion object Keys {
        val THEME = stringPreferencesKey("theme_mode")
        val CURRENCY = stringPreferencesKey("currency_code")
        val SYMBOL = stringPreferencesKey("currency_symbol")
        val DECIMALS = booleanPreferencesKey("show_decimals")
        val GROUPING = stringPreferencesKey("digit_grouping")
        val WEEK_START = stringPreferencesKey("week_start")
        val WEEKEND = stringSetPreferencesKey("weekend_days")
        val MONTH_START = intPreferencesKey("month_start_day")
        val YEAR_START = stringPreferencesKey("year_start_month")
        val KEYPAD = stringPreferencesKey("keypad_layout")
        val ONBOARDED = booleanPreferencesKey("onboarding_completed")
        val OPEN_ON = stringPreferencesKey("open_app_on")

        inline fun <reified E : Enum<E>> enumOr(value: String?, default: E): E = value?.let { v -> enumValues<E>().firstOrNull { it.name == v } } ?: default

        fun read(p: Preferences): UserSettings {
            val d = UserSettings()
            val weekend = p[WEEKEND]?.mapNotNull { v -> DayOfWeek.entries.firstOrNull { it.name == v } }?.toSet()
            return UserSettings(
                themeMode = enumOr(p[THEME], d.themeMode),
                moneyFormat = MoneyFormat(
                    currencyCode = p[CURRENCY] ?: d.moneyFormat.currencyCode,
                    symbol = p[SYMBOL] ?: d.moneyFormat.symbol,
                    showDecimals = p[DECIMALS] ?: d.moneyFormat.showDecimals,
                    grouping = enumOr(p[GROUPING], d.moneyFormat.grouping),
                ),
                periodConfig = PeriodConfig(
                    weekStart = enumOr(p[WEEK_START], d.periodConfig.weekStart),
                    weekendDays = weekend ?: d.periodConfig.weekendDays,
                    monthStartDay = p[MONTH_START]?.takeIf { it in 1..31 } ?: d.periodConfig.monthStartDay,
                    yearStartMonth = enumOr<Month>(p[YEAR_START], d.periodConfig.yearStartMonth),
                ),
                keypadLayout = enumOr<KeypadLayout>(p[KEYPAD], d.keypadLayout),
                openAppOn = enumOr<StartScreen>(p[OPEN_ON], d.openAppOn),
                onboardingCompleted = p[ONBOARDED] ?: d.onboardingCompleted,
            )
        }

        fun write(p: MutablePreferences, s: UserSettings) {
            p[THEME] = s.themeMode.name
            p[CURRENCY] = s.moneyFormat.currencyCode
            p[SYMBOL] = s.moneyFormat.symbol
            p[DECIMALS] = s.moneyFormat.showDecimals
            p[GROUPING] = s.moneyFormat.grouping.name
            p[WEEK_START] = s.periodConfig.weekStart.name
            p[WEEKEND] = s.periodConfig.weekendDays.map { it.name }.toSet()
            p[MONTH_START] = s.periodConfig.monthStartDay
            p[YEAR_START] = s.periodConfig.yearStartMonth.name
            p[KEYPAD] = s.keypadLayout.name
            p[ONBOARDED] = s.onboardingCompleted
            p[OPEN_ON] = s.openAppOn.name
        }
    }
}
