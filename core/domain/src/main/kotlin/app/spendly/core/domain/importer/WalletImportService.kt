package app.spendly.core.domain.importer

import app.spendly.core.domain.wallet.WalletImportPlan

/** What the preview screen shows before anything is written. */
data class ImportPreview(
    val fileName: String?,
    val fileSha256: String,
    val plan: WalletImportPlan,
    /** Rows of this file that are already in Spendly (re-import). */
    val alreadyPresent: Int,
) {
    val newRows: Int get() = plan.transactions.size - alreadyPresent
}

data class ImportOutcome(
    val batchId: String,
    val inserted: Int,
    val alreadyPresent: Int,
    val categoriesCreated: Int,
    /** Records of the file found in the database with matching amount, date and type. */
    val verified: Int,
    val total: Int,
    val problems: List<String>,
) {
    val fullyVerified: Boolean get() = problems.isEmpty() && verified == total
}

class ImportFileException(message: String, cause: Throwable? = null) : Exception(message, cause)

interface WalletImportService {
    /** Reads and analyses the file at [uri] (a content:// URI from the system picker). */
    suspend fun preview(uri: String): ImportPreview

    /** Imports atomically, then re-reads the database to verify every record. */
    suspend fun import(preview: ImportPreview): ImportOutcome

    suspend fun undo(batchId: String)
}

/** First-run setup for people who do not import. */
interface CategorySeeder {
    /** Creates the starter categories if there are none yet. Returns how many were created. */
    suspend fun seedDefaultsIfEmpty(): Int
}
