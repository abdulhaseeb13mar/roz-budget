package app.spendly.core.domain.ledger

import app.spendly.core.model.CategoryId
import app.spendly.core.model.TransactionId
import app.spendly.core.model.TransactionSource
import java.time.LocalDateTime
import java.time.ZoneId

/** What the user entered on the Add/Edit screen. */
data class ExpenseDraft(
    val amountMinor: Long,
    val categoryId: CategoryId,
    /** Wall-clock time where the expense happened, interpreted in [zone]. */
    val localDateTime: LocalDateTime,
    val zone: ZoneId,
    val note: String?,
    val source: TransactionSource,
)

sealed class LedgerError(message: String) : IllegalArgumentException(message) {
    class InvalidAmount(amount: Long) : LedgerError("Amount must be positive, was $amount")
    class UnknownCategory(id: CategoryId) : LedgerError("Unknown category $id")
    class CategoryNotPickable(id: CategoryId) : LedgerError("Category $id is archived, merged or deleted")
    class NotFound(id: TransactionId) : LedgerError("Transaction $id not found")
    class NoteTooLong(length: Int) : LedgerError("Note is $length characters; max ${ExpenseRules.MAX_NOTE_LENGTH}")
}

object ExpenseRules {
    const val MAX_NOTE_LENGTH = 500
    const val MAX_AMOUNT_MINOR = 99_999_999_999L

    /** Trims and normalises a note; blank becomes null. */
    fun normaliseNote(note: String?): String? = note?.trim()?.replace(Regex("\\s+"), " ")?.ifEmpty { null }
}

/**
 * The single write path for the ledger. Implementations validate, stamp ids and timestamps,
 * and notify observers (widget, backup). No other code may write transactions.
 */
interface LedgerWriter {
    suspend fun addExpense(draft: ExpenseDraft): TransactionId
    suspend fun updateExpense(id: TransactionId, draft: ExpenseDraft)

    /** Soft delete (tombstone). */
    suspend fun delete(id: TransactionId)

    /** Undo a soft delete. */
    suspend fun restore(id: TransactionId)
}
