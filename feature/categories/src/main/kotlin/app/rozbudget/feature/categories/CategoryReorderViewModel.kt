package app.rozbudget.feature.categories

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.rozbudget.core.domain.repository.CategoryRepository
import app.rozbudget.core.domain.repository.CategoryWriter
import app.rozbudget.core.model.CategoryId
import app.rozbudget.core.model.CategoryTree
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
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ReorderUiState(
    val loading: Boolean = true,
    /** "Groups", or the group whose categories are being ordered. */
    val title: String = "",
    val items: ImmutableList<CategoryItem> = persistentListOf(),
    val changed: Boolean = false,
)

/** Orders the groups ([parentId] null) or the categories of one group. Saved on Done. */
@HiltViewModel(assistedFactory = CategoryReorderViewModel.Factory::class)
class CategoryReorderViewModel @AssistedInject constructor(
    @Assisted private val parentId: String?,
    private val categories: CategoryRepository,
    private val writer: CategoryWriter,
) : ViewModel() {

    @AssistedFactory
    interface Factory {
        fun create(parentId: String?): CategoryReorderViewModel
    }

    private val mutableState = MutableStateFlow(ReorderUiState())
    val state: StateFlow<ReorderUiState> = mutableState.asStateFlow()

    private val effects = Channel<Unit>(Channel.BUFFERED)

    /** Emits when the screen should close. */
    val closed: Flow<Unit> = effects.receiveAsFlow()

    init {
        viewModelScope.launch {
            val visible = categories.observeAll().first().filter { !it.isDeleted && it.mergedIntoId == null }
            val tree = CategoryTree(visible)
            val siblings = if (parentId == null) tree.groups.map { it.group } else tree.groups.firstOrNull { it.group.id.value == parentId }?.children.orEmpty()
            mutableState.value = ReorderUiState(
                loading = false,
                title = parentId?.let { id -> tree[CategoryId(id)]?.name } ?: "Groups",
                items = siblings.map {
                    CategoryItem(it.id.value, it.name, it.iconKey, it.colorKey, it.isGroup, it.isArchived, count = 0, totalMinor = 0)
                }.toImmutableList(),
            )
        }
    }

    fun move(from: Int, to: Int) = mutableState.update { s ->
        if (from !in s.items.indices || to !in s.items.indices || from == to) return@update s
        val list = s.items.toMutableList().apply { add(to, removeAt(from)) }
        s.copy(items = list.toImmutableList(), changed = true)
    }

    fun done() {
        viewModelScope.launch {
            val s = mutableState.value
            if (s.changed) writer.reorder(parentId?.let(::CategoryId), s.items.map { CategoryId(it.id) })
            effects.send(Unit)
        }
    }
}
