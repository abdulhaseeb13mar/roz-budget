package app.rozbudget.core.model

/** Stable identifier of a category (UUID text). */
@JvmInline
value class CategoryId(val value: String) {
    override fun toString(): String = value
}

/** Stable identifier of a transaction (UUID text). */
@JvmInline
value class TransactionId(val value: String) {
    override fun toString(): String = value
}
