package app.rozbudget.feature.categories

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.rozbudget.core.domain.repository.CategoryError
import app.rozbudget.core.domain.repository.CategoryRepository
import app.rozbudget.core.domain.repository.CategoryWriter
import app.rozbudget.core.domain.repository.NewCategory
import app.rozbudget.core.domain.repository.SummaryRepository
import app.rozbudget.core.model.Category
import app.rozbudget.core.model.CategoryId
import app.rozbudget.core.model.CategoryTotal
import app.rozbudget.core.model.CategoryTree
import app.rozbudget.core.model.DateRange
import app.rozbudget.core.ui.AppMessages
import app.rozbudget.core.ui.CategoryChoices
import app.rozbudget.core.ui.PickerGroup
import app.rozbudget.core.ui.UserMessage
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate

@Immutable
data class ParentOption(val id: String?, val name: String, val iconKey: String, val colorKey: String)

data class CategoryEditUiState(
    val loading: Boolean = true,
    val isNew: Boolean = true,
    val name: String = "",
    val iconKey: String = DEFAULT_ICON,
    val colorKey: String = DEFAULT_COLOR,
    val parentId: String? = null,
    val parentName: String? = null,
    /** False for a group that still has categories: it can't go inside another group. */
    val canChangeParent: Boolean = true,
    val parentOptions: ImmutableList<ParentOption> = persistentListOf(),
    val archived: Boolean = false,
    val childCount: Int = 0,
    val expenseCount: Int = 0,
    val mergeTargets: ImmutableList<PickerGroup> = persistentListOf(),
    val error: String? = null,
    /** Set when Delete was refused; the screen offers Archive or Merge instead. */
    val deleteRefusal: String? = null,
    val busy: Boolean = false,
) {
    val isGroup: Boolean get() = parentId == null
    val canSave: Boolean get() = !loading && !busy && name.isNotBlank()
    val title: String get() = when {
        isNew && isGroup -> "New group"
        isNew -> "New category"
        isGroup -> "Edit group"
        else -> "Edit category"
    }

    companion object {
        const val DEFAULT_ICON = "category"
        const val DEFAULT_COLOR = "cat_lime"
    }
}

sealed interface CategoryEditEffect {
    data object Close : CategoryEditEffect
}

@HiltViewModel(assistedFactory = CategoryEditViewModel.Factory::class)
class CategoryEditViewModel @AssistedInject constructor(
    @Assisted("id") private val categoryId: String?,
    @Assisted("parent") private val initialParentId: String?,
    private val categories: CategoryRepository,
    private val summaries: SummaryRepository,
    private val writer: CategoryWriter,
    private val messages: AppMessages,
) : ViewModel() {

    @AssistedFactory
    interface Factory {
        fun create(@Assisted("id") id: String?, @Assisted("parent") parentId: String?): CategoryEditViewModel
    }

    private data class Form(val name: String, val iconKey: String, val colorKey: String, val parentId: String?)

    private val form = MutableStateFlow<Form?>(null)
    private val error = MutableStateFlow<String?>(null)
    private val deleteRefusal = MutableStateFlow<String?>(null)
    private val busy = MutableStateFlow(false)
    private val effects = Channel<CategoryEditEffect>(Channel.BUFFERED)
    val effect: Flow<CategoryEditEffect> = effects.receiveAsFlow()

    private val allTime = DateRange(LocalDate.of(1970, 1, 1), LocalDate.of(9999, 12, 31))

    init {
        viewModelScope.launch {
            val all = categories.observeAll().first()
            val existing = categoryId?.let { id -> all.firstOrNull { it.id.value == id } }
            val parent = initialParentId?.let { id -> all.firstOrNull { it.id.value == id } }
            form.value = if (existing != null) {
                Form(existing.name, existing.iconKey, existing.colorKey, existing.parentId?.value)
            } else {
                Form("", parent?.iconKey ?: CategoryEditUiState.DEFAULT_ICON, parent?.colorKey ?: CategoryEditUiState.DEFAULT_COLOR, parent?.id?.value)
            }
        }
    }

    val state: StateFlow<CategoryEditUiState> = combine(
        combine(form, error, deleteRefusal, busy) { f, e, r, b -> Quad(f, e, r, b) },
        categories.observeAll(),
        summaries.observeByCategory(allTime),
    ) { (f, e, r, b), all, totals -> build(f, e, r, b, all, totals) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CategoryEditUiState())

    private data class Quad(val form: Form?, val error: String?, val refusal: String?, val busy: Boolean)

    private fun build(f: Form?, e: String?, refusal: String?, b: Boolean, all: List<Category>, totals: List<CategoryTotal>): CategoryEditUiState {
        if (f == null) return CategoryEditUiState()
        val visible = all.filter { !it.isDeleted && it.mergedIntoId == null }
        val tree = CategoryTree(visible)
        val self = categoryId?.let { id -> visible.firstOrNull { it.id.value == id } }
        val children = self?.let { s -> visible.count { it.parentId == s.id } } ?: 0
        val canChangeParent = self == null || !self.isGroup || children == 0
        val options = buildList {
            add(ParentOption(null, "None (make it a group)", "category", "cat_slate"))
            tree.groups.map { it.group }.filter { it.id.value != categoryId }.forEach {
                add(ParentOption(it.id.value, it.name, it.iconKey, it.colorKey))
            }
        }
        val targets = if (self == null) {
            persistentListOf()
        } else {
            CategoryChoices.groups(tree) { c ->
                c.id != self.id && c.parentId != self.id && !c.isArchived && (children == 0 || c.isGroup)
            }
        }
        return CategoryEditUiState(
            loading = false,
            isNew = categoryId == null,
            name = f.name,
            iconKey = f.iconKey,
            colorKey = f.colorKey,
            parentId = f.parentId,
            parentName = f.parentId?.let { id -> visible.firstOrNull { it.id.value == id }?.name },
            canChangeParent = canChangeParent,
            parentOptions = options.toImmutableList(),
            archived = self?.isArchived == true,
            childCount = children,
            expenseCount = self?.let { s -> totals.firstOrNull { it.categoryId == s.id }?.count } ?: 0,
            mergeTargets = targets,
            error = e,
            deleteRefusal = refusal,
            busy = b,
        )
    }

    fun onName(value: String) = edit { it.copy(name = value.take(NAME_LIMIT)) }
    fun onIcon(key: String) = edit { it.copy(iconKey = key) }
    fun onColor(key: String) = edit { it.copy(colorKey = key) }
    fun onParent(id: String?) = edit { it.copy(parentId = id) }
    fun dismissRefusal() {
        deleteRefusal.value = null
    }

    private fun edit(change: (Form) -> Form) {
        form.update { it?.let(change) }
        error.value = null
    }

    fun onSave() {
        val f = form.value ?: return
        run {
            if (categoryId == null) {
                writer.create(NewCategory(f.name, f.parentId?.let(::CategoryId), f.iconKey, f.colorKey))
                messages.post(UserMessage("Added ${f.name.trim()}"))
            } else {
                val id = CategoryId(categoryId)
                val before = categories.get(id)
                writer.edit(id, f.name, f.iconKey, f.colorKey)
                if (before != null && before.parentId?.value != f.parentId) {
                    val undo = writer.move(id, f.parentId?.let(::CategoryId))
                    val where = f.parentId?.let { p -> categories.get(CategoryId(p))?.name }?.let { "to $it" } ?: "out as a group"
                    messages.post(UserMessage("Moved ${f.name.trim()} $where", "Undo") { writer.undo(undo) })
                }
            }
            effects.send(CategoryEditEffect.Close)
        }
    }

    fun onToggleArchive() {
        val id = categoryId?.let(::CategoryId) ?: return
        run {
            val name = categories.get(id)?.name.orEmpty()
            if (state.value.archived) {
                writer.unarchive(id)
                messages.post(UserMessage("$name is back in the picker"))
            } else {
                writer.archive(id)
                messages.post(UserMessage("Archived $name. Its history stays in your totals.", "Undo") { writer.unarchive(id) })
            }
        }
    }

    fun onDelete() {
        val id = categoryId?.let(::CategoryId) ?: return
        run {
            val name = categories.get(id)?.name.orEmpty()
            try {
                val undo = writer.delete(id)
                messages.post(UserMessage("Deleted $name", "Undo") { writer.undo(undo) })
                effects.send(CategoryEditEffect.Close)
            } catch (e: CategoryError.InUse) {
                deleteRefusal.value = e.message
            } catch (e: CategoryError.HasChildren) {
                deleteRefusal.value = e.message
            }
        }
    }

    fun onMerge(targetId: String) {
        val id = categoryId?.let(::CategoryId) ?: return
        run {
            val name = categories.get(id)?.name.orEmpty()
            val target = categories.get(CategoryId(targetId))?.name.orEmpty()
            val result = writer.merge(id, CategoryId(targetId))
            val records = result.movedRecords
            val moved = if (records == 1) "1 record moved" else "$records records moved"
            messages.post(UserMessage("Merged $name into $target · $moved", "Undo") { writer.undo(result.undo) })
            effects.send(CategoryEditEffect.Close)
        }
    }

    /** Runs a write; validation errors show on the screen instead of crashing. */
    private fun run(block: suspend () -> Unit) {
        if (busy.value) return
        busy.value = true
        viewModelScope.launch {
            try {
                block()
            } catch (e: CategoryError) {
                error.value = e.message
            } finally {
                busy.value = false
            }
        }
    }

    private companion object {
        const val NAME_LIMIT = 40
    }
}
