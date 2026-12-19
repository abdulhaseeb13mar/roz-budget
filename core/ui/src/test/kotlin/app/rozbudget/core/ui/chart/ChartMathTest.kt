package app.rozbudget.core.ui.chart

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class ChartMathTest {

    @Test fun axisLandsOnRoundNumbers() {
        // Rs 7,340 (in paisa) over three gridlines: steps of Rs 2,500 up to Rs 7,500.
        assertThat(AxisScale.of(734_000)).isEqualTo(AxisScale(750_000, 250_000))
        assertThat(AxisScale.of(734_000).ticks).containsExactly(250_000L, 500_000L, 750_000L).inOrder()
        assertThat(AxisScale.of(100_00)).isEqualTo(AxisScale(100_00, 50_00))
        assertThat(AxisScale.of(1)).isEqualTo(AxisScale(1, 1))
        assertThat(AxisScale.of(0).fraction(0)).isEqualTo(0f)
        assertThat(AxisScale(1_000, 500).fraction(250)).isEqualTo(0.25f)
        assertThat(AxisScale(1_000, 500).fraction(2_000)).isEqualTo(1f)
    }

    @Test fun axisTopAlwaysCoversTheMaximum() {
        listOf(1L, 7L, 99L, 101L, 12_345L, 999_999L, 1_000_001L, 87_654_321L).forEach { max ->
            val s = AxisScale.of(max)
            assertThat(s.top).isAtLeast(max)
            assertThat(s.ticks.size).isAtMost(5)
        }
    }

    @Test fun slicesAreFoundClockwiseFromTwelve() {
        val values = listOf(50L, 25L, 25L)
        assertThat(sliceAt(values, 0f)).isEqualTo(0)
        assertThat(sliceAt(values, 179.9f)).isEqualTo(0)
        assertThat(sliceAt(values, 180f)).isEqualTo(1)
        assertThat(sliceAt(values, 300f)).isEqualTo(2)
        assertThat(sliceAt(values, 360f)).isEqualTo(2)
        assertThat(sliceAt(listOf(0L, 0L), 10f)).isNull()
    }

    @Test fun heatLevelsSplitSpendingDaysIntoQuartiles() {
        val levels = heatLevels(listOf(0, 10, 20, 30, 40, 50, 60, 70, 80, 0, 1_000))
        assertThat(levels.toList()).containsExactly(0, 1, 1, 1, 2, 2, 3, 3, 4, 0, 4).inOrder()
        assertThat(heatLevels(listOf(0L, 0L)).toList()).containsExactly(0, 0)
        // One rent-sized day doesn't wash out the rest: the ordinary days still spread over the levels.
        assertThat(heatLevels(listOf(5, 6, 7, 8, 3_000_000)).toList()).containsExactly(1, 1, 2, 3, 4).inOrder()
    }

    @Test fun calendarCellsWrapByWeek() {
        // A month starting on a Tuesday with Monday-first weeks.
        assertThat(calendarCell(0, 1)).isEqualTo(0 to 1)
        assertThat(calendarCell(5, 1)).isEqualTo(0 to 6)
        assertThat(calendarCell(6, 1)).isEqualTo(1 to 0)
    }
}
