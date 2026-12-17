package app.spendly.core.model

import java.time.Instant

enum class CategoryOrigin { USER, WALLET_IMPORT }

/**
 * A spending category. Two levels: a group (parentId == null) and its categories.
 * Transactions may point at either level.
 */
data class Category(
    val id: CategoryId,
    val parentId: CategoryId?,
    val name: String,
    val iconKey: String,
    val colorKey: String,
    val sortOrder: Int,
    val archivedAt: Instant? = null,
    val mergedIntoId: CategoryId? = null,
    val origin: CategoryOrigin = CategoryOrigin.USER,
    val originRef: String? = null,
    val createdAt: Instant,
    val updatedAt: Instant,
    val deletedAt: Instant? = null,
) {
    val isGroup: Boolean get() = parentId == null
    val isArchived: Boolean get() = archivedAt != null
    val isDeleted: Boolean get() = deletedAt != null

    /** Selectable when adding a new expense. */
    val isPickable: Boolean get() = !isArchived && !isDeleted && mergedIntoId == null
}

/** A group with its (sorted) child categories. */
data class CategoryGroup(
    val group: Category,
    val children: List<Category>,
)

/** Category hierarchy helpers built from a flat list. */
class CategoryTree(categories: List<Category>) {
    private val byId: Map<CategoryId, Category> = categories.associateBy { it.id }

    val groups: List<CategoryGroup> = categories
        .filter { it.parentId == null }
        .sortedWith(compareBy({ it.sortOrder }, { it.name.lowercase() }))
        .map { group ->
            CategoryGroup(
                group = group,
                children = categories
                    .filter { it.parentId == group.id }
                    .sortedWith(compareBy({ it.sortOrder }, { it.name.lowercase() })),
            )
        }

    operator fun get(id: CategoryId): Category? = byId[id]

    fun parentOf(id: CategoryId): Category? = byId[id]?.parentId?.let { byId[it] }

    /** The group a category belongs to (itself if it is a group). */
    fun groupOf(id: CategoryId): Category? {
        val c = byId[id] ?: return null
        return if (c.parentId == null) c else byId[c.parentId]
    }

    /** Follows merge pointers to the category that currently represents [id]. */
    fun resolve(id: CategoryId): Category? {
        var current = byId[id] ?: return null
        val seen = mutableSetOf<CategoryId>()
        while (current.mergedIntoId != null && seen.add(current.id)) {
            current = byId[current.mergedIntoId!!] ?: return current
        }
        return current
    }

    /** "Group › Category", or just the group name. */
    fun displayPath(id: CategoryId): String {
        val c = byId[id] ?: return ""
        val parent = c.parentId?.let { byId[it] }
        return if (parent == null) c.name else "${parent.name} › ${c.name}"
    }

    /** All ids of a category plus its children (for "include subcategories" filters). */
    fun withDescendants(id: CategoryId): Set<CategoryId> =
        buildSet {
            add(id)
            byId.values.filter { it.parentId == id }.forEach { add(it.id) }
        }

    val all: Collection<Category> get() = byId.values
}
