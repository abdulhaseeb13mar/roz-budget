package app.rozbudget.feature.insights

import app.rozbudget.core.domain.explore.RangeSpec
import app.rozbudget.core.domain.insights.DailyIndex
import app.rozbudget.core.domain.time.FixedClock
import app.rozbudget.core.domain.time.RangePreset
import app.rozbudget.core.model.Transaction
import app.rozbudget.core.model.UserSettings
import app.rozbudget.core.testing.Build
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * A made-up year, 1 Jan to Thursday 17 Dec 2026: rent on the 1st, groceries every evening (none on
 * 3, 4 and 9 Dec), dinner out on Saturdays, a streaming plan on the 5th, a gadget on the 20th
 * (Rs 2,000, 3,500 or 5,000, so never a recurring payment), and one Rs 48,000 gadget on 10 Dec.
 */
internal object InsightsFixture {
    val today: LocalDate = LocalDate.of(2026, 12, 17)
    val clock = FixedClock.at(LocalDateTime.of(2026, 12, 17, 18, 0))

    val categories = listOf(
        Build.category("home", name = "Home", icon = "home", color = "cat_indigo"),
        Build.category("rent", "home", "Rent", icon = "apartment", color = "cat_indigo"),
        Build.category("food", name = "Food", icon = "restaurant", color = "cat_orange"),
        Build.category("groc", "food", "Groceries", icon = "grocery", color = "cat_green"),
        Build.category("rest", "food", "Restaurants", icon = "restaurant", color = "cat_red"),
        Build.category("fun", name = "Leisure", icon = "movie", color = "cat_violet"),
        Build.category("subs", "fun", "Subscriptions", icon = "subscriptions", color = "cat_rose"),
        Build.category("gadgets", name = "Gadgets", icon = "devices", color = "cat_sky"),
    )

    private val gaps = setOf(LocalDate.of(2026, 12, 3), LocalDate.of(2026, 12, 4), LocalDate.of(2026, 12, 9))

    val expenses: List<Transaction> = buildList {
        var n = 0
        var day = LocalDate.of(2026, 1, 1)
        while (!day.isAfter(today)) {
            if (day.dayOfMonth == 1) add(Build.expense("rent${n++}", "rent", 30_000, day.atTime(10, 0)))
            if (day !in gaps) add(Build.expense("groc${n++}", "groc", 800L + (day.dayOfMonth % 5) * 100, day.atTime(19, 30)))
            if (day.dayOfWeek == DayOfWeek.SATURDAY) add(Build.expense("rest${n++}", "rest", 2_400, day.atTime(21, 0)))
            if (day.dayOfMonth == 5) add(Build.expense("subs${n++}", "subs", 1_500, day.atTime(9, 0), note = "Streaming"))
            if (day.dayOfMonth == 20) add(Build.expense("gad${n++}", "gadgets", 2_000L + (day.monthValue % 3) * 1_500, day.atTime(16, 0)))
            day = day.plusDays(1)
        }
        add(Build.expense("big", "gadgets", 48_000, LocalDateTime.of(2026, 12, 10, 16, 0), note = "New laptop"))
    }

    fun data(spec: RangeSpec = RangeSpec.Preset(RangePreset.THIS_MONTH), settings: UserSettings = UserSettings()): InsightsData =
        InsightsData.of(settings, spec, today, DailyIndex.of(Build.daily(expenses)), expenses, categories)

    fun total(from: String, to: String): Long =
        expenses.filter { it.localDate >= LocalDate.parse(from) && it.localDate <= LocalDate.parse(to) }.sumOf { it.amountMinor }
}
