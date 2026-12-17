package app.spendly.core.database

import app.spendly.core.database.entity.CategoryEntity
import app.spendly.core.database.entity.TransactionEntity
import java.time.LocalDate

object DbFixtures {
    const val T0 = 1_766_000_000_000L

    fun category(id: String, parent: String? = null, name: String = id) = CategoryEntity(
        id = id, parentId = parent, name = name, iconKey = "category", colorKey = "cat_lime", sortOrder = 0,
        archivedAt = null, mergedIntoId = null, origin = "USER", originRef = null,
        createdAt = T0, updatedAt = T0, deletedAt = null,
    )

    fun tx(
        id: String,
        category: String,
        rupees: Long,
        date: String = "2026-12-17",
        type: String = "EXPENSE",
        note: String? = null,
        deletedAt: Long? = null,
    ) = TransactionEntity(
        id = id, type = type, amountMinor = rupees * 100, currency = "PKR", categoryId = category,
        occurredAt = LocalDate.parse(date).toEpochDay() * 86_400_000L + 12 * 3_600_000L, utcOffsetMin = 300,
        localDate = LocalDate.parse(date).toEpochDay(), note = note, source = "APP", importBatchId = null,
        originRef = null, createdAt = T0, updatedAt = T0, deletedAt = deletedAt,
    )

    fun day(date: String) = LocalDate.parse(date).toEpochDay()
}
