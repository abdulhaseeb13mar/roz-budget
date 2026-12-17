package app.spendly.core.data.importer

import androidx.room3.withWriteTransaction
import androidx.tracing.trace
import app.spendly.core.database.SpendlyDatabase
import app.spendly.core.database.entity.CategoryEntity
import app.spendly.core.database.entity.ImportBatchEntity
import app.spendly.core.database.entity.TransactionEntity
import app.spendly.core.domain.id.Uuids
import app.spendly.core.domain.ledger.ChangeReason
import app.spendly.core.domain.ledger.LedgerChangeListener
import app.spendly.core.domain.time.AppClock
import app.spendly.core.domain.wallet.WalletImportPlan
import app.spendly.core.domain.wallet.WalletImportPlanner
import app.spendly.core.model.CategoryOrigin
import app.spendly.core.model.TransactionSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

data class ImportResult(val batchId: String, val inserted: Int, val alreadyPresent: Int, val categoriesCreated: Int, val issues: Int)

/**
 * Applies a [WalletImportPlan] in one write transaction: all or nothing. Re-importing the same
 * (or a newer, longer) export only adds rows that are not already present, including rows the
 * user has since deleted in Spendly (those stay deleted).
 */
@Singleton
class WalletImporter @Inject constructor(
    private val db: SpendlyDatabase,
    private val clock: AppClock,
    private val listeners: Set<@JvmSuppressWildcards LedgerChangeListener>,
) {
    suspend fun preview(bytes: ByteArray, zone: ZoneId, currency: String): WalletImportPlan = withContext(Dispatchers.Default) {
        trace("WalletImporter.preview") { WalletImportPlanner.plan(bytes.toString(Charsets.UTF_8), zone, currency) }
    }

    suspend fun apply(plan: WalletImportPlan, fileName: String?, fileBytes: ByteArray?): ImportResult {
        val categoryDao = db.categoryDao()
        val txDao = db.transactionDao()
        val batchDao = db.importBatchDao()
        val now = clock.instant().toEpochMilli()
        val batchId = Uuids.v7(clock.instant())

        val result = db.withWriteTransaction {
            batchDao.insert(
                ImportBatchEntity(
                    id = batchId, source = SOURCE_WALLET, fileName = fileName, fileSha256 = fileBytes?.let(::sha256),
                    startedAt = now, finishedAt = null, rowsRead = plan.rowsRead, inserted = 0, updated = 0,
                    skipped = 0, failed = plan.issues.size, status = STATUS_RUNNING, reportJson = null,
                ),
            )

            // Categories: create the missing ones (groups first), then resolve merges.
            val all = categoryDao.getAllIncludingDeleted().associateBy { it.id }.toMutableMap()
            val created = ArrayList<String>()
            for (c in plan.categories) {
                if (c.id in all) continue
                val entity = CategoryEntity(
                    id = c.id, parentId = c.parentId, name = c.name, iconKey = c.iconKey, colorKey = c.colorKey,
                    sortOrder = c.sortOrder, archivedAt = null, mergedIntoId = null, origin = CategoryOrigin.WALLET_IMPORT.name,
                    originRef = c.originRef, createdAt = now, updatedAt = now, deletedAt = null,
                )
                categoryDao.insert(entity)
                all[c.id] = entity
                created += c.id
            }
            fun resolve(id: String): String {
                var current = id
                val seen = HashSet<String>()
                while (seen.add(current)) current = all[current]?.mergedIntoId ?: return current
                return current
            }

            // Transactions: skip ids already present (in any state).
            val existing = plan.transactions.map { it.id }.chunked(CHUNK).flatMap { txDao.existingIds(it) }.toHashSet()
            val fresh = plan.transactions.filter { it.id !in existing }
            fresh.chunked(CHUNK).forEach { chunk ->
                txDao.insertAll(
                    chunk.map { t ->
                        TransactionEntity(
                            id = t.id, type = t.type.name, amountMinor = t.amountMinor, currency = t.currency,
                            categoryId = resolve(t.categoryId), occurredAt = t.occurredAt.toEpochMilli(),
                            utcOffsetMin = t.utcOffsetMinutes, localDate = t.localDate.toEpochDay(), note = t.note,
                            source = TransactionSource.WALLET_IMPORT.name, importBatchId = batchId, originRef = t.originRef,
                            createdAt = now, updatedAt = now, deletedAt = null,
                        )
                    },
                )
            }

            val report = JSONObject()
                .put("createdCategoryIds", JSONArray(created))
                .put("issues", JSONArray(plan.issues.map { JSONObject().put("line", it.line).put("reason", it.reason) }))
                .put("zone", plan.zone.id)
            batchDao.update(
                batchDao.get(batchId)!!.copy(
                    finishedAt = clock.instant().toEpochMilli(),
                    inserted = fresh.size,
                    skipped = existing.size,
                    status = STATUS_DONE,
                    reportJson = report.toString(),
                ),
            )
            ImportResult(batchId, fresh.size, existing.size, created.size, plan.issues.size)
        }
        listeners.forEach { it.onLedgerChanged(ChangeReason.BULK_IMPORT) }
        return result
    }

    /** Removes everything one import added: its transactions and any categories it created that are now unused. */
    suspend fun undo(batchId: String): Int {
        val removed = db.withWriteTransaction {
            val batch = db.importBatchDao().get(batchId) ?: return@withWriteTransaction 0
            val deleted = db.transactionDao().deleteBatch(batchId)
            val created = batch.reportJson?.let { json ->
                val arr = JSONObject(json).optJSONArray("createdCategoryIds") ?: JSONArray()
                (0 until arr.length()).map { arr.getString(it) }
            }.orEmpty()
            removeUnusedCategories(created.toSet())
            db.importBatchDao().update(batch.copy(status = STATUS_UNDONE, finishedAt = clock.instant().toEpochMilli()))
            deleted
        }
        listeners.forEach { it.onLedgerChanged(ChangeReason.BULK_IMPORT) }
        return removed
    }

    /**
     * Deletes categories from [candidates] that no transaction uses, no category points at
     * (as parent or merge target). Children go first so their now-empty groups can follow.
     */
    private suspend fun removeUnusedCategories(candidates: Set<String>) {
        if (candidates.isEmpty()) return
        val catDao = db.categoryDao()
        val inUse = db.transactionDao().referencedCategoryIds().toHashSet()
        repeat(2) {
            val all = catDao.getAllIncludingDeleted()
            val referenced = all.flatMap { listOfNotNull(it.parentId, it.mergedIntoId) }.toHashSet()
            val removable = all.filter { it.id in candidates && it.id !in inUse && it.id !in referenced }.map { it.id }
            if (removable.isNotEmpty()) catDao.deleteByIds(removable)
        }
    }

    companion object {
        const val SOURCE_WALLET = "WALLET_CSV"
        const val STATUS_RUNNING = "RUNNING"
        const val STATUS_DONE = "DONE"
        const val STATUS_UNDONE = "UNDONE"
        private const val CHUNK = 500 // below SQLite's 999 bound-variable limit on API 26

        fun sha256(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
    }
}
