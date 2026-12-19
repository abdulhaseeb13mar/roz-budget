package app.rozbudget.feature.insights

import app.rozbudget.core.domain.insights.CategoryLevel
import app.rozbudget.core.domain.insights.Change
import app.rozbudget.core.domain.insights.Insight
import app.rozbudget.core.domain.insights.InsightRules
import app.rozbudget.core.domain.insights.InsightsEngine
import app.rozbudget.core.domain.money.MoneyFormatter
import app.rozbudget.core.domain.time.PeriodMath
import app.rozbudget.core.model.CategoryId
import app.rozbudget.core.model.CategoryTree
import app.rozbudget.core.model.DateRange
import app.rozbudget.core.model.Granularity
import app.rozbudget.core.model.PeriodConfig
import app.rozbudget.core.model.Transaction
import app.rozbudget.core.ui.DateLabels
import app.rozbudget.core.ui.TransactionRowModel
import app.rozbudget.core.ui.period.PeriodLabels
import kotlinx.collections.immutable.toImmutableList
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/** Turns one [InsightsData] snapshot into the Insights screen. Pure, so it is tested directly. */
internal object InsightsPresenter {

    private const val TOP_EXPENSES = 5
    private const val CALENDAR_DAYS = 371L

    fun present(d: InsightsData, o: InsightsOptions): InsightsUiState {
        val (title, subtitle) = PeriodLabels.title(d.spec, d.frame.range, d.today, d.config)
        val base = InsightsUiState(
            loading = false,
            format = d.format,
            title = title,
            subtitle = subtitle,
            spec = d.spec,
            canStep = d.spec.canStep,
        )
        if (d.index.count(d.frame.range) == 0) return base.copy(isEmpty = true)
        return base.copy(
            overview = overview(d),
            highlights = InsightRules.evaluate(d.index, d.expenses, d.frame, d.today, d.config, d.tree).map { highlight(it, d) }.toImmutableList(),
            pace = pace(d),
            categories = categories(d, o.level),
            trend = trend(d, o),
            patterns = patterns(d),
            top = InsightsEngine.top(d.expenses, d.frame.range, TOP_EXPENSES).map { row(it, d.tree, d.today) }.toImmutableList(),
        )
    }

    // ---- overview -------------------------------------------------------------------------

    private fun overview(d: InsightsData): OverviewUi {
        val o = InsightsEngine.overview(d.index, d.frame, d.today, d.config)
        return OverviewUi(
            totalMinor = o.totalMinor,
            count = o.count,
            perDayMinor = o.perDayMinor,
            vsPrevious = o.vsPrevious?.let { change(it, d) },
            vsLastYear = o.vsLastYear?.let { change(it, d) },
            projectedMinor = o.projection?.projectedMinor,
            usualMinor = o.projection?.usualMonthMinor,
        )
    }

    private fun change(c: Change, d: InsightsData): ChangeUi? {
        val ratio = c.ratio ?: return null
        val running = d.frame.isRunning(d.today)
        val label = d.frame.granularity?.takeIf { !running }?.let { PeriodLabels.bucket(it, c.base, d.config) } ?: shortSpan(c.base, d.today)
        return ChangeUi(percent(ratio), ratio > 0, "vs $label")
    }

    // ---- highlights -----------------------------------------------------------------------

    fun highlight(insight: Insight, d: InsightsData): HighlightUi {
        val f = d.format
        fun money(minor: Long) = MoneyFormatter.format(minor, f)
        fun name(id: CategoryId) = d.tree[id]?.name ?: "Unknown"
        return when (insight) {
            is Insight.Mover -> {
                val up = insight.currentMinor > insight.averageMinor
                val sign = if (up) "+" else "−"
                // The title stays short enough for one line; the body says what "usual" means.
                val average =
                    d.frame.granularity?.let { "${insight.periods}-${PeriodLabels.per(it)} average" } ?: "average of ${insight.periods} earlier ranges"
                val usual = if (d.frame.isRunning(
                        d.today,
                    )
                ) {
                    " so far, usually ${money(insight.averageMinor)} by this day"
                } else {
                    ", usually ${money(insight.averageMinor)}"
                }
                HighlightUi(
                    key = "mover-${insight.categoryId.value}",
                    icon = if (up) "trending_up" else "trending_down",
                    tone = if (up) Tone.WORSE else Tone.BETTER,
                    title = "${name(insight.categoryId)} $sign${percent(insight.ratio)}% vs usual",
                    body = "${money(insight.currentMinor)}$usual ($average)",
                    target = HighlightTarget.Category(insight.categoryId.value),
                )
            }

            is Insight.Unusual -> HighlightUi(
                key = "unusual-${insight.expense.id.value}",
                icon = "warning",
                tone = Tone.WORSE,
                title = "Unusual: ${money(insight.expense.amountMinor)} in ${name(insight.expense.categoryId)}",
                body = "${multiple(insight.multiple)} your typical large expense · ${DateLabels.day(insight.expense.localDate, d.today)}",
                target = HighlightTarget.Expense(insight.expense.id.value),
            )

            is Insight.Recurring -> HighlightUi(
                key = "recurring-${insight.categoryId.value}-${insight.note.orEmpty()}",
                icon = "event_repeat",
                tone = Tone.NOTE,
                title = "Recurring: ${insight.note ?: name(insight.categoryId)}",
                body = "About ${money(insight.monthlyMinor)} a month for ${insight.months} months" +
                    (if (insight.note != null) " in ${name(insight.categoryId)}" else "") +
                    " · last on ${DateLabels.day(insight.last, d.today)}",
                target = HighlightTarget.Category(insight.categoryId.value),
            )

            is Insight.WeekendHeavy -> HighlightUi(
                key = "weekend",
                icon = "weekend",
                tone = Tone.NOTE,
                title = "Weekends: ${percent(insight.share)}% of the spending",
                body = "${money(insight.weekendPerDayMinor)} per weekend day vs ${money(insight.weekdayPerDayMinor)} per weekday",
                target = HighlightTarget.Section(InsightsSection.PATTERNS),
            )

            is Insight.NoSpendDays -> HighlightUi(
                key = "no-spend",
                icon = "savings",
                tone = Tone.BETTER,
                title = "${insight.days} no-spend days",
                body =
                insight.longest?.takeIf { it.dayCount > 1 }?.let { "Longest run: ${it.dayCount} days, ${shortSpan(it, d.today)}" }
                    ?: "Spread out across the range",
                target = HighlightTarget.Section(InsightsSection.PATTERNS),
            )

            is Insight.PaceWarning -> {
                val up = insight.ratio > 0
                HighlightUi(
                    key = "pace",
                    icon = "speed",
                    tone = if (up) Tone.WORSE else Tone.BETTER,
                    title = "On pace for ${money(insight.projectedMinor)}",
                    body = "${percent(insight.ratio)}% ${if (up) "above" else "below"} a usual month (${money(insight.usualMinor)})",
                    target = HighlightTarget.Section(InsightsSection.PACE),
                )
            }

            is Insight.Concentration -> HighlightUi(
                key = "concentration",
                icon = "pie_chart",
                tone = Tone.NOTE,
                title = "${name(insight.categoryId)}: ${percent(insight.share)}% of the spending",
                body = "${money(insight.totalMinor)} of ${money(d.index.total(d.frame.range))}",
                target = HighlightTarget.Category(insight.categoryId.value),
            )
        }
    }

    // ---- pace -----------------------------------------------------------------------------

    private fun pace(d: InsightsData): PaceUi? {
        val p = InsightsEngine.pace(d.index, d.frame, d.today, d.config) ?: return null
        // A lone line says little: the card needs something to measure against.
        if (p.previous == null && p.average == null) return null
        val g = d.frame.granularity
        return PaceUi(
            length = p.length,
            start = d.frame.range.start,
            current = p.current.toImmutableList(),
            previous = p.previous?.toImmutableList(),
            average = p.average?.toImmutableList(),
            currentLabel = g?.let { PeriodLabels.bucket(it, d.frame.range, d.config) } ?: "This range",
            previousLabel = g?.let { PeriodLabels.bucket(it, d.frame.previous(d.config), d.config) } ?: "Previous range",
            averageLabel = p.average?.let { g?.let { "${p.averageOf}-${PeriodLabels.per(it)} average" } ?: "Average of ${p.averageOf}" },
        )
    }

    // ---- categories -----------------------------------------------------------------------

    fun categories(d: InsightsData, level: CategoryLevel): CategoriesUi {
        val rows = InsightsEngine.categories(d.index, d.frame, d.today, d.config, d.tree, level)
        return CategoriesUi(
            level = level,
            totalMinor = d.index.total(d.frame.range),
            rows = rows.map { c ->
                val category = d.tree[c.categoryId]
                CategoryRowUi(
                    id = c.categoryId.value,
                    name = category?.name ?: "Unknown",
                    colorKey = category?.colorKey ?: "cat_slate",
                    totalMinor = c.totalMinor,
                    share = c.share.toFloat(),
                    count = c.count,
                    changePercent = c.change?.ratio?.let(::percent),
                    changeUp = (c.change?.ratio ?: 0.0) > 0,
                    spark = c.spark.toImmutableList(),
                )
            }.toImmutableList(),
        )
    }

    // ---- trend ----------------------------------------------------------------------------

    private fun trendCount(g: Granularity) = when (g) {
        Granularity.WEEK -> 12
        Granularity.MONTH -> 12
        Granularity.QUARTER -> 8
        else -> 6
    }

    fun trend(d: InsightsData, o: InsightsOptions): TrendUi {
        val range = d.frame.range
        val end = minOf(range.endInclusive, maxOf(d.today, range.start))
        val t = InsightsEngine.trend(d.index, end, o.trend, trendCount(o.trend), d.today, d.config, d.tree, stackTop = if (o.stacked) 5 else 0)
        return TrendUi(
            granularity = o.trend,
            stacked = o.stacked,
            labels = t.buckets.map { axisLabel(o.trend, it, d.config) }.toImmutableList(),
            names = t.buckets.map { PeriodLabels.bucket(o.trend, it, d.config) }.toImmutableList(),
            totals = t.totals.toImmutableList(),
            stacks = t.stacks.map { s ->
                val category = s.categoryId?.let { d.tree[it] }
                StackUi(s.categoryId?.value, category?.name ?: "Other", category?.colorKey, s.totals.toImmutableList())
            }.toImmutableList(),
            rolling = t.rolling.toImmutableList(),
            lastIsPartial = t.lastIsPartial,
        )
    }

    private val dayMonth = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)
    private val month = DateTimeFormatter.ofPattern("MMM", Locale.ENGLISH)

    private fun axisLabel(g: Granularity, r: DateRange, config: PeriodConfig): String = when (g) {
        Granularity.WEEK, Granularity.WEEKEND, Granularity.DAY -> r.start.format(dayMonth)
        Granularity.MONTH -> PeriodMath.monthLabelOf(r.start, config).atDay(1).format(month)
        Granularity.QUARTER, Granularity.YEAR -> PeriodLabels.bucket(g, r, config).replace(" 20", " ’")
    }

    // ---- patterns -------------------------------------------------------------------------

    private fun patterns(d: InsightsData): PatternsUi? {
        val p = InsightsEngine.patterns(d.index, d.expenses, d.frame, d.today, d.config) ?: return null
        val trimmed = p.calendar.size > CALENDAR_DAYS
        val calendar = if (trimmed) p.calendar.takeLast(CALENDAR_DAYS.toInt()) else p.calendar
        return PatternsUi(
            weekdays = p.weekdayAverage.map { it.first }.toImmutableList(),
            weekdayAverages = p.weekdayAverage.map { it.second }.toImmutableList(),
            hasWeekend = d.config.weekendDays.isNotEmpty() && p.weekendDayShare > 0,
            weekendPercent = percent(p.weekendShare),
            weekendDayPercent = percent(p.weekendDayShare),
            weekendPerDayMinor = p.weekendPerDayMinor,
            weekdayPerDayMinor = p.weekdayPerDayMinor,
            hours = p.byHour.toImmutableList(),
            weekStart = d.config.weekStart,
            calendarStart = calendar.first().date,
            calendar = calendar.map { it.totalMinor }.toImmutableList(),
            calendarTrimmed = trimmed,
            noSpendDays = p.noSpendDays,
            longestNoSpend = p.longestNoSpend?.takeIf { it.dayCount > 1 }?.let { "${it.dayCount} days, ${shortSpan(it, d.today)}" },
        )
    }

    // ---- shared ---------------------------------------------------------------------------

    fun row(tx: Transaction, tree: CategoryTree, today: LocalDate): TransactionRowModel {
        val category = tree.resolve(tx.categoryId)
        return TransactionRowModel(
            id = tx.id.value,
            title = category?.name ?: "Unknown",
            subtitle = tx.note ?: category?.let { tree.parentOf(it.id)?.name },
            iconKey = category?.iconKey ?: "category",
            colorKey = category?.colorKey ?: "cat_slate",
            amountMinor = tx.amountMinor,
            timeLabel = DateLabels.day(tx.localDate, today),
        )
    }

    fun percent(ratio: Double): Int = (abs(ratio) * 100).roundToInt()

    /** "4.1×", or "12×" from ten up. */
    fun multiple(m: Double): String = if (m >= 10) "${m.roundToInt()}×" else "%.1f×".format(Locale.ENGLISH, m)

    /** "1 Jan 2024". */
    fun longDate(date: LocalDate): String = date.format(fullDate)

    private val fullDate = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)

    /** A range without the year when it lies wholly in [today]'s year: "1 – 17 Nov". */
    fun shortSpan(r: DateRange, today: LocalDate): String {
        val span = PeriodLabels.span(r)
        return if (r.start.year == today.year && r.endInclusive.year == today.year) span.removeSuffix(" ${today.year}") else span
    }
}
