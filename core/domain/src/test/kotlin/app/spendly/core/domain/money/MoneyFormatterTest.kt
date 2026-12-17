package app.spendly.core.domain.money

import app.spendly.core.model.DigitGrouping
import app.spendly.core.model.MoneyFormat
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class MoneyFormatterTest {
    private val pkr = MoneyFormat()
    private val southAsian = pkr.copy(grouping = DigitGrouping.SOUTH_ASIAN)
    private val decimals = pkr.copy(showDecimals = true)

    @Test fun `formats whole rupees with western grouping`() {
        assertThat(MoneyFormatter.format(125_000, pkr)).isEqualTo("Rs 1,250")
        assertThat(MoneyFormatter.format(0, pkr)).isEqualTo("Rs 0")
        assertThat(MoneyFormatter.format(14_000, pkr)).isEqualTo("Rs 140")
        assertThat(MoneyFormatter.format(21_670_000, pkr)).isEqualTo("Rs 216,700")
        assertThat(MoneyFormatter.format(1_434_290_000, pkr)).isEqualTo("Rs 14,342,900")
        assertThat(MoneyFormatter.format(-340_000, pkr)).isEqualTo("Rs -3,400")
        assertThat(MoneyFormatter.format(99_999_999_999, pkr)).isEqualTo("Rs 1,000,000,000") // 999,999,999.99 rounds up
    }

    @Test fun `south asian grouping`() {
        assertThat(MoneyFormatter.formatNumber(125_000_000, southAsian)).isEqualTo("12,50,000")
        assertThat(MoneyFormatter.formatNumber(1_434_290_000, southAsian)).isEqualTo("1,43,42,900")
        assertThat(MoneyFormatter.formatNumber(100_000, southAsian)).isEqualTo("1,000")
        assertThat(MoneyFormatter.formatNumber(99_900, southAsian)).isEqualTo("999")
    }

    @Test fun `decimals only when enabled and non zero`() {
        assertThat(MoneyFormatter.format(125_050, decimals)).isEqualTo("Rs 1,250.50")
        assertThat(MoneyFormatter.format(125_005, decimals)).isEqualTo("Rs 1,250.05")
        assertThat(MoneyFormatter.format(125_000, decimals)).isEqualTo("Rs 1,250")
        assertThat(MoneyFormatter.format(125_050, pkr)).isEqualTo("Rs 1,251")
    }

    @Test fun `symbol can be omitted`() {
        assertThat(MoneyFormatter.format(125_000, pkr, withSymbol = false)).isEqualTo("1,250")
    }

    @Test fun `compact formatting`() {
        fun c(rupees: Long) = MoneyFormatter.formatCompact(rupees * 100, pkr, withSymbol = false)
        assertThat(c(950)).isEqualTo("950")
        assertThat(c(1_000)).isEqualTo("1K")
        assertThat(c(1_250)).isEqualTo("1.3K")
        assertThat(c(12_340)).isEqualTo("12.3K")
        assertThat(c(99_960)).isEqualTo("100K")
        assertThat(c(216_700)).isEqualTo("217K")
        assertThat(c(999_950)).isEqualTo("1M")
        assertThat(c(1_434_290)).isEqualTo("1.4M")
        assertThat(c(14_342_900)).isEqualTo("14.3M")
        assertThat(c(2_100_000_000)).isEqualTo("2.1B")
        assertThat(MoneyFormatter.formatCompact(15_432_000, pkr)).isEqualTo("Rs 154K")
        assertThat(MoneyFormatter.formatCompact(-15_432_000, pkr)).isEqualTo("Rs -154K")
    }
}
