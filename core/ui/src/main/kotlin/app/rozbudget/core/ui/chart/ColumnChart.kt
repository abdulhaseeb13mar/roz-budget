package app.rozbudget.core.ui.chart

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlin.math.ceil

/** One column: its parts from the bottom up (in the chart's colour order) and its axis label. */
@Immutable
data class ChartColumn(val label: String, val parts: ImmutableList<Long>, val partial: Boolean = false) {
    val total: Long get() = parts.sum()
}

/**
 * Columns, optionally stacked, with an optional line (a rolling average) through their centres.
 * Tapping a column selects it; the others fade. A [ChartColumn.partial] column (a period still
 * running) is drawn lighter. Blank labels are skipped, and labels thin out when they would overlap.
 */
@Composable
fun ColumnChart(
    columns: ImmutableList<ChartColumn>,
    colors: ImmutableList<Color>,
    description: String,
    format: (Long) -> String,
    modifier: Modifier = Modifier,
    line: ImmutableList<Long?> = persistentListOf(),
    selected: Int? = null,
    onSelect: (Int?) -> Unit = {},
) {
    val measurer = rememberTextMeasurer(cacheSize = 64)
    val axisStyle = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    val grid = MaterialTheme.colorScheme.outlineVariant
    val lineColor = MaterialTheme.colorScheme.onSurface
    val current by rememberUpdatedState(selected)
    val select by rememberUpdatedState(onSelect)
    val count = columns.size
    val scale = remember(columns, line) { AxisScale.of(maxOf(columns.maxOfOrNull { it.total } ?: 0L, line.maxOfOrNull { it ?: 0L } ?: 0L)) }
    val gutter = axisGutter(scale, measurer, axisStyle, format)
    Canvas(
        modifier
            .chartSemantics(description, count, selected, onSelect)
            .pointerInput(count, gutter) {
                detectTapGestures { p ->
                    if (count == 0 || p.x < gutter) return@detectTapGestures
                    val i = ((p.x - gutter) / ((size.width - gutter) / count)).toInt().coerceIn(0, count - 1)
                    select(if (i == current) null else i)
                }
            },
    ) {
        if (count == 0) return@Canvas
        val labelHeight = measurer.measure("0", axisStyle).size.height.toFloat()
        val hasLabels = columns.any { it.label.isNotBlank() }
        val top = labelHeight + 4.dp.toPx()
        val bottom = size.height - if (hasLabels) labelHeight + 6.dp.toPx() else 0f
        drawGrid(scale, gutter, top, bottom, measurer, axisStyle, grid, format)

        val slot = (size.width - gutter) / count
        val barWidth = (slot * 0.62f).coerceAtMost(40.dp.toPx())
        val radius = (barWidth / 4).coerceAtMost(6.dp.toPx())
        columns.forEachIndexed { i, column ->
            val height = scale.fraction(column.total) * (bottom - top)
            if (height <= 0f) return@forEachIndexed
            val left = gutter + i * slot + (slot - barWidth) / 2
            val alpha = when {
                selected != null && selected != i -> 0.35f
                column.partial -> 0.55f
                else -> 1f
            }
            val shape = Path().apply {
                addRoundRect(
                    RoundRect(left, bottom - height, left + barWidth, bottom, CornerRadius(radius), CornerRadius(radius), CornerRadius.Zero, CornerRadius.Zero),
                )
            }
            clipPath(shape) {
                var y = bottom
                column.parts.forEachIndexed { p, value ->
                    val h = scale.fraction(value) * (bottom - top)
                    if (h > 0f) drawRect(colors.getOrElse(p) { colors.last() }, Offset(left, y - h), Size(barWidth, h), alpha = alpha)
                    y -= h
                }
            }
        }

        if (line.any { it != null }) {
            val path = Path()
            var drawing = false
            line.forEachIndexed { i, v ->
                if (v == null) {
                    drawing = false
                    return@forEachIndexed
                }
                val x = gutter + i * slot + slot / 2
                val y = bottom - scale.fraction(v) * (bottom - top)
                if (drawing) path.lineTo(x, y) else path.moveTo(x, y)
                drawing = true
            }
            drawPath(path, lineColor, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        }

        if (hasLabels) {
            val widest = columns.maxOf { measurer.measure(it.label, axisStyle).size.width }
            val every = ceil((widest + 6.dp.toPx()) / slot).toInt().coerceAtLeast(1)
            columns.forEachIndexed { i, column ->
                if (column.label.isBlank() || i % every != 0) return@forEachIndexed
                val text = measurer.measure(column.label, axisStyle)
                val x = (gutter + i * slot + slot / 2 - text.size.width / 2).coerceIn(0f, size.width - text.size.width)
                drawText(text, topLeft = Offset(x, size.height - text.size.height))
            }
        }
    }
}
