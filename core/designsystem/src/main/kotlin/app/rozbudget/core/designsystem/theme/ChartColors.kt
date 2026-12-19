package app.rozbudget.core.designsystem.theme

import androidx.compose.ui.graphics.Color
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cbrt
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** Smallest colour difference (CIEDE2000) between two parts of one chart. */
const val MIN_CHART_DISTANCE = 12.0

/**
 * Colours for the parts of one chart, largest part first. Each part keeps its category colour unless
 * it is hard to tell from a part already coloured (the same key, or a near hue such as red and
 * rose) or from a [reserved] colour (the grey of "Other"); then it takes the category colour that
 * differs most from all of them.
 */
fun RozBudgetColors.distinctColors(keys: List<String>, reserved: List<Color> = emptyList()): List<Color> {
    val pool = categoryKeys.map(::category)
    val taken = ArrayList(reserved)
    return keys.map { key ->
        val own = category(key)
        val pick = if (taken.all { colorDistance(own, it) >= MIN_CHART_DISTANCE }) {
            own
        } else {
            pool.maxByOrNull { c -> taken.minOfOrNull { colorDistance(c, it) } ?: Double.MAX_VALUE } ?: own
        }
        taken += pick
        pick
    }
}

/** Perceptual difference between two colours (CIEDE2000; about 2 is just noticeable side by side). */
fun colorDistance(a: Color, b: Color): Double = Lab.of(a).distance(Lab.of(b))

private data class Lab(val l: Double, val a: Double, val b: Double) {

    fun distance(o: Lab): Double {
        val c1 = hypot(a, b)
        val c2 = hypot(o.a, o.b)
        val cMean7 = ((c1 + c2) / 2).pow(7)
        val g = 0.5 * (1 - sqrt(cMean7 / (cMean7 + 25.0.pow(7))))
        val a1 = (1 + g) * a
        val a2 = (1 + g) * o.a
        val c1p = hypot(a1, b)
        val c2p = hypot(a2, o.b)
        val h1 = hue(b, a1)
        val h2 = hue(o.b, a2)
        val dL = o.l - l
        val dC = c2p - c1p
        val dh = when {
            c1p * c2p == 0.0 -> 0.0
            h2 - h1 > 180 -> h2 - h1 - 360
            h2 - h1 < -180 -> h2 - h1 + 360
            else -> h2 - h1
        }
        val dH = 2 * sqrt(c1p * c2p) * sin(rad(dh / 2))
        val lMean = (l + o.l) / 2
        val cMean = (c1p + c2p) / 2
        val hMean = when {
            c1p * c2p == 0.0 -> h1 + h2
            abs(h1 - h2) > 180 -> if (h1 + h2 < 360) (h1 + h2 + 360) / 2 else (h1 + h2 - 360) / 2
            else -> (h1 + h2) / 2
        }
        val t = 1 - 0.17 * cos(rad(hMean - 30)) + 0.24 * cos(rad(2 * hMean)) + 0.32 * cos(rad(3 * hMean + 6)) - 0.20 * cos(rad(4 * hMean - 63))
        val dTheta = 30 * exp(-((hMean - 275) / 25).pow(2))
        val rc = 2 * sqrt(cMean.pow(7) / (cMean.pow(7) + 25.0.pow(7)))
        val sl = 1 + 0.015 * (lMean - 50).pow(2) / sqrt(20 + (lMean - 50).pow(2))
        val sc = 1 + 0.045 * cMean
        val sh = 1 + 0.015 * cMean * t
        val rt = -sin(rad(2 * dTheta)) * rc
        return sqrt((dL / sl).pow(2) + (dC / sc).pow(2) + (dH / sh).pow(2) + rt * (dC / sc) * (dH / sh))
    }

    companion object {
        /** sRGB to CIELAB under D65. */
        fun of(c: Color): Lab {
            fun lin(v: Float) = if (v <= 0.04045f) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
            val r = lin(c.red)
            val g = lin(c.green)
            val b = lin(c.blue)
            val x = (0.4124 * r + 0.3576 * g + 0.1805 * b) / 0.95047
            val y = 0.2126 * r + 0.7152 * g + 0.0722 * b
            val z = (0.0193 * r + 0.1192 * g + 0.9505 * b) / 1.08883
            fun f(t: Double) = if (t > 0.008856) cbrt(t) else 7.787 * t + 16.0 / 116
            return Lab(116 * f(y) - 16, 500 * (f(x) - f(y)), 200 * (f(y) - f(z)))
        }

        private fun hue(b: Double, a: Double): Double = (Math.toDegrees(atan2(b, a)) + 360) % 360

        private fun rad(deg: Double) = Math.toRadians(deg)
    }
}
