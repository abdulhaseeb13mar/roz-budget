package app.rozbudget.core.database.dao

import androidx.room3.Dao
import androidx.room3.Query
import androidx.room3.Transaction
import app.rozbudget.core.database.entity.CategoryTotalRow
import app.rozbudget.core.database.entity.DailySummaryEntity
import app.rozbudget.core.database.entity.DailyTotalRow
import app.rozbudget.core.database.entity.DateTotalRow
import kotlinx.coroutines.flow.Flow

@Dao
interface SummaryDao {
    @Query(
        """SELECT local_date, category_id, SUM(total_minor) AS total_minor, SUM(tx_count) AS tx_count
           FROM daily_summary WHERE type = 'EXPENSE' AND local_date BETWEEN :start AND :end
           GROUP BY local_date, category_id ORDER BY local_date""",
    )
    fun observeDaily(start: Long, end: Long): Flow<List<DailyTotalRow>>

    @Query(
        """SELECT local_date, category_id, SUM(total_minor) AS total_minor, SUM(tx_count) AS tx_count
           FROM daily_summary WHERE type = 'EXPENSE' AND local_date BETWEEN :start AND :end
           GROUP BY local_date, category_id ORDER BY local_date""",
    )
    suspend fun daily(start: Long, end: Long): List<DailyTotalRow>

    /** One row per day across all categories: the series for charts over long ranges. */
    @Query(
        """SELECT local_date, SUM(total_minor) AS total_minor, SUM(tx_count) AS tx_count
           FROM daily_summary WHERE type = 'EXPENSE' AND local_date BETWEEN :start AND :end
           GROUP BY local_date ORDER BY local_date""",
    )
    suspend fun dateTotals(start: Long, end: Long): List<DateTotalRow>

    @Query(
        """SELECT category_id, SUM(total_minor) AS total_minor, SUM(tx_count) AS tx_count
           FROM daily_summary WHERE type = 'EXPENSE' AND local_date BETWEEN :start AND :end
           GROUP BY category_id ORDER BY total_minor DESC, category_id""",
    )
    fun observeByCategory(start: Long, end: Long): Flow<List<CategoryTotalRow>>

    @Query("SELECT * FROM daily_summary ORDER BY local_date, category_id, type, currency")
    suspend fun all(): List<DailySummaryEntity>

    @Query("DELETE FROM daily_summary")
    suspend fun clear()

    @Query(
        """INSERT INTO daily_summary (local_date, category_id, type, currency, total_minor, tx_count)
           SELECT local_date, category_id, type, currency, SUM(amount_minor), COUNT(*)
           FROM transactions WHERE deleted_at IS NULL
           GROUP BY local_date, category_id, type, currency""",
    )
    suspend fun insertFromTransactions()

    @Transaction
    suspend fun rebuild(): Int {
        clear()
        insertFromTransactions()
        return count()
    }

    @Query("SELECT COUNT(*) FROM daily_summary")
    suspend fun count(): Int

    /** Rows that differ between the rollup and a fresh recomputation (0 = healthy). */
    @Query(
        """SELECT
             (SELECT COUNT(*) FROM (
                SELECT local_date, category_id, type, currency, total_minor, tx_count FROM daily_summary
                EXCEPT
                SELECT local_date, category_id, type, currency, SUM(amount_minor), COUNT(*)
                FROM transactions WHERE deleted_at IS NULL GROUP BY local_date, category_id, type, currency))
           + (SELECT COUNT(*) FROM (
                SELECT local_date, category_id, type, currency, SUM(amount_minor), COUNT(*)
                FROM transactions WHERE deleted_at IS NULL GROUP BY local_date, category_id, type, currency
                EXCEPT
                SELECT local_date, category_id, type, currency, total_minor, tx_count FROM daily_summary))""",
    )
    suspend fun mismatchCount(): Int
}
