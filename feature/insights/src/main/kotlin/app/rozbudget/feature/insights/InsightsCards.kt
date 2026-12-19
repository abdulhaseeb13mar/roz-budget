package app.rozbudget.feature.insights

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.rozbudget.core.designsystem.icon.RozBudgetIcon
import app.rozbudget.core.designsystem.theme.AmountStyles
import app.rozbudget.core.designsystem.theme.RozBudgetTheme
import app.rozbudget.core.designsystem.theme.distinctColors
import app.rozbudget.core.domain.insights.CategoryLevel
import app.rozbudget.core.domain.money.MoneyFormatter
import app.rozbudget.core.model.Granularity
import app.rozbudget.core.model.MoneyFormat
import app.rozbudget.core.ui.AmountText
import app.rozbudget.core.ui.TransactionRow
import app.rozbudget.core.ui.TransactionRowModel
import app.rozbudget.core.ui.chart.CalendarHeatmap
import app.rozbudget.core.ui.chart.ChartColumn
import app.rozbudget.core.ui.chart.ChartLine
import app.rozbudget.core.ui.chart.ChartReadout
import app.rozbudget.core.ui.chart.ColumnChart
import app.rozbudget.core.ui.chart.DonutChart
import app.rozbudget.core.ui.chart.LineChart
import app.rozbudget.core.ui.chart.Sparkline
import app.rozbudget.core.ui.period.PeriodLabels
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import java.time.DayOfWeek
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

// ---- shared pieces ------------------------------------------------------------------------

@Composable
internal fun InsightCard(title: String, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
            Spacer(Modifier.height(8.dp))
            content()
        }
    }
}

@Composable
private fun SubHeading(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(top = 12.dp, bottom = 4.dp),
    )
}

@Composable
internal fun upColor(up: Boolean): Color = if (up) MaterialTheme.colorScheme.error else RozBudgetTheme.colors.success

private fun money(minor: Long, format: MoneyFormat) = MoneyFormatter.format(minor, format)

private val dayMonth = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)
private val weekdayDayMonthYear = DateTimeFormatter.ofPattern("EEE, d MMM yyyy", Locale.ENGLISH)

private fun compact(format: MoneyFormat): (Long) -> String = { MoneyFormatter.formatCompact(it, format, withSymbol = false) }

@Composable
private fun Dot(color: Color, modifier: Modifier = Modifier) {
    Box(modifier.size(10.dp).clip(CircleShape).background(color))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Legend(items: List<Pair<Color, String>>, modifier: Modifier = Modifier) {
    FlowRow(modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        items.forEach { (color, label) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Dot(color)
                Text(" $label", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
        }
    }
}

// ---- overview -----------------------------------------------------------------------------

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun OverviewCard(o: OverviewUi, format: MoneyFormat, modifier: Modifier = Modifier) {
    InsightCard("Overview", modifier) {
        AmountText(o.totalMinor, format, style = AmountStyles.hero)
        Text(
            "${expenses(o.count)} · ${money(o.perDayMinor, format)} a day",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        val changes = listOfNotNull(o.vsPrevious, o.vsLastYear)
        if (changes.isNotEmpty()) {
            FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                changes.forEach { c ->
                    val color = upColor(c.up)
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.semantics(mergeDescendants = true) {}) {
                        RozBudgetIcon(
                            if (c.up) "trending_up" else "trending_down",
                            contentDescription = if (c.up) "Up" else "Down",
                            tint = color,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(" ${c.percent}% ${c.label}", style = MaterialTheme.typography.bodyMedium, color = color)
                    }
                }
            }
        }
        o.projectedMinor?.let { projected ->
            val usual = o.usualMinor?.let { " · a usual month is ${money(it, format)}" }.orEmpty()
            Text(
                "On pace for ${money(projected, format)}$usual",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}

internal fun expenses(n: Int) = if (n == 1) "1 expense" else "%,d expenses".format(Locale.ENGLISH, n)

// ---- highlights ---------------------------------------------------------------------------

@Composable
internal fun HighlightsCard(items: ImmutableList<HighlightUi>, onOpen: (HighlightTarget) -> Unit, modifier: Modifier = Modifier) {
    InsightCard("Highlights", modifier) {
        items.forEach { h ->
            val tint = when (h.tone) {
                Tone.WORSE -> MaterialTheme.colorScheme.error
                Tone.BETTER -> RozBudgetTheme.colors.success
                Tone.NOTE -> RozBudgetTheme.colors.info
            }
            Row(
                Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).clickable { onOpen(h.target) }.padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(36.dp).clip(CircleShape).background(tint.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
                    RozBudgetIcon(h.icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
                }
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(h.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                    Text(h.body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                RozBudgetIcon("chevron_right", contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

// ---- pace ---------------------------------------------------------------------------------

@Composable
internal fun PaceCard(p: PaceUi, format: MoneyFormat, modifier: Modifier = Modifier) {
    var selected by rememberSaveable(p.start, p.length) { mutableStateOf<Int?>(null) }
    val current = MaterialTheme.colorScheme.primary
    val previous = RozBudgetTheme.colors.info
    val average = MaterialTheme.colorScheme.outline
    InsightCard("Spending pace", modifier) {
        val at = selected ?: p.current.lastIndex
        val parts = buildList {
            p.current.getOrNull(at)?.let { add("${p.currentLabel} ${money(it, format)}") }
            p.previous?.getOrNull(at)?.let { add("${p.previousLabel} ${money(it, format)}") }
            p.average?.getOrNull(at)?.let { add("average ${money(it, format)}") }
        }
        val day = p.start.plusDays(at.toLong())
        ChartReadout("Day ${at + 1} (${day.dayOfMonth} ${day.month.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)}): ${parts.joinToString(" · ")}")
        val lines = buildList {
            p.average?.let { add(ChartLine(it, average, dashed = true)) }
            p.previous?.let { add(ChartLine(it, previous, width = 1.5.dp)) }
            add(ChartLine(p.current, current, width = 3.dp))
        }.toImmutableList()
        val description = buildString {
            append("Spending pace. ${p.currentLabel}: ${money(p.current.last(), format)} by day ${p.current.size}.")
            p.previous?.getOrNull(p.current.lastIndex)?.let { append(" ${p.previousLabel}: ${money(it, format)} by the same day.") }
            p.average?.getOrNull(p.current.lastIndex)?.let { append(" ${p.averageLabel}: ${money(it, format)}.") }
        }
        LineChart(
            lines = lines,
            length = p.length,
            description = description,
            format = compact(format),
            xLabel = { i -> p.start.plusDays(i.toLong()).let { if (p.length <= 31) "${it.dayOfMonth}" else it.format(dayMonth) } },
            modifier = Modifier.fillMaxWidth().height(180.dp).padding(top = 8.dp),
            selected = selected,
            onSelect = { selected = it },
        )
        Legend(
            listOfNotNull(
                current to p.currentLabel,
                p.previousLabel?.takeIf { p.previous != null }?.let { previous to it },
                p.averageLabel?.let { average to it },
            ),
        )
    }
}

// ---- categories ---------------------------------------------------------------------------

private const val DONUT_PARTS = 5
private const val ROWS_SHOWN = 8

@Composable
internal fun CategoriesCard(
    c: CategoriesUi,
    format: MoneyFormat,
    onLevel: (CategoryLevel) -> Unit,
    onCategory: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var selected by rememberSaveable(c.level) { mutableStateOf<Int?>(null) }
    var expanded by rememberSaveable(c.level) { mutableStateOf(false) }
    val other = MaterialTheme.colorScheme.outline
    val top = c.rows.take(DONUT_PARTS)
    val colors = RozBudgetTheme.colors.let { x -> remember(x, top, other) { x.distinctColors(top.map { it.colorKey }, listOf(other)) } }
    val rest = c.rows.drop(DONUT_PARTS).sumOf { it.totalMinor }
    InsightCard("Categories", modifier) {
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            listOf(CategoryLevel.GROUP to "Groups", CategoryLevel.CATEGORY to "Categories").forEachIndexed { i, (level, label) ->
                SegmentedButton(
                    selected = c.level == level,
                    onClick = { onLevel(level) },
                    shape = SegmentedButtonDefaults.itemShape(i, 2),
                ) { Text(label) }
            }
        }
        val values = (top.map { it.totalMinor } + listOfNotNull(rest.takeIf { it > 0 })).toImmutableList()
        val sliceColors = (colors + other).toImmutableList()
        val description = "Share of spending. " + top.joinToString(", ") { "${it.name} ${(it.share * 100).toInt()}%" } +
            if (rest > 0) ", other ${(rest * 100 / c.totalMinor.coerceAtLeast(1))}%" else ""
        Box(Modifier.fillMaxWidth().padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
            DonutChart(values, sliceColors, description, Modifier.size(180.dp), selected = selected, onSelect = { selected = it }) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(110.dp).clearAndSetSemantics {}) {
                    val i = selected
                    if (i == null) {
                        Text("Total", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(MoneyFormatter.formatCompact(c.totalMinor, format), style = AmountStyles.large)
                    } else {
                        val name = top.getOrNull(i)?.name ?: "Other"
                        val amount = top.getOrNull(i)?.totalMinor ?: rest
                        Text(
                            name,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text("${amount * 100 / c.totalMinor.coerceAtLeast(1)}%", style = AmountStyles.large)
                        Text(MoneyFormatter.formatCompact(amount, format), style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
        val shown = if (expanded) c.rows else c.rows.take(ROWS_SHOWN)
        shown.forEachIndexed { i, row -> CategoryShareRow(row, colors.getOrElse(i) { other }, format) { onCategory(row.id) } }
        if (c.rows.size > ROWS_SHOWN) {
            TextButton(onClick = { expanded = !expanded }) { Text(if (expanded) "Show fewer" else "Show all ${c.rows.size}") }
        }
    }
}

@Composable
internal fun CategoryShareRow(row: CategoryRowUi, color: Color, format: MoneyFormat, onClick: () -> Unit) {
    val change = row.changePercent?.let { if (it == 0) "no change" else "${if (row.changeUp) "up" else "down"} $it%" }
    Row(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).clickable(onClick = onClick).padding(vertical = 8.dp)
            .semantics(mergeDescendants = true) {
                contentDescription =
                    listOfNotNull(
                        row.name,
                        money(row.totalMinor, format),
                        "${(row.share * 100).toInt()}% of spending",
                        change?.let {
                            "$it on the previous period"
                        },
                    )
                        .joinToString(", ")
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Dot(color)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(row.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${(row.share * 100).toInt()}%", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                row.changePercent?.let {
                    Text(
                        if (it == 0) "  no change" else "  ${if (row.changeUp) "▲" else "▼"} $it%",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (it == 0) MaterialTheme.colorScheme.onSurfaceVariant else upColor(row.changeUp),
                    )
                }
            }
        }
        Sparkline(row.spark, color, Modifier.width(48.dp).height(20.dp))
        // A fixed width keeps the sparklines in one column whatever the amounts.
        AmountText(
            row.totalMinor,
            format,
            modifier = Modifier.padding(start = 12.dp).widthIn(min = 96.dp),
            style = AmountStyles.row.copy(textAlign = TextAlign.End),
        )
    }
}

// ---- trend --------------------------------------------------------------------------------

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TrendCard(t: TrendUi, format: MoneyFormat, onTrend: (Granularity) -> Unit, onStacked: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    var selected by rememberSaveable(t.granularity, t.labels.size) { mutableStateOf<Int?>(null) }
    val other = MaterialTheme.colorScheme.outline
    val primary = MaterialTheme.colorScheme.primary
    val keys = t.stacks.mapNotNull { it.colorKey }
    val stackColors = RozBudgetTheme.colors.let { x -> remember(x, keys, other) { x.distinctColors(keys, listOf(other)) } }
    val colors = if (t.stacked && t.stacks.isNotEmpty()) {
        t.stacks.map { s -> if (s.colorKey == null) other else stackColors[keys.indexOf(s.colorKey).coerceAtLeast(0)] }
    } else {
        listOf(primary)
    }.toImmutableList()
    InsightCard("Trend", modifier) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(
                Granularity.WEEK to "Weeks",
                Granularity.MONTH to "Months",
                Granularity.QUARTER to "Quarters",
                Granularity.YEAR to "Years",
            ).forEach { (g, label) ->
                FilterChip(selected = t.granularity == g, onClick = { onTrend(g) }, label = { Text(label) })
            }
            FilterChip(selected = t.stacked, onClick = { onStacked(!t.stacked) }, label = { Text("By group") })
        }
        val at = selected ?: t.totals.lastIndex
        val soFar = if (at == t.totals.lastIndex && t.lastIsPartial) " so far" else ""
        val avg = t.rolling.getOrNull(at)?.let { " · 3-${per(t.granularity)} average ${money(it, format)}" }.orEmpty()
        ChartReadout("${t.names[at]}$soFar: ${money(t.totals[at], format)}$avg")
        val columns = t.totals.indices.map { i ->
            val parts = if (t.stacked && t.stacks.isNotEmpty()) t.stacks.map { it.totals[i] } else listOf(t.totals[i])
            ChartColumn(t.labels[i], parts.toImmutableList(), partial = i == t.totals.lastIndex && t.lastIsPartial)
        }.toImmutableList()
        val description = "Spending by ${per(t.granularity)}, ${t.names.first()} to ${t.names.last()}. " +
            "Highest ${t.names[t.totals.indexOf(t.totals.max())]} at ${money(t.totals.max(), format)}."
        ColumnChart(
            columns = columns,
            colors = colors,
            description = description,
            format = compact(format),
            modifier = Modifier.fillMaxWidth().height(200.dp).padding(top = 8.dp),
            line = t.rolling,
            selected = selected,
            onSelect = { selected = it },
        )
        val legend = buildList {
            if (t.stacked) t.stacks.forEachIndexed { i, s -> add(colors.getOrElse(i) { other } to s.name) }
            add(MaterialTheme.colorScheme.onSurface to "3-${per(t.granularity)} average")
        }
        Legend(legend)
    }
}

private fun per(g: Granularity) = PeriodLabels.per(g)

// ---- patterns -----------------------------------------------------------------------------

@Composable
internal fun PatternsCard(p: PatternsUi, format: MoneyFormat, modifier: Modifier = Modifier) {
    val primary = MaterialTheme.colorScheme.primary
    InsightCard("Patterns", modifier) {
        var day by rememberSaveable { mutableStateOf<Int?>(null) }
        SubHeading("Average per weekday")
        val name = { d: DayOfWeek -> d.getDisplayName(TextStyle.FULL, Locale.ENGLISH) }
        day?.let { ChartReadout("${name(p.weekdays[it])}s: ${money(p.weekdayAverages[it], format)} on average") }
        ColumnChart(
            columns = p.weekdays.mapIndexed { i, d ->
                ChartColumn(d.getDisplayName(TextStyle.SHORT, Locale.ENGLISH), persistentListOf(p.weekdayAverages[i]))
            }.toImmutableList(),
            colors = persistentListOf(primary),
            description =
            "Average spend per weekday. " + p.weekdays.indices.joinToString(", ") { "${name(p.weekdays[it])} ${money(p.weekdayAverages[it], format)}" },
            format = compact(format),
            modifier = Modifier.fillMaxWidth().height(130.dp),
            selected = day,
            onSelect = { day = it },
        )
        if (p.hasWeekend) {
            Text(
                "Weekends took ${p.weekendPercent}% of the spending on ${p.weekendDayPercent}% of the days: " +
                    "${money(p.weekendPerDayMinor, format)} a weekend day, ${money(p.weekdayPerDayMinor, format)} a weekday.",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(top = 8.dp),
            )
        }

        var hour by rememberSaveable { mutableStateOf<Int?>(null) }
        SubHeading("By time of day")
        hour?.let { ChartReadout("${hourLabel(it)} – ${hourLabel((it + 1) % 24)}: ${money(p.hours[it], format)}") }
        val busiest = p.hours.indexOf(p.hours.max())
        ColumnChart(
            columns = p.hours.mapIndexed { h, v -> ChartColumn(if (h % 6 == 0) hourLabel(h) else "", persistentListOf(v)) }.toImmutableList(),
            colors = persistentListOf(primary),
            description = "Spending by hour of day. Busiest ${hourLabel(busiest)} to ${hourLabel((busiest + 1) % 24)}.",
            format = compact(format),
            modifier = Modifier.fillMaxWidth().height(120.dp),
            selected = hour,
            onSelect = { hour = it },
        )

        var cell by rememberSaveable(p.calendarStart) { mutableStateOf<Int?>(null) }
        SubHeading(if (p.calendarTrimmed) "Calendar, last 12 months" else "Calendar")
        cell?.let { ChartReadout("${p.calendarStart.plusDays(it.toLong()).format(weekdayDayMonthYear)}: ${money(p.calendar[it], format)}") }
        CalendarHeatmap(
            start = p.calendarStart,
            values = p.calendar,
            weekStart = p.weekStart,
            color = primary,
            description = "Daily spending calendar. ${p.noSpendDays} days without spending.",
            modifier = Modifier.fillMaxWidth(),
            selected = cell,
            onSelect = { cell = it },
        )
        Text(
            when {
                p.noSpendDays == 0 -> "No days without spending"
                p.longestNoSpend != null -> "${p.noSpendDays} no-spend days · longest run ${p.longestNoSpend}"
                else -> "${p.noSpendDays} no-spend ${if (p.noSpendDays == 1) "day" else "days"}"
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}

internal fun hourLabel(h: Int) = when {
    h == 0 -> "12 am"
    h < 12 -> "$h am"
    h == 12 -> "12 pm"
    else -> "${h - 12} pm"
}

// ---- top expenses -------------------------------------------------------------------------

@Composable
internal fun TopExpensesCard(rows: ImmutableList<TransactionRowModel>, format: MoneyFormat, onExpense: (String) -> Unit, modifier: Modifier = Modifier) {
    InsightCard("Top expenses", modifier) {
        // Rows bring their own 16dp inset; let them span the card so text lines up with the title.
        rows.forEach { row -> TransactionRow(model = row, format = format, onClick = { onExpense(row.id) }, modifier = Modifier.bleed(16.dp)) }
    }
}

/** Widens a child by [by] on both sides, undoing the parent's padding for full-width rows. */
internal fun Modifier.bleed(by: Dp): Modifier = layout { measurable, constraints ->
    val extra = by.roundToPx() * 2
    val placeable = measurable.measure(constraints.copy(minWidth = constraints.minWidth + extra, maxWidth = constraints.maxWidth + extra))
    layout(placeable.width - extra, placeable.height) { placeable.place(-extra / 2, 0) }
}
