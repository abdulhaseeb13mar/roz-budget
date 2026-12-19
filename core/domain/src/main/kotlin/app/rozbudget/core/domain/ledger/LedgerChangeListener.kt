package app.rozbudget.core.domain.ledger

/**
 * Notified after any committed change to transactions or categories (add, edit, delete, import,
 * merge). Implementations must return quickly; heavy work (widget refresh, backup scheduling) is
 * enqueued, not done inline.
 */
fun interface LedgerChangeListener {
    fun onLedgerChanged(reason: ChangeReason)
}

enum class ChangeReason { EXPENSE_ADDED, EXPENSE_UPDATED, EXPENSE_DELETED, EXPENSE_RESTORED, CATEGORIES_CHANGED, BULK_IMPORT }
