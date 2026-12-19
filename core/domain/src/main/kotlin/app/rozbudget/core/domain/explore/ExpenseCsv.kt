package app.rozbudget.core.domain.explore

import app.rozbudget.core.model.CategoryTree
import app.rozbudget.core.model.Transaction
import app.rozbudget.core.model.TransactionSource
import java.math.BigDecimal
import java.time.format.DateTimeFormatter

/**
 * Writes expenses as CSV (RFC 4180: comma-separated, CRLF line ends, quotes doubled) for
 * spreadsheets. Oldest first. Cells that a spreadsheet would run as a formula are prefixed with
 * an apostrophe.
 */
object ExpenseCsv {
    val HEADER = listOf("Date", "Time", "Amount", "Currency", "Category", "Group", "Note", "Source")

    private val date = DateTimeFormatter.ISO_LOCAL_DATE
    private val time = DateTimeFormatter.ofPattern("HH:mm")

    fun write(expenses: List<Transaction>, tree: CategoryTree): String = buildString {
        appendRow(HEADER)
        expenses.sortedWith(compareBy<Transaction> { it.occurredAt }.thenBy { it.id.value }).forEach { tx ->
            val category = tree[tx.categoryId]
            val group = tree.parentOf(tx.categoryId)
            val local = tx.localDateTime
            appendRow(
                listOf(
                    local.toLocalDate().format(date),
                    local.toLocalTime().format(time),
                    BigDecimal.valueOf(tx.amountMinor, 2).toPlainString(),
                    tx.currency,
                    category?.name.orEmpty(),
                    group?.name.orEmpty(),
                    tx.note.orEmpty(),
                    sourceLabel(tx.source),
                ),
            )
        }
    }

    fun sourceLabel(source: TransactionSource): String = when (source) {
        TransactionSource.APP -> "App"
        TransactionSource.QUICK_ADD -> "Quick Add"
        TransactionSource.WIDGET -> "Widget"
        TransactionSource.SHORTCUT -> "Shortcut"
        TransactionSource.IMPORT -> "Imported"
        TransactionSource.BACKUP -> "Backup"
    }

    private fun StringBuilder.appendRow(cells: List<String>) {
        cells.forEachIndexed { i, cell ->
            if (i > 0) append(',')
            append(escape(cell))
        }
        append("\r\n")
    }

    internal fun escape(cell: String): String {
        val safe = if (cell.isNotEmpty() && cell[0] in "=+-@\t\r") "'$cell" else cell
        return if (safe.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) "\"" + safe.replace("\"", "\"\"") + "\"" else safe
    }
}
