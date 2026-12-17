package app.spendly.core.domain.backup

import java.time.Instant

/** What a backup holds, read from its manifest without loading the data. */
data class BackupSummary(
    val createdAt: Instant,
    val appVersion: String,
    val categories: Int,
    val transactions: Int,
)

/** An exported backup file ready for the share sheet. [shareUri] is a content:// URI. */
data class ExportedBackup(val shareUri: String, val fileName: String, val sizeBytes: Long, val summary: BackupSummary)

data class RestoreOutcome(val categories: Int, val transactions: Int, val summariesVerified: Boolean)

/** A backup that cannot be used. [message] is written for the user. Nothing was changed. */
class BackupException(message: String, cause: Throwable? = null) : Exception(message, cause)

interface BackupService {
    /** Writes a complete backup file and returns a URI the share sheet can read. */
    suspend fun exportForSharing(): ExportedBackup

    /**
     * A snapshot restored by Android Auto Backup from a previous install, offered only while
     * Spendly has no expenses yet. Null when there is nothing to offer.
     */
    suspend fun previousInstallSnapshot(): BackupSummary?

    /** Restores [previousInstallSnapshot] into the empty ledger, settings included. */
    suspend fun restorePreviousInstall(): RestoreOutcome
}
