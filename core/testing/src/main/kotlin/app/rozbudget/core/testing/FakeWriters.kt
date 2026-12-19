package app.rozbudget.core.testing

import app.rozbudget.core.domain.repository.CategoryError
import app.rozbudget.core.domain.repository.CategoryUndo
import app.rozbudget.core.domain.repository.CategoryWriter
import app.rozbudget.core.domain.repository.MergeResult
import app.rozbudget.core.domain.repository.NewCategory
import app.rozbudget.core.domain.repository.SummaryRepository
import app.rozbudget.core.domain.summary.SummaryCalculator
import app.rozbudget.core.model.Category
import app.rozbudget.core.model.CategoryId
import app.rozbudget.core.model.CategoryTotal
import app.rozbudget.core.model.DailyCategoryTotal
import app.rozbudget.core.model.DateRange
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import java.time.Instant

/**
 * Category writer over a [FakeCategoryRepository]: applies simplified versions of the real rules
 * and records every call. Set [failNext] to make the next call throw.
 */
class FakeCategoryWriter(private val repo: FakeCategoryRepository) : CategoryWriter {
    val calls = mutableListOf<String>()
    var failNext: CategoryError? = null
    private var next = 1

    private fun check(call: String) {
        calls += call
        failNext?.let {
            failNext = null
            throw it
        }
    }

    private fun get(id: CategoryId) = repo.state.value.firstOrNull { it.id == id } ?: throw CategoryError.NotFound(id)
    private fun put(c: Category) = repo.state.update { list -> list.map { if (it.id == c.id) c else it } }

    override suspend fun create(category: NewCategory): CategoryId {
        check("create:${category.name}:${category.parentId?.value}")
        val id = CategoryId("new${next++}")
        repo.state.update {
            it + Build.category(id.value, category.parentId?.value, category.name.trim(), category.iconKey, category.colorKey)
        }
        return id
    }

    override suspend fun rename(id: CategoryId, name: String) {
        check("rename:${id.value}:$name")
        put(get(id).copy(name = name))
    }

    override suspend fun edit(id: CategoryId, name: String, iconKey: String, colorKey: String) {
        check("edit:${id.value}:$name:$iconKey:$colorKey")
        put(get(id).copy(name = name.trim(), iconKey = iconKey, colorKey = colorKey))
    }

    override suspend fun archive(id: CategoryId) {
        check("archive:${id.value}")
        put(get(id).copy(archivedAt = Instant.EPOCH))
    }

    override suspend fun unarchive(id: CategoryId) {
        check("unarchive:${id.value}")
        put(get(id).copy(archivedAt = null))
    }

    override suspend fun move(id: CategoryId, newParentId: CategoryId?): CategoryUndo {
        check("move:${id.value}:${newParentId?.value}")
        val before = get(id)
        put(before.copy(parentId = newParentId))
        return CategoryUndo(listOf(before))
    }

    override suspend fun reorder(parentId: CategoryId?, orderedIds: List<CategoryId>) {
        check("reorder:${parentId?.value}:${orderedIds.joinToString(",") { it.value }}")
        orderedIds.forEachIndexed { i, id -> put(get(id).copy(sortOrder = i)) }
    }

    override suspend fun merge(sourceId: CategoryId, targetId: CategoryId): MergeResult {
        check("merge:${sourceId.value}:${targetId.value}")
        val before = get(sourceId)
        put(before.copy(mergedIntoId = targetId))
        return MergeResult(movedRecords = 3, movedCategories = 0, undo = CategoryUndo(listOf(before)))
    }

    override suspend fun delete(id: CategoryId): CategoryUndo {
        check("delete:${id.value}")
        val before = get(id)
        put(before.copy(deletedAt = Instant.EPOCH))
        return CategoryUndo(listOf(before))
    }

    override suspend fun undo(undo: CategoryUndo) {
        calls += "undo:${undo.categoriesBefore.joinToString(",") { it.id.value }}"
        undo.categoriesBefore.forEach(::put)
    }
}

/** Summaries computed from a [FakeLedger], the way the database triggers keep them. */
class FakeSummaryRepository(private val ledger: FakeLedger) : SummaryRepository {
    private fun dailyOf(range: DateRange): List<DailyCategoryTotal> = Build.daily(ledger.rows.value.values.toList()).filter { it.date in range }

    override fun observeDaily(range: DateRange): Flow<List<DailyCategoryTotal>> = ledger.rows.map { dailyOf(range) }
    override suspend fun daily(range: DateRange): List<DailyCategoryTotal> = dailyOf(range)
    override fun observeByCategory(range: DateRange): Flow<List<CategoryTotal>> = ledger.rows.map { SummaryCalculator.byCategory(dailyOf(range), range) }
    override suspend fun rebuild(): Int = 0
    override suspend fun verify(): Boolean = true
}

class FakeSavedViewRepository : app.rozbudget.core.domain.explore.SavedViewRepository {
    val state = kotlinx.coroutines.flow.MutableStateFlow<List<app.rozbudget.core.domain.explore.SavedView>>(emptyList())
    override val views: Flow<List<app.rozbudget.core.domain.explore.SavedView>> = state

    override suspend fun save(view: app.rozbudget.core.domain.explore.SavedView) = state.update { list ->
        if (list.any { it.id == view.id }) list.map { if (it.id == view.id) view else it } else list + view
    }

    override suspend fun delete(id: String) = state.update { list -> list.filterNot { it.id == id } }

    override suspend fun upsertAll(views: List<app.rozbudget.core.domain.explore.SavedView>) = state.update { list ->
        val incoming = views.associateBy { it.id }
        val known = list.mapTo(HashSet()) { it.id }
        list.map { incoming[it.id] ?: it } + views.filter { it.id !in known }
    }
}

/** Records written files instead of touching the disk. */
class FakeShareableFiles : app.rozbudget.core.domain.export.ShareableFiles {
    val written = mutableListOf<Triple<String, String, Boolean>>()
    override suspend fun writeText(fileName: String, text: String, withBom: Boolean): String {
        written += Triple(fileName, text, withBom)
        return "content://test/$fileName"
    }
}
