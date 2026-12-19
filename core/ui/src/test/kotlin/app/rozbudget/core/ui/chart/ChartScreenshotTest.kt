package app.rozbudget.core.ui.chart

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.rozbudget.core.designsystem.theme.RozBudgetTheme
import app.rozbudget.core.designsystem.theme.distinctColors
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.DayOfWeek
import java.time.LocalDate

/** Golden screenshots of the chart primitives with made-up figures. Record: ./gradlew :core:ui:recordRoborazziDebug */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class ChartScreenshotTest {

    private val compact: (Long) -> String = { minor ->
        val rupees = minor / 100
        if (rupees >= 1_000) "${rupees / 1_000}K" else "$rupees"
    }

    private fun both(name: String, content: @Composable () -> Unit) {
        listOf(false to "light", true to "dark").forEach { (dark, suffix) ->
            captureRoboImage("src/test/screenshots/${name}_$suffix.png") {
                RozBudgetTheme(darkTheme = dark) {
                    Surface(color = MaterialTheme.colorScheme.surface) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) { content() }
                    }
                }
            }
        }
    }

    @Test fun columnsStackedWithAverage() = both("chart_columns") {
        val keys = listOf("cat_orange", "cat_red", "cat_rose")
        val colors = (
            RozBudgetTheme.colors.distinctColors(
                keys,
                listOf(MaterialTheme.colorScheme.outline),
            ) + MaterialTheme.colorScheme.outline
            ).toImmutableList()
        val months = listOf("Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
        val columns = months.mapIndexed { i, m ->
            ChartColumn(
                m,
                persistentListOf(30_000_00L + i * 1_000_00, 12_000_00L + (i % 3) * 4_000_00, 6_000_00L + i * 900_00, 3_500_00L),
                partial =
                i == months.lastIndex,
            )
        }.toImmutableList()
        val totals = columns.map { it.total }
        val rolling = totals.indices.map { i -> if (i < 2) null else totals.subList(i - 2, i + 1).average().toLong() }.toImmutableList()
        ChartReadout("Oct: Rs 53,700")
        ColumnChart(columns, colors, "Spending by month", compact, Modifier.fillMaxWidth().height(180.dp), line = rolling, selected = 3)
        val hours = (0 until 24).map { h ->
            ChartColumn(
                if (h % 6 ==
                    0
                ) {
                    "$h"
                } else {
                    ""
                },
                persistentListOf(((h - 13) * (h - 13)).let { 30_000L * (170 - it).coerceAtLeast(0) }),
            )
        }
        ColumnChart(hours.toImmutableList(), persistentListOf(RozBudgetTheme.colors.brand), "Spending by hour", compact, Modifier.fillMaxWidth().height(120.dp))
    }

    @Test fun paceLines() = both("chart_pace") {
        val month = (1..17).runningFold(0L) { acc, d -> acc + 1_000_00 + if (d % 7 == 6) 2_500_00 else 0 }.drop(1).map { it + 30_000_00 }
        val last = (1..30).runningFold(0L) { acc, d -> acc + 1_100_00 + if (d % 7 == 2) 2_000_00 else 0 }.drop(1).map { it + 30_000_00 }
        val avg = (1..31).map { 30_000_00L + it * 1_250_00L }
        LineChart(
            persistentListOf(
                ChartLine(avg.toImmutableList(), MaterialTheme.colorScheme.outline, dashed = true),
                ChartLine(last.toImmutableList(), RozBudgetTheme.colors.info, width = 1.5.dp),
                ChartLine(month.toImmutableList(), RozBudgetTheme.colors.brand, width = 3.dp),
            ),
            length = 31,
            description = "Spending pace",
            format = compact,
            xLabel = { "${it + 1}" },
            modifier = Modifier.fillMaxWidth().height(180.dp),
        )
        LineChart(
            persistentListOf(
                ChartLine(month.toImmutableList(), RozBudgetTheme.colors.brand, width = 3.dp),
                ChartLine(last.toImmutableList(), RozBudgetTheme.colors.info),
            ),
            length = 31,
            description = "Spending pace",
            format = compact,
            xLabel = { "${it + 1}" },
            modifier = Modifier.fillMaxWidth().height(140.dp),
            selected = 9,
        )
    }

    @Test fun donutAndSparklines() = both("chart_donut") {
        val keys = listOf("cat_orange", "cat_sky", "cat_red", "cat_rose", "cat_green")
        val other = MaterialTheme.colorScheme.outline
        val colors = (RozBudgetTheme.colors.distinctColors(keys, listOf(other)) + other).toImmutableList()
        val values = persistentListOf(42_000L, 21_000, 12_000, 9_000, 6_000, 10_000)
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            DonutChart(values, colors, "Categories", Modifier.size(150.dp)) {
                Text("Rs 100K", style = MaterialTheme.typography.titleMedium)
            }
            DonutChart(values, colors, "Categories", Modifier.size(150.dp), selected = 1) {
                Text("21%", style = MaterialTheme.typography.titleMedium)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            colors.take(4).forEachIndexed { i, c ->
                Sparkline(persistentListOf(4L, 6L, 5L + i, 8L, 7L, 9L - i), c, Modifier.width(56.dp).height(20.dp))
            }
        }
    }

    @Test fun calendars() = both("chart_calendar") {
        val color = MaterialTheme.colorScheme.primary
        val december = (1..17).map { d -> if (d in setOf(3, 4, 9)) 0L else 1_000_00L + (d * 37 % 11) * 400_00 + if (d == 1) 30_000_00 else 0 }
        CalendarHeatmap(LocalDate.of(2026, 12, 1), december.toImmutableList(), DayOfWeek.MONDAY, color, "December", Modifier.fillMaxWidth(), selected = 9)
        val year = (0 until 365).map { i -> if (i % 9 == 4) 0L else 500_00L + (i * 53 % 17) * 300_00 }
        CalendarHeatmap(LocalDate.of(2025, 12, 18), year.toImmutableList(), DayOfWeek.MONDAY, color, "Last 12 months", Modifier.fillMaxWidth())
    }
}
