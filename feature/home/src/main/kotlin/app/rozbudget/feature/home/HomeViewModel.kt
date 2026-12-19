package app.rozbudget.feature.home

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.rozbudget.core.domain.ledger.LedgerWriter
import app.rozbudget.core.domain.money.MoneyFormatter
import app.rozbudget.core.domain.repository.CategoryRepository
import app.rozbudget.core.domain.repository.SettingsRepository
import app.rozbudget.core.domain.repository.SummaryRepository
import app.rozbudget.core.domain.repository.TransactionRepository
import app.rozbudget.core.domain.summary.CategoryShares
import app.rozbudget.core.domain.summary.SummaryCalculator
import app.rozbudget.core.domain.time.AppClock
import app.rozbudget.core.domain.time.PeriodMath
import app.rozbudget.core.model.CategoryTree
import app.rozbudget.core.model.DailyCategoryTotal
import app.rozbudget.core.model.DateRange
import app.rozbudget.core.model.Granularity
import app.rozbudget.core.model.MoneyFormat
import app.rozbudget.core.model.Transaction
import app.rozbudget.core.model.TransactionId
import app.rozbudget.core.model.UserSettings
import app.rozbudget.core.ui.AppMessages
import app.rozbudget.core.ui.DateLabels
import app.rozbudget.core.ui.TransactionRowModel
import app.rozbudget.core.ui.UserMessage
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import javax.inject.Inject
import kotlin.math.roundToInt

@Immutable
data class CategoryShare(val name: String, val colorKey: String, val share: Float, val totalMinor: Long)

@Immutable
data class DaySection(val key: String, val label: String, val totalMinor: Long, val rows: ImmutableList<TransactionRowModel>)

@Immutable
data class Comparison(val percent: Int, val up: Boolean, val label: String)

@Immutable
data class HomeUiState(
    val loading: Boolean = true,
    val format: MoneyFormat = MoneyFormat(),
    val periodLabel: String = "",
    val canGoNext: Boolean = false,
    val isCurrentPeriod: Boolean = true,
    val totalMinor: Long = 0,
    val comparison: Comparison? = null,
    val perDayMinor: Long = 0,
    val todayMinor: Long? = null,
    val weekMinor: Long? = null,
    val shares: ImmutableList<CategoryShare> = persistentListOf(),
    val days: ImmutableList<DaySection> = persistentListOf(),
) {
    val isEmpty: Boolean get() = !loading && days.isEmpty()
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class HomeViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val categories: CategoryRepository,
    private val transactions: TransactionRepository,
    private val summaries: SummaryRepository,
    private val writer: LedgerWriter,
    private val messages: AppMessages,
    private val clock: AppClock,
) : ViewModel() {

    private val monthOffset = MutableStateFlow(0)

    val state: StateFlow<HomeUiState> = combine(settingsRepository.settings, monthOffset) { s, o -> s to o }
        .flatMapLatest { (settings, offset) ->
            val today = clock.today()
            val config = settings.periodConfig
            val month = PeriodMath.shift(today, Granularity.MONTH, offset, config)
            val previous = PeriodMath.shift(today, Granularity.MONTH, offset - 1, config)
            val week = PeriodMath.periodOf(today, Granularity.WEEK, config)
            val dailyRange = DateRange(minOf(previous.start, week.start), maxOf(month.endInclusive, today))
            combine(
                summaries.observeDaily(dailyRange),
                transactions.observeExpenses(month),
                categories.observeAll(),
            ) { daily, txs, cats ->
                build(settings, offset, today, month, previous, week, daily, txs, CategoryTree(cats))
            }
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    fun previousPeriod() = monthOffset.update { it - 1 }
    fun nextPeriod() = monthOffset.update { minOf(0, it + 1) }
    fun currentPeriod() = monthOffset.update { 0 }

    fun delete(id: String) {
        viewModelScope.launch {
            val tx = transactions.get(TransactionId(id)) ?: return@launch
            writer.delete(tx.id)
            val name = categories.get(tx.categoryId)?.name.orEmpty()
            val format = state.value.format
            messages.post(
                UserMessage("Deleted ${MoneyFormatter.format(tx.amountMinor, format)} · $name", "Undo") { writer.restore(tx.id) },
            )
        }
    }

    internal companion object {
        fun build(
            settings: UserSettings,
            offset: Int,
            today: LocalDate,
            month: DateRange,
            previous: DateRange,
            week: DateRange,
            daily: List<DailyCategoryTotal>,
            txs: List<Transaction>,
            tree: CategoryTree,
        ): HomeUiState {
            val isCurrent = offset == 0
            // Current period: compare month-to-date with the same number of days of the previous period.
            val effective = if (isCurrent) DateRange(month.start, minOf(today, month.endInclusive)) else month
            val elapsed = effective.dayCount
            val prevComparable = DateRange(
                previous.start,
                minOf(previous.start.plusDays(elapsed - 1), previous.endInclusive),
            )
            val total = SummaryCalculator.totals(daily, month).totalMinor
            val prevTotal = SummaryCalculator.totals(daily, prevComparable).totalMinor
            val labelMonth: YearMonth = PeriodMath.monthLabelOf(month.start, settings.periodConfig)
            val prevLabel = DateLabels.shortMonth(labelMonth.minusMonths(1))
            val comparison = if (prevTotal > 0 && total > 0) {
                val pct = ((total - prevTotal) * 100.0 / prevTotal).roundToInt()
                Comparison(kotlin.math.abs(pct), pct > 0, "vs $prevLabel")
            } else {
                null
            }

            val shares = CategoryShares.of(daily, month, tree).map { CategoryShare(it.name, it.colorKey, it.share, it.totalMinor) }

            val days = txs.groupBy { it.localDate }
                .toSortedMap(compareByDescending { it })
                .map { (date, list) ->
                    DaySection(
                        key = date.toString(),
                        label = DateLabels.day(date, today),
                        totalMinor = list.sumOf { it.amountMinor },
                        rows = list.sortedByDescending { it.occurredAt }.map { row(it, tree) }.toImmutableList(),
                    )
                }

            return HomeUiState(
                loading = false,
                format = settings.moneyFormat,
                periodLabel = DateLabels.month(labelMonth),
                canGoNext = !isCurrent,
                isCurrentPeriod = isCurrent,
                totalMinor = total,
                comparison = comparison,
                perDayMinor = if (elapsed > 0) total / elapsed else 0,
                todayMinor = if (isCurrent) SummaryCalculator.totals(daily, DateRange.single(today)).totalMinor else null,
                weekMinor = if (isCurrent) SummaryCalculator.totals(daily, DateRange(week.start, today)).totalMinor else null,
                shares = shares.toImmutableList(),
                days = days.toImmutableList(),
            )
        }

        private fun row(tx: Transaction, tree: CategoryTree): TransactionRowModel {
            val category = tree[tx.categoryId]
            val parent = tree.parentOf(tx.categoryId)
            return TransactionRowModel(
                id = tx.id.value,
                title = category?.name ?: "Unknown",
                subtitle = tx.note ?: parent?.name,
                iconKey = category?.iconKey ?: "category",
                colorKey = category?.colorKey ?: "cat_slate",
                amountMinor = tx.amountMinor,
                timeLabel = DateLabels.time(tx.localDateTime.toLocalTime()),
            )
        }
    }
}
