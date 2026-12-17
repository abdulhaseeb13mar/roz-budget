package app.spendly.core.data.repository

import androidx.tracing.trace
import app.spendly.core.database.dao.CategoryDao
import app.spendly.core.database.dao.TransactionDao
import app.spendly.core.database.entity.TransactionEntity
import app.spendly.core.domain.id.Uuids
import app.spendly.core.domain.ledger.ChangeReason
import app.spendly.core.domain.ledger.ExpenseDraft
import app.spendly.core.domain.ledger.ExpenseRules
import app.spendly.core.domain.ledger.LedgerChangeListener
import app.spendly.core.domain.ledger.LedgerError
import app.spendly.core.domain.ledger.LedgerWriter
import app.spendly.core.domain.repository.SettingsRepository
import app.spendly.core.domain.time.AppClock
import app.spendly.core.domain.time.LocalDates
import app.spendly.core.model.CategoryId
import app.spendly.core.model.TransactionId
import app.spendly.core.model.TransactionType
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RoomLedgerWriter @Inject constructor(
    private val transactions: TransactionDao,
    private val categories: CategoryDao,
    private val settings: SettingsRepository,
    private val clock: AppClock,
    private val listeners: Set<@JvmSuppressWildcards LedgerChangeListener>,
) : LedgerWriter {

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
        if (transactions.restore(id.value, clock.instant().toEpochMilli()) == 0) {
            transactions.get(id.value) ?: throw LedgerError.NotFound(id)
            return // not deleted
        }
        notify(ChangeReason.EXPENSE_RESTORED)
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
}
