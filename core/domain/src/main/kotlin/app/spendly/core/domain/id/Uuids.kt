package app.spendly.core.domain.id

import java.nio.ByteBuffer
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.Instant
import java.util.UUID

/** UUID generation: time-ordered v7 for new rows, name-based v5 for deterministic imports. */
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

    /** RFC 9562 UUIDv5 (SHA-1, name-based): same namespace + name always yields the same id. */
    fun v5(namespace: UUID, name: String): String {
        val sha1 = MessageDigest.getInstance("SHA-1")
        sha1.update(toBytes(namespace))
        sha1.update(name.toByteArray(Charsets.UTF_8))
        val hash = sha1.digest().copyOf(16)
        hash[6] = ((hash[6].toInt() and 0x0F) or 0x50).toByte() // version 5
        hash[8] = ((hash[8].toInt() and 0x3F) or 0x80).toByte()
        return toUuid(hash).toString()
    }

    /** Namespace for everything Spendly derives deterministically (Wallet imports). */
    val SPENDLY_NAMESPACE: UUID = UUID.fromString("5b0c6f3e-7c1d-4a8e-9f2a-1d6e3c8b4a70")

    private fun toBytes(uuid: UUID): ByteArray =
        ByteBuffer.allocate(16).putLong(uuid.mostSignificantBits).putLong(uuid.leastSignificantBits).array()

    private fun toUuid(bytes: ByteArray): UUID {
        val bb = ByteBuffer.wrap(bytes)
        return UUID(bb.long, bb.long)
    }
}
