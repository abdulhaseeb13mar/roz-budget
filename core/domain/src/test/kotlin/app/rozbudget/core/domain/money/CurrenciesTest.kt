package app.rozbudget.core.domain.money

import app.rozbudget.core.model.DigitGrouping
import app.rozbudget.core.model.MoneyFormat
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.util.Locale

class CurrenciesTest {
    @Test fun tableIsWellFormed() {
        assertThat(Currencies.all.size).isAtLeast(150)
        Currencies.all.forEach {
            assertThat(it.code).matches("[A-Z]{3}")
            assertThat(it.symbol).isNotEmpty()
            assertThat(it.symbol.length).isAtMost(4) // the Currency symbol setting keeps four characters
        }
        assertThat(Currencies.all.map { it.code }).containsNoDuplicates()
        assertThat(Currencies.info(Currencies.FALLBACK)).isNotNull()
    }

    @Test fun countriesMapToTheirCurrency() {
        assertThat(Currencies.forCountry("PK")).isEqualTo("PKR")
        assertThat(Currencies.forCountry("us")).isEqualTo("USD")
        assertThat(Currencies.forCountry(" jp ")).isEqualTo("JPY")
        assertThat(Currencies.forCountry("DE")).isEqualTo("EUR")
        assertThat(Currencies.forCountry("AE")).isEqualTo("AED")
        assertThat(Currencies.forCountry("IN")).isEqualTo("INR")
        // Bulgaria uses the euro from 2026; older currency data still says BGN.
        assertThat(Currencies.forCountry("BG")).isEqualTo("EUR")
    }

    @Test fun unknownOrInvalidCountriesGiveNothing() {
        listOf("", "X", "USA", "12", "AQ", "ZZ").forEach { assertThat(Currencies.forCountry(it)).isNull() }
    }

    @Test fun freshInstallUsesTheFirstKnownCountry() {
        assertThat(
            Currencies.defaultFormat(listOf("", "ZZ", "pk", "US")),
        ).isEqualTo(MoneyFormat("PKR", "Rs", showDecimals = false, grouping = DigitGrouping.WESTERN))
        assertThat(Currencies.defaultFormat(listOf("US"))).isEqualTo(MoneyFormat("USD", "$", showDecimals = true, grouping = DigitGrouping.WESTERN))
        assertThat(Currencies.defaultFormat(listOf("JP"))).isEqualTo(MoneyFormat("JPY", "¥", showDecimals = false, grouping = DigitGrouping.WESTERN))
        assertThat(Currencies.defaultFormat(listOf("IN"))).isEqualTo(MoneyFormat("INR", "₹", showDecimals = false, grouping = DigitGrouping.SOUTH_ASIAN))
        assertThat(Currencies.defaultFormat(listOf("FR")).symbol).isEqualTo("€")
    }

    @Test fun noKnownCountryFallsBackToDollars() {
        assertThat(Currencies.defaultFormat(emptyList()).currencyCode).isEqualTo("USD")
        assertThat(Currencies.defaultFormat(listOf("AQ")).currencyCode).isEqualTo("USD")
    }

    @Test fun pickingACurrencyBringsItsSymbolAndDecimals() {
        val rupees = MoneyFormat("PKR", "Rs", showDecimals = false, grouping = DigitGrouping.SOUTH_ASIAN)
        assertThat(Currencies.switchTo(rupees, "usd")).isEqualTo(MoneyFormat("USD", "$", showDecimals = true, grouping = DigitGrouping.SOUTH_ASIAN))
        assertThat(Currencies.switchTo(rupees, "JPY")).isEqualTo(rupees.copy(currencyCode = "JPY", symbol = "¥"))
    }

    @Test fun rePickingTheSameCurrencyKeepsTheUsersChoices() {
        val custom = MoneyFormat("PKR", "₨", showDecimals = true)
        assertThat(Currencies.switchTo(custom, "PKR")).isSameInstanceAs(custom)
        assertThat(Currencies.switchTo(custom, "QQQ")).isSameInstanceAs(custom)
    }

    @Test fun namesComeFromThePlatform() {
        assertThat(Currencies.displayName("PKR", Locale.US)).isEqualTo("Pakistani Rupee")
        assertThat(Currencies.displayName("QQQ", Locale.US)).isEqualTo("QQQ")
    }

    @Test fun searchMatchesNameCodeAndSymbolWithTheCurrentFirst() {
        assertThat(Currencies.search("", current = "PKR", locale = Locale.US).first().code).isEqualTo("PKR")
        assertThat(Currencies.search("", current = null, locale = Locale.US)).hasSize(Currencies.all.size)
        assertThat(Currencies.search("rupee", current = null, locale = Locale.US).map { it.code }).containsAtLeast("PKR", "INR", "LKR", "NPR")
        assertThat(Currencies.search("eur", current = null, locale = Locale.US).map { it.code }).contains("EUR")
        assertThat(Currencies.search("$", current = null, locale = Locale.US).map { it.code }).containsAtLeast("USD", "CAD", "AUD")
        assertThat(Currencies.search("zzzz", current = null, locale = Locale.US)).isEmpty()
    }
}
