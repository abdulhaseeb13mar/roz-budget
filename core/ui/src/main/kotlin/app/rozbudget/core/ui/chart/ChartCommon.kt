package app.rozbudget.core.ui.chart

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow

/** Round axis numbers: a top value and a step that land gridlines on 1, 2, 2.5 or 5 × 10ⁿ. */
data class AxisScale(val top: Long, val step: Long) {
    val ticks: List<Long> get() = (1..(top / step)).map { it * step }

    /** 0 at the baseline, 1 at [top]. */
    fun fraction(value: Long): Float = if (top <= 0) 0f else (value.toFloat() / top).coerceIn(0f, 1f)

    companion object {
        fun of(max: Long, ticks: Int = 3): AxisScale {
            if (max <= 0) return AxisScale(ticks.toLong(), 1)
            val raw = max.toDouble() / ticks
            val magnitude = 10.0.pow(floor(log10(raw)))
            val step = ceil(listOf(1.0, 2.0, 2.5, 5.0, 10.0).first { it * magnitude >= raw } * magnitude).toLong().coerceAtLeast(1)
            return AxisScale(ceil(max.toDouble() / step).toLong() * step, step)
        }
    }
}

/**
 * What TalkBack says for a chart: a spoken [description], plus "Next" and "Previous" actions that
 * move the selection one point at a time (the caller announces it with a [ChartReadout]).
 */
internal fun Modifier.chartSemantics(description: String, count: Int, selected: Int?, onSelect: (Int?) -> Unit): Modifier = semantics {
    contentDescription = description
    if (count > 0) {
        customActions = listOf(
            CustomAccessibilityAction("Next") {
                onSelect(((selected ?: -1) + 1).coerceAtMost(count - 1))
                true
            },
            CustomAccessibilityAction("Previous") {
                onSelect(((selected ?: count) - 1).coerceAtLeast(0))
                true
            },
        )
    }
}

/** The value of the selected point, read out by TalkBack when it changes. */
@Composable
fun ChartReadout(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        minLines = 2,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
}

/** Width of the strip left of the plot that holds the gridline values. */
@Composable
internal fun axisGutter(scale: AxisScale, measurer: TextMeasurer, style: TextStyle, format: (Long) -> String): Float {
    val density = LocalDensity.current
    return remember(scale, style, format, density) {
        (scale.ticks.maxOfOrNull { measurer.measure(format(it), style).size.width } ?: 0) + with(density) { 6.dp.toPx() }
    }
}

/** A baseline and dashed gridlines right of [gutter], each value right-aligned in the gutter beside its line. */
internal fun DrawScope.drawGrid(
    scale: AxisScale,
    gutter: Float,
    top: Float,
    bottom: Float,
    measurer: TextMeasurer,
    style: TextStyle,
    grid: Color,
    format: (Long) -> String,
) {
    val dash = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()))
    drawLine(grid, Offset(gutter, bottom), Offset(size.width, bottom), strokeWidth = 1.dp.toPx())
    for (tick in scale.ticks) {
        val y = bottom - scale.fraction(tick) * (bottom - top)
        drawLine(grid, Offset(gutter, y), Offset(size.width, y), strokeWidth = 1.dp.toPx(), pathEffect = dash)
        val label = measurer.measure(format(tick), style)
        drawText(label, topLeft = Offset(gutter - 6.dp.toPx() - label.size.width, y - label.size.height / 2f))
    }
}
