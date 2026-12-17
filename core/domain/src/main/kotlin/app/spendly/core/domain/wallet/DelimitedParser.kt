package app.spendly.core.domain.wallet

/**
 * RFC 4180-style parser for delimiter-separated text: quoted fields, doubled quotes ("") inside
 * quotes, delimiters and newlines inside quotes, CRLF or LF line endings, optional UTF-8 BOM.
 * Returns rows with their 1-based starting line number.
 */
object DelimitedParser {
    data class Row(val line: Int, val fields: List<String>)

    class MalformedException(val line: Int, message: String) : IllegalArgumentException("Line $line: $message")

    fun parse(text: String, delimiter: Char = ';'): List<Row> {
        val src = text.removePrefix("\uFEFF")
        val rows = ArrayList<Row>()
        val field = StringBuilder()
        var fields = ArrayList<String>()
        var line = 1
        var rowStartLine = 1
        var inQuotes = false
        var fieldStarted = false
        var i = 0
        fun endField() {
            fields.add(field.toString())
            field.setLength(0)
            fieldStarted = false
        }
        fun endRow() {
            endField()
            // Skip completely empty lines.
            if (!(fields.size == 1 && fields[0].isEmpty())) rows.add(Row(rowStartLine, fields))
            fields = ArrayList()
        }
        while (i < src.length) {
            val c = src[i]
            if (inQuotes) {
                when {
                    c == '"' && i + 1 < src.length && src[i + 1] == '"' -> {
                        field.append('"')
                        i++
                    }

                    c == '"' -> inQuotes = false

                    else -> {
                        if (c == '\n') line++
                        field.append(c)
                    }
                }
            } else {
                when (c) {
                    '"' -> {
                        if (field.isNotEmpty()) throw MalformedException(line, "unexpected quote inside an unquoted field")
                        inQuotes = true
                        fieldStarted = true
                    }

                    delimiter -> endField()

                    '\r' -> Unit

                    // handled by the following \n (or ignored if a lone CR)
                    '\n' -> {
                        endRow()
                        line++
                        rowStartLine = line
                    }

                    else -> field.append(c)
                }
            }
            i++
        }
        if (inQuotes) throw MalformedException(rowStartLine, "unterminated quoted field")
        if (field.isNotEmpty() || fields.isNotEmpty() || fieldStarted) endRow()
        return rows
    }
}
