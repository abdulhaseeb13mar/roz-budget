package app.rozbudget.core.designsystem

import androidx.compose.ui.graphics.Color
import app.rozbudget.core.designsystem.theme.DarkColors
import app.rozbudget.core.designsystem.theme.DarkRozBudgetColors
import app.rozbudget.core.designsystem.theme.LightColors
import app.rozbudget.core.designsystem.theme.LightRozBudgetColors
import app.rozbudget.core.designsystem.theme.MIN_CHART_DISTANCE
import app.rozbudget.core.designsystem.theme.RozBudgetColors
import app.rozbudget.core.designsystem.theme.colorDistance
import app.rozbudget.core.designsystem.theme.distinctColors
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import org.junit.Test
import kotlin.random.Random

/** Palette checker: the parts of any chart stay distinct in both themes. */
class ChartColorsTest {

    private fun minDistance(colors: List<Color>): Double {
        var min = Double.MAX_VALUE
        for (i in colors.indices) for (j in i + 1 until colors.size) min = minOf(min, colorDistance(colors[i], colors[j]))
        return min
    }

    @Test fun distanceMatchesReferenceValues() {
        // Reference values from an independent implementation that reproduces Sharma, Wu & Dalal's test pairs.
        assertThat(colorDistance(Color.Black, Color.White)).isWithin(0.1).of(100.0)
        assertThat(colorDistance(Color(0xFFDC2626), Color(0xFFDC2626))).isWithin(1e-9).of(0.0)
        assertThat(colorDistance(Color(0xFFFF0000), Color(0xFF0000FF))).isWithin(0.2).of(52.9)
    }

    @Test fun distinctCategoriesKeepTheirOwnColours() {
        val keys = listOf("cat_orange", "cat_sky", "cat_green", "cat_violet", "cat_slate")
        listOf(LightRozBudgetColors, DarkRozBudgetColors).forEach { x ->
            assertThat(x.distinctColors(keys)).isEqualTo(keys.map(x::category))
        }
    }

    @Test fun nearHuesAndRepeatedKeysAreSeparated() {
        listOf(LightRozBudgetColors to LightColors.outline, DarkRozBudgetColors to DarkColors.outline).forEach { (x, other) ->
            val colors = x.distinctColors(listOf("cat_red", "cat_rose", "cat_red", "cat_indigo", "cat_violet"), reserved = listOf(other))
            assertThat(colors.first()).isEqualTo(x.category("cat_red"))
            assertThat(minDistance(colors + other)).isAtLeast(MIN_CHART_DISTANCE)
        }
    }

    private fun checkAll(x: RozBudgetColors, other: Color, label: String) {
        val keys = x.categoryKeys.toList()
        // Every pair and triple of categories, then many random sets of six (top five plus "Other").
        val sets = keys.flatMap { a -> keys.map { b -> listOf(a, b) } } +
            keys.flatMap { a -> keys.flatMap { b -> keys.map { c -> listOf(a, b, c) } } }
        val random = Random(7)
        val sixes = List(3_000) { List(5) { keys[random.nextInt(keys.size)] } }
        (sets + sixes).forEach { set ->
            val colors = x.distinctColors(set, reserved = listOf(other))
            val min = minDistance(colors + other)
            assertWithMessage("$label $set: %.1f".format(min)).that(min).isAtLeast(MIN_CHART_DISTANCE)
        }
    }

    @Test fun anyLightChartIsDistinct() = checkAll(LightRozBudgetColors, LightColors.outline, "light")

    @Test fun anyDarkChartIsDistinct() = checkAll(DarkRozBudgetColors, DarkColors.outline, "dark")
}
