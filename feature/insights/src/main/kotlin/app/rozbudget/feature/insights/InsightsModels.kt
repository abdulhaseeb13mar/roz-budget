package app.rozbudget.feature.insights

import androidx.compose.runtime.Immutable
import app.rozbudget.core.domain.explore.RangeSpec
import app.rozbudget.core.domain.insights.CategoryLevel
import app.rozbudget.core.domain.time.RangePreset
import app.rozbudget.core.model.Granularity
import app.rozbudget.core.model.MoneyFormat
import app.rozbudget.core.ui.TransactionRowModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import java.time.DayOfWeek
import java.time.LocalDate

/** The parts of the Insights screen a highlight can point at. */
enum class InsightsSection { OVERVIEW, HIGHLIGHTS, PACE, CATEGORIES, TREND, PATTERNS, TOP }

/** Choices made on the screen itself (not part of the shared period). */
data class InsightsOptions(val level: CategoryLevel = CategoryLevel.GROUP, val trend: Granularity = Granularity.MONTH, val stacked: Boolean = true)

@Immutable
data class InsightsUiState(
    val loading: Boolean = true,
    val format: MoneyFormat = MoneyFormat(),
    val title: String = "",
    val subtitle: String? = null,
    val spec: RangeSpec = RangeSpec.Preset(RangePreset.THIS_MONTH),
    val canStep: Boolean = true,
    val isEmpty: Boolean = false,
    val overview: OverviewUi? = null,
    val highlights: ImmutableList<HighlightUi> = persistentListOf(),
    val pace: PaceUi? = null,
    val categories: CategoriesUi? = null,
    val trend: TrendUi? = null,
    val patterns: PatternsUi? = null,
    val top: ImmutableList<TransactionRowModel> = persistentListOf(),
)

@Immutable
data class ChangeUi(val percent: Int, val up: Boolean, val label: String)

@Immutable
data class OverviewUi(
    val totalMinor: Long,
    val count: Int,
    val perDayMinor: Long,
    val vsPrevious: ChangeUi?,
    val vsLastYear: ChangeUi?,
    /** "On pace for Rs 70,500", with the usual month when it comes from history. */
    val projectedMinor: Long?,
    val usualMinor: Long?,
)

enum class Tone { WORSE, BETTER, NOTE }

sealed interface HighlightTarget {
    data class Category(val id: String) : HighlightTarget

    data class Expense(val id: String) : HighlightTarget

    data class Section(val section: InsightsSection) : HighlightTarget
}

@Immutable
data class HighlightUi(val key: String, val icon: String, val tone: Tone, val title: String, val body: String, val target: HighlightTarget)

@Immutable
data class PaceUi(
    val length: Int,
    val start: LocalDate,
    val current: ImmutableList<Long>,
    val previous: ImmutableList<Long>?,
    val average: ImmutableList<Long>?,
    val currentLabel: String,
    val previousLabel: String?,
    val averageLabel: String?,
)

@Immutable
data class CategoryRowUi(
    val id: String,
    val name: String,
    val colorKey: String,
    val totalMinor: Long,
    val share: Float,
    val count: Int,
    /** Change against the previous period (same days so far); null when it had nothing. */
    val changePercent: Int?,
    val changeUp: Boolean,
    val spark: ImmutableList<Long>,
)

@Immutable
data class CategoriesUi(val level: CategoryLevel, val totalMinor: Long, val rows: ImmutableList<CategoryRowUi>)

@Immutable
data class StackUi(val id: String?, val name: String, val colorKey: String?, val totals: ImmutableList<Long>)

@Immutable
data class TrendUi(
    val granularity: Granularity,
    val stacked: Boolean,
    /** Short axis labels and full names (for the readout) of each column. */
    val labels: ImmutableList<String>,
    val names: ImmutableList<String>,
    val totals: ImmutableList<Long>,
    val stacks: ImmutableList<StackUi>,
    val rolling: ImmutableList<Long?>,
    val lastIsPartial: Boolean,
)

@Immutable
data class PatternsUi(
    val weekdays: ImmutableList<DayOfWeek>,
    val weekdayAverages: ImmutableList<Long>,
    val hasWeekend: Boolean,
    val weekendPercent: Int,
    val weekendDayPercent: Int,
    val weekendPerDayMinor: Long,
    val weekdayPerDayMinor: Long,
    val hours: ImmutableList<Long>,
    val weekStart: DayOfWeek,
    val calendarStart: LocalDate,
    val calendar: ImmutableList<Long>,
    /** The calendar shows only the last year of a longer range. */
    val calendarTrimmed: Boolean,
    val noSpendDays: Int,
    val longestNoSpend: String?,
)
