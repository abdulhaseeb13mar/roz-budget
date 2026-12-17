package app.spendly.core.domain.repository

import app.spendly.core.model.CategoryId

/** Input for creating a category or group. */
data class NewCategory(
    val name: String,
    val parentId: CategoryId?,
    val iconKey: String,
    val colorKey: String,
)

sealed class CategoryError(message: String) : IllegalArgumentException(message) {
    class BlankName : CategoryError("Name must not be blank")
    class DuplicateName(name: String) : CategoryError("A category named \"$name\" already exists here")
    class TooDeep : CategoryError("Categories can only be two levels deep")
    class NotFound(id: CategoryId) : CategoryError("Category $id not found")
}

interface CategoryWriter {
    suspend fun create(category: NewCategory): CategoryId
    suspend fun rename(id: CategoryId, name: String)
    suspend fun archive(id: CategoryId)
    suspend fun unarchive(id: CategoryId)
}
