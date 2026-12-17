package app.spendly.core.domain.wallet

import app.spendly.core.domain.id.Uuids
import app.spendly.core.domain.time.LocalDates
import app.spendly.core.model.TransactionType
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException

/** A category (or group, when [parentId] is null) the import needs. */
data class PlannedCategory(
    val id: String,
    val parentId: String?,
    val name: String,
    val iconKey: String,
    val colorKey: String,
    val sortOrder: Int,
    val originRef: String,
)

data class PlannedTransaction(
    val id: String,
    val type: TransactionType,
    val amountMinor: Long,
    val currency: String,
    val categoryId: String,
    val occurredAt: Instant,
    val utcOffsetMinutes: Int,
    val localDate: LocalDate,
    val note: String?,
    val originRef: String,
    val line: Int,
)

data class RowIssue(val line: Int, val reason: String)

data class WalletImportPlan(
    val categories: List<PlannedCategory>,
    val transactions: List<PlannedTransaction>,
    val issues: List<RowIssue>,
    val rowsRead: Int,
    val zone: ZoneId,
) {
    val expenses: List<PlannedTransaction> get() = transactions.filter { it.type == TransactionType.EXPENSE }
    val expenseTotalMinor: Long get() = expenses.sumOf { it.amountMinor }
    val incomeCount: Int get() = transactions.count { it.type == TransactionType.INCOME }
    val firstDate: LocalDate? get() = transactions.minOfOrNull { it.localDate }
    val lastDate: LocalDate? get() = transactions.maxOfOrNull { it.localDate }
    val groupCount: Int get() = categories.count { it.parentId == null }
    val childCategoryCount: Int get() = categories.count { it.parentId != null }
}

/**
 * Turns a Wallet CSV export into an import plan (PLAN.md §9). Pure: no database access, so it is
 * fully unit-testable and the preview screen can show exactly what will happen.
 */
object WalletImportPlanner {
    private val DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
    private val REQUIRED = listOf("category", "currency", "amount", "type", "date")

    class NotAWalletExport(message: String) : IllegalArgumentException(message)

    fun plan(text: String, zone: ZoneId, currency: String = "PKR"): WalletImportPlan {
        val rows = try {
            DelimitedParser.parse(text, ';')
        } catch (e: DelimitedParser.MalformedException) {
            throw NotAWalletExport(e.message ?: "Malformed file")
        }
        if (rows.isEmpty()) throw NotAWalletExport("The file is empty")
        val header = rows.first().fields.map { it.trim().lowercase() }
        val missing = REQUIRED.filter { it !in header }
        if (missing.isNotEmpty()) throw NotAWalletExport("Missing columns: ${missing.joinToString()}")
        val col = header.withIndex().associate { (i, name) -> name to i }

        val categories = LinkedHashMap<String, PlannedCategory>()
        val transactions = ArrayList<PlannedTransaction>()
        val issues = ArrayList<RowIssue>()
        val occurrences = HashMap<String, Int>()

        fun groupCategory(group: WalletCatalog.Group): PlannedCategory =
            categories.getOrPut(groupId(group)) { groupCategoryFor(group) }

        for (row in rows.drop(1)) {
            fun f(name: String): String = col[name]?.let { row.fields.getOrNull(it) }?.trim().orEmpty()
            val line = row.line
            if (row.fields.size < header.size) {
                issues += RowIssue(line, "has ${row.fields.size} columns, expected ${header.size}")
                continue
            }
            if (f("transfer").equals("true", ignoreCase = true)) {
                issues += RowIssue(line, "transfer between accounts (skipped)")
                continue
            }
            val rowCurrency = f("currency")
            if (!rowCurrency.equals(currency, ignoreCase = true)) {
                issues += RowIssue(line, "currency $rowCurrency is not $currency (skipped)")
                continue
            }
            val amount = f("amount").replace(",", "").toBigDecimalOrNull()
            if (amount == null) {
                issues += RowIssue(line, "amount \"${f("amount")}\" is not a number")
                continue
            }
            if (amount.signum() == 0) {
                issues += RowIssue(line, "zero amount (skipped)")
                continue
            }
            val type = when (f("type").lowercase()) {
                "expenses", "expense" -> TransactionType.EXPENSE
                "income" -> TransactionType.INCOME
                else -> {
                    issues += RowIssue(line, "unknown type \"${f("type")}\"")
                    continue
                }
            }
            if (type == TransactionType.EXPENSE && amount.signum() > 0) {
                issues += RowIssue(line, "positive expense (refund) is not supported (skipped)")
                continue
            }
            val minor = try {
                amount.abs().movePointRight(2).setScale(0, java.math.RoundingMode.UNNECESSARY).longValueExact()
            } catch (e: ArithmeticException) {
                issues += RowIssue(line, "amount \"${f("amount")}\" has more than two decimals")
                continue
            }
            val local = try {
                LocalDateTime.parse(f("date"), DATE)
            } catch (e: DateTimeParseException) {
                issues += RowIssue(line, "date \"${f("date")}\" is not yyyy-MM-dd HH:mm:ss")
                continue
            }
            val categoryName = f("category").ifEmpty { "Uncategorised" }
            val envelope = f("envelope_id").toIntOrNull()
            val group = WalletCatalog.groupFor(envelope)
            val groupCat = groupCategory(group)
            val category = if (categoryName.equals(group.name, ignoreCase = true)) {
                groupCat
            } else {
                val planned = childCategoryFor(envelope, categoryName)
                categories.getOrPut(planned.id) { planned }
            }
            val note = listOf(f("payee"), f("note")).filter { it.isNotBlank() }.joinToString(" · ").ifEmpty { null }
            val key = "wallet|${f("date")}|${f("amount")}|$categoryName|${envelope ?: ""}|${note.orEmpty()}"
            val occurrence = occurrences.merge(key, 1, Int::plus)!! - 1
            val stamp = LocalDates.resolve(local, zone)
            transactions += PlannedTransaction(
                id = Uuids.v5(Uuids.SPENDLY_NAMESPACE, "$key|$occurrence"),
                type = type,
                amountMinor = minor,
                currency = currency.uppercase(),
                categoryId = category.id,
                occurredAt = stamp.instant,
                utcOffsetMinutes = stamp.utcOffsetMinutes,
                localDate = stamp.localDate,
                note = note,
                originRef = "wallet:${envelope ?: ""}:$categoryName",
                line = line,
            )
        }
        return WalletImportPlan(
            categories = categories.values.sortedWith(compareBy({ it.parentId != null }, { it.sortOrder })),
            transactions = transactions,
            issues = issues,
            rowsRead = rows.size - 1,
            zone = zone,
        )
    }

    fun groupCategoryFor(group: WalletCatalog.Group) = PlannedCategory(
        id = groupId(group),
        parentId = null,
        name = group.name,
        iconKey = group.icon,
        colorKey = group.color,
        sortOrder = if (group.number == 0) 99 else group.number,
        originRef = "wallet-group:${group.number}",
    )

    fun childCategoryFor(envelope: Int?, name: String): PlannedCategory {
        val group = WalletCatalog.groupFor(envelope)
        return PlannedCategory(
            id = Uuids.v5(Uuids.SPENDLY_NAMESPACE, "wallet-cat|${envelope ?: ""}|$name"),
            parentId = groupId(group),
            name = name,
            iconKey = WalletCatalog.iconFor(name, group),
            colorKey = group.color,
            sortOrder = envelope?.rem(1000) ?: 999,
            originRef = "wallet:${envelope ?: ""}:$name",
        )
    }

    fun groupId(group: WalletCatalog.Group): String =
        Uuids.v5(Uuids.SPENDLY_NAMESPACE, "wallet-group|${if (group.number == 0) "other" else group.number}")
}
