package app.spendly.feature.insights

import app.spendly.core.domain.di.ComputeDispatcher
import app.spendly.core.domain.explore.PeriodSelection
import app.spendly.core.domain.explore.RangeSpec
import app.spendly.core.domain.insights.DailyIndex
import app.spendly.core.domain.insights.PeriodFrame
import app.spendly.core.domain.repository.CategoryRepository
import app.spendly.core.domain.repository.SettingsRepository
import app.spendly.core.domain.repository.SummaryRepository
import app.spendly.core.domain.repository.TransactionRepository
import app.spendly.core.domain.time.AppClock
import app.spendly.core.model.Category
import app.spendly.core.model.CategoryTree
import app.spendly.core.model.DateRange
import app.spendly.core.model.MoneyFormat
import app.spendly.core.model.PeriodConfig
import app.spendly.core.model.Transaction
import app.spendly.core.model.UserSettings
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import java.time.LocalDate
import javax.inject.Inject

/** Everything the Insights screens compute from: one snapshot of the data for the selected range. */
class InsightsData(
    val settings: UserSettings,
    val spec: RangeSpec,
    val today: LocalDate,
    val frame: PeriodFrame,
    val index: DailyIndex,
    /** Expenses of the range and the year before it (for unusual amounts and recurring payments). */
    val expenses: List<Transaction>,
    val tree: CategoryTree,
) {
    val config: PeriodConfig get() = settings.periodConfig
    val format: MoneyFormat get() = settings.moneyFormat

    companion object {
        fun of(
            settings: UserSettings,
            spec: RangeSpec,
            today: LocalDate,
            index: DailyIndex,
            expenses: List<Transaction>,
            categories: List<Category>,
        ): InsightsData {
            val range = spec.resolve(today, settings.periodConfig, index.bounds)
            val granularity = (spec.concrete(today, settings.periodConfig) as? RangeSpec.Period)?.granularity
            return InsightsData(settings, spec, today, PeriodFrame(range, granularity), index, expenses, CategoryTree(categories))
        }
    }
}

/**
 * Loads [InsightsData] whenever the data, the settings or the shared period change. The daily
 * rollup is read and indexed once per data change and shared, so stepping periods only reads the
 * expenses of the new range.
 */
class InsightsSource @Inject constructor(
    private val settings: SettingsRepository,
    private val period: PeriodSelection,
    private val summaries: SummaryRepository,
    private val transactions: TransactionRepository,
    private val categories: CategoryRepository,
    private val clock: AppClock,
    @ComputeDispatcher private val compute: CoroutineDispatcher,
) {
    @OptIn(ExperimentalCoroutinesApi::class)
    fun data(scope: CoroutineScope): Flow<InsightsData> {
        val index = summaries.observeDaily(EVERYTHING)
            .map(DailyIndex::of)
            .flowOn(compute)
            .shareIn(scope, SharingStarted.WhileSubscribed(5_000), replay = 1)
        return combine(settings.settings, period.range, categories.observeAll(), ::Triple)
            .flatMapLatest { (s, spec, cats) ->
                val today = clock.today()
                val raw = if (spec == RangeSpec.AllTime) {
                    EVERYTHING
                } else {
                    spec.resolve(today, s.periodConfig, null).let { DateRange(it.start.minusDays(HISTORY_DAYS), it.endInclusive) }
                }
                combine(index, transactions.observeExpenses(raw)) { idx, txs -> InsightsData.of(s, spec, today, idx, txs, cats) }
            }
            .flowOn(compute)
    }

    fun step(steps: Int, data: InsightsData?) {
        val today = clock.today()
        val config = data?.config ?: PeriodConfig()
        period.update { if (it.canStep) it.step(steps, today, config) else it }
    }

    fun set(spec: RangeSpec) = period.set(spec)

    companion object {
        val EVERYTHING = DateRange(LocalDate.of(1970, 1, 1), LocalDate.of(9999, 12, 31))
        const val HISTORY_DAYS = 366L
    }
}
