package app.rozbudget.core.domain.id

import java.nio.ByteBuffer
import java.security.SecureRandom
import java.time.Instant
import java.util.UUID

/** UUID generation: time-ordered v7 for new rows. */
object Uuids {
    private val random = SecureRandom()

    /** RFC 9562 UUIDv7: 48-bit Unix ms timestamp, then random bits. Sorts by creation time. */
    fun v7(now: Instant = Instant.now()): String {
        val ms = now.toEpochMilli()
        val bytes = ByteArray(16)
        random.nextBytes(bytes)
        bytes[0] = (ms ushr 40).toByte()
        bytes[1] = (ms ushr 32).toByte()
        bytes[2] = (ms ushr 24).toByte()
        bytes[3] = (ms ushr 16).toByte()
        bytes[4] = (ms ushr 8).toByte()
        bytes[5] = ms.toByte()
        bytes[6] = ((bytes[6].toInt() and 0x0F) or 0x70).toByte() // version 7
        bytes[8] = ((bytes[8].toInt() and 0x3F) or 0x80).toByte() // IETF variant
        return toUuid(bytes).toString()
    }

    private fun toUuid(bytes: ByteArray): UUID {
        val bb = ByteBuffer.wrap(bytes)
        return UUID(bb.long, bb.long)
    }
}
