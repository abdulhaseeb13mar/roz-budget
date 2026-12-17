package app.spendly.core.domain.time

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

/** Conversions between wall-clock time and the stored (instant, offset, local date) triple. */
object LocalDates {
    /** The local date of [instant] as seen with [utcOffsetMinutes]. */
    fun localDateOf(instant: Instant, utcOffsetMinutes: Int): LocalDate =
        instant.atOffset(ZoneOffset.ofTotalSeconds(utcOffsetMinutes * 60)).toLocalDate()

    /** Resolves a wall-clock time in [zone] to an instant and the offset in effect then. */
    fun resolve(localDateTime: LocalDateTime, zone: ZoneId): Stamp {
        val zoned = localDateTime.atZone(zone)
        return Stamp(
            instant = zoned.toInstant(),
            utcOffsetMinutes = zoned.offset.totalSeconds / 60,
            localDate = zoned.toLocalDate(),
        )
    }

    data class Stamp(val instant: Instant, val utcOffsetMinutes: Int, val localDate: LocalDate)
}
