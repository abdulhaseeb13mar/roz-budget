package app.rozbudget.core.domain.money

import app.rozbudget.core.model.DigitGrouping
import app.rozbudget.core.model.MoneyFormat
import kotlin.math.abs

/**
 * Formats minor-unit amounts (hundredths of the currency). Locale-independent on purpose: the app always shows
 * Latin digits and the user's chosen grouping, regardless of the phone's language.
 */
object MoneyFormatter {

    /** "Rs 1,250" (or "Rs 1,250.50" when decimals are on and the amount has a fraction). */
    fun format(amountMinor: Long, format: MoneyFormat, withSymbol: Boolean = true): String {
        val number = formatNumber(amountMinor, format)
        return if (withSymbol) "${format.symbol} $number" else number
    }

    /**
     * Number only, grouped: "1,250", "-3,400", "12,50,000".
     * With decimals hidden, hundredths round half up (1,250.50 → 1,251), so a shown total
     * never looks smaller than the money it stands for. A zero result drops its sign.
     */
    fun formatNumber(amountMinor: Long, format: MoneyFormat): String {
        val absMinor = abs(amountMinor)
        val whole = if (format.showDecimals) absMinor / 100 else (absMinor + 50) / 100
        val fraction = if (format.showDecimals) absMinor % 100 else 0L
        val grouped = group(whole, format.grouping)
        val decimals = if (fraction != 0L) "." + fraction.toString().padStart(2, '0') else ""
        val negative = amountMinor < 0 && (whole != 0L || fraction != 0L)
        return (if (negative) "-" else "") + grouped + decimals
    }

    /** Compact form for charts and widgets: 950, 1.2K, 34K, 1.4M, 2.1B. */
    fun formatCompact(amountMinor: Long, format: MoneyFormat, withSymbol: Boolean = true): String {
        val whole = (abs(amountMinor) + 50) / 100
        val sign = if (amountMinor < 0 && whole != 0L) "-" else ""
        val body = compactBody(whole)
        return if (withSymbol) "${format.symbol} $sign$body" else sign + body
    }

    private val UNITS = longArrayOf(1_000, 1_000_000, 1_000_000_000)
    private val SUFFIXES = arrayOf("K", "M", "B")

    /** One decimal below 100 of a unit (1.3K, 12.5K), whole numbers above (217K); 999,950 → 1M. */
    private fun compactBody(whole: Long): String {
        if (whole < 1_000) return whole.toString()
        var i = when {
            whole >= 1_000_000_000 -> 2
            whole >= 1_000_000 -> 1
            else -> 0
        }
        while (true) {
            val unit = UNITS[i]
            val rounded = (whole + unit / 2) / unit
            if (rounded >= 1000 && i < UNITS.lastIndex) {
                i++
                continue
            }
            val tenths = (whole * 10 + unit / 2) / unit
            val text = when {
                tenths >= 1000 -> rounded.toString()
                tenths % 10 == 0L -> (tenths / 10).toString()
                else -> "${tenths / 10}.${tenths % 10}"
            }
            return text + SUFFIXES[i]
        }
    }

    internal fun group(value: Long, grouping: DigitGrouping): String {
        val digits = value.toString()
        if (digits.length <= 3) return digits
        val sb = StringBuilder()
        when (grouping) {
            DigitGrouping.WESTERN -> {
                digits.forEachIndexed { i, c ->
                    if (i > 0 && (digits.length - i) % 3 == 0) sb.append(',')
                    sb.append(c)
                }
            }

            DigitGrouping.SOUTH_ASIAN -> {
                val head = digits.substring(0, digits.length - 3)
                val tail = digits.substring(digits.length - 3)
                head.forEachIndexed { i, c ->
                    if (i > 0 && (head.length - i) % 2 == 0) sb.append(',')
                    sb.append(c)
                }
                sb.append(',').append(tail)
            }
        }
        return sb.toString()
    }
}
