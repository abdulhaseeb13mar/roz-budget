package app.rozbudget.core.ui

import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/** Human labels for dates and times, consistent across screens. */
object DateLabels {
    private val time = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)
    private val dayShort = DateTimeFormatter.ofPattern("EEE, d MMM", Locale.ENGLISH)
    private val dayWithYear = DateTimeFormatter.ofPattern("EEE, d MMM yyyy", Locale.ENGLISH)

    fun time(t: LocalTime): String = t.format(time).replace("AM", "am").replace("PM", "pm")

    /** "Today", "Yesterday", "Tomorrow", "Mon, 15 Dec", or "Mon, 15 Dec 2025" for other years. */
    fun day(date: LocalDate, today: LocalDate): String = when (date) {
        today -> "Today"
        today.minusDays(1) -> "Yesterday"
        today.plusDays(1) -> "Tomorrow"
        else -> date.format(if (date.year == today.year) dayShort else dayWithYear)
    }

    fun month(ym: YearMonth): String = "${ym.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH)} ${ym.year}"

    fun shortMonth(ym: YearMonth): String = ym.month.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)
}
