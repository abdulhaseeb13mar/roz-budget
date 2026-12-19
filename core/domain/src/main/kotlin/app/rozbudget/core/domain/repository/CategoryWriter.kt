package app.rozbudget.core.domain.repository

import app.rozbudget.core.model.Category
import app.rozbudget.core.model.CategoryId
import app.rozbudget.core.model.TransactionId

/** Input for creating a category or group. */
data class NewCategory(val name: String, val parentId: CategoryId?, val iconKey: String, val colorKey: String)

sealed class CategoryError(message: String) : IllegalArgumentException(message) {
    class BlankName : CategoryError("Give it a name")
    class DuplicateName(name: String) : CategoryError("\"$name\" already exists here")
    class TooDeep : CategoryError("Categories can only be two levels deep")
    class NotFound(id: CategoryId) : CategoryError("Category $id not found")

    /** Delete refused: expenses (or merged categories) still point at it. */
    class InUse(val expenses: Int) :
        CategoryError(
            if (expenses >
                0
            ) {
                "It has $expenses ${if (expenses == 1) "expense" else "expenses"}. Archive it, or merge it into another category."
            } else {
                "Other categories were merged into it. Archive it instead."
            },
        )

    /** Delete or merge-into-a-category refused while the group still has categories. */
    class HasChildren : CategoryError("Move, merge or delete its categories first")
    class InvalidMerge(reason: String) : CategoryError(reason)
    class InvalidMove(reason: String) : CategoryError(reason)
}

/** An expense whose category an operation changed: from [from] to [to]. */
data class MovedTransaction(val id: TransactionId, val from: CategoryId, val to: CategoryId)

/**
 * What a category operation changed, so Undo can put it back: the categories as they were before,
 * and the expenses it moved. Undo is a new edit (fresh `updatedAt`), so backups and merges see it.
 */
data class CategoryUndo(val categoriesBefore: List<Category>, val movedTransactions: List<MovedTransaction> = emptyList()) {
    val isEmpty: Boolean get() = categoriesBefore.isEmpty() && movedTransactions.isEmpty()

    companion object {
        val NONE = CategoryUndo(emptyList())
    }
}

/** Result of merging one category into another. */
data class MergeResult(
    /** Records (expenses and hidden income, deleted ones included) that now belong to the target. */
    val movedRecords: Int,
    /** Child categories that moved into the target group (group merges only). */
    val movedCategories: Int,
    val undo: CategoryUndo,
)

/**
 * The single write path for categories. Every change is validated, atomic, stamps `updatedAt`
 * and notifies [app.rozbudget.core.domain.ledger.LedgerChangeListener]s.
 *
 * Rules (docs/PLAN.md §7.6): two levels at most; names unique within a group (case and spaces
 * ignored); delete only when unused; every destructive change returns a [CategoryUndo].
 */
interface CategoryWriter {
    suspend fun create(category: NewCategory): CategoryId
    suspend fun rename(id: CategoryId, name: String)

    /** Changes name, icon and colour together (the edit sheet). */
    suspend fun edit(id: CategoryId, name: String, iconKey: String, colorKey: String)
    suspend fun archive(id: CategoryId)
    suspend fun unarchive(id: CategoryId)

    /**
     * Moves a category into another group, or makes it a group when [newParentId] is null.
     * A group can move into another group only when it has no categories of its own.
     */
    suspend fun move(id: CategoryId, newParentId: CategoryId?): CategoryUndo

    /** Sets the display order of the siblings under [parentId] (null: the groups). */
    suspend fun reorder(parentId: CategoryId?, orderedIds: List<CategoryId>)

    /**
     * Merges [sourceId] into [targetId]: every record of the source moves to the target, and the
     * source is retired with `mergedIntoId`, so later imports that mention it land in the target.
     * Merging a group into a group also moves its categories (a same-named one merges too).
     */
    suspend fun merge(sourceId: CategoryId, targetId: CategoryId): MergeResult

    /** Deletes an unused category (tombstone). Throws [CategoryError.InUse] otherwise. */
    suspend fun delete(id: CategoryId): CategoryUndo

    /** Puts back what [undo] describes. */
    suspend fun undo(undo: CategoryUndo)
}
