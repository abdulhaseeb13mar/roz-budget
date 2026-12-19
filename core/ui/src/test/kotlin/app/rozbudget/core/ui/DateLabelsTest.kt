package app.rozbudget.core.ui

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth

class DateLabelsTest {
    private val today = LocalDate.of(2026, 12, 18)

    @Test fun relativeDays() {
        assertThat(DateLabels.day(today, today)).isEqualTo("Today")
        assertThat(DateLabels.day(today.minusDays(1), today)).isEqualTo("Yesterday")
        assertThat(DateLabels.day(today.plusDays(1), today)).isEqualTo("Tomorrow")
        assertThat(DateLabels.day(LocalDate.of(2026, 12, 15), today)).isEqualTo("Tue, 15 Dec")
        assertThat(DateLabels.day(LocalDate.of(2025, 12, 15), today)).isEqualTo("Mon, 15 Dec 2025")
    }

    @Test fun timesAndMonths() {
        assertThat(DateLabels.time(LocalTime.of(20, 35))).isEqualTo("8:35 pm")
        assertThat(DateLabels.time(LocalTime.of(0, 5))).isEqualTo("12:05 am")
        assertThat(DateLabels.month(YearMonth.of(2026, 12))).isEqualTo("December 2026")
    }
}
