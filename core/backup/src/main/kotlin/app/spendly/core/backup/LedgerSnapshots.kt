package app.spendly.core.backup

import androidx.room3.withReadTransaction
import androidx.room3.withWriteTransaction
import app.spendly.core.database.SpendlyDatabase
import app.spendly.core.domain.backup.BackupException
import app.spendly.core.domain.ledger.ChangeReason
import app.spendly.core.domain.ledger.LedgerChangeListener
import app.spendly.core.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Provider

/** Reads and writes the whole ledger for backups. */
class LedgerSnapshots @Inject constructor(
    private val db: SpendlyDatabase,
    private val settings: SettingsRepository,
    // Provider: the listener set contains the device snapshot writer, which depends on this class.
    private val listeners: Provider<Set<@JvmSuppressWildcards LedgerChangeListener>>,
) {
    /** One consistent read of everything, settings included. */
    suspend fun capture(): BackupData {
        val (categories, transactions, batches) = db.withReadTransaction {
            Triple(
                db.categoryDao().getAllIncludingDeleted(),
                db.transactionDao().getAllIncludingDeleted(),
                db.importBatchDao().all(),
            )
        }
        return BackupData(
            categories = categories.map { it.toRecord() },
            transactions = transactions.map { it.toRecord() },
            importBatches = batches.map { it.toRecord() },
            settings = settings.settings.first().toRecord(),
        ).canonical()
    }

    /** True when the database holds no rows at all: a fresh install. */
    suspend fun isEmpty(): Boolean = db.withReadTransaction {
        db.transactionDao().countAll() == 0 && db.categoryDao().countAll() == 0
    }

    suspend fun hasTransactions(): Boolean = db.transactionDao().countAll() > 0

    /**
     * Restores [data] into a ledger without transactions, atomically. Unused starter categories
     * (from "Start fresh") are replaced. Settings are applied after the data commits.
     */
    suspend fun restoreIntoEmpty(data: BackupData) {
        BackupCodec.validate(data)
        db.withWriteTransaction {
            if (db.transactionDao().countAll() > 0) {
                throw BackupException("Spendly already has expenses. Merging a backup arrives in a later version.")
            }
            db.categoryDao().deleteAll()
            db.importBatchDao().deleteAll()
            db.importBatchDao().insertAll(data.importBatches.map { it.toEntity() })
            // Parents before children; merge targets are linked after every category exists.
            val ordered = data.categories.sortedWith(compareBy({ it.parentId != null }, { it.id }))
            db.categoryDao().insertAll(ordered.map { it.toEntity().copy(mergedIntoId = null) })
            val merged = data.categories.filter { it.mergedIntoId != null }.map { it.toEntity() }
            if (merged.isNotEmpty()) db.categoryDao().updateAll(merged)
            data.transactions.chunked(CHUNK).forEach { chunk -> db.transactionDao().insertAll(chunk.map { it.toEntity() }) }
        }
        settings.update { data.settings.applyTo(it).copy(onboardingCompleted = true) }
        listeners.get().forEach { it.onLedgerChanged(ChangeReason.BULK_IMPORT) }
    }

    private companion object {
        const val CHUNK = 500
    }
}
