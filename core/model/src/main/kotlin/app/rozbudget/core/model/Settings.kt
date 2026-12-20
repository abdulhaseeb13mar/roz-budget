package app.rozbudget.core.model

enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** PHONE = 1-2-3 on the top row (like the dialer); CALCULATOR = 7-8-9 on top. */
enum class KeypadLayout { PHONE, CALCULATOR }

/** What opening the app from the launcher shows first. */
enum class StartScreen { HOME, ADD_EXPENSE }

/** WESTERN = 1,250,000 · SOUTH_ASIAN = 12,50,000 */
enum class DigitGrouping { WESTERN, SOUTH_ASIAN }

/**
 * The defaults are the app's original money format, kept for installs that saved none (T79).
 * A fresh install starts in its region's currency instead (`Currencies.defaultFormat`).
 */
data class MoneyFormat(
    val currencyCode: String = "PKR",
    val symbol: String = "Rs",
    val showDecimals: Boolean = false,
    val grouping: DigitGrouping = DigitGrouping.WESTERN,
)

data class UserSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val moneyFormat: MoneyFormat = MoneyFormat(),
    val periodConfig: PeriodConfig = PeriodConfig(),
    val keypadLayout: KeypadLayout = KeypadLayout.PHONE,
    val openAppOn: StartScreen = StartScreen.HOME,
    val onboardingCompleted: Boolean = false,
)
