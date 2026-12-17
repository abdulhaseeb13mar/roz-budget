package app.spendly.core.model

enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** PHONE = 1-2-3 on the top row (like the dialer); CALCULATOR = 7-8-9 on top. */
enum class KeypadLayout { PHONE, CALCULATOR }

/** WESTERN = 1,250,000 · SOUTH_ASIAN = 12,50,000 */
enum class DigitGrouping { WESTERN, SOUTH_ASIAN }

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
    val onboardingCompleted: Boolean = false,
)
