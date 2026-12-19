package app.rozbudget.core.ui.chart

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import kotlinx.collections.immutable.ImmutableList
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

/** 0 for a day without spending, otherwise 1–4 by quartile of the days with spending. */
internal fun heatLevels(values: List<Long>): IntArray {
    val spent = values.filter { it > 0 }.sorted()
    if (spent.isEmpty()) return IntArray(values.size)
    val q1 = spent[(spent.size - 1) / 4]
    val q2 = spent[(spent.size - 1) / 2]
    val q3 = spent[(spent.size - 1) * 3 / 4]
    return IntArray(values.size) { i ->
        val v = values[i]
        when {
            v <= 0 -> 0
            v <= q1 -> 1
            v <= q2 -> 2
            v <= q3 -> 3
            else -> 4
        }
    }
}

/** Where day [index] sits: its week (0-based) and its position in the week. */
internal fun calendarCell(index: Int, offset: Int): Pair<Int, Int> = (index + offset) / 7 to (index + offset) % 7

private val LEVEL_ALPHA = floatArrayOf(0f, 0.28f, 0.5f, 0.74f, 1f)

/**
 * Daily spend from [start], shaded by quartile; days without spending are empty outlines. Up to six weeks it is a month calendar with day
 * numbers (weeks as rows); longer ranges become a strip of week columns with month names on top.
 */
@Composable
fun CalendarHeatmap(
    start: LocalDate,
    values: ImmutableList<Long>,
    weekStart: DayOfWeek,
    color: Color,
    description: String,
    modifier: Modifier = Modifier,
    selected: Int? = null,
    onSelect: (Int?) -> Unit = {},
) {
    val offset = (start.dayOfWeek.value - weekStart.value + 7) % 7
    val weeks = (offset + values.size + 6) / 7
    val month = weeks <= 6
    val measurer = rememberTextMeasurer(cacheSize = 48)
    val small = MaterialTheme.typography.labelSmall
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val empty = MaterialTheme.colorScheme.outlineVariant
    val outline = MaterialTheme.colorScheme.onSurface
    val onStrong = if (color.luminance() > 0.4f) Color.Black else Color.White
    val current by rememberUpdatedState(selected)
    val select by rememberUpdatedState(onSelect)
    val labelHeight = remember(measurer, small) { measurer.measure("Sep", small).size.height }
    val headerGap = with(LocalDensity.current) { 4.dp.toPx() }

    // A month grid has a weekday row; a strip has a row of month names as tall as the text.
    fun header(cell: Float) = if (month) cell * 0.8f else labelHeight + headerGap
    Canvas(
        modifier
            .layout { measurable, constraints ->
                val width = constraints.maxWidth
                val cell = width / if (month) 7f else weeks.toFloat()
                val height = (header(cell) + cell * if (month) weeks else 7).roundToInt()
                val placeable = measurable.measure(Constraints.fixed(width, height))
                layout(width, height) { placeable.place(0, 0) }
            }
            .chartSemantics(description, values.size, selected, onSelect)
            .pointerInput(values.size, offset) {
                detectTapGestures { p ->
                    val cell = if (month) size.width / 7f else size.width / weeks.toFloat()
                    val headerPx = header(cell)
                    if (p.y < headerPx) return@detectTapGestures
                    val row = ((p.y - headerPx) / cell).toInt()
                    val col = (p.x / cell).toInt()
                    val i = (if (month) row * 7 + col else col * 7 + row) - offset
                    if (i in values.indices) select(if (i == current) null else i)
                }
            },
    ) {
        val levels = heatLevels(values)
        val cell = if (month) size.width / 7f else size.width / weeks
        val gap = (cell * 0.12f).coerceIn(1.dp.toPx(), 3.dp.toPx())
        val headerPx = header(cell)
        val radius = CornerRadius((cell * 0.18f).coerceAtMost(6.dp.toPx()))
        val textStyle = small.copy(color = muted)

        if (month) {
            for (d in 0 until 7) {
                val name = weekStart.plus(d.toLong()).getDisplayName(TextStyle.NARROW, Locale.ENGLISH)
                val t = measurer.measure(name, textStyle)
                drawText(t, topLeft = Offset(d * cell + (cell - t.size.width) / 2, (headerPx - t.size.height) / 2))
            }
        } else {
            var lastLabelEnd = -1f
            values.indices.forEach { i ->
                val date = start.plusDays(i.toLong())
                if (date.dayOfMonth != 1 && i != 0) return@forEach
                val (week, _) = calendarCell(i, offset)
                val t = measurer.measure(date.month.getDisplayName(TextStyle.SHORT, Locale.ENGLISH), textStyle)
                val x = (week * cell).coerceAtMost(size.width - t.size.width)
                if (x > lastLabelEnd) {
                    drawText(t, topLeft = Offset(x, 0f))
                    lastLabelEnd = x + t.size.width + 4.dp.toPx()
                }
            }
        }

        values.indices.forEach { i ->
            val (week, day) = calendarCell(i, offset)
            val col = if (month) day else week
            val row = if (month) week else day
            val topLeft = Offset(col * cell + gap / 2, headerPx + row * cell + gap / 2)
            val side = cell - gap
            val level = levels[i]
            if (level == 0) {
                // No spending: an empty cell, so these days read as gaps.
                val inset = 0.5.dp.toPx()
                drawRoundRect(empty, topLeft + Offset(inset, inset), Size(side - 2 * inset, side - 2 * inset), radius, style = Stroke(1.dp.toPx()))
            } else {
                drawRoundRect(color, topLeft, Size(side, side), radius, alpha = LEVEL_ALPHA[level])
            }
            if (i == selected) drawRoundRect(outline, topLeft, Size(side, side), radius, style = Stroke(2.dp.toPx()))
            if (month) {
                val ink = if (level >= 3) onStrong else muted
                val t = measurer.measure(start.plusDays(i.toLong()).dayOfMonth.toString(), small.copy(color = ink))
                drawText(t, topLeft = Offset(topLeft.x + (side - t.size.width) / 2, topLeft.y + (side - t.size.height) / 2))
            }
        }
    }
}
