package app.rozbudget.core.domain.money

/** Keys of the in-app amount keypad. */
sealed interface AmountKey {
    data class Digit(val value: Int) : AmountKey {
        init {
            require(value in 0..9)
        }
    }

    data object DoubleZero : AmountKey
    data object Decimal : AmountKey
    data object Plus : AmountKey
    data object Minus : AmountKey
    data object Backspace : AmountKey
    data object Clear : AmountKey
}

/**
 * Immutable state of the amount being typed, e.g. `450+120`. Supports quick sums with `+` / `-`,
 * optional two decimals, and guards every term to at most [MAX_INTEGER_DIGITS] digits.
 *
 * The [text] uses ASCII `+` and `-`; [display] renders it for humans ("450 + 120").
 */
data class AmountInput(val text: String = "") {

    fun press(key: AmountKey, decimalsEnabled: Boolean): AmountInput = when (key) {
        is AmountKey.Digit -> appendDigits(key.value.toString())
        AmountKey.DoubleZero -> appendDigits("00")
        AmountKey.Decimal -> appendDecimal(decimalsEnabled)
        AmountKey.Plus -> appendOperator('+')
        AmountKey.Minus -> appendOperator('-')
        AmountKey.Backspace -> AmountInput(text.dropLast(1))
        AmountKey.Clear -> AmountInput()
    }

    private val currentTerm: String get() = text.substringAfterLast('+').substringAfterLast('-')

    private fun appendDigits(digits: String): AmountInput {
        var term = currentTerm
        var result = text
        for (d in digits) {
            val fracPart = if ('.' in term) term.substringAfter('.') else null
            val intPart = term.substringBefore('.')
            when {
                fracPart != null && fracPart.length >= 2 -> break

                fracPart == null && intPart == "0" -> {
                    // A lone leading zero is replaced ("0" then "5" gives "5"), never "05" or "00".
                    if (d != '0') {
                        result = result.dropLast(1) + d
                        term = term.dropLast(1) + d
                    }
                }

                fracPart == null && intPart.length >= MAX_INTEGER_DIGITS -> break

                else -> {
                    result += d
                    term += d
                }
            }
        }
        return AmountInput(result)
    }

    private fun appendDecimal(enabled: Boolean): AmountInput {
        if (!enabled || '.' in currentTerm) return this
        return AmountInput(text + if (currentTerm.isEmpty()) "0." else ".")
    }

    private fun appendOperator(op: Char): AmountInput {
        if (text.isEmpty()) return this
        val last = text.last()
        if (last == '+' || last == '-') return AmountInput(text.dropLast(1) + op) // replace operator
        if (last == '.') return AmountInput(text.dropLast(1) + op)
        if (text.count { it == '+' || it == '-' } >= MAX_TERMS - 1) return this
        return AmountInput(text + op)
    }

    /** True when the user is summing several items. */
    val isExpression: Boolean get() = text.drop(1).any { it == '+' || it == '-' }

    /** Evaluated total in minor units, or null when empty / not positive / out of range. */
    val totalMinor: Long?
        get() {
            if (text.isEmpty()) return null
            var total = 0L
            var sign = 1
            var term = StringBuilder()
            fun flush(): Boolean {
                if (term.isEmpty()) return true
                val minor = termToMinor(term.toString()) ?: return false
                total += sign * minor
                term = StringBuilder()
                return true
            }
            for (c in text) {
                when (c) {
                    '+', '-' -> {
                        if (!flush()) return null
                        sign = if (c == '+') 1 else -1
                    }

                    else -> term.append(c)
                }
            }
            if (!flush()) return null
            return if (total in 1..MAX_TOTAL_MINOR) total else null
        }

    /** Human rendering: "450 + 120". */
    val display: String get() = text.replace("+", " + ").replace("-", " − ")

    companion object {
        const val MAX_INTEGER_DIGITS = 9
        const val MAX_TERMS = 20
        const val MAX_TOTAL_MINOR = 99_999_999_999L // 999,999,999.99

        fun termToMinor(term: String): Long? {
            if (term.isEmpty() || term == ".") return null
            val intPart = term.substringBefore('.').ifEmpty { "0" }
            val frac = if ('.' in term) term.substringAfter('.').padEnd(2, '0').take(2) else "00"
            if (!intPart.all(Char::isDigit) || !frac.all(Char::isDigit)) return null
            return intPart.toLong() * 100 + frac.toLong()
        }

        /** Starts an edit session from an existing amount. */
        fun fromMinor(amountMinor: Long): AmountInput {
            val whole = amountMinor / 100
            val frac = amountMinor % 100
            return AmountInput(if (frac == 0L) whole.toString() else "$whole.${frac.toString().padStart(2, '0')}")
        }
    }
}
