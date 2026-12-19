package app.rozbudget.core.testing

import app.rozbudget.core.domain.ledger.ExpenseDraft
import app.rozbudget.core.domain.ledger.LedgerWriter
import app.rozbudget.core.domain.repository.CategoryRepository
import app.rozbudget.core.domain.repository.MovedTransaction
import app.rozbudget.core.domain.repository.TransactionRepository
import app.rozbudget.core.domain.repository.UsageRepository
import app.rozbudget.core.domain.suggest.UsageSample
import app.rozbudget.core.model.Category
import app.rozbudget.core.model.CategoryId
import app.rozbudget.core.model.DateRange
import app.rozbudget.core.model.Transaction
import app.rozbudget.core.model.TransactionId
import app.rozbudget.core.model.TransactionType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import java.time.Instant
import java.time.LocalDate

class FakeCategoryRepository(initial: List<Category> = emptyList()) : CategoryRepository {
    val state = MutableStateFlow(initial)
    override fun observeAll(): Flow<List<Category>> = state
    override suspend fun getAll(): List<Category> = state.value
    override suspend fun get(id: CategoryId): Category? = state.value.firstOrNull { it.id == id }
}

class FakeUsageRepository(var samples: List<UsageSample> = emptyList()) : UsageRepository {
    override suspend fun samplesSince(since: LocalDate): List<UsageSample> = samples.filter { !it.at.toLocalDate().isBefore(since) }
}

/** In-memory ledger that records every call; doubles as a TransactionRepository. */
class FakeLedger :
    LedgerWriter,
    TransactionRepository {
    val rows = MutableStateFlow<Map<TransactionId, Transaction>>(emptyMap())
    val drafts = mutableListOf<ExpenseDraft>()
    private var next = 1
    var failNext: Throwable? = null

    override suspend fun addExpense(draft: ExpenseDraft): TransactionId {
        failNext?.let {
            failNext = null
            throw it
        }
        drafts += draft
        val id = TransactionId("tx${next++}")
        rows.update { it + (id to draft.toTransaction(id)) }
        return id
    }

    override suspend fun updateExpense(id: TransactionId, draft: ExpenseDraft) {
        failNext?.let {
            failNext = null
            throw it
        }
        drafts += draft
        rows.update { it + (id to draft.toTransaction(id)) }
    }

    override suspend fun delete(id: TransactionId) {
        rows.update { m -> m[id]?.let { m + (id to it.copy(deletedAt = Instant.EPOCH)) } ?: m }
    }

    override suspend fun restore(id: TransactionId) {
        rows.update { m -> m[id]?.let { m + (id to it.copy(deletedAt = null)) } ?: m }
    }

    override suspend fun recategorize(ids: Collection<TransactionId>, categoryId: CategoryId): List<MovedTransaction> {
        val moves = ids.distinct().mapNotNull { id ->
            rows.value[id]?.takeIf { !it.isDeleted && it.categoryId != categoryId }?.let { MovedTransaction(id, it.categoryId, categoryId) }
        }
        rows.update { m -> m + moves.associate { it.id to m.getValue(it.id).copy(categoryId = categoryId) } }
        return moves
    }

    override suspend fun undoRecategorize(moves: List<MovedTransaction>) {
        rows.update { m ->
            m + moves.mapNotNull { mv -> m[mv.id]?.takeIf { it.categoryId == mv.to }?.let { mv.id to it.copy(categoryId = mv.from) } }
        }
    }

    override suspend fun deleteAll(ids: Collection<TransactionId>): Int {
        val hit = ids.distinct().filter { rows.value[it]?.isDeleted == false }
        rows.update { m -> m + hit.associateWith { m.getValue(it).copy(deletedAt = Instant.EPOCH) } }
        return hit.size
    }

    override suspend fun restoreAll(ids: Collection<TransactionId>): Int {
        val hit = ids.distinct().filter { rows.value[it]?.isDeleted == true }
        rows.update { m -> m + hit.associateWith { m.getValue(it).copy(deletedAt = null) } }
        return hit.size
    }

    fun put(tx: Transaction) = rows.update { it + (tx.id to tx) }

    private fun active() = rows.value.values.filter { !it.isDeleted && it.type == TransactionType.EXPENSE }

    override fun observeExpensesSince(since: LocalDate) = rows.map { _ -> active().filter { !it.localDate.isBefore(since) } }
    override fun observeExpenses(range: DateRange) = rows.map { _ -> active().filter { it.localDate in range } }
    override suspend fun expensesSince(since: LocalDate) = active().filter { !it.localDate.isBefore(since) }
    override suspend fun get(id: TransactionId) = rows.value[id]
    override fun observe(id: TransactionId) = rows.map { it[id] }
    override suspend fun countAll() = rows.value.size
    override fun observeDeletedExpenses() = rows.map { m ->
        m.values.filter { it.isDeleted && it.type == TransactionType.EXPENSE }.sortedByDescending { it.deletedAt }
    }
    override suspend fun expenseDateBounds(): DateRange? = active().takeIf { it.isNotEmpty() }
        ?.let { list -> DateRange(list.minOf { it.localDate }, list.maxOf { it.localDate }) }

    private fun ExpenseDraft.toTransaction(id: TransactionId): Transaction {
        val zoned = localDateTime.atZone(zone)
        return Transaction(
            id = id, type = TransactionType.EXPENSE, amountMinor = amountMinor, currency = "PKR", categoryId = categoryId,
            occurredAt = zoned.toInstant(), utcOffsetMinutes = zoned.offset.totalSeconds / 60, localDate = zoned.toLocalDate(),
            note = note, source = source, createdAt = Instant.EPOCH, updatedAt = Instant.EPOCH,
        )
    }
}
