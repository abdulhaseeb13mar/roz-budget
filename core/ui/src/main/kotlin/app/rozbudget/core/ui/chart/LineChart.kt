package app.rozbudget.core.ui.chart

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.collections.immutable.ImmutableList
import kotlin.math.roundToInt

private val DOT = 4.dp

/** One line: values for the first points of the x axis (it may stop early), drawn solid or dashed. */
@Immutable
data class ChartLine(val points: ImmutableList<Long>, val color: Color, val dashed: Boolean = false, val width: Dp = 2.dp)

/**
 * Lines over a fixed x axis of [length] points (the days of a month, say). Tap or drag to select a
 * point: a guide line and a dot on each line mark it. Without a selection the last line, drawn on top, ends in a dot. [xLabel] names the first, middle and last points.
 */
@Composable
fun LineChart(
    lines: ImmutableList<ChartLine>,
    length: Int,
    description: String,
    format: (Long) -> String,
    xLabel: (Int) -> String,
    modifier: Modifier = Modifier,
    selected: Int? = null,
    onSelect: (Int?) -> Unit = {},
) {
    val measurer = rememberTextMeasurer(cacheSize = 16)
    val axisStyle = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    val grid = MaterialTheme.colorScheme.outlineVariant
    val guide = MaterialTheme.colorScheme.outline
    val surface = MaterialTheme.colorScheme.surface
    val select by rememberUpdatedState(onSelect)
    val scale = remember(lines) { AxisScale.of(lines.maxOfOrNull { l -> l.points.maxOrNull() ?: 0L } ?: 0L) }
    val gutter = axisGutter(scale, measurer, axisStyle, format)
    val inset = with(LocalDensity.current) { DOT.toPx() }

    fun index(x: Float, width: Int): Int {
        val span = width - gutter - 2 * inset
        return if (length <= 1 || span <= 0f) 0 else ((x - gutter - inset) / span * (length - 1)).roundToInt().coerceIn(0, length - 1)
    }
    Canvas(
        modifier
            .chartSemantics(description, length, selected, onSelect)
            .pointerInput(length, gutter) { detectTapGestures { select(index(it.x, size.width)) } }
            .pointerInput(length, gutter) { detectHorizontalDragGestures { change, _ -> select(index(change.position.x, size.width)) } },
    ) {
        if (length < 2) return@Canvas
        val labelHeight = measurer.measure("0", axisStyle).size.height.toFloat()
        val top = labelHeight + 4.dp.toPx()
        val bottom = size.height - labelHeight - 6.dp.toPx()
        drawGrid(scale, gutter, top, bottom, measurer, axisStyle, grid, format)
        val dot = DOT.toPx()
        // Keep the end dots inside the plot.
        val span = size.width - gutter - 2 * dot
        fun x(i: Int) = gutter + dot + span * i / (length - 1)
        fun y(v: Long) = bottom - scale.fraction(v) * (bottom - top)

        selected?.let { drawLine(guide, Offset(x(it), top), Offset(x(it), bottom), strokeWidth = 1.dp.toPx()) }
        lines.forEachIndexed { n, line ->
            if (line.points.isEmpty()) return@forEachIndexed
            val path = Path()
            line.points.forEachIndexed { i, v -> if (i == 0) path.moveTo(x(i), y(v)) else path.lineTo(x(i), y(v)) }
            val dash = if (line.dashed) PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx())) else null
            drawPath(path, line.color, style = Stroke(line.width.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round, pathEffect = dash))
            val at = if (selected != null) selected.takeIf { it < line.points.size } else line.points.lastIndex.takeIf { n == lines.lastIndex }
            if (at != null) {
                drawCircle(surface, dot + 1.5.dp.toPx(), Offset(x(at), y(line.points[at])))
                drawCircle(line.color, dot, Offset(x(at), y(line.points[at])))
            }
        }

        listOf(0, (length - 1) / 2, length - 1).distinct().forEach { i ->
            val text = measurer.measure(xLabel(i), axisStyle)
            val tx = (x(i) - text.size.width / 2).coerceIn(0f, size.width - text.size.width)
            drawText(text, topLeft = Offset(tx, size.height - text.size.height))
        }
    }
}
