package app.rozbudget.core.domain.backup.cloud

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

class BackupRulesTest {
    private val zone = ZoneId.of("Asia/Karachi")
    private fun at(y: Int, m: Int, d: Int, h: Int = 12, min: Int = 0): Instant = LocalDateTime.of(y, m, d, h, min).atZone(zone).toInstant()

    // ---- Schedule ----

    @Test fun neverBackedUpIsDue() {
        assertThat(BackupSchedule.isDue(null, BackupFrequency.YEARLY, at(2026, 12, 18), zone)).isTrue()
    }

    @Test fun twiceADayIsDueTwoHoursEarlyAtMost() {
        val last = at(2026, 12, 18, 9)
        assertThat(BackupSchedule.isDue(last, BackupFrequency.TWICE_A_DAY, at(2026, 12, 18, 18, 59), zone)).isFalse()
        assertThat(BackupSchedule.isDue(last, BackupFrequency.TWICE_A_DAY, at(2026, 12, 18, 19, 0), zone)).isTrue()
    }

    @Test fun threeADayAllowsAQuarterEarly() {
        val last = at(2026, 12, 18, 0)
        // 8 h interval: early by at most 2 h (a quarter), so due from 06:00.
        assertThat(BackupSchedule.isDue(last, BackupFrequency.THREE_A_DAY, at(2026, 12, 18, 5, 59), zone)).isFalse()
        assertThat(BackupSchedule.isDue(last, BackupFrequency.THREE_A_DAY, at(2026, 12, 18, 6, 0), zone)).isTrue()
    }

    @Test fun monthlyFollowsTheCalendar() {
        val last = at(2026, 1, 31, 10)
        assertThat(BackupSchedule.nextDue(last, BackupFrequency.MONTHLY, zone)).isEqualTo(at(2026, 2, 28, 10))
        assertThat(BackupSchedule.isDue(last, BackupFrequency.MONTHLY, at(2026, 2, 28, 7, 59), zone)).isFalse()
        assertThat(BackupSchedule.isDue(last, BackupFrequency.MONTHLY, at(2026, 2, 28, 8, 0), zone)).isTrue()
    }

    @Test fun changingTheFrequencyAppliesFromTheLastBackup() {
        val last = at(2026, 12, 1)
        val now = at(2026, 12, 18)
        assertThat(BackupSchedule.isDue(last, BackupFrequency.MONTHLY, now, zone)).isFalse()
        assertThat(BackupSchedule.isDue(last, BackupFrequency.WEEKLY, now, zone)).isTrue()
    }

    @Test fun aClockMovedBackStartsAfresh() {
        val last = at(2026, 12, 18, 12)
        assertThat(BackupSchedule.isDue(last, BackupFrequency.DAILY, at(2026, 12, 18, 11, 30), zone)).isFalse() // within slack
        assertThat(BackupSchedule.isDue(last, BackupFrequency.DAILY, at(2026, 12, 18, 10, 59), zone)).isTrue()
    }

    @Test fun overdueMeansHalfAnIntervalLateAtMostHalfADay() {
        val last = at(2026, 12, 18, 0)
        // Twice a day: due 12:00, overdue from 18:00.
        assertThat(BackupSchedule.isOverdue(last, BackupFrequency.TWICE_A_DAY, at(2026, 12, 18, 17, 59), zone)).isFalse()
        assertThat(BackupSchedule.isOverdue(last, BackupFrequency.TWICE_A_DAY, at(2026, 12, 18, 18, 0), zone)).isTrue()
        // Weekly: due 25 Dec 00:00, overdue from 12:00 that day.
        assertThat(BackupSchedule.isOverdue(last, BackupFrequency.WEEKLY, at(2026, 12, 25, 11, 59), zone)).isFalse()
        assertThat(BackupSchedule.isOverdue(last, BackupFrequency.WEEKLY, at(2026, 12, 25, 12, 0), zone)).isTrue()
        assertThat(BackupSchedule.isOverdue(null, BackupFrequency.WEEKLY, at(2026, 12, 25), zone)).isTrue()
    }

    @Test fun alertAfterTwiceTheIntervalOfFailures() {
        val since = at(2026, 12, 18, 0)
        assertThat(BackupSchedule.shouldAlert(since, BackupFrequency.TWICE_A_DAY, since + Duration.ofHours(24))).isFalse()
        assertThat(BackupSchedule.shouldAlert(since, BackupFrequency.TWICE_A_DAY, since + Duration.ofHours(24).plusMinutes(1))).isTrue()
        assertThat(BackupSchedule.shouldAlert(null, BackupFrequency.TWICE_A_DAY, since + Duration.ofDays(30))).isFalse()
    }

    // ---- Retention ----

    private fun file(id: String, at: Instant) = CloudBackupFile(id, "rozbudget-backup-$id.rozbudget", at, 1_000)

    @Test fun everythingFromTheLastWeekIsKept() {
        val now = at(2026, 12, 18, 20)
        val files = (0 until 21).map { file("f$it", now - Duration.ofHours(8L * it)) } // 3 a day for 7 days
        assertThat(BackupRetention.toDelete(files, now, zone)).isEmpty()
    }

    @Test fun olderBackupsThinOutToWeeksMonthsAndYears() {
        val now = at(2026, 12, 18, 20)
        // Twice a day for four years, as automatic backups would leave them.
        val files = (0 until 4 * 365 * 2).map { file("f$it", now - Duration.ofHours(12L * it)) }
        val kept = files.filterNot { it.id in BackupRetention.toDelete(files, now, zone) }

        val lastWeek = kept.count { it.createdAt >= at(2026, 12, 11, 0) }
        assertThat(lastWeek).isAtLeast(14)
        val weeks = kept.filter { it.createdAt < at(2026, 12, 11, 0) && it.createdAt >= at(2026, 9, 18, 0) }
        assertThat(weeks.size).isIn(12..15) // about one a week for 3 months
        val months = kept.filter { it.createdAt < at(2026, 9, 18, 0) && it.createdAt >= at(2024, 12, 18, 0) }
        assertThat(months.size).isIn(21..25) // about one a month for 2 years
        val years = kept.filter { it.createdAt < at(2024, 12, 18, 0) }
        assertThat(years.size).isIn(2..3)
        assertThat(kept.size).isLessThan(80) // decades of backups stay small (§10.4)
    }

    @Test fun eachBucketKeepsItsNewestAndTheNewestOverallStays() {
        val now = at(2026, 12, 18)
        val old1 = file("old1", at(2020, 3, 1))
        val old2 = file("old2", at(2020, 7, 1))
        assertThat(BackupRetention.toDelete(listOf(old1, old2), now, zone)).containsExactly("old1")
        assertThat(BackupRetention.toDelete(listOf(old1), now, zone)).isEmpty()
    }

    @Test fun retentionIsStable() {
        val now = at(2026, 12, 18, 20)
        val files = (0 until 400).map { file("f$it", now - Duration.ofHours(12L * it)) }
        val kept = files.filterNot { it.id in BackupRetention.toDelete(files, now, zone) }
        assertThat(BackupRetention.toDelete(kept, now, zone)).isEmpty() // pruning twice deletes nothing more
    }
}
