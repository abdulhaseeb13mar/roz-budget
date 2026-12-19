package app.rozbudget.widget

import android.content.Context
import android.content.Intent
import app.rozbudget.core.domain.repository.CategoryRepository
import app.rozbudget.core.domain.repository.SettingsRepository
import app.rozbudget.core.domain.repository.SummaryRepository
import app.rozbudget.core.domain.summary.CategoryShares
import app.rozbudget.core.domain.summary.Slice
import app.rozbudget.core.domain.time.AppClock
import app.rozbudget.core.domain.time.PeriodMath
import app.rozbudget.core.model.CategoryTree
import app.rozbudget.core.model.Granularity
import app.rozbudget.core.model.MoneyFormat
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.update
import java.time.format.TextStyle
import java.util.Locale
import javax.inject.Inject

/** What the month widget shows: the same groups and figures as the donut on Home. */
data class MonthWidgetState(
    /** "December" (the label month, which honours a custom month start day). */
    val title: String,
    val totalMinor: Long,
    val format: MoneyFormat,
    val slices: List<Slice>,
)

class MonthWidgetSource @Inject constructor(
    private val settings: SettingsRepository,
    private val categories: CategoryRepository,
    private val summaries: SummaryRepository,
    private val clock: AppClock,
) {
    /**
     * The month is worked out afresh on every [DayChanges] tick, so a widget session that is still
     * running when the date changes (midnight, clock or time-zone change) moves to the new month.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun observe(): Flow<MonthWidgetState> = combine(DayChanges.ticks, settings.settings) { _, s -> s }.flatMapLatest { s ->
        val month = PeriodMath.periodOf(clock.today(), Granularity.MONTH, s.periodConfig)
        val title = PeriodMath.monthLabelOf(month.start, s.periodConfig).month.getDisplayName(TextStyle.FULL, Locale.ENGLISH)
        combine(categories.observeAll(), summaries.observeDaily(month)) { cats, daily ->
            val slices = CategoryShares.of(daily, month, CategoryTree(cats))
            MonthWidgetState(title, slices.sumOf { it.totalMinor }, s.moneyFormat, slices)
        }
    }

    suspend fun load(): MonthWidgetState = observe().first()
}

/** Bumped by [WidgetClockReceiver] when the date may have changed under a running widget. */
object DayChanges {
    private val _ticks = MutableStateFlow(0L)
    val ticks: StateFlow<Long> = _ticks

    fun bump() = _ticks.update { it + 1 }
}

/** Screens the widgets open. The app provides them, since only it knows its activities. */
interface WidgetLaunches {
    /** The app on Home (not a launcher start, so "Open the app on" doesn't apply). */
    fun home(context: Context): Intent

    /** Quick Add, recording the widget as the expense's source. */
    fun addExpense(context: Context): Intent
}

@EntryPoint
@InstallIn(SingletonComponent::class)
interface WidgetEntryPoint {
    fun monthSource(): MonthWidgetSource
    fun launches(): WidgetLaunches
}
