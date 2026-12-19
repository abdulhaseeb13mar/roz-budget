package app.rozbudget.feature.home

import app.rozbudget.core.domain.time.PeriodMath
import app.rozbudget.core.model.CategoryTree
import app.rozbudget.core.model.DateRange
import app.rozbudget.core.model.Granularity
import app.rozbudget.core.model.PeriodConfig
import app.rozbudget.core.model.UserSettings
import app.rozbudget.core.testing.Build
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class HomeStateTest {
    private val today = LocalDate.of(2026, 12, 17)
    private val tree = CategoryTree(
        listOf(
            Build.category("food", name = "Food & Drinks", color = "cat_orange"),
            Build.category("home-food", "food", "Home food", color = "cat_orange"),
            Build.category("transport", name = "Transportation", color = "cat_indigo"),
            Build.category("fuel", "transport", "Fuel", color = "cat_indigo"),
        ),
    )
    private val txs = listOf(
        Build.expense("a", "home-food", 660, LocalDateTime.of(2026, 12, 17, 20, 35)),
        Build.expense("b", "fuel", 3000, LocalDateTime.of(2026, 12, 16, 9, 0), note = "full tank"),
        Build.expense("c", "home-food", 340, LocalDateTime.of(2026, 12, 17, 13, 0)),
        Build.expense("p1", "fuel", 2000, LocalDateTime.of(2026, 11, 10, 9, 0)),
        Build.expense("p2", "fuel", 9000, LocalDateTime.of(2026, 11, 25, 9, 0)), // after Nov 17: not comparable
    )

    private fun state(offset: Int = 0, config: PeriodConfig = PeriodConfig()): HomeUiState {
        val month = PeriodMath.shift(today, Granularity.MONTH, offset, config)
        val prev = PeriodMath.shift(today, Granularity.MONTH, offset - 1, config)
        val week = PeriodMath.periodOf(today, Granularity.WEEK, config)
        val monthTx = txs.filter { it.localDate in month }
        return HomeViewModel.build(
            UserSettings(periodConfig = config), offset, today, month, prev, week, Build.daily(txs), monthTx, tree,
        )
    }

    @Test fun currentMonthTotalsAndMonthToDateComparison() {
        val s = state()
        assertThat(s.periodLabel).isEqualTo("December 2026")
        assertThat(s.totalMinor).isEqualTo(400_000)
        // Dec 1–17 (Rs 4,000) vs Nov 1–17 (Rs 2,000) → +100%.
        assertThat(s.comparison).isEqualTo(Comparison(100, up = true, label = "vs Nov"))
        assertThat(s.perDayMinor).isEqualTo(400_000L / 17)
        assertThat(s.todayMinor).isEqualTo(100_000)
        assertThat(s.weekMinor).isEqualTo(400_000)
        assertThat(s.canGoNext).isFalse()
    }

    @Test fun daysAreNewestFirstWithRowsNewestFirst() {
        val s = state()
        assertThat(s.days.map { it.label }).containsExactly("Today", "Yesterday").inOrder()
        assertThat(s.days.first().rows.map { it.id }).containsExactly("a", "c").inOrder()
        assertThat(s.days.first().totalMinor).isEqualTo(100_000)
        val fuelRow = s.days[1].rows.single()
        assertThat(fuelRow.title).isEqualTo("Fuel")
        assertThat(fuelRow.subtitle).isEqualTo("full tank")
        assertThat(s.days.first().rows.first().subtitle).isEqualTo("Food & Drinks")
        assertThat(s.days.first().rows.first().timeLabel).isEqualTo("8:35 pm")
    }

    @Test fun sharesRollUpToGroups() {
        val s = state()
        assertThat(s.shares.map { it.name }).containsExactly("Transportation", "Food & Drinks").inOrder()
        assertThat(s.shares.first().share).isWithin(0.001f).of(0.75f)
    }

    @Test fun pastMonthComparesFullMonths() {
        val s = state(offset = -1)
        assertThat(s.periodLabel).isEqualTo("November 2026")
        assertThat(s.totalMinor).isEqualTo(1_100_000)
        assertThat(s.comparison).isNull() // nothing in October
        assertThat(s.todayMinor).isNull()
        assertThat(s.canGoNext).isTrue()
        assertThat(s.perDayMinor).isEqualTo(1_100_000L / 30)
    }

    @Test fun paydayMonthsAreLabelledByTheirStartMonth() {
        val s = state(config = PeriodConfig(monthStartDay = 25))
        // 17 Dec belongs to the period 25 Nov – 24 Dec, labelled November.
        assertThat(s.periodLabel).isEqualTo("November 2026")
        assertThat(s.totalMinor).isEqualTo(1_300_000) // p2 (25 Nov) + Dec rows
    }

    @Test fun emptyMonth() {
        val s = state(offset = -3)
        assertThat(s.isEmpty).isTrue()
        assertThat(s.totalMinor).isEqualTo(0)
        @Suppress("UNUSED_VARIABLE")
        val unused = DateRange.single(today)
    }
}
