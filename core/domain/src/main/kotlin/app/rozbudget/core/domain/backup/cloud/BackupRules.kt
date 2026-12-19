package app.rozbudget.core.domain.backup.cloud

import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.IsoFields

/** When automatic backups are due (docs/PLAN.md §10.4). Pure, so frequency and clock changes are testable. */
object BackupSchedule {
    /** The scheduled check may run a little early (WorkManager's flex window): allow up to 2 hours, a quarter of the interval at most. */
    private val MAX_EARLY = Duration.ofHours(2)

    /** A last success further than this in the future means the clock was moved back: start afresh. */
    private val CLOCK_SLACK = Duration.ofHours(1)

    fun nextDue(lastSuccess: Instant?, frequency: BackupFrequency, zone: ZoneId): Instant? {
        if (lastSuccess == null) return null
        frequency.duration?.let { return lastSuccess + it }
        return lastSuccess.atZone(zone).plus(frequency.period).toInstant()
    }

    fun isDue(lastSuccess: Instant?, frequency: BackupFrequency, now: Instant, zone: ZoneId): Boolean {
        if (lastSuccess == null) return true
        if (lastSuccess > now + CLOCK_SLACK) return true
        val due = nextDue(lastSuccess, frequency, zone)!!
        val early = minOf(MAX_EARLY, frequency.approximate.dividedBy(4))
        return now >= due - early
    }

    /** Overdue enough to catch up outside the schedule: a whole interval late (Battery Saver holds jobs; T52). */
    fun isOverdue(lastSuccess: Instant?, frequency: BackupFrequency, now: Instant, zone: ZoneId): Boolean {
        val due = nextDue(lastSuccess, frequency, zone) ?: return true
        return now >= due + minOf(frequency.approximate, Duration.ofDays(1)).dividedBy(2)
    }

    /** Failing for longer than twice the interval: time to tell the user (§10.4). */
    fun shouldAlert(failingSince: Instant?, frequency: BackupFrequency, now: Instant): Boolean =
        failingSince != null && Duration.between(failingSince, now) > frequency.approximate.multipliedBy(2)
}

/**
 * Which Drive backups to delete (docs/PLAN.md §10.4): keep everything from the last 7 days, then the
 * newest of each week for 3 months, of each month for 2 years, and of each year after that. The
 * newest backup is always kept.
 */
object BackupRetention {
    fun toDelete(files: List<CloudBackupFile>, now: Instant, zone: ZoneId): Set<String> {
        if (files.size <= 1) return emptySet()
        val newestFirst = files.sortedByDescending { it.createdAt }
        val keep = HashSet<String>()
        keep += newestFirst.first().id
        val seen = HashSet<String>()
        val today = now.atZone(zone).toLocalDate()
        for (f in newestFirst) {
            val day = f.createdAt.atZone(zone).toLocalDate()
            val bucket = when {
                !day.isBefore(today.minusDays(7)) -> "all:${f.id}"
                !day.isBefore(today.minusMonths(3)) -> "week:${day.get(IsoFields.WEEK_BASED_YEAR)}-${day.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR)}"
                !day.isBefore(today.minusYears(2)) -> "month:${day.year}-${day.monthValue}"
                else -> "year:${day.year}"
            }
            if (seen.add(bucket)) keep += f.id // newest first, so the first in a bucket is its newest
        }
        return files.map { it.id }.filterNot { it in keep }.toSet()
    }
}
