package app.rozbudget.core.data.repository

import androidx.room3.withWriteTransaction
import app.rozbudget.core.database.RozBudgetDatabase
import app.rozbudget.core.database.entity.CategoryEntity
import app.rozbudget.core.domain.category.CategorySeeder
import app.rozbudget.core.domain.category.StarterCategories
import app.rozbudget.core.domain.ledger.ChangeReason
import app.rozbudget.core.domain.ledger.LedgerChangeListener
import app.rozbudget.core.domain.time.AppClock
import app.rozbudget.core.model.CategoryOrigin
import javax.inject.Inject

class RoomCategorySeeder @Inject constructor(
    private val db: RozBudgetDatabase,
    private val clock: AppClock,
    private val listeners: Set<@JvmSuppressWildcards LedgerChangeListener>,
) : CategorySeeder {
    override suspend fun seedDefaultsIfEmpty(): Int {
        val created = db.withWriteTransaction {
            val dao = db.categoryDao()
            if (dao.countActive() > 0) return@withWriteTransaction 0
            val now = clock.instant().toEpochMilli()
            val existing = dao.getAllIncludingDeleted().map { it.id }.toHashSet()
            val fresh = StarterCategories.all().filter { it.id !in existing }.map { c ->
                CategoryEntity(
                    id = c.id, parentId = c.parentId, name = c.name, iconKey = c.iconKey, colorKey = c.colorKey,
                    sortOrder = c.sortOrder, archivedAt = null, mergedIntoId = null, origin = CategoryOrigin.USER.name,
                    originRef = null, createdAt = now, updatedAt = now, deletedAt = null,
                )
            }
            dao.insertAll(fresh)
            fresh.size
        }
        if (created > 0) listeners.forEach { it.onLedgerChanged(ChangeReason.CATEGORIES_CHANGED) }
        return created
    }
}
