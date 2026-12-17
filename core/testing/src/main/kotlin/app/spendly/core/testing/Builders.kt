package app.spendly.core.testing

import app.spendly.core.model.Category
import app.spendly.core.model.CategoryId
import app.spendly.core.model.DailyCategoryTotal
import app.spendly.core.model.Transaction
import app.spendly.core.model.TransactionId
import app.spendly.core.model.TransactionSource
import app.spendly.core.model.TransactionType
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset

/** Test-data builders (synthetic data only). */
object Build {
    private val T0: Instant = Instant.parse("2026-01-01T00:00:00Z")

    fun category(id: String, parent: String? = null, name: String = id, icon: String = "category", color: String = "cat_lime") =
        Category(CategoryId(id), parent?.let(::CategoryId), name, icon, color, 0, createdAt = T0, updatedAt = T0)

    fun expense(id: String, category: String, rupees: Long, at: LocalDateTime, note: String? = null, offsetMin: Int = 300) =
        Transaction(
            id = TransactionId(id), type = TransactionType.EXPENSE, amountMinor = rupees * 100, currency = "PKR",
            categoryId = CategoryId(category), occurredAt = at.toInstant(ZoneOffset.ofTotalSeconds(offsetMin * 60)),
            utcOffsetMinutes = offsetMin, localDate = at.toLocalDate(), note = note, source = TransactionSource.APP,
            createdAt = T0, updatedAt = T0,
        )

    /** Rolls transactions up the way the database triggers do. */
    fun daily(txs: List<Transaction>): List<DailyCategoryTotal> =
        txs.filter { !it.isDeleted && it.type == TransactionType.EXPENSE }
            .groupBy { it.localDate to it.categoryId }
            .map { (k, v) -> DailyCategoryTotal(k.first, k.second, v.sumOf { it.amountMinor }, v.size) }

    fun date(s: String): LocalDate = LocalDate.parse(s)
}
