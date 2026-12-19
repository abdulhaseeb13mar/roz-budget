package app.rozbudget.core.data.repository

import androidx.room3.withWriteTransaction
import androidx.tracing.trace
import app.rozbudget.core.database.RozBudgetDatabase
import app.rozbudget.core.database.entity.TransactionEntity
import app.rozbudget.core.domain.id.Uuids
import app.rozbudget.core.domain.ledger.ChangeReason
import app.rozbudget.core.domain.ledger.ExpenseDraft
import app.rozbudget.core.domain.ledger.ExpenseRules
import app.rozbudget.core.domain.ledger.LedgerChangeListener
import app.rozbudget.core.domain.ledger.LedgerError
import app.rozbudget.core.domain.ledger.LedgerWriter
import app.rozbudget.core.domain.repository.MovedTransaction
import app.rozbudget.core.domain.repository.SettingsRepository
import app.rozbudget.core.domain.time.AppClock
import app.rozbudget.core.domain.time.LocalDates
import app.rozbudget.core.model.CategoryId
import app.rozbudget.core.model.TransactionId
import app.rozbudget.core.model.TransactionType
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RoomLedgerWriter @Inject constructor(
    private val db: RozBudgetDatabase,
    private val settings: SettingsRepository,
    private val clock: AppClock,
    private val listeners: Set<@JvmSuppressWildcards LedgerChangeListener>,
) : LedgerWriter {

    private val transactions get() = db.transactionDao()
    private val categories get() = db.categoryDao()

    override suspend fun addExpense(draft: ExpenseDraft): TransactionId = trace("LedgerWriter.add") {
        validate(draft, currentCategory = null)
        val now = clock.instant()
        val stamp = LocalDates.resolve(draft.localDateTime, draft.zone)
        val id = Uuids.v7(now)
        transactions.insert(
            TransactionEntity(
                id = id,
                type = TransactionType.EXPENSE.name,
                amountMinor = draft.amountMinor,
                currency = settings.settings.first().moneyFormat.currencyCode,
                categoryId = draft.categoryId.value,
                occurredAt = stamp.instant.toEpochMilli(),
                utcOffsetMin = stamp.utcOffsetMinutes,
                localDate = stamp.localDate.toEpochDay(),
                note = ExpenseRules.normaliseNote(draft.note),
                source = draft.source.name,
                importBatchId = null,
                originRef = null,
                createdAt = now.toEpochMilli(),
                updatedAt = now.toEpochMilli(),
                deletedAt = null,
            ),
        )
        notify(ChangeReason.EXPENSE_ADDED)
        TransactionId(id)
    }

    override suspend fun updateExpense(id: TransactionId, draft: ExpenseDraft) = trace("LedgerWriter.update") {
        val existing = transactions.get(id.value)?.takeIf { it.deletedAt == null } ?: throw LedgerError.NotFound(id)
        validate(draft, currentCategory = CategoryId(existing.categoryId))
        val stamp = LocalDates.resolve(draft.localDateTime, draft.zone)
        transactions.update(
            existing.copy(
                amountMinor = draft.amountMinor,
                categoryId = draft.categoryId.value,
                occurredAt = stamp.instant.toEpochMilli(),
                utcOffsetMin = stamp.utcOffsetMinutes,
                localDate = stamp.localDate.toEpochDay(),
                note = ExpenseRules.normaliseNote(draft.note),
                updatedAt = clock.instant().toEpochMilli(),
            ),
        )
        notify(ChangeReason.EXPENSE_UPDATED)
    }

    override suspend fun delete(id: TransactionId) {
        if (transactions.softDelete(id.value, clock.instant().toEpochMilli()) == 0) {
            transactions.get(id.value) ?: throw LedgerError.NotFound(id)
            return // already deleted
        }
        notify(ChangeReason.EXPENSE_DELETED)
    }

    override suspend fun restore(id: TransactionId) {
        val restored = db.withWriteTransaction {
            val now = clock.instant().toEpochMilli()
            if (transactions.restore(id.value, now) == 0) {
                transactions.get(id.value) ?: throw LedgerError.NotFound(id)
                return@withWriteTransaction false // not deleted
            }
            reviveCategoryOf(listOf(id.value), now)
            true
        }
        if (restored) notify(ChangeReason.EXPENSE_RESTORED)
    }

    override suspend fun recategorize(ids: Collection<TransactionId>, categoryId: CategoryId): List<MovedTransaction> = trace("LedgerWriter.recategorize") {
        val moves = db.withWriteTransaction {
            val target = categories.get(categoryId.value)
                ?.takeIf { it.deletedAt == null }
                ?: throw LedgerError.UnknownCategory(categoryId)
            if (target.archivedAt != null || target.mergedIntoId != null) throw LedgerError.CategoryNotPickable(categoryId)
            val now = clock.instant().toEpochMilli()
            ids.map { it.value }.distinct().chunked(CHUNK).flatMap { chunk ->
                val rows = transactions.getByIds(chunk).filter { it.deletedAt == null && it.categoryId != categoryId.value }
                rows.groupBy { it.categoryId }.forEach { (from, group) ->
                    transactions.moveToCategory(group.map { it.id }, from = from, to = categoryId.value, now = now)
                }
                rows.map { MovedTransaction(TransactionId(it.id), CategoryId(it.categoryId), categoryId) }
            }
        }
        if (moves.isNotEmpty()) notify(ChangeReason.EXPENSE_UPDATED)
        moves
    }

    override suspend fun undoRecategorize(moves: List<MovedTransaction>) {
        if (moves.isEmpty()) return
        db.withWriteTransaction {
            val now = clock.instant().toEpochMilli()
            moves.groupBy { it.from to it.to }.forEach { (key, list) ->
                list.chunked(CHUNK).forEach { chunk ->
                    transactions.moveToCategory(chunk.map { it.id.value }, from = key.second.value, to = key.first.value, now = now)
                }
            }
        }
        notify(ChangeReason.EXPENSE_UPDATED)
    }

    override suspend fun deleteAll(ids: Collection<TransactionId>): Int {
        val count = db.withWriteTransaction {
            val now = clock.instant().toEpochMilli()
            ids.map { it.value }.distinct().chunked(CHUNK).sumOf { transactions.softDeleteAll(it, now) }
        }
        if (count > 0) notify(ChangeReason.EXPENSE_DELETED)
        return count
    }

    override suspend fun restoreAll(ids: Collection<TransactionId>): Int {
        val count = db.withWriteTransaction {
            val now = clock.instant().toEpochMilli()
            ids.map { it.value }.distinct().chunked(CHUNK).sumOf { chunk ->
                transactions.restoreAll(chunk, now).also { reviveCategoryOf(chunk, now) }
            }
        }
        if (count > 0) notify(ChangeReason.EXPENSE_RESTORED)
        return count
    }

    /**
     * A restored record may point at a category deleted after the record was (delete only checks
     * live records). Bring such categories, and their groups, back so nothing is orphaned.
     */
    private suspend fun reviveCategoryOf(transactionIds: List<String>, now: Long) {
        val categoryIds = transactions.getByIds(transactionIds).map { it.categoryId }.distinct()
        val found = categories.getByIds(categoryIds)
        val parents = categories.getByIds(found.mapNotNull { it.parentId }.distinct())
        (found + parents).filter { it.deletedAt != null }.distinctBy { it.id }.forEach {
            categories.update(it.copy(deletedAt = null, updatedAt = now))
        }
    }

    /**
     * Amount in range, note within limit, and a category that is selectable. When editing, the
     * expense may keep its current category even if that has since been archived.
     */
    private suspend fun validate(draft: ExpenseDraft, currentCategory: CategoryId?) {
        if (draft.amountMinor !in 1..ExpenseRules.MAX_AMOUNT_MINOR) throw LedgerError.InvalidAmount(draft.amountMinor)
        val note = ExpenseRules.normaliseNote(draft.note)
        if (note != null && note.length > ExpenseRules.MAX_NOTE_LENGTH) throw LedgerError.NoteTooLong(note.length)
        val category = categories.get(draft.categoryId.value)
            ?.takeIf { it.deletedAt == null }
            ?: throw LedgerError.UnknownCategory(draft.categoryId)
        val pickable = category.archivedAt == null && category.mergedIntoId == null
        if (!pickable && draft.categoryId != currentCategory) throw LedgerError.CategoryNotPickable(draft.categoryId)
    }

    private fun notify(reason: ChangeReason) = listeners.forEach { it.onLedgerChanged(reason) }

    private companion object {
        const val CHUNK = 500
    }
}
