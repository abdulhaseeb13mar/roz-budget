package app.rozbudget.widget

import app.rozbudget.core.domain.summary.Slice
import app.rozbudget.core.model.MoneyFormat
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.time.Duration
import java.time.ZoneId
import java.time.ZonedDateTime

class WidgetLogicTest {

    // ---- donut geometry ------------------------------------------------------------------------

    @Test fun noSpendingMeansNoSegments() {
        assertThat(DonutGeometry.arcs(emptyList())).isEmpty()
        assertThat(DonutGeometry.arcs(listOf(0f, 0f))).isEmpty()
    }

    @Test fun oneCategoryIsAFullRing() {
        assertThat(DonutGeometry.arcs(listOf(1f))).containsExactly(Arc(-90f, 360f))
    }

    @Test fun segmentsStartAtTheTopAndFillTheRingWithGaps() {
        val arcs = DonutGeometry.arcs(listOf(0.5f, 0.3f, 0.2f))
        assertThat(arcs.first().startDeg).isWithin(0.01f).of(-90f + DonutGeometry.GAP_DEG / 2)
        assertThat(arcs.sumOf { it.sweepDeg.toDouble() } + DonutGeometry.GAP_DEG * 3).isWithin(0.01).of(360.0)
        // Each segment begins one gap after the previous one ends.
        arcs.zipWithNext().forEach { (a, b) -> assertThat(b.startDeg).isWithin(0.01f).of(a.startDeg + a.sweepDeg + DonutGeometry.GAP_DEG) }
        assertThat(arcs[0].sweepDeg).isGreaterThan(arcs[1].sweepDeg)
    }

    @Test fun tinySharesStayVisible() {
        val arcs = DonutGeometry.arcs(listOf(0.995f, 0.004f, 0.001f))
        assertThat(arcs.minOf { it.sweepDeg }).isAtLeast(DonutGeometry.MIN_SWEEP_DEG)
        assertThat(arcs.sumOf { it.sweepDeg.toDouble() } + DonutGeometry.GAP_DEG * 3).isWithin(0.01).of(360.0)
    }

    // ---- midnight refresh ----------------------------------------------------------------------

    private val karachi = ZoneId.of("Asia/Karachi")

    @Test fun refreshesJustAfterTheNextMidnight() {
        val evening = ZonedDateTime.of(2026, 12, 31, 23, 59, 30, 0, karachi)
        assertThat(WidgetClock.untilNextRefresh(evening)).isEqualTo(Duration.ofSeconds(90))
        val justAfter = ZonedDateTime.of(2027, 1, 1, 0, 0, 30, 0, karachi)
        assertThat(WidgetClock.untilNextRefresh(justAfter)).isEqualTo(Duration.ofHours(24).plusSeconds(30))
    }

    @Test fun aShortDayIsCountedInWallClockTime() {
        // Clocks go forward 1 h in London on 29 Mar 2026: midnight→00:01 is still the next local day.
        val london = ZoneId.of("Europe/London")
        val before = ZonedDateTime.of(2026, 3, 28, 12, 0, 0, 0, london)
        assertThat(WidgetClock.untilNextRefresh(before)).isEqualTo(Duration.ofHours(12).plusMinutes(1))
        val beforeJump = ZonedDateTime.of(2026, 3, 29, 0, 30, 0, 0, london)
        assertThat(WidgetClock.untilNextRefresh(beforeJump)).isEqualTo(Duration.ofHours(22).plusMinutes(31))
    }

    // ---- legend ------------------------------------------------------------------------------

    private fun state(vararg shares: Pair<String, Float>) = MonthWidgetState(
        "December",
        100_000_00,
        MoneyFormat(),
        shares.map { (n, s) -> Slice(n, "cat_x", s, (s * 100_000_00).toLong()) },
    )

    @Test fun legendFoldsWhatDoesNotFitIntoOther() {
        val s = state("Food" to 0.4f, "Rent" to 0.3f, "Fuel" to 0.15f, "Gifts" to 0.1f, "Other" to 0.05f)
        assertThat(legend(s, 6).map { it.name }).containsExactly("Food", "Rent", "Fuel", "Gifts", "Other").inOrder()
        val three = legend(s, 3)
        assertThat(three.map { it.name }).containsExactly("Food", "Rent", "Other").inOrder()
        assertThat(three.last().share).isWithin(1e-6f).of(0.3f)
    }

    @Test fun percentagesRoundAndNeverShowZeroForSomething() {
        assertThat(percent(0.324f)).isEqualTo("32%")
        assertThat(percent(1f)).isEqualTo("100%")
        assertThat(percent(0.003f)).isEqualTo("<1%")
        assertThat(percent(0f)).isEqualTo("0%")
    }

    @Test fun healingRedrawRunsAtMostTwiceADay() {
        val h = Widgets.HEAL_INTERVAL_MS
        assertThat(Widgets.isHealDue(lastHealAt = 0L, now = 5_000L)).isTrue()
        assertThat(Widgets.isHealDue(lastHealAt = 1_000L, now = 1_000L)).isFalse()
        assertThat(Widgets.isHealDue(lastHealAt = 1_000L, now = 1_000L + h - 1)).isFalse()
        assertThat(Widgets.isHealDue(lastHealAt = 1_000L, now = 1_000L + h)).isTrue()
        assertThat(Widgets.isHealDue(lastHealAt = 1_000L + h, now = 1_000L)).isTrue() // clock moved back
    }
}
