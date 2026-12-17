package app.spendly.core.domain.time

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

/**
 * Source of "now". The zone is read on every call so travelling or changing the phone's
 * time zone is picked up immediately. Tests use [FixedClock].
 */
interface AppClock {
    fun instant(): Instant
    fun zone(): ZoneId

    fun now(): LocalDateTime = LocalDateTime.ofInstant(instant(), zone())
    fun today(): LocalDate = now().toLocalDate()
    fun currentOffset(): ZoneOffset = zone().rules.getOffset(instant())
}

object SystemClock : AppClock {
    override fun instant(): Instant = Instant.now()
    override fun zone(): ZoneId = ZoneId.systemDefault()
}

class FixedClock(
    var fixedInstant: Instant,
    var fixedZone: ZoneId = ZoneId.of("Asia/Karachi"),
) : AppClock {
    override fun instant(): Instant = fixedInstant
    override fun zone(): ZoneId = fixedZone

    companion object {
        fun at(localDateTime: LocalDateTime, zone: ZoneId = ZoneId.of("Asia/Karachi")) =
            FixedClock(localDateTime.atZone(zone).toInstant(), zone)
    }
}
