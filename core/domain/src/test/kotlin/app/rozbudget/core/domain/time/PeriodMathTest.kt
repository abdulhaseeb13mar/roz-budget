package app.rozbudget.core.domain.time

import app.rozbudget.core.model.DateRange
import app.rozbudget.core.model.Granularity
import app.rozbudget.core.model.PeriodConfig
import com.google.common.truth.Truth.assertThat
import io.kotest.property.Arb
import io.kotest.property.arbitrary.element
import io.kotest.property.arbitrary.int
import io.kotest.property.arbitrary.long
import io.kotest.property.checkAll
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.time.DayOfWeek
import java.time.DayOfWeek.FRIDAY
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.SATURDAY
import java.time.DayOfWeek.SUNDAY
import java.time.LocalDate
import java.time.Month

class PeriodMathTest {
    private val default = PeriodConfig()
    private fun d(s: String) = LocalDate.parse(s)
    private fun r(a: String, b: String) = DateRange(d(a), d(b))

    // 2026-12-17 is a Thursday.

    @Test fun `week starts on configured day`() {
        assertThat(PeriodMath.periodOf(d("2026-12-17"), Granularity.WEEK, default)).isEqualTo(r("2026-12-14", "2026-12-20"))
        assertThat(PeriodMath.periodOf(d("2026-12-17"), Granularity.WEEK, default.copy(weekStart = SUNDAY)))
            .isEqualTo(r("2026-12-13", "2026-12-19"))
        assertThat(PeriodMath.periodOf(d("2026-12-17"), Granularity.WEEK, default.copy(weekStart = SATURDAY)))
            .isEqualTo(r("2026-12-12", "2026-12-18"))
        // The week-start day itself begins a new week.
        assertThat(PeriodMath.periodOf(d("2026-12-14"), Granularity.WEEK, default)).isEqualTo(r("2026-12-14", "2026-12-20"))
    }

    @Test fun `calendar month quarter and year by default`() {
        assertThat(PeriodMath.periodOf(d("2026-12-17"), Granularity.MONTH, default)).isEqualTo(r("2026-12-01", "2026-12-31"))
        assertThat(PeriodMath.periodOf(d("2026-12-17"), Granularity.QUARTER, default)).isEqualTo(r("2026-10-01", "2026-12-31"))
        assertThat(PeriodMath.periodOf(d("2026-02-10"), Granularity.QUARTER, default)).isEqualTo(r("2026-01-01", "2026-03-31"))
        assertThat(PeriodMath.periodOf(d("2026-12-17"), Granularity.YEAR, default)).isEqualTo(r("2026-01-01", "2026-12-31"))
        assertThat(PeriodMath.periodOf(d("2024-02-29"), Granularity.MONTH, default)).isEqualTo(r("2024-02-01", "2024-02-29"))
    }

    @Test fun `payday month starting on the 25th`() {
        val c = default.copy(monthStartDay = 25)
        assertThat(PeriodMath.periodOf(d("2026-12-17"), Granularity.MONTH, c)).isEqualTo(r("2026-11-25", "2026-12-24"))
        assertThat(PeriodMath.periodOf(d("2026-12-25"), Granularity.MONTH, c)).isEqualTo(r("2026-12-25", "2027-01-24"))
        assertThat(PeriodMath.periodOf(d("2026-12-24"), Granularity.MONTH, c)).isEqualTo(r("2026-11-25", "2026-12-24"))
    }

    @Test fun `month start day 31 clamps to short months`() {
        val c = default.copy(monthStartDay = 31)
        assertThat(PeriodMath.periodOf(d("2026-02-15"), Granularity.MONTH, c)).isEqualTo(r("2026-01-31", "2026-02-27"))
        assertThat(PeriodMath.periodOf(d("2026-02-28"), Granularity.MONTH, c)).isEqualTo(r("2026-02-28", "2026-03-30"))
        assertThat(PeriodMath.periodOf(d("2026-04-30"), Granularity.MONTH, c)).isEqualTo(r("2026-04-30", "2026-05-30"))
        assertThat(PeriodMath.periodOf(d("2028-02-29"), Granularity.MONTH, c)).isEqualTo(r("2028-02-29", "2028-03-30"))
    }

    @Test fun `fiscal year starting in July`() {
        val c = default.copy(yearStartMonth = Month.JULY)
        assertThat(PeriodMath.periodOf(d("2026-12-17"), Granularity.YEAR, c)).isEqualTo(r("2026-07-01", "2027-06-30"))
        assertThat(PeriodMath.periodOf(d("2026-03-01"), Granularity.YEAR, c)).isEqualTo(r("2025-07-01", "2026-06-30"))
        assertThat(PeriodMath.periodOf(d("2026-08-05"), Granularity.QUARTER, c)).isEqualTo(r("2026-07-01", "2026-09-30"))
        assertThat(PeriodMath.periodOf(d("2026-12-17"), Granularity.QUARTER, c)).isEqualTo(r("2026-10-01", "2026-12-31"))
        assertThat(PeriodMath.periodOf(d("2027-01-02"), Granularity.QUARTER, c)).isEqualTo(r("2027-01-01", "2027-03-31"))
    }

    @Test fun `quarter and year honour month start day`() {
        val c = default.copy(monthStartDay = 25)
        // 2026-01-10 belongs to the month labelled December 2025 → Q4 2025.
        assertThat(PeriodMath.periodOf(d("2026-01-10"), Granularity.QUARTER, c)).isEqualTo(r("2025-10-25", "2026-01-24"))
        assertThat(PeriodMath.periodOf(d("2026-01-10"), Granularity.YEAR, c)).isEqualTo(r("2025-01-25", "2026-01-24"))
    }

    @Test fun `weekend is a run of consecutive weekend days`() {
        assertThat(PeriodMath.periodOf(d("2026-12-19"), Granularity.WEEKEND, default)).isEqualTo(r("2026-12-19", "2026-12-20"))
        assertThat(PeriodMath.periodOf(d("2026-12-20"), Granularity.WEEKEND, default)).isEqualTo(r("2026-12-19", "2026-12-20"))
        // On a weekday the current weekend is the most recent one.
        assertThat(PeriodMath.periodOf(d("2026-12-17"), Granularity.WEEKEND, default)).isEqualTo(r("2026-12-12", "2026-12-13"))
        val friSat = default.copy(weekendDays = setOf(FRIDAY, SATURDAY))
        assertThat(PeriodMath.periodOf(d("2026-12-19"), Granularity.WEEKEND, friSat)).isEqualTo(r("2026-12-18", "2026-12-19"))
    }

    @Test fun `weekend buckets are independent of week start`() {
        val sundayStart = default.copy(weekStart = SUNDAY)
        val buckets = PeriodMath.buckets(r("2026-12-01", "2026-12-31"), Granularity.WEEKEND, sundayStart)
        assertThat(buckets).containsExactly(
            r("2026-12-05", "2026-12-06"),
            r("2026-12-12", "2026-12-13"),
            r("2026-12-19", "2026-12-20"),
            r("2026-12-26", "2026-12-27"),
        ).inOrder()
        assertThat(buckets.flatMap { it.days().toList() }.all { sundayStart.isWeekend(it) }).isTrue()
    }

    @Test fun `weekend buckets are clipped to the range`() {
        assertThat(PeriodMath.buckets(r("2026-12-01", "2026-12-05"), Granularity.WEEKEND, default))
            .containsExactly(r("2026-12-05", "2026-12-05"))
        assertThat(PeriodMath.buckets(r("2026-12-14", "2026-12-18"), Granularity.WEEKEND, default)).isEmpty()
        assertThat(PeriodMath.buckets(r("2026-12-01", "2026-12-31"), Granularity.WEEKEND, default.copy(weekendDays = emptySet())))
            .isEmpty()
    }

    @Test fun `week buckets clip first and last week`() {
        val b = PeriodMath.buckets(r("2026-12-01", "2026-12-31"), Granularity.WEEK, default)
        assertThat(b.first()).isEqualTo(r("2026-12-01", "2026-12-06"))
        assertThat(b.last()).isEqualTo(r("2026-12-28", "2026-12-31"))
        assertThat(b).hasSize(5)
    }

    @Test fun `month buckets over several years`() {
        val b = PeriodMath.buckets(r("2022-03-01", "2026-12-16"), Granularity.MONTH, default)
        assertThat(b).hasSize(58)
        assertThat(b.last()).isEqualTo(r("2026-12-01", "2026-12-16"))
    }

    @Test fun `shift moves by whole periods`() {
        assertThat(PeriodMath.shift(d("2026-12-17"), Granularity.MONTH, -1, default)).isEqualTo(r("2026-11-01", "2026-11-30"))
        assertThat(PeriodMath.shift(d("2026-12-17"), Granularity.MONTH, 1, default)).isEqualTo(r("2027-01-01", "2027-01-31"))
        assertThat(PeriodMath.shift(d("2026-03-31"), Granularity.MONTH, -1, default)).isEqualTo(r("2026-02-01", "2026-02-28"))
        assertThat(PeriodMath.shift(d("2026-12-17"), Granularity.WEEK, -2, default)).isEqualTo(r("2026-11-30", "2026-12-06"))
        assertThat(PeriodMath.shift(d("2026-12-17"), Granularity.YEAR, -4, default)).isEqualTo(r("2022-01-01", "2022-12-31"))
        assertThat(PeriodMath.shift(d("2026-12-17"), Granularity.MONTH, -1, default.copy(monthStartDay = 25)))
            .isEqualTo(r("2026-10-25", "2026-11-24"))
        assertThat(PeriodMath.shift(d("2026-12-17"), Granularity.WEEKEND, 1, default)).isEqualTo(r("2026-12-19", "2026-12-20"))
        assertThat(PeriodMath.shift(d("2026-12-17"), Granularity.WEEKEND, -1, default)).isEqualTo(r("2026-12-05", "2026-12-06"))
        assertThat(PeriodMath.shift(d("2026-12-17"), Granularity.DAY, 0, default)).isEqualTo(r("2026-12-17", "2026-12-17"))
    }

    @Test fun `presets`() {
        val today = d("2026-12-17")
        assertThat(RangePreset.TODAY.resolve(today, default)).isEqualTo(r("2026-12-17", "2026-12-17"))
        assertThat(RangePreset.YESTERDAY.resolve(today, default)).isEqualTo(r("2026-12-16", "2026-12-16"))
        assertThat(RangePreset.LAST_7_DAYS.resolve(today, default).dayCount).isEqualTo(7)
        assertThat(RangePreset.LAST_7_DAYS.resolve(today, default).endInclusive).isEqualTo(today)
        assertThat(RangePreset.LAST_MONTH.resolve(today, default)).isEqualTo(r("2026-11-01", "2026-11-30"))
        assertThat(RangePreset.LAST_QUARTER.resolve(today, default)).isEqualTo(r("2026-07-01", "2026-09-30"))
        assertThat(RangePreset.YEAR_TO_DATE.resolve(today, default)).isEqualTo(r("2026-01-01", "2026-12-17"))
        assertThat(RangePreset.LAST_YEAR.resolve(today, default)).isEqualTo(r("2025-01-01", "2025-12-31"))
        assertThat(RangePreset.THIS_WEEK.resolve(today, default)).isEqualTo(r("2026-12-14", "2026-12-20"))
    }

    @Test fun `previous period of same length`() {
        assertThat(PeriodMath.previousOfSameLength(r("2026-12-01", "2026-12-17"))).isEqualTo(r("2026-11-14", "2026-11-30"))
    }

    @Test fun `buckets tile any range exactly for every granularity except weekend`() = runTest {
        val grans = listOf(Granularity.DAY, Granularity.WEEK, Granularity.MONTH, Granularity.QUARTER, Granularity.YEAR)
        checkAll(
            400,
            Arb.long(0L, 20_000L),
            Arb.int(0, 900),
            Arb.element(grans),
            Arb.element(DayOfWeek.entries),
            Arb.int(1, 31),
            Arb.element(Month.entries),
        ) { startOffset, length, g, weekStart, monthStart, yearStart ->
            val start = LocalDate.of(2000, 1, 1).plusDays(startOffset)
            val range = DateRange(start, start.plusDays(length.toLong()))
            val config = PeriodConfig(weekStart = weekStart, monthStartDay = monthStart, yearStartMonth = yearStart)
            val buckets = PeriodMath.buckets(range, g, config)
            assertThat(buckets.first().start).isEqualTo(range.start)
            assertThat(buckets.last().endInclusive).isEqualTo(range.endInclusive)
            buckets.zipWithNext().forEach { (a, b) -> assertThat(a.endInclusive.plusDays(1)).isEqualTo(b.start) }
            // Every day maps to the bucket whose full period contains it.
            buckets.forEach { b ->
                val p = PeriodMath.periodOf(b.start, g, config)
                assertThat(p.intersect(range)).isEqualTo(b)
            }
        }
    }

    @Test fun `periods always contain their date and shifting back and forth is identity`() = runTest {
        val context = checkAll(
            400,
            Arb.long(0L, 20_000L),
            Arb.element(Granularity.entries),
            Arb.int(1, 31),
            Arb.element(Month.entries),
            Arb.element(DayOfWeek.entries),
        ) { offset, g, monthStart, yearStart, weekStart ->
            val date = LocalDate.of(2000, 1, 1).plusDays(offset)
            val config = PeriodConfig(weekStart = weekStart, monthStartDay = monthStart, yearStartMonth = yearStart)
            val p = PeriodMath.periodOf(date, g, config)
            if (g != Granularity.WEEKEND || config.isWeekend(date)) assertThat(date in p).isTrue()
            val forward = PeriodMath.shift(p.start, g, 3, config)
            val back = PeriodMath.shift(forward.start, g, -3, config)
            assertThat(back).isEqualTo(p)
        }
        assertThat(context.attempts()).isEqualTo(400)
    }

    @Test fun `default weekend is saturday and sunday`() {
        assertThat(default.weekendDays).containsExactly(SATURDAY, SUNDAY)
        assertThat(default.weekStart).isEqualTo(MONDAY)
    }
}
