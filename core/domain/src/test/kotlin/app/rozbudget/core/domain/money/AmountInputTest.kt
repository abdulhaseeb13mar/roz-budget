package app.rozbudget.core.domain.money

import app.rozbudget.core.domain.money.AmountKey.Backspace
import app.rozbudget.core.domain.money.AmountKey.Clear
import app.rozbudget.core.domain.money.AmountKey.Decimal
import app.rozbudget.core.domain.money.AmountKey.Digit
import app.rozbudget.core.domain.money.AmountKey.DoubleZero
import app.rozbudget.core.domain.money.AmountKey.Minus
import app.rozbudget.core.domain.money.AmountKey.Plus
import com.google.common.truth.Truth.assertThat
import io.kotest.property.Arb
import io.kotest.property.arbitrary.element
import io.kotest.property.arbitrary.list
import io.kotest.property.checkAll
import kotlinx.coroutines.test.runTest
import org.junit.Test

class AmountInputTest {
    private fun type(vararg keys: AmountKey, decimals: Boolean = false): AmountInput = keys.fold(AmountInput()) { acc, k -> acc.press(k, decimals) }

    private fun digits(s: String): Array<AmountKey> = s.map {
        when (it) {
            '+' -> Plus
            '-' -> Minus
            '.' -> Decimal
            else -> Digit(it.digitToInt())
        }
    }.toTypedArray()

    @Test fun `empty input has no total`() {
        assertThat(AmountInput().totalMinor).isNull()
    }

    @Test fun `typing digits builds whole rupees`() {
        val input = type(*digits("1250"))
        assertThat(input.text).isEqualTo("1250")
        assertThat(input.totalMinor).isEqualTo(125_000)
    }

    @Test fun `zero is not a valid amount and leading zeros collapse`() {
        assertThat(type(Digit(0)).totalMinor).isNull()
        assertThat(type(Digit(0), Digit(0), Digit(5)).text).isEqualTo("5")
        assertThat(type(DoubleZero).text).isEqualTo("0")
        assertThat(type(Digit(5), DoubleZero).text).isEqualTo("500")
    }

    @Test fun `sums with plus`() {
        val input = type(*digits("450+120"))
        assertThat(input.totalMinor).isEqualTo(57_000)
        assertThat(input.isExpression).isTrue()
        assertThat(input.display).isEqualTo("450 + 120")
    }

    @Test fun `minus subtracts but a non-positive result is invalid`() {
        assertThat(type(*digits("500-120")).totalMinor).isEqualTo(38_000)
        assertThat(type(*digits("100-150")).totalMinor).isNull()
        assertThat(type(*digits("100-100")).totalMinor).isNull()
    }

    @Test fun `trailing operator is ignored when evaluating`() {
        assertThat(type(*digits("450+")).totalMinor).isEqualTo(45_000)
    }

    @Test fun `operators cannot lead or repeat`() {
        assertThat(type(Plus).text).isEmpty()
        assertThat(type(*digits("5"), Plus, Minus).text).isEqualTo("5-")
    }

    @Test fun `decimals only when enabled and at most two places`() {
        assertThat(type(*digits("12.5")).text).isEqualTo("125")
        val withDecimals = type(*digits("12.555"), decimals = true)
        assertThat(withDecimals.text).isEqualTo("12.55")
        assertThat(withDecimals.totalMinor).isEqualTo(1_255)
        assertThat(type(Decimal, Digit(5), decimals = true).text).isEqualTo("0.5")
        assertThat(type(Decimal, Digit(5), decimals = true).totalMinor).isEqualTo(50)
        assertThat(type(*digits("1.2.3"), decimals = true).text).isEqualTo("1.23")
    }

    @Test fun `each term is limited to nine integer digits`() {
        val input = type(*digits("12345678901"))
        assertThat(input.text).isEqualTo("123456789")
        assertThat(input.totalMinor).isEqualTo(12_345_678_900)
    }

    @Test fun `sum above the maximum is invalid`() {
        assertThat(type(*digits("999999999+1")).totalMinor).isNull()
    }

    @Test fun `backspace and clear`() {
        assertThat(type(*digits("450+1"), Backspace, Backspace).text).isEqualTo("450")
        assertThat(type(*digits("450"), Clear).text).isEmpty()
        assertThat(type(Backspace).text).isEmpty()
    }

    @Test fun `fromMinor round trips`() {
        assertThat(AmountInput.fromMinor(125_000).text).isEqualTo("1250")
        assertThat(AmountInput.fromMinor(125_050).text).isEqualTo("1250.50")
        assertThat(AmountInput.fromMinor(125_050).totalMinor).isEqualTo(125_050)
    }

    @Test fun `any key sequence yields a well formed input`() = runTest {
        val keys = listOf(Digit(0), Digit(1), Digit(7), Digit(9), DoubleZero, Decimal, Plus, Minus, Backspace)
        checkAll(500, Arb.list(Arb.element(keys), 0..40)) { seq ->
            val input = seq.fold(AmountInput()) { acc, k -> acc.press(k, decimalsEnabled = true) }
            assertThat(input.text).doesNotContain("++")
            assertThat(input.text).doesNotContain("..")
            assertThat(input.text.firstOrNull()).isNotIn(listOf('+', '-'))
            input.totalMinor?.let { assertThat(it).isIn(1L..AmountInput.MAX_TOTAL_MINOR) }
        }
    }
}
