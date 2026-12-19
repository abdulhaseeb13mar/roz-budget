package app.rozbudget.core.backup

import app.rozbudget.core.domain.backup.BackupException
import app.rozbudget.core.domain.backup.BackupSummary
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.time.Instant
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/*
 * Backup file format v1 (docs/PLAN.md §10.1): a ZIP holding manifest.json and data.json.
 * data.json is canonical (rows sorted by id, fixed field order, no creation time inside), so the
 * same data always gives the same bytes and its SHA-256 doubles as the content fingerprint.
 * Field names are part of the format: never rename them; add new optional fields instead.
 */

const val BACKUP_FORMAT_NAME = "rozbudget-backup"
const val BACKUP_FORMAT_VERSION = 1
const val BACKUP_EXTENSION = "rozbudget"

/** Backup file names: `rozbudget-backup-2026-12-18T0930.rozbudget`. */
const val BACKUP_FILE_PREFIX = "rozbudget-backup-"

@Serializable
data class BackupCounts(val categories: Int, val transactions: Int, val deletedTransactions: Int, val importBatches: Int)

@Serializable
data class BackupManifest(
    val format: String = BACKUP_FORMAT_NAME,
    val formatVersion: Int = BACKUP_FORMAT_VERSION,
    val schemaVersion: Int,
    val appVersion: String,
    /** ISO-8601 instant. */
    val createdAt: String,
    val counts: BackupCounts,
    val dataSha256: String,
)

@Serializable
data class CategoryRecord(
    val id: String,
    val parentId: String? = null,
    val name: String,
    val iconKey: String,
    val colorKey: String,
    val sortOrder: Int,
    val archivedAt: Long? = null,
    val mergedIntoId: String? = null,
    val origin: String,
    val originRef: String? = null,
    val createdAt: Long,
    val updatedAt: Long,
    val deletedAt: Long? = null,
)

@Serializable
data class TransactionRecord(
    val id: String,
    val type: String,
    val amountMinor: Long,
    val currency: String,
    val categoryId: String,
    /** Epoch milliseconds. */
    val occurredAt: Long,
    val utcOffsetMin: Int,
    /** Epoch day of the wall-clock date where it happened. */
    val localDate: Long,
    val note: String? = null,
    val source: String,
    val importBatchId: String? = null,
    val originRef: String? = null,
    val createdAt: Long,
    val updatedAt: Long,
    val deletedAt: Long? = null,
)

@Serializable
data class ImportBatchRecord(
    val id: String,
    val source: String,
    val fileName: String? = null,
    val fileSha256: String? = null,
    val startedAt: Long,
    val finishedAt: Long? = null,
    val rowsRead: Int,
    val inserted: Int,
    val updated: Int,
    val skipped: Int,
    val failed: Int,
    val status: String,
    val reportJson: String? = null,
)

/** Settings that travel with your data. Device-only state (onboarding) is left out. */
@Serializable
data class SettingsRecord(
    val themeMode: String? = null,
    val currencyCode: String? = null,
    val currencySymbol: String? = null,
    val showDecimals: Boolean? = null,
    val digitGrouping: String? = null,
    val weekStart: String? = null,
    val weekendDays: List<String>? = null,
    val monthStartDay: Int? = null,
    val yearStartMonth: String? = null,
    val keypadLayout: String? = null,
)

@Serializable
data class BackupData(
    val categories: List<CategoryRecord>,
    val transactions: List<TransactionRecord>,
    val importBatches: List<ImportBatchRecord> = emptyList(),
    val settings: SettingsRecord = SettingsRecord(),
    /**
     * Saved Explore views in the app's own JSON form (core:datastore `SavedViewsJson`), in the
     * order they are shown. Absent when there are none, so such backups keep their old bytes.
     */
    val savedViews: JsonArray? = null,
) {
    /** Canonical order: everything sorted by id. */
    fun canonical() = copy(
        categories = categories.sortedBy { it.id },
        transactions = transactions.sortedBy { it.id },
        importBatches = importBatches.sortedBy { it.id },
    )

    fun counts() = BackupCounts(
        categories = categories.size,
        transactions = transactions.size,
        deletedTransactions = transactions.count { it.deletedAt != null },
        importBatches = importBatches.size,
    )
}

class DecodedBackup(val manifest: BackupManifest, val data: BackupData) {
    val summary: BackupSummary get() = manifest.toSummary()
}

fun BackupManifest.toSummary() = BackupSummary(
    createdAt = runCatching { Instant.parse(createdAt) }.getOrDefault(Instant.EPOCH),
    appVersion = appVersion,
    categories = counts.categories,
    transactions = counts.transactions - counts.deletedTransactions,
)

object BackupCodec {
    private const val MANIFEST = "manifest.json"
    private const val DATA = "data.json"

    /** Far above any real ledger (5 years ≈ 2 MB of JSON), low enough to stop a zip bomb. */
    private const val MAX_ENTRY_BYTES = 256L * 1024 * 1024
    private const val MAX_ENTRIES = 32
    private const val MAX_AMOUNT_MINOR = 99_999_999_999L
    private val TYPES = setOf("EXPENSE", "INCOME")

    private val json = Json {
        encodeDefaults = true
        explicitNulls = false
        ignoreUnknownKeys = true // newer minor additions stay readable
    }

    /** The canonical data.json bytes; their SHA-256 is the content fingerprint. */
    fun dataBytes(data: BackupData): ByteArray = json.encodeToString(BackupData.serializer(), data.canonical()).encodeToByteArray()

    fun sha256(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    fun encode(data: BackupData, schemaVersion: Int, appVersion: String, createdAt: Instant): ByteArray {
        val canonical = data.canonical()
        validate(canonical)
        val dataBytes = dataBytes(canonical)
        val manifest = BackupManifest(
            schemaVersion = schemaVersion,
            appVersion = appVersion,
            createdAt = createdAt.toString(),
            counts = canonical.counts(),
            dataSha256 = sha256(dataBytes),
        )
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            zip.putNextEntry(ZipEntry(MANIFEST).apply { time = createdAt.toEpochMilli() })
            zip.write(json.encodeToString(BackupManifest.serializer(), manifest).encodeToByteArray())
            zip.closeEntry()
            zip.putNextEntry(ZipEntry(DATA).apply { time = createdAt.toEpochMilli() })
            zip.write(dataBytes)
            zip.closeEntry()
        }
        return out.toByteArray()
    }

    /** Reads only the manifest: cheap enough for prompts and lists. */
    fun readManifest(bytes: ByteArray): BackupManifest {
        val entries = unzip(bytes, onlyManifest = true)
        return parseManifest(entries[MANIFEST] ?: throw BackupException("This file isn't a Roz Budget backup"))
    }

    /** Fully reads and checks a backup. Throws [BackupException] with a user-facing reason. */
    fun decode(bytes: ByteArray): DecodedBackup {
        val entries = unzip(bytes, onlyManifest = false)
        val manifest = parseManifest(entries[MANIFEST] ?: throw BackupException("This file isn't a Roz Budget backup"))
        val dataBytes = entries[DATA] ?: throw BackupException("This backup is incomplete (no data)")
        if (sha256(dataBytes) != manifest.dataSha256) throw BackupException("This backup is damaged (checksum mismatch)")
        val data = try {
            json.decodeFromString(BackupData.serializer(), dataBytes.decodeToString())
        } catch (e: Exception) {
            throw BackupException("This backup is damaged (unreadable data)", e)
        }
        if (data.counts() != manifest.counts) throw BackupException("This backup is damaged (record counts differ)")
        validate(data)
        return DecodedBackup(manifest, data)
    }

    private fun parseManifest(bytes: ByteArray): BackupManifest {
        val manifest = try {
            json.decodeFromString(BackupManifest.serializer(), bytes.decodeToString())
        } catch (e: Exception) {
            throw BackupException("This file isn't a Roz Budget backup", e)
        }
        if (manifest.format != BACKUP_FORMAT_NAME) throw BackupException("This file isn't a Roz Budget backup")
        if (manifest.formatVersion > BACKUP_FORMAT_VERSION) {
            throw BackupException("This backup was made by a newer Roz Budget. Update the app to open it.")
        }
        if (manifest.formatVersion < 1) throw BackupException("This backup is damaged (unknown version)")
        return manifest
    }

    private fun unzip(bytes: ByteArray, onlyManifest: Boolean): Map<String, ByteArray> {
        val found = HashMap<String, ByteArray>()
        try {
            ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
                var count = 0
                while (true) {
                    val entry = zip.nextEntry ?: break
                    if (++count > MAX_ENTRIES) throw BackupException("This file isn't a Roz Budget backup")
                    if (entry.isDirectory || entry.name !in setOf(MANIFEST, DATA)) continue
                    if (onlyManifest && entry.name != MANIFEST) continue
                    found[entry.name] = readLimited(zip)
                    if (onlyManifest) break
                }
            }
        } catch (e: BackupException) {
            throw e
        } catch (e: Exception) {
            throw BackupException("This file isn't a Roz Budget backup", e)
        }
        return found
    }

    private fun readLimited(zip: ZipInputStream): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(64 * 1024)
        var total = 0L
        while (true) {
            val n = zip.read(buffer)
            if (n < 0) break
            total += n
            if (total > MAX_ENTRY_BYTES) throw BackupException("This backup is too large to be genuine")
            out.write(buffer, 0, n)
        }
        return out.toByteArray()
    }

    /** Referential and value checks, so a bad file is rejected before anything is written. */
    fun validate(data: BackupData) {
        fun fail(why: String): Nothing = throw BackupException("This backup is damaged ($why)")
        val categoryIds = HashSet<String>()
        data.categories.forEach { if (!categoryIds.add(it.id)) fail("duplicate category ${it.id}") }
        val parents = data.categories.associate { it.id to it.parentId }
        data.categories.forEach { c ->
            if (c.name.isBlank()) fail("category without a name")
            c.parentId?.let { p ->
                if (p !in categoryIds) fail("missing parent category")
                if (parents[p] != null) fail("categories nested too deep")
            }
            c.mergedIntoId?.let { if (it !in categoryIds || it == c.id) fail("bad category merge") }
        }
        val batchIds = data.importBatches.map { it.id }.toHashSet()
        if (batchIds.size != data.importBatches.size) fail("duplicate import batch")
        val txIds = HashSet<String>()
        data.transactions.forEach { t ->
            if (!txIds.add(t.id)) fail("duplicate record ${t.id}")
            if (t.type !in TYPES) fail("unknown record type")
            if (t.amountMinor !in 1..MAX_AMOUNT_MINOR) fail("amount out of range")
            if (t.categoryId !in categoryIds) fail("record with unknown category")
            if (t.utcOffsetMin !in -18 * 60..18 * 60) fail("bad time zone")
            t.importBatchId?.let { if (it !in batchIds) fail("record with unknown import") }
        }
    }
}
