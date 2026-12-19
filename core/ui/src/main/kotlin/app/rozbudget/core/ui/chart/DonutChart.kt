package app.rozbudget.core.ui.chart

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.collections.immutable.ImmutableList
import kotlin.math.atan2
import kotlin.math.hypot

/** The slice under an angle (degrees clockwise from 12 o'clock), or null outside every slice. */
internal fun sliceAt(values: List<Long>, degrees: Float): Int? {
    val total = values.sum()
    if (total <= 0) return null
    var start = 0f
    values.forEachIndexed { i, v ->
        val sweep = 360f * v / total
        if (degrees >= start && degrees < start + sweep) return i
        start += sweep
    }
    return values.indexOfLast { it > 0 }.takeIf { it >= 0 }
}

/**
 * A ring of [values] in [colors], clockwise from 12 o'clock, with [center] inside. Tapping a slice
 * selects it: it grows and the others fade.
 */
@Composable
fun DonutChart(
    values: ImmutableList<Long>,
    colors: ImmutableList<Color>,
    description: String,
    modifier: Modifier = Modifier,
    thickness: Dp = 22.dp,
    selected: Int? = null,
    onSelect: (Int?) -> Unit = {},
    center: @Composable BoxScope.() -> Unit = {},
) {
    val current by rememberUpdatedState(selected)
    val select by rememberUpdatedState(onSelect)
    val data by rememberUpdatedState(values)
    Box(modifier.aspectRatio(1f).chartSemantics(description, values.size, selected, onSelect), contentAlignment = Alignment.Center) {
        Canvas(
            Modifier.fillMaxSize().pointerInput(Unit) {
                detectTapGestures { p ->
                    val c = Offset(size.width / 2f, size.height / 2f)
                    val r = minOf(size.width, size.height) / 2f
                    if (hypot(p.x - c.x, p.y - c.y) < r - thickness.toPx() * 2.2f) return@detectTapGestures
                    val degrees = ((Math.toDegrees(atan2((p.y - c.y).toDouble(), (p.x - c.x).toDouble())) + 450) % 360).toFloat()
                    val i = sliceAt(data, degrees)
                    select(if (i == current) null else i)
                }
            },
        ) {
            val total = values.sum()
            if (total <= 0) return@Canvas
            val grow = 5.dp.toPx()
            val stroke = thickness.toPx()
            val diameter = minOf(size.width, size.height) - stroke - 2 * grow
            val topLeft = Offset((size.width - diameter) / 2, (size.height - diameter) / 2)
            val gap = if (values.count { it > 0 } > 1) 1.6f else 0f
            var start = -90f
            values.forEachIndexed { i, v ->
                val sweep = 360f * v / total
                if (sweep <= 0f) return@forEachIndexed
                val isSelected = selected == i
                val width = if (isSelected) stroke + grow else stroke
                drawArc(
                    color = colors.getOrElse(i) { colors.last() },
                    startAngle = start + gap / 2,
                    sweepAngle = (sweep - gap).coerceAtLeast(0.5f),
                    useCenter = false,
                    topLeft = topLeft,
                    size = Size(diameter, diameter),
                    style = Stroke(width),
                    alpha = if (selected != null && !isSelected) 0.35f else 1f,
                )
                start += sweep
            }
        }
        center()
    }
}
