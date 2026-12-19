package app.rozbudget.core.backup

import app.rozbudget.core.database.entity.CategoryEntity
import app.rozbudget.core.database.entity.ImportBatchEntity
import app.rozbudget.core.database.entity.TransactionEntity
import java.util.Locale

/** The writes a merge needs, in the order they must be applied. */
internal class MergePlan(
    /** Parents before children; merge links are set afterwards through [categoryUpdates]. */
    val categoryInserts: List<CategoryEntity>,
    val categoryUpdates: List<CategoryEntity>,
    val batchInserts: List<ImportBatchEntity>,
    val transactionInserts: List<TransactionEntity>,
    val transactionUpdates: List<TransactionEntity>,
    val transactionsUnchanged: Int,
    /** A category id from the file → the category its records land in on this phone. */
    val categoryFor: (String) -> String = { it },
) {
    val isEmpty: Boolean
        get() = categoryInserts.isEmpty() && categoryUpdates.isEmpty() && batchInserts.isEmpty() &&
            transactionInserts.isEmpty() && transactionUpdates.isEmpty()
}

/**
 * Merging a backup into existing data (docs/PLAN.md §10.5), planned without I/O so the preview
 * and the import apply exactly the same rules:
 * - rows match by id: a new row is inserted; for a row both sides have, the newer `updatedAt`
 *   wins, deletes (tombstones) included, so nothing comes back that was deleted later;
 * - a category new to this phone but named like one of yours, in the same group, maps onto yours;
 * - records follow category merges made on this phone;
 * - merging the same file again changes nothing.
 * Categories keep their group on this phone: moving categories between groups isn't merged.
 */
internal object BackupMerge {

    fun plan(
        localCategories: List<CategoryEntity>,
        /** This phone's rows that share an id with the file. */
        localTransactions: Map<String, TransactionEntity>,
        localBatchIds: Set<String>,
        data: BackupData,
    ): MergePlan {
        val current = localCategories.associateBy { it.id }.toMutableMap()
        val byName = HashMap<String, String>()
        localCategories.filter { it.deletedAt == null }
            .sortedWith(compareBy({ it.mergedIntoId != null }, { it.archivedAt != null }, { it.sortOrder }, { it.id }))
            .forEach { byName.putIfAbsent(nameKey(it.parentId, it.name), it.id) }

        val idMap = HashMap<String, String>() // file category id -> id on this phone
        val inserts = LinkedHashMap<String, CategoryEntity>()
        val updates = LinkedHashMap<String, CategoryEntity>()

        // Groups first, so every category's group is already mapped.
        for (c in data.categories.sortedWith(compareBy({ it.parentId != null }, { it.sortOrder }, { it.id }))) {
            val mine = current[c.id]
            if (mine != null) {
                idMap[c.id] = c.id
                if (c.updatedAt > mine.updatedAt) {
                    val newer = c.toEntity().copy(parentId = mine.parentId, mergedIntoId = mine.mergedIntoId)
                    current[c.id] = newer
                    updates[c.id] = newer
                }
                continue
            }
            val parent = c.parentId?.let { groupOf(idMap[it] ?: it, current) }
            val sameName = byName[nameKey(parent, c.name)]
            if (sameName != null && c.deletedAt == null) {
                idMap[c.id] = sameName
                continue
            }
            val fresh = c.toEntity().copy(parentId = parent, mergedIntoId = null)
            idMap[c.id] = c.id
            current[c.id] = fresh
            inserts[c.id] = fresh
            if (c.deletedAt == null) byName.putIfAbsent(nameKey(parent, c.name), c.id)
        }

        // Merge links: for categories the file brings in or edited later than this phone did.
        val links = ArrayList<CategoryEntity>()
        for (c in data.categories) {
            val into = c.mergedIntoId ?: continue
            val self = idMap[c.id] ?: continue
            val target = idMap[into] ?: continue
            if (self == target) continue
            when (self) {
                in inserts -> links += inserts.getValue(self).copy(mergedIntoId = target).also { current[self] = it }
                in updates -> updates[self] = updates.getValue(self).copy(mergedIntoId = target).also { current[self] = it }
            }
        }

        fun resolve(id: String): String {
            var at = id
            val seen = HashSet<String>()
            while (seen.add(at)) at = current[at]?.mergedIntoId ?: return at
            return at
        }

        val txInserts = ArrayList<TransactionEntity>()
        val txUpdates = ArrayList<TransactionEntity>()
        var unchanged = 0
        for (t in data.transactions) {
            val mine = localTransactions[t.id]
            when {
                mine == null -> txInserts += t.toEntity().copy(categoryId = resolve(idMap[t.categoryId] ?: t.categoryId))
                t.updatedAt > mine.updatedAt -> txUpdates += t.toEntity().copy(categoryId = resolve(idMap[t.categoryId] ?: t.categoryId))
                else -> unchanged++
            }
        }

        return MergePlan(
            categoryInserts = inserts.values.toList(),
            categoryUpdates = updates.values.toList() + links,
            batchInserts = data.importBatches.filter { it.id !in localBatchIds }.map { it.toEntity() },
            transactionInserts = txInserts,
            transactionUpdates = txUpdates,
            transactionsUnchanged = unchanged,
            categoryFor = { resolve(idMap[it] ?: it) },
        )
    }

    private fun nameKey(parentId: String?, name: String) = "${parentId.orEmpty()}\u0000${name.trim().lowercase(Locale.ROOT)}"

    /** Categories nest one level: a category placed under another category joins that one's group. */
    private fun groupOf(id: String, categories: Map<String, CategoryEntity>): String = categories[id]?.parentId ?: id
}
