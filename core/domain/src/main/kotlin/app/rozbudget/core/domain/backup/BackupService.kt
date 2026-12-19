package app.rozbudget.core.domain.backup

import java.time.Instant
import java.time.LocalDate

/** What a backup holds, read from its manifest without loading the data. */
data class BackupSummary(val createdAt: Instant, val appVersion: String, val categories: Int, val transactions: Int)

/** A complete backup in memory, for uploading. [fingerprint] is the SHA-256 of its data (unchanged data, same value). */
class CreatedBackup(val bytes: ByteArray, val fileName: String, val fingerprint: String, val summary: BackupSummary)

/** An exported backup file ready for the share sheet. [shareUri] is a content:// URI. */
data class ExportedBackup(val shareUri: String, val fileName: String, val sizeBytes: Long, val summary: BackupSummary)

data class RestoreOutcome(val categories: Int, val transactions: Int, val summariesVerified: Boolean)

/**
 * How a backup file goes in: whole into an empty Roz Budget ([RESTORE]), merged into existing data
 * ([MERGE]), or in place of existing data after a safety copy of it is kept ([REPLACE]).
 */
enum class ImportMode { RESTORE, MERGE, REPLACE }

data class BackupGroup(val name: String, val categories: List<String>)

/** What importing a backup file would do. Computed before anything is written. */
data class BackupImportPreview(
    val uri: String,
    val fileName: String?,
    /** The SHA-256 of the backup's data; import refuses a file that changed since the preview. */
    val fingerprint: String,
    val summary: BackupSummary,
    val expenses: Int,
    val expenseTotalMinor: Long,
    /** Income records travel with the data but stay hidden: Roz Budget tracks expenses. */
    val hiddenIncome: Int,
    val firstDate: LocalDate?,
    val lastDate: LocalDate?,
    val groups: List<BackupGroup>,
    val categoryCount: Int,
    val mode: ImportMode,
    /** Records the import adds, updates (a newer edit or delete in the file) or leaves alone. */
    val newRecords: Int,
    val updatedRecords: Int,
    val unchangedRecords: Int,
    val newCategories: Int,
    /** Expenses on this phone now: what a Replace would take away (kept in the safety copy). */
    val currentExpenses: Int = 0,
) {
    val changes: Int get() = newRecords + updatedRecords
}

data class BackupImportOutcome(
    val mode: ImportMode,
    val inserted: Int,
    val updated: Int,
    val unchanged: Int,
    val categoriesAdded: Int,
    /** Records in the file, and how many were found in the database exactly as expected afterwards. */
    val records: Int,
    val verified: Int,
    val summariesVerified: Boolean,
) {
    val fullyVerified: Boolean get() = verified == records && summariesVerified
}

/** A backup that cannot be used. [message] is written for the user. Nothing was changed. */
class BackupException(message: String, cause: Throwable? = null) : Exception(message, cause)

interface BackupService {
    /** Writes a complete backup file and returns a URI the share sheet can read. */
    suspend fun exportForSharing(): ExportedBackup

    /** A complete backup of the data as it is now, in memory (automatic Drive backups). */
    suspend fun createBackup(): CreatedBackup

    /**
     * A snapshot restored by Android Auto Backup from a previous install, offered only while
     * Roz Budget has no expenses yet. Null when there is nothing to offer.
     */
    suspend fun previousInstallSnapshot(): BackupSummary?

    /** Restores [previousInstallSnapshot] into the empty ledger, settings included. */
    suspend fun restorePreviousInstall(): RestoreOutcome

    /** Reads and checks the backup file at [uri] (from the system picker). Writes nothing. */
    suspend fun inspectFile(uri: String): BackupImportPreview

    /**
     * Imports the previewed file atomically: restores it whole into an empty Roz Budget (settings
     * included), otherwise merges it (docs/PLAN.md §10.5), or with [replace] puts it in place of
     * the data on this phone after keeping a safety copy of that data ([safetyCopy]). Then
     * verifies every record.
     */
    suspend fun importFile(preview: BackupImportPreview, replace: Boolean = false): BackupImportOutcome

    /** The data from before the last Replace, while it can still be put back. */
    suspend fun safetyCopy(): BackupSummary?

    /** Puts the [safetyCopy] back in place of the current data, then discards it. */
    suspend fun undoReplace(): BackupImportOutcome
}
