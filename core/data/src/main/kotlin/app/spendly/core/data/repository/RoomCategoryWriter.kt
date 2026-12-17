package app.spendly.core.data.repository

import app.spendly.core.database.dao.CategoryDao
import app.spendly.core.database.entity.CategoryEntity
import app.spendly.core.domain.id.Uuids
import app.spendly.core.domain.ledger.ChangeReason
import app.spendly.core.domain.ledger.LedgerChangeListener
import app.spendly.core.domain.repository.CategoryError
import app.spendly.core.domain.repository.CategoryWriter
import app.spendly.core.domain.repository.NewCategory
import app.spendly.core.domain.time.AppClock
import app.spendly.core.model.CategoryId
import app.spendly.core.model.CategoryOrigin
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RoomCategoryWriter @Inject constructor(
    private val dao: CategoryDao,
    private val clock: AppClock,
    private val listeners: Set<@JvmSuppressWildcards LedgerChangeListener>,
) : CategoryWriter {

    override suspend fun create(category: NewCategory): CategoryId {
        val name = normaliseName(category.name)
        val all = dao.getActive()
        category.parentId?.let { parentId ->
            val parent = all.firstOrNull { it.id == parentId.value } ?: throw CategoryError.NotFound(parentId)
            if (parent.parentId != null) throw CategoryError.TooDeep()
        }
        ensureUnique(name, category.parentId?.value, all, exceptId = null)
        val now = clock.instant().toEpochMilli()
        val id = Uuids.v7(clock.instant())
        dao.insert(
            CategoryEntity(
                id = id,
                parentId = category.parentId?.value,
                name = name,
                iconKey = category.iconKey,
                colorKey = category.colorKey,
                sortOrder = (all.filter { it.parentId == category.parentId?.value }.maxOfOrNull { it.sortOrder } ?: -1) + 1,
                archivedAt = null,
                mergedIntoId = null,
                origin = CategoryOrigin.USER.name,
                originRef = null,
                createdAt = now,
                updatedAt = now,
                deletedAt = null,
            ),
        )
        notifyChanged()
        return CategoryId(id)
    }

    override suspend fun rename(id: CategoryId, name: String) {
        val existing = dao.get(id.value)?.takeIf { it.deletedAt == null } ?: throw CategoryError.NotFound(id)
        val clean = normaliseName(name)
        ensureUnique(clean, existing.parentId, dao.getActive(), exceptId = existing.id)
        dao.update(existing.copy(name = clean, updatedAt = clock.instant().toEpochMilli()))
        notifyChanged()
    }

    override suspend fun archive(id: CategoryId) = setArchived(id, archived = true)
    override suspend fun unarchive(id: CategoryId) = setArchived(id, archived = false)

    private suspend fun setArchived(id: CategoryId, archived: Boolean) {
        val existing = dao.get(id.value)?.takeIf { it.deletedAt == null } ?: throw CategoryError.NotFound(id)
        val now = clock.instant().toEpochMilli()
        dao.update(existing.copy(archivedAt = if (archived) now else null, updatedAt = now))
        notifyChanged()
    }

    private fun normaliseName(name: String): String {
        val clean = name.trim().replace(Regex("\\s+"), " ")
        if (clean.isEmpty()) throw CategoryError.BlankName()
        return clean.take(MAX_NAME_LENGTH)
    }

    private fun ensureUnique(name: String, parentId: String?, all: List<CategoryEntity>, exceptId: String?) {
        val clash = all.any { it.parentId == parentId && it.id != exceptId && it.name.equals(name, ignoreCase = true) }
        if (clash) throw CategoryError.DuplicateName(name)
    }

    private fun notifyChanged() = listeners.forEach { it.onLedgerChanged(ChangeReason.CATEGORIES_CHANGED) }

    companion object {
        const val MAX_NAME_LENGTH = 40
    }
}
