package app.rozbudget.core.domain.money

import app.rozbudget.core.model.MoneyFormat
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class MoneyFormatterRoundingTest {
    private val hidden = MoneyFormat(showDecimals = false)
    private val shown = MoneyFormat(showDecimals = true)

    @Test fun hiddenDecimalsRoundHalfUp() {
        assertThat(MoneyFormatter.format(125_050, hidden)).isEqualTo("Rs 1,251")
        assertThat(MoneyFormatter.format(125_049, hidden)).isEqualTo("Rs 1,250")
        assertThat(MoneyFormatter.format(99_999_950, hidden)).isEqualTo("Rs 1,000,000")
        assertThat(MoneyFormatter.format(-125_050, hidden)).isEqualTo("Rs -1,251")
    }

    @Test fun tinyNegativeIsNotMinusZero() {
        assertThat(MoneyFormatter.format(-30, hidden)).isEqualTo("Rs 0")
        assertThat(MoneyFormatter.formatCompact(-30, hidden)).isEqualTo("Rs 0")
    }

    @Test fun shownDecimalsAreExact() {
        assertThat(MoneyFormatter.format(125_050, shown)).isEqualTo("Rs 1,250.50")
        assertThat(MoneyFormatter.format(125_000, shown)).isEqualTo("Rs 1,250")
        assertThat(MoneyFormatter.format(-5, shown)).isEqualTo("Rs -0.05")
    }
}
