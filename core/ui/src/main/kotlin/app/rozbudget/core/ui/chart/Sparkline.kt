package app.rozbudget.core.ui.chart

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import kotlinx.collections.immutable.ImmutableList

/** A small trend line ending in a dot. Decorative: the row it sits in says the figures. */
@Composable
fun Sparkline(values: ImmutableList<Long>, color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier.clearAndSetSemantics {}) {
        if (values.size < 2) return@Canvas
        val max = values.max().coerceAtLeast(1)
        val dot = 2.dp.toPx()
        val top = dot
        val bottom = size.height - dot
        fun x(i: Int) = dot + (size.width - 2 * dot) * i / (values.size - 1)
        fun y(v: Long) = bottom - (bottom - top) * v / max
        val path = Path()
        values.forEachIndexed { i, v -> if (i == 0) path.moveTo(x(i), y(v)) else path.lineTo(x(i), y(v)) }
        drawPath(path, color, style = Stroke(1.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawCircle(color, dot, Offset(x(values.lastIndex), y(values.last())))
    }
}
