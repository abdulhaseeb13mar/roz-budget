package app.rozbudget.widget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import androidx.core.graphics.createBitmap

/** One donut segment, in degrees clockwise from 3 o'clock (Canvas convention). */
data class Arc(val startDeg: Float, val sweepDeg: Float)

/** Pure donut geometry: segments start at 12 o'clock, with small gaps between them. */
object DonutGeometry {
    const val GAP_DEG = 3f
    const val MIN_SWEEP_DEG = 2f

    /** Arcs for [shares] (any positive weights). Every segment stays visible; together they fill the ring. */
    fun arcs(shares: List<Float>): List<Arc> {
        val weights = shares.filter { it > 0f }
        if (weights.isEmpty()) return emptyList()
        if (weights.size == 1) return listOf(Arc(-90f, 360f))
        val available = 360f - GAP_DEG * weights.size
        val spread = available - MIN_SWEEP_DEG * weights.size
        val total = weights.sum()
        var start = -90f + GAP_DEG / 2
        return weights.map { w ->
            val sweep = MIN_SWEEP_DEG + spread * w / total
            Arc(start, sweep).also { start += sweep + GAP_DEG }
        }
    }
}

/**
 * Renders donut segments as white alpha masks. The widget tints each mask with a day/night colour,
 * so the launcher can switch light and dark without the app redrawing anything.
 */
object DonutMasks {
    /** Ring thickness as a fraction of the diameter. */
    private const val THICKNESS = 0.17f

    fun segments(arcs: List<Arc>, sizePx: Int): List<Bitmap> = arcs.map {
        draw(sizePx) { rect, paint -> drawArc(rect, it.startDeg, it.sweepDeg, false, paint) }
    }

    fun ring(sizePx: Int): Bitmap = draw(sizePx) { rect, paint -> drawOval(rect, paint) }

    private inline fun draw(sizePx: Int, block: Canvas.(RectF, Paint) -> Unit): Bitmap {
        val bitmap = createBitmap(sizePx, sizePx)
        val stroke = sizePx * THICKNESS
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = stroke
            strokeCap = Paint.Cap.BUTT
            color = Color.WHITE
        }
        val inset = stroke / 2
        Canvas(bitmap).block(RectF(inset, inset, sizePx - inset, sizePx - inset), paint)
        return bitmap
    }
}
