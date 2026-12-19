package app.rozbudget.core.database.dao

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.Query
import androidx.room3.Update
import app.rozbudget.core.database.entity.DateBoundsRow
import app.rozbudget.core.database.entity.TransactionEntity
import app.rozbudget.core.database.entity.UsageRow
import kotlinx.coroutines.flow.Flow

/**
 * Writes are explicit inserts and updates; never REPLACE or @Upsert. A REPLACE is a delete plus an
 * insert, which would silently reset created_at and fight the soft-delete model.
 */
@Dao
interface TransactionDao {
    @Insert
    suspend fun insert(tx: TransactionEntity)

    @Insert
    suspend fun insertAll(txs: List<TransactionEntity>)

    @Update
    suspend fun update(tx: TransactionEntity)

    @Update
    suspend fun updateAll(txs: List<TransactionEntity>)

    @Query("SELECT * FROM transactions WHERE id = :id")
    suspend fun get(id: String): TransactionEntity?

    @Query("SELECT * FROM transactions WHERE id = :id")
    fun observe(id: String): Flow<TransactionEntity?>

    @Query("SELECT * FROM transactions WHERE id IN (:ids)")
    suspend fun getByIds(ids: List<String>): List<TransactionEntity>

    @Query(
        """SELECT * FROM transactions
           WHERE type = 'EXPENSE' AND deleted_at IS NULL AND local_date >= :sinceEpochDay
           ORDER BY occurred_at DESC""",
    )
    fun observeExpensesSince(sinceEpochDay: Long): Flow<List<TransactionEntity>>

    @Query(
        """SELECT * FROM transactions
           WHERE type = 'EXPENSE' AND deleted_at IS NULL AND local_date >= :sinceEpochDay
           ORDER BY occurred_at DESC""",
    )
    suspend fun expensesSince(sinceEpochDay: Long): List<TransactionEntity>

    @Query(
        """SELECT * FROM transactions
           WHERE type = 'EXPENSE' AND deleted_at IS NULL AND local_date BETWEEN :startEpochDay AND :endEpochDay
           ORDER BY occurred_at DESC""",
    )
    fun observeExpensesBetween(startEpochDay: Long, endEpochDay: Long): Flow<List<TransactionEntity>>

    @Query(
        """SELECT * FROM transactions WHERE type = 'EXPENSE' AND deleted_at IS NULL
           ORDER BY occurred_at DESC LIMIT :limit""",
    )
    fun observeRecentExpenses(limit: Int): Flow<List<TransactionEntity>>

    @Query(
        """SELECT category_id, occurred_at, utc_offset_min, amount_minor FROM transactions
           WHERE type = 'EXPENSE' AND deleted_at IS NULL AND local_date >= :sinceEpochDay""",
    )
    suspend fun usageSince(sinceEpochDay: Long): List<UsageRow>

    @Query(
        """SELECT MIN(local_date) AS first_date, MAX(local_date) AS last_date FROM transactions
           WHERE type = 'EXPENSE' AND deleted_at IS NULL""",
    )
    suspend fun expenseDateBounds(): DateBoundsRow

    @Query("SELECT * FROM transactions WHERE type = 'EXPENSE' AND deleted_at IS NOT NULL ORDER BY deleted_at DESC, occurred_at DESC")
    fun observeDeletedExpenses(): Flow<List<TransactionEntity>>

    @Query("SELECT COUNT(*) FROM transactions")
    suspend fun countAll(): Int

    /** Removes every row, deletes included (Replace restore only; summaries follow via trigger). */
    @Query("DELETE FROM transactions")
    suspend fun deleteAll()

    @Query("SELECT COUNT(*) FROM transactions WHERE type = 'EXPENSE' AND deleted_at IS NULL")
    suspend fun countActiveExpenses(): Int

    @Query("SELECT COUNT(*) FROM transactions WHERE type = 'EXPENSE' AND deleted_at IS NULL")
    fun observeActiveExpenseCount(): Flow<Int>

    /** Everything, tombstones and income included (backup). */
    @Query("SELECT * FROM transactions ORDER BY id")
    suspend fun getAllIncludingDeleted(): List<TransactionEntity>

    @Query("UPDATE transactions SET deleted_at = :now, updated_at = :now WHERE id = :id AND deleted_at IS NULL")
    suspend fun softDelete(id: String, now: Long): Int

    @Query("UPDATE transactions SET deleted_at = NULL, updated_at = :now WHERE id = :id AND deleted_at IS NOT NULL")
    suspend fun restore(id: String, now: Long): Int

    @Query("UPDATE transactions SET deleted_at = :now, updated_at = :now WHERE id IN (:ids) AND deleted_at IS NULL")
    suspend fun softDeleteAll(ids: List<String>, now: Long): Int

    @Query("UPDATE transactions SET deleted_at = NULL, updated_at = :now WHERE id IN (:ids) AND deleted_at IS NOT NULL")
    suspend fun restoreAll(ids: List<String>, now: Long): Int

    @Query("SELECT COUNT(*) FROM transactions WHERE category_id = :categoryId AND deleted_at IS NULL")
    suspend fun countActiveInCategory(categoryId: String): Int

    @Query("SELECT id FROM transactions WHERE id IN (:ids)")
    suspend fun existingIds(ids: List<String>): List<String>

    /** Every record of a category, deleted ones and income included (category merges). */
    @Query("SELECT id FROM transactions WHERE category_id = :categoryId ORDER BY id")
    suspend fun idsInCategory(categoryId: String): List<String>

    @Query("UPDATE transactions SET category_id = :to, updated_at = :now WHERE category_id = :from")
    suspend fun moveAllToCategory(from: String, to: String, now: Long): Int

    /** Moves the given records from [from] to [to]; records no longer in [from] are left alone. */
    @Query("UPDATE transactions SET category_id = :to, updated_at = :now WHERE id IN (:ids) AND category_id = :from")
    suspend fun moveToCategory(ids: List<String>, from: String, to: String, now: Long): Int
}
