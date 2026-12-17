package app.spendly.feature.entry

import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.spendly.core.domain.di.ApplicationScope
import app.spendly.core.domain.ledger.ExpenseDraft
import app.spendly.core.domain.ledger.ExpenseRules
import app.spendly.core.domain.ledger.LedgerWriter
import app.spendly.core.domain.money.AmountInput
import app.spendly.core.domain.money.AmountKey
import app.spendly.core.domain.money.MoneyFormatter
import app.spendly.core.domain.repository.CategoryRepository
import app.spendly.core.domain.repository.SettingsRepository
import app.spendly.core.domain.repository.TransactionRepository
import app.spendly.core.domain.repository.UsageRepository
import app.spendly.core.domain.suggest.SuggestionRanker
import app.spendly.core.domain.suggest.UsageSample
import app.spendly.core.domain.time.AppClock
import app.spendly.core.model.Category
import app.spendly.core.model.CategoryId
import app.spendly.core.model.CategoryTree
import app.spendly.core.model.KeypadLayout
import app.spendly.core.model.MoneyFormat
import app.spendly.core.model.TransactionId
import app.spendly.core.model.TransactionSource
import app.spendly.core.model.UserSettings
import app.spendly.core.ui.AppMessages
import app.spendly.core.ui.DateLabels
import app.spendly.core.ui.UserMessage
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

@Immutable
data class CategoryChoice(val id: String, val name: String, val groupName: String?, val iconKey: String, val colorKey: String)

@Immutable
data class PickerGroup(val group: CategoryChoice, val children: ImmutableList<CategoryChoice>)

@Immutable
data class SavedBanner(val text: String, val count: Int, val transactionId: String)

@Immutable
data class EntryUiState(
    val isEdit: Boolean = false,
    val loading: Boolean = true,
    val format: MoneyFormat = MoneyFormat(),
    val keypadLayout: KeypadLayout = KeypadLayout.PHONE,
    val amountText: String = "",
    val amountDisplay: String = "",
    val expressionDisplay: String? = null,
    val hasAmount: Boolean = false,
    val selected: CategoryChoice? = null,
    val suggestions: ImmutableList<CategoryChoice> = persistentListOf(),
    val frequentAmounts: ImmutableList<Long> = persistentListOf(),
    val pickerGroups: ImmutableList<PickerGroup> = persistentListOf(),
    val date: LocalDate = LocalDate.MIN,
    val dateLabel: String = "",
    val isToday: Boolean = true,
    val isYesterday: Boolean = false,
    val isFuture: Boolean = false,
    val timeLabel: String = "",
    val time: LocalTime = LocalTime.MIDNIGHT,
    val note: String = "",
    val keepAdding: Boolean = false,
    val banner: SavedBanner? = null,
) {
    val canSave: Boolean get() = hasAmount && selected != null && !loading
}

sealed interface EntryEffect {
    data object Close : EntryEffect
}

@HiltViewModel(assistedFactory = EntryViewModel.Factory::class)
class EntryViewModel @AssistedInject constructor(
    @Assisted private val editId: String?,
    @Assisted private val source: TransactionSource,
    private val savedState: SavedStateHandle,
    private val settingsRepository: SettingsRepository,
    private val categoryRepository: CategoryRepository,
    private val transactions: TransactionRepository,
    private val usage: UsageRepository,
    private val writer: LedgerWriter,
    private val messages: AppMessages,
    private val clock: AppClock,
    @param:ApplicationScope private val appScope: CoroutineScope,
) : ViewModel() {

    @AssistedFactory
    interface Factory {
        fun create(editId: String?, source: TransactionSource): EntryViewModel
    }

    /** The user's draft. Everything here survives process death. */
    private data class Draft(
        val amount: String,
        val categoryId: String?,
        val dateEpochDay: Long?,
        val timeSecond: Int?,
        val note: String,
        val keepAdding: Boolean,
    )

    private val draft = MutableStateFlow(
        Draft(
            amount = savedState[KEY_AMOUNT] ?: "",
            categoryId = savedState[KEY_CATEGORY],
            dateEpochDay = savedState[KEY_DATE],
            timeSecond = savedState[KEY_TIME],
            note = savedState[KEY_NOTE] ?: "",
            keepAdding = savedState[KEY_KEEP] ?: false,
        ),
    )

    private data class Loaded(
        val tree: CategoryTree,
        val samples: List<UsageSample>,
        /** In edit mode: the expense's original offset, to keep its wall-clock time. */
        val editZone: ZoneId?,
        val editCategoryId: String?,
    )

    private val loaded = MutableStateFlow<Loaded?>(null)
    private val banner = MutableStateFlow<SavedBanner?>(null)
    private var savedInSession = 0
    private val effects = Channel<EntryEffect>(Channel.BUFFERED)
    val effect: Flow<EntryEffect> = effects.receiveAsFlow()

    val state: StateFlow<EntryUiState> = combine(draft, loaded, settingsRepository.settings, banner) { d, l, s, b ->
        render(d, l, s, b)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, EntryUiState(isEdit = editId != null))

    init {
        viewModelScope.launch {
            val categories = categoryRepository.getAll()
            var editZone: ZoneId? = null
            var editCategory: String? = null
            if (editId != null) {
                val tx = transactions.get(TransactionId(editId))
                if (tx == null || tx.isDeleted) {
                    effects.send(EntryEffect.Close)
                    return@launch
                }
                editZone = ZoneOffset.ofTotalSeconds(tx.utcOffsetMinutes * 60)
                editCategory = tx.categoryId.value
                if (savedState.get<Boolean>(KEY_PREFILLED) != true) {
                    val local = tx.localDateTime
                    update {
                        Draft(
                            amount = AmountInput.fromMinor(tx.amountMinor).text,
                            categoryId = tx.categoryId.value,
                            dateEpochDay = local.toLocalDate().toEpochDay(),
                            timeSecond = local.toLocalTime().toSecondOfDay(),
                            note = tx.note.orEmpty(),
                            keepAdding = false,
                        )
                    }
                    savedState[KEY_PREFILLED] = true
                }
            }
            val samples = usage.samplesSince(clock.today().minusDays(SAMPLE_DAYS))
            loaded.value = Loaded(CategoryTree(categories), samples, editZone, editCategory)
        }
    }

    // ---- Events ------------------------------------------------------------------------

    fun onKey(key: AmountKey) {
        val decimals = currentSettings.moneyFormat.showDecimals
        update { it.copy(amount = AmountInput(it.amount).press(key, decimals).text) }
    }

    fun onFrequentAmount(amountMinor: Long) = update { it.copy(amount = AmountInput.fromMinor(amountMinor).text) }

    fun onCategory(id: String) = update { it.copy(categoryId = id) }

    fun onToday() = update { it.copy(dateEpochDay = null) }
    fun onYesterday() = update { it.copy(dateEpochDay = clock.today().minusDays(1).toEpochDay()) }
    fun onDate(date: LocalDate) = update { it.copy(dateEpochDay = if (date == clock.today()) null else date.toEpochDay()) }
    fun onTime(time: LocalTime) = update { it.copy(timeSecond = time.toSecondOfDay()) }
    fun onNote(note: String) = update { it.copy(note = note.take(ExpenseRules.MAX_NOTE_LENGTH)) }
    fun onKeepAdding(enabled: Boolean) = update { it.copy(keepAdding = enabled) }

    fun onSave() {
        val s = state.value
        val d = draft.value
        val amount = AmountInput(d.amount).totalMinor ?: return
        val categoryId = d.categoryId ?: return
        if (!s.canSave) return
        val loadedNow = loaded.value ?: return
        val zone = loadedNow.editZone ?: clock.zone()
        val today = clock.today()
        val date = d.dateEpochDay?.let(LocalDate::ofEpochDay) ?: today
        val time = d.timeSecond?.let { LocalTime.ofSecondOfDay(it.toLong()) } ?: clock.now().toLocalTime()
        val expenseDraft = ExpenseDraft(
            amountMinor = amount,
            categoryId = CategoryId(categoryId),
            localDateTime = date.atTime(time),
            zone = zone,
            note = d.note,
            source = source,
        )
        val name = s.selected?.name.orEmpty()
        val label = "${MoneyFormatter.format(amount, s.format)} · $name"

        if (editId != null) {
            effects.trySend(EntryEffect.Close)
            appScope.launch {
                runCatching { writer.updateExpense(TransactionId(editId), expenseDraft) }
                    .onSuccess { messages.post(UserMessage("Updated $label")) }
                    .onFailure { messages.post(UserMessage("Couldn't save: ${it.message}")) }
            }
            return
        }

        if (d.keepAdding) {
            // Clear amount and category; keep date (and an explicitly chosen time).
            update { it.copy(amount = "", categoryId = null, note = "") }
            val count = ++savedInSession
            appScope.launch {
                runCatching { writer.addExpense(expenseDraft) }
                    .onSuccess { id -> banner.value = SavedBanner("Saved $label", count, id.value) }
                    .onFailure { messages.post(UserMessage("Couldn't save: ${it.message}")) }
            }
        } else {
            effects.trySend(EntryEffect.Close)
            appScope.launch {
                runCatching { writer.addExpense(expenseDraft) }
                    .onSuccess { id -> messages.post(UserMessage("Saved $label", "Undo") { writer.delete(id) }) }
                    .onFailure { messages.post(UserMessage("Couldn't save: ${it.message}")) }
            }
        }
    }

    /** Undo the last save made in Keep-adding mode. */
    fun onUndoBanner() {
        val b = banner.value ?: return
        banner.value = null
        appScope.launch { writer.delete(TransactionId(b.transactionId)) }
    }

    fun onDelete() {
        val id = editId ?: return
        val s = state.value
        effects.trySend(EntryEffect.Close)
        appScope.launch {
            writer.delete(TransactionId(id))
            val label = "${MoneyFormatter.format(AmountInput(s.amountText).totalMinor ?: 0, s.format)} · ${s.selected?.name.orEmpty()}"
            messages.post(UserMessage("Deleted $label", "Undo") { writer.restore(TransactionId(id)) })
        }
    }

    // ---- State -------------------------------------------------------------------------

    private var currentSettings = UserSettings()

    private fun update(transform: (Draft) -> Draft) {
        draft.update(transform)
        val d = draft.value
        savedState[KEY_AMOUNT] = d.amount
        savedState[KEY_CATEGORY] = d.categoryId
        savedState[KEY_DATE] = d.dateEpochDay
        savedState[KEY_TIME] = d.timeSecond
        savedState[KEY_NOTE] = d.note
        savedState[KEY_KEEP] = d.keepAdding
    }

    private fun render(d: Draft, l: Loaded?, settings: UserSettings, b: SavedBanner?): EntryUiState {
        currentSettings = settings
        val format = settings.moneyFormat
        val input = AmountInput(d.amount)
        val total = input.totalMinor
        val today = clock.today()
        val date = d.dateEpochDay?.let(LocalDate::ofEpochDay) ?: today
        val time = d.timeSecond?.let { LocalTime.ofSecondOfDay(it.toLong()) } ?: clock.now().toLocalTime()
        val tree = l?.tree
        val selected = d.categoryId?.let { id -> tree?.let { choice(it, CategoryId(id)) } }
        val eligible = tree?.all?.filter { it.isPickable }.orEmpty()

        val suggestions = if (l == null) {
            emptyList()
        } else {
            val ranked = SuggestionRanker.rank(l.samples, date.atTime(time), settings.periodConfig, eligible.map { it.id }.toSet(), SUGGESTIONS)
            val filler = eligible.filter { it.parentId != null && it.id !in ranked }.sortedBy { it.sortOrder }
            (ranked + filler.map { it.id }).take(SUGGESTIONS).mapNotNull { choice(l.tree, it) }
        }
        val frequent = if (l != null && d.categoryId != null) {
            SuggestionRanker.frequentAmounts(l.samples, CategoryId(d.categoryId), clock.now())
        } else {
            emptyList()
        }

        return EntryUiState(
            isEdit = editId != null,
            loading = l == null,
            format = format,
            keypadLayout = settings.keypadLayout,
            amountText = d.amount,
            amountDisplay = MoneyFormatter.format(total ?: 0, format),
            expressionDisplay = if (input.isExpression) input.display else null,
            hasAmount = total != null,
            selected = selected,
            suggestions = suggestions.toImmutableList(),
            frequentAmounts = frequent.toImmutableList(),
            pickerGroups = tree?.let { pickerGroups(it, l.editCategoryId) } ?: persistentListOf(),
            date = date,
            dateLabel = DateLabels.day(date, today),
            isToday = date == today,
            isYesterday = date == today.minusDays(1),
            isFuture = date.isAfter(today),
            time = time,
            timeLabel = DateLabels.time(time),
            note = d.note,
            keepAdding = d.keepAdding,
            banner = b,
        )
    }

    private fun choice(tree: CategoryTree, id: CategoryId): CategoryChoice? {
        val c = tree.resolve(id) ?: return null
        return CategoryChoice(c.id.value, c.name, tree.parentOf(c.id)?.name, c.iconKey, c.colorKey)
    }

    private fun pickerGroups(tree: CategoryTree, keepId: String?): ImmutableList<PickerGroup> {
        fun visible(c: Category) = c.isPickable || c.id.value == keepId
        return tree.groups.filter { visible(it.group) || it.children.any(::visible) }.map { g ->
            PickerGroup(
                group = CategoryChoice(g.group.id.value, g.group.name, null, g.group.iconKey, g.group.colorKey),
                children = g.children.filter(::visible)
                    .map { CategoryChoice(it.id.value, it.name, g.group.name, it.iconKey, it.colorKey) }
                    .toImmutableList(),
            )
        }.toImmutableList()
    }

    private companion object {
        const val KEY_AMOUNT = "amount"
        const val KEY_CATEGORY = "category"
        const val KEY_DATE = "date"
        const val KEY_TIME = "time"
        const val KEY_NOTE = "note"
        const val KEY_KEEP = "keepAdding"
        const val KEY_PREFILLED = "prefilled"
        const val SAMPLE_DAYS = 180L
        const val SUGGESTIONS = 8
    }
}
