package app.rozbudget.core.model

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset

enum class TransactionType { EXPENSE, INCOME }

/** Where a row came from. Captured at write time; useful for analytics and the future AI layer. */
enum class TransactionSource { APP, QUICK_ADD, WIDGET, SHORTCUT, IMPORT, BACKUP }

/**
 * A ledger row. Amounts are always positive minor units (hundredths of the currency); [type] carries the direction.
 * The UI is expenses-only (decision U3); income rows exist only as hidden history.
 */
data class Transaction(
    val id: TransactionId,
    val type: TransactionType,
    val amountMinor: Long,
    val currency: String,
    val categoryId: CategoryId,
    val occurredAt: Instant,
    val utcOffsetMinutes: Int,
    val localDate: LocalDate,
    val note: String?,
    val source: TransactionSource,
    val importBatchId: String? = null,
    val originRef: String? = null,
    val createdAt: Instant,
    val updatedAt: Instant,
    val deletedAt: Instant? = null,
) {
    /** Wall-clock time where the expense happened. */
    val localDateTime: LocalDateTime
        get() = occurredAt.atOffset(ZoneOffset.ofTotalSeconds(utcOffsetMinutes * 60)).toLocalDateTime()

    val isDeleted: Boolean get() = deletedAt != null
}
