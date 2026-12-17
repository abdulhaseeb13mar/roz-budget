package app.spendly.core.data.repository

import androidx.room3.withWriteTransaction
import app.spendly.core.database.SpendlyDatabase
import app.spendly.core.database.entity.CategoryEntity
import app.spendly.core.domain.importer.CategorySeeder
import app.spendly.core.domain.ledger.ChangeReason
import app.spendly.core.domain.ledger.LedgerChangeListener
import app.spendly.core.domain.time.AppClock
import app.spendly.core.domain.wallet.DefaultCategories
import app.spendly.core.model.CategoryOrigin
import javax.inject.Inject

class RoomCategorySeeder @Inject constructor(
    private val db: SpendlyDatabase,
    private val clock: AppClock,
    private val listeners: Set<@JvmSuppressWildcards LedgerChangeListener>,
) : CategorySeeder {
    override suspend fun seedDefaultsIfEmpty(): Int {
        val created = db.withWriteTransaction {
            val dao = db.categoryDao()
            if (dao.countActive() > 0) return@withWriteTransaction 0
            val now = clock.instant().toEpochMilli()
            val existing = dao.getAllIncludingDeleted().map { it.id }.toHashSet()
            val fresh = DefaultCategories.all().filter { it.id !in existing }.map { c ->
                CategoryEntity(
                    id = c.id, parentId = c.parentId, name = c.name, iconKey = c.iconKey, colorKey = c.colorKey,
                    sortOrder = c.sortOrder, archivedAt = null, mergedIntoId = null, origin = CategoryOrigin.USER.name,
                    originRef = c.originRef, createdAt = now, updatedAt = now, deletedAt = null,
                )
            }
            dao.insertAll(fresh)
            fresh.size
        }
        if (created > 0) listeners.forEach { it.onLedgerChanged(ChangeReason.CATEGORIES_CHANGED) }
        return created
    }
}
