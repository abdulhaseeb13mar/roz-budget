package app.rozbudget.core.data.repository

import androidx.room3.withWriteTransaction
import app.rozbudget.core.data.mapper.toEntity
import app.rozbudget.core.data.mapper.toModel
import app.rozbudget.core.database.RozBudgetDatabase
import app.rozbudget.core.database.entity.CategoryEntity
import app.rozbudget.core.domain.id.Uuids
import app.rozbudget.core.domain.ledger.ChangeReason
import app.rozbudget.core.domain.ledger.LedgerChangeListener
import app.rozbudget.core.domain.repository.CategoryError
import app.rozbudget.core.domain.repository.CategoryUndo
import app.rozbudget.core.domain.repository.CategoryWriter
import app.rozbudget.core.domain.repository.MergeResult
import app.rozbudget.core.domain.repository.MovedTransaction
import app.rozbudget.core.domain.repository.NewCategory
import app.rozbudget.core.domain.time.AppClock
import app.rozbudget.core.model.CategoryId
import app.rozbudget.core.model.CategoryOrigin
import app.rozbudget.core.model.TransactionId
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Categories in two levels. "Visible" below means not deleted and not merged: merged categories
 * are retired (they only redirect later imports) and take no part in name uniqueness.
 *
 * Backups reject nesting deeper than two levels counting every row, deleted and merged ones
 * included, so a group may only move under another group together with all of its hidden rows.
 */
@Singleton
class RoomCategoryWriter @Inject constructor(
    private val db: RozBudgetDatabase,
    private val clock: AppClock,
    private val listeners: Set<@JvmSuppressWildcards LedgerChangeListener>,
) : CategoryWriter {

    private val categories get() = db.categoryDao()
    private val transactions get() = db.transactionDao()

    override suspend fun create(category: NewCategory): CategoryId = write {
        createInTransaction(category)
    }.also { notifyChanged() }

    private suspend fun createInTransaction(category: NewCategory): CategoryId {
        val name = normaliseName(category.name)
        val all = categories.getActive()
        category.parentId?.let { parentId ->
            val parent = all.visible(parentId)
            if (parent.parentId != null) throw CategoryError.TooDeep()
        }
        ensureUnique(name, category.parentId?.value, all, exceptId = null)
        val now = clock.instant().toEpochMilli()
        val id = Uuids.v7(clock.instant())
        categories.insert(
            CategoryEntity(
                id = id,
                parentId = category.parentId?.value,
                name = name,
                iconKey = category.iconKey,
                colorKey = category.colorKey,
                sortOrder = nextSortOrder(all, category.parentId?.value),
                archivedAt = null,
                mergedIntoId = null,
                origin = CategoryOrigin.USER.name,
                originRef = null,
                createdAt = now,
                updatedAt = now,
                deletedAt = null,
            ),
        )
        return CategoryId(id)
    }

    override suspend fun rename(id: CategoryId, name: String) {
        val existing = categories.get(id.value)?.takeIf { it.deletedAt == null } ?: throw CategoryError.NotFound(id)
        edit(id, name, existing.iconKey, existing.colorKey)
    }

    override suspend fun edit(id: CategoryId, name: String, iconKey: String, colorKey: String) {
        val changed = write {
            val all = categories.getActive()
            val existing = all.visible(id)
            val clean = normaliseName(name)
            ensureUnique(clean, existing.parentId, all, exceptId = existing.id)
            val updated = existing.copy(name = clean, iconKey = iconKey, colorKey = colorKey)
            if (updated == existing) return@write false
            categories.update(updated.copy(updatedAt = now()))
            true
        }
        if (changed) notifyChanged()
    }

    override suspend fun archive(id: CategoryId) = setArchived(id, archived = true)
    override suspend fun unarchive(id: CategoryId) = setArchived(id, archived = false)

    private suspend fun setArchived(id: CategoryId, archived: Boolean) {
        write {
            val existing = categories.get(id.value)?.takeIf { it.deletedAt == null } ?: throw CategoryError.NotFound(id)
            if ((existing.archivedAt != null) == archived) return@write
            val now = now()
            categories.update(existing.copy(archivedAt = if (archived) now else null, updatedAt = now))
        }
        notifyChanged()
    }

    override suspend fun move(id: CategoryId, newParentId: CategoryId?): CategoryUndo {
        val undo = write {
            val all = categories.getActive()
            val moving = all.visible(id)
            if (moving.parentId == newParentId?.value) return@write CategoryUndo.NONE
            val hidden = mutableListOf<CategoryEntity>()
            if (newParentId != null) {
                if (newParentId == id) throw CategoryError.InvalidMove("A group can't go inside itself")
                val parent = all.visible(newParentId)
                if (parent.parentId != null) throw CategoryError.InvalidMove("Pick a group to move it into")
                val children = categories.getAllIncludingDeleted().filter { it.parentId == moving.id }
                if (children.any { it.isVisible }) {
                    throw CategoryError.InvalidMove("Only a group without categories can go inside another group")
                }
                hidden += children
            }
            ensureUnique(moving.name, newParentId?.value, all, exceptId = moving.id)
            val now = now()
            categories.update(moving.copy(parentId = newParentId?.value, sortOrder = nextSortOrder(all, newParentId?.value), updatedAt = now))
            // Retired rows of a group that becomes a category follow it, keeping two levels.
            hidden.forEach { categories.update(it.copy(parentId = newParentId?.value, updatedAt = now)) }
            CategoryUndo(categoriesBefore = (listOf(moving) + hidden).map { it.toModel() })
        }
        if (!undo.isEmpty) notifyChanged()
        return undo
    }

    override suspend fun reorder(parentId: CategoryId?, orderedIds: List<CategoryId>) {
        val changed = write {
            val siblings = categories.getActive().filter { it.parentId == parentId?.value }.associateBy { it.id }
            val now = now()
            var changed = false
            orderedIds.forEachIndexed { index, id ->
                val sibling = siblings[id.value] ?: throw CategoryError.NotFound(id)
                if (sibling.sortOrder != index) {
                    categories.update(sibling.copy(sortOrder = index, updatedAt = now))
                    changed = true
                }
            }
            changed
        }
        if (changed) notifyChanged()
    }

    override suspend fun merge(sourceId: CategoryId, targetId: CategoryId): MergeResult {
        val result = write {
            if (sourceId == targetId) throw CategoryError.InvalidMerge("Pick a different category to merge into")
            val all = categories.getActive()
            val source = all.visible(sourceId)
            val target = all.visible(targetId)
            if (target.parentId == source.id) throw CategoryError.InvalidMerge("A group can't merge into one of its own categories")
            val visibleChildren = all.filter { it.parentId == source.id && it.isVisible }
            if (visibleChildren.isNotEmpty() && target.parentId != null) throw CategoryError.HasChildren()

            val now = now()
            val before = mutableListOf(source)
            val moved = mutableListOf<MovedTransaction>()
            var movedCategories = 0

            suspend fun moveRecords(from: CategoryEntity, into: CategoryEntity) {
                moved += transactions.idsInCategory(from.id).map {
                    MovedTransaction(TransactionId(it), CategoryId(from.id), CategoryId(into.id))
                }
                transactions.moveAllToCategory(from.id, into.id, now)
            }

            // Group into group: its categories join the target, or merge into a same-named one.
            val targetChildren = all.filter { it.parentId == target.id && it.isVisible }
            var nextOrder = nextSortOrder(all, target.id)
            for (child in visibleChildren) {
                before += child
                val twin = targetChildren.firstOrNull { nameKey(it.name) == nameKey(child.name) }
                if (twin != null) {
                    moveRecords(child, twin)
                    categories.update(child.copy(mergedIntoId = twin.id, updatedAt = now))
                } else {
                    categories.update(child.copy(parentId = target.id, sortOrder = nextOrder++, updatedAt = now))
                }
                movedCategories++
            }
            moveRecords(source, target)
            categories.update(source.copy(mergedIntoId = target.id, updatedAt = now))
            MergeResult(movedRecords = moved.size, movedCategories = movedCategories, undo = CategoryUndo(before.map { it.toModel() }, moved))
        }
        notifyChanged()
        return result
    }

    override suspend fun delete(id: CategoryId): CategoryUndo {
        val undo = write {
            val all = categories.getActive()
            val existing = all.visible(id)
            val used = transactions.countActiveInCategory(existing.id)
            if (used > 0) throw CategoryError.InUse(used)
            if (all.any { it.mergedIntoId == existing.id }) throw CategoryError.InUse(0)
            if (all.any { it.parentId == existing.id && it.isVisible }) throw CategoryError.HasChildren()
            val now = now()
            categories.update(existing.copy(deletedAt = now, updatedAt = now))
            CategoryUndo(listOf(existing.toModel()))
        }
        notifyChanged()
        return undo
    }

    override suspend fun undo(undo: CategoryUndo) {
        if (undo.isEmpty) return
        write {
            val now = now()
            undo.categoriesBefore.forEach { snapshot ->
                val current = categories.get(snapshot.id.value) ?: return@forEach
                categories.update(
                    current.copy(
                        parentId = snapshot.parentId?.value,
                        name = snapshot.name,
                        iconKey = snapshot.iconKey,
                        colorKey = snapshot.colorKey,
                        sortOrder = snapshot.sortOrder,
                        archivedAt = snapshot.archivedAt?.toEpochMilli(),
                        mergedIntoId = snapshot.mergedIntoId?.value,
                        deletedAt = snapshot.deletedAt?.toEpochMilli(),
                        updatedAt = now,
                    ),
                )
            }
            // Only records still where the operation put them go back; later edits win.
            undo.movedTransactions.groupBy { it.from to it.to }.forEach { (key, list) ->
                list.chunked(CHUNK).forEach { chunk ->
                    transactions.moveToCategory(chunk.map { it.id.value }, from = key.second.value, to = key.first.value, now = now)
                }
            }
        }
        notifyChanged()
    }

    // ---- helpers --------------------------------------------------------------------------

    private suspend fun <T> write(block: suspend () -> T): T = db.withWriteTransaction { block() }

    private fun now() = clock.instant().toEpochMilli()

    private val CategoryEntity.isVisible: Boolean get() = deletedAt == null && mergedIntoId == null

    private fun List<CategoryEntity>.visible(id: CategoryId): CategoryEntity =
        firstOrNull { it.id == id.value && it.isVisible } ?: throw CategoryError.NotFound(id)

    private fun nextSortOrder(all: List<CategoryEntity>, parentId: String?): Int =
        (all.filter { it.parentId == parentId }.maxOfOrNull { it.sortOrder } ?: -1) + 1

    private fun normaliseName(name: String): String {
        val clean = name.trim().replace(Regex("\\s+"), " ")
        if (clean.isEmpty()) throw CategoryError.BlankName()
        return clean.take(MAX_NAME_LENGTH)
    }

    private fun nameKey(name: String) = name.trim().replace(Regex("\\s+"), " ").lowercase()

    private fun ensureUnique(name: String, parentId: String?, all: List<CategoryEntity>, exceptId: String?) {
        val clash = all.any { it.isVisible && it.parentId == parentId && it.id != exceptId && nameKey(it.name) == nameKey(name) }
        if (clash) throw CategoryError.DuplicateName(name)
    }

    private fun notifyChanged() = listeners.forEach { it.onLedgerChanged(ChangeReason.CATEGORIES_CHANGED) }

    companion object {
        const val MAX_NAME_LENGTH = 40
        private const val CHUNK = 500
    }
}
