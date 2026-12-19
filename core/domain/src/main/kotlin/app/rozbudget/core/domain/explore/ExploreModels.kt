package app.rozbudget.core.domain.explore

import app.rozbudget.core.domain.time.PeriodMath
import app.rozbudget.core.domain.time.RangePreset
import app.rozbudget.core.model.CategoryId
import app.rozbudget.core.model.DateRange
import app.rozbudget.core.model.Granularity
import app.rozbudget.core.model.PeriodConfig
import app.rozbudget.core.model.TransactionSource
import kotlinx.coroutines.flow.Flow
import java.time.DayOfWeek
import java.time.LocalDate

/** Which days of the week an Explore filter keeps. */
enum class DayFilter { ALL, WEEKDAYS, WEEKENDS, SPECIFIC }

/**
 * Explore filters. Empty sets and nulls mean "any". Picking a group in [categoryIds] includes its
 * categories. [weekdays] applies only with [DayFilter.SPECIFIC].
 */
data class ExpenseFilter(
    val categoryIds: Set<CategoryId> = emptySet(),
    val minAmountMinor: Long? = null,
    val maxAmountMinor: Long? = null,
    val days: DayFilter = DayFilter.ALL,
    val weekdays: Set<DayOfWeek> = emptySet(),
    val text: String = "",
    /** null: any; true: only with a note; false: only without. */
    val hasNote: Boolean? = null,
    val sources: Set<TransactionSource> = emptySet(),
) {
    /** Filters shown as active on the Filters button (text search is shown separately). */
    val activeCount: Int
        get() = listOf(
            categoryIds.isNotEmpty(),
            minAmountMinor != null || maxAmountMinor != null,
            days != DayFilter.ALL && !(days == DayFilter.SPECIFIC && weekdays.isEmpty()),
            hasNote != null,
            sources.isNotEmpty(),
        ).count { it }

    val isEmpty: Boolean get() = activeCount == 0 && text.isBlank()

    companion object {
        val NONE = ExpenseFilter()
    }
}

/** How Explore shows the range: the list of expenses, or totals per period. */
enum class ExploreView(val granularity: Granularity?) {
    LIST(null),
    DAY(Granularity.DAY),
    WEEK(Granularity.WEEK),
    WEEKEND(Granularity.WEEKEND),
    MONTH(Granularity.MONTH),
    QUARTER(Granularity.QUARTER),
    YEAR(Granularity.YEAR),
}

/**
 * The date range Explore shows. Presets stay relative to today (so a saved "This month" view
 * always means the current month); ◀ ▶ turn them into concrete ranges.
 */
sealed interface RangeSpec {
    /** The whole [granularity] period containing [anchor]. Steps by one period. */
    data class Period(val granularity: Granularity, val anchor: LocalDate) : RangeSpec

    data class Preset(val preset: RangePreset) : RangeSpec

    /** Any start and end. Steps by its own length. */
    data class Custom(val range: DateRange) : RangeSpec

    /** From the first to the last expense. Can't step. */
    data object AllTime : RangeSpec

    /**
     * The concrete range. [bounds] are the first and last expense dates (for All time); with no
     * data, All time is just [today].
     */
    fun resolve(today: LocalDate, config: PeriodConfig, bounds: DateRange?): DateRange = when (this) {
        is Period -> PeriodMath.periodOf(anchor, granularity, config)
        is Preset -> preset.resolve(today, config)
        is Custom -> range
        AllTime -> bounds?.let { DateRange(minOf(it.start, today), maxOf(it.endInclusive, today)) } ?: DateRange.single(today)
    }

    val canStep: Boolean get() = this != AllTime

    /** The spec [steps] periods (or lengths) away; negative goes back in time. */
    fun step(steps: Int, today: LocalDate, config: PeriodConfig): RangeSpec = when (this) {
        is Period -> Period(granularity, PeriodMath.shift(anchor, granularity, steps, config).start)

        is Preset -> concrete(today, config).step(steps, today, config)

        is Custom -> {
            val days = range.dayCount * steps
            Custom(DateRange(range.start.plusDays(days), range.endInclusive.plusDays(days)))
        }

        AllTime -> this
    }

    /** A preset as the concrete period or range it means today. */
    fun concrete(today: LocalDate, config: PeriodConfig): RangeSpec {
        if (this !is Preset) return this
        val range = preset.resolve(today, config)
        val granularity = when (preset) {
            RangePreset.TODAY, RangePreset.YESTERDAY -> Granularity.DAY
            RangePreset.THIS_WEEK, RangePreset.LAST_WEEK -> Granularity.WEEK
            RangePreset.THIS_MONTH, RangePreset.LAST_MONTH -> Granularity.MONTH
            RangePreset.THIS_QUARTER, RangePreset.LAST_QUARTER -> Granularity.QUARTER
            RangePreset.THIS_YEAR, RangePreset.LAST_YEAR -> Granularity.YEAR
            else -> null
        }
        return if (granularity != null) Period(granularity, range.start) else Custom(range)
    }

    /**
     * For saving a view: a period containing [today] becomes the matching "This …" preset, so the
     * saved view keeps meaning the current period.
     */
    fun relativeTo(today: LocalDate, config: PeriodConfig): RangeSpec {
        if (this !is Period || today !in resolve(today, config, null)) return this
        return Preset(
            when (granularity) {
                Granularity.DAY -> RangePreset.TODAY
                Granularity.WEEK, Granularity.WEEKEND -> RangePreset.THIS_WEEK
                Granularity.MONTH -> RangePreset.THIS_MONTH
                Granularity.QUARTER -> RangePreset.THIS_QUARTER
                Granularity.YEAR -> RangePreset.THIS_YEAR
            },
        ).takeIf { granularity != Granularity.WEEKEND } ?: this
    }
}

/** A named combination of range, view and filters; pinned ones show at the top of Explore. */
data class SavedView(val id: String, val name: String, val range: RangeSpec, val view: ExploreView, val filter: ExpenseFilter, val pinned: Boolean = true)

interface SavedViewRepository {
    val views: Flow<List<SavedView>>

    /** Adds [view], or replaces the one with the same id. */
    suspend fun save(view: SavedView)
    suspend fun delete(id: String)

    /** Adds [views], replacing those with the same id and keeping the rest (restoring backups). */
    suspend fun upsertAll(views: List<SavedView>)
}
