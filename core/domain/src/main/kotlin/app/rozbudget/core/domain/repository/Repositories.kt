package app.rozbudget.core.domain.repository

import app.rozbudget.core.model.Category
import app.rozbudget.core.model.CategoryId
import app.rozbudget.core.model.CategoryTotal
import app.rozbudget.core.model.DailyCategoryTotal
import app.rozbudget.core.model.DateRange
import app.rozbudget.core.model.Transaction
import app.rozbudget.core.model.TransactionId
import app.rozbudget.core.model.UserSettings
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

interface CategoryRepository {
    /** All non-deleted categories (archived and merged included), sorted. */
    fun observeAll(): Flow<List<Category>>
    suspend fun getAll(): List<Category>
    suspend fun get(id: CategoryId): Category?
}

interface TransactionRepository {
    /** Active (not deleted) expenses with local date >= [since], newest first. */
    fun observeExpensesSince(since: LocalDate): Flow<List<Transaction>>

    /** Active expenses in [range], newest first. */
    fun observeExpenses(range: DateRange): Flow<List<Transaction>>

    suspend fun expensesSince(since: LocalDate): List<Transaction>
    suspend fun get(id: TransactionId): Transaction?
    fun observe(id: TransactionId): Flow<Transaction?>

    /** Count of all rows including hidden income and tombstones (diagnostics). */
    suspend fun countAll(): Int

    /** Deleted expenses, most recently deleted first (Recently deleted). */
    fun observeDeletedExpenses(): Flow<List<Transaction>>

    /** First and last local date of any active expense, or null when empty. */
    suspend fun expenseDateBounds(): DateRange?
}

/**
 * Read side of the summary layer. Backed by the trigger-maintained daily rollup, so every
 * function is fast regardless of history size. Expenses only (decision U3).
 */
interface SummaryRepository {
    /** Daily per-category totals in [range]. */
    fun observeDaily(range: DateRange): Flow<List<DailyCategoryTotal>>
    suspend fun daily(range: DateRange): List<DailyCategoryTotal>

    /** Total per category in [range], largest first. */
    fun observeByCategory(range: DateRange): Flow<List<CategoryTotal>>

    /** Recomputes the rollup from raw rows; returns the number of rollup rows written. */
    suspend fun rebuild(): Int

    /** True when the rollup equals a from-scratch recomputation. */
    suspend fun verify(): Boolean
}

interface SettingsRepository {
    val settings: Flow<UserSettings>
    suspend fun update(transform: (UserSettings) -> UserSettings)
}

/** Past expenses reduced for the suggestion engine. */
interface UsageRepository {
    suspend fun samplesSince(since: LocalDate): List<app.rozbudget.core.domain.suggest.UsageSample>
}
