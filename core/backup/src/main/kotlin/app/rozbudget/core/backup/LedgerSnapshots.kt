package app.rozbudget.core.backup

import androidx.room3.withReadTransaction
import androidx.room3.withWriteTransaction
import app.rozbudget.core.database.RozBudgetDatabase
import app.rozbudget.core.datastore.SavedViewsJson
import app.rozbudget.core.domain.backup.BackupException
import app.rozbudget.core.domain.explore.SavedViewRepository
import app.rozbudget.core.domain.ledger.ChangeReason
import app.rozbudget.core.domain.ledger.LedgerChangeListener
import app.rozbudget.core.domain.repository.SettingsRepository
import app.rozbudget.core.model.CategoryId
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import javax.inject.Inject
import javax.inject.Provider

/** Reads and writes the whole ledger for backups. */
class LedgerSnapshots @Inject constructor(
    private val db: RozBudgetDatabase,
    private val settings: SettingsRepository,
    private val savedViews: SavedViewRepository,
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
            savedViews = savedViews.views.first().takeIf { it.isNotEmpty() }?.let { Json.parseToJsonElement(SavedViewsJson.encode(it)).jsonArray },
        ).canonical()
    }

    /** True when the database holds no rows at all: a fresh install. */
    suspend fun isEmpty(): Boolean = db.withReadTransaction {
        db.transactionDao().countAll() == 0 && db.categoryDao().countAll() == 0
    }

    suspend fun hasTransactions(): Boolean = db.transactionDao().countAll() > 0

    suspend fun activeExpenses(): Int = db.transactionDao().countActiveExpenses()

    /**
     * Restores [data] into a ledger without transactions, atomically. Unused starter categories
     * (from "Start fresh") are replaced. Settings are applied after the data commits.
     */
    suspend fun restoreIntoEmpty(data: BackupData) {
        BackupCodec.validate(data)
        db.withWriteTransaction {
            if (db.transactionDao().countAll() > 0) {
                throw BackupException("Roz Budget already has expenses, so this backup can only be merged")
            }
            db.categoryDao().deleteAll()
            db.importBatchDao().deleteAll()
            insertAll(data)
        }
        afterWholeRestore(data)
    }

    /**
     * Replaces everything on this phone with [data] in one transaction (the Replace restore):
     * records, deletes, categories and import history, then the backup's settings. The caller
     * keeps a safety copy first.
     */
    suspend fun replaceAll(data: BackupData) {
        BackupCodec.validate(data)
        db.withWriteTransaction {
            db.transactionDao().deleteAll()
            db.summaryDao().clear() // the delete trigger empties it already; this makes it certain
            db.categoryDao().deleteAll()
            db.importBatchDao().deleteAll()
            insertAll(data)
        }
        afterWholeRestore(data)
    }

    private suspend fun insertAll(data: BackupData) {
        db.importBatchDao().insertAll(data.importBatches.map { it.toEntity() })
        // Parents before children; merge targets are linked after every category exists.
        val ordered = data.categories.sortedWith(compareBy({ it.parentId != null }, { it.id }))
        db.categoryDao().insertAll(ordered.map { it.toEntity().copy(mergedIntoId = null) })
        val merged = data.categories.filter { it.mergedIntoId != null }.map { it.toEntity() }
        if (merged.isNotEmpty()) db.categoryDao().updateAll(merged)
        data.transactions.chunked(CHUNK).forEach { chunk -> db.transactionDao().insertAll(chunk.map { it.toEntity() }) }
    }

    private suspend fun afterWholeRestore(data: BackupData) {
        settings.update { data.settings.applyTo(it).copy(onboardingCompleted = true) }
        restoreViews(data) { it }
        listeners.get().forEach { it.onLedgerChanged(ChangeReason.BULK_IMPORT) }
    }

    /**
     * Saved views from [data] are added, or replace those with the same id; views only this phone
     * has are kept. Their category filters follow the categories the records landed in.
     */
    private suspend fun restoreViews(data: BackupData, categoryFor: (String) -> String) {
        val raw = data.savedViews ?: return
        val views = SavedViewsJson.decode(raw.toString()).map { v ->
            v.copy(filter = v.filter.copy(categoryIds = v.filter.categoryIds.mapTo(LinkedHashSet()) { CategoryId(categoryFor(it.value)) }))
        }
        savedViews.upsertAll(views)
    }

    /** What merging [data] would change. Reads only. */
    internal suspend fun planMerge(data: BackupData): MergePlan = db.withReadTransaction { loadAndPlan(data) }

    /**
     * Merges [data] into the current ledger atomically (docs/PLAN.md §10.5); see [BackupMerge].
     * Settings on this phone stay as they are. Returns what was written.
     */
    internal suspend fun merge(data: BackupData): MergePlan {
        BackupCodec.validate(data)
        val plan = db.withWriteTransaction {
            val p = loadAndPlan(data)
            if (p.batchInserts.isNotEmpty()) db.importBatchDao().insertAll(p.batchInserts)
            if (p.categoryInserts.isNotEmpty()) db.categoryDao().insertAll(p.categoryInserts)
            if (p.categoryUpdates.isNotEmpty()) db.categoryDao().updateAll(p.categoryUpdates)
            p.transactionInserts.chunked(CHUNK).forEach { db.transactionDao().insertAll(it) }
            p.transactionUpdates.chunked(CHUNK).forEach { db.transactionDao().updateAll(it) }
            p
        }
        restoreViews(data, plan.categoryFor)
        if (!plan.isEmpty) listeners.get().forEach { it.onLedgerChanged(ChangeReason.BULK_IMPORT) }
        return plan
    }

    /**
     * Re-reads every record of [data] from the database. A record counts as verified when it is
     * there and, if this import wrote it ([written]), has the file's amount, type, time and state.
     */
    internal suspend fun verifyRecords(data: BackupData, written: Set<String>): Int {
        val rows = data.transactions.map { it.id }.chunked(CHUNK).flatMap { db.transactionDao().getByIds(it) }.associateBy { it.id }
        return data.transactions.count { t ->
            val row = rows[t.id]
            row != null &&
                (
                    t.id !in written ||
                        (
                            row.amountMinor == t.amountMinor && row.type == t.type && row.occurredAt == t.occurredAt &&
                                row.localDate == t.localDate && row.deletedAt == t.deletedAt
                            )
                    )
        }
    }

    private suspend fun loadAndPlan(data: BackupData): MergePlan {
        val local = data.transactions.map { it.id }.chunked(CHUNK).flatMap { db.transactionDao().getByIds(it) }.associateBy { it.id }
        return BackupMerge.plan(
            localCategories = db.categoryDao().getAllIncludingDeleted(),
            localTransactions = local,
            localBatchIds = db.importBatchDao().all().mapTo(HashSet()) { it.id },
            data = data,
        )
    }

    private companion object {
        const val CHUNK = 500
    }
}
