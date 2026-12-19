package app.rozbudget.core.database

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.cash.turbine.test
import app.rozbudget.core.database.DbFixtures.category
import app.rozbudget.core.database.DbFixtures.day
import app.rozbudget.core.database.DbFixtures.tx
import app.rozbudget.core.database.entity.DailySummaryEntity
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RollupTriggerTest {
    private lateinit var db: RozBudgetDatabase
    private val txDao get() = db.transactionDao()
    private val summary get() = db.summaryDao()

    @Before fun setUp() = runTest {
        db = DatabaseFactory.inMemory(ApplicationProvider.getApplicationContext())
        db.categoryDao().insertAll(listOf(category("food"), category("fuel"), category("salary")))
    }

    @After fun tearDown() = db.close()

    private suspend fun rollup() = summary.all()
    private fun row(date: String, cat: String, rupees: Long, count: Int, type: String = "EXPENSE") =
        DailySummaryEntity(day(date), cat, type, "PKR", rupees * 100, count)

    @Test fun insertAddsToRollup() = runTest {
        txDao.insert(tx("a", "food", 450))
        txDao.insert(tx("b", "food", 120))
        txDao.insert(tx("c", "fuel", 3000))
        assertThat(rollup()).containsExactly(row("2026-12-17", "food", 570, 2), row("2026-12-17", "fuel", 3000, 1))
        assertThat(summary.mismatchCount()).isEqualTo(0)
    }

    @Test fun insertingTombstoneDoesNotCount() = runTest {
        txDao.insert(tx("a", "food", 450, deletedAt = 1))
        assertThat(rollup()).isEmpty()
    }

    @Test fun softDeleteAndRestore() = runTest {
        txDao.insert(tx("a", "food", 450))
        txDao.insert(tx("b", "food", 120))
        assertThat(txDao.softDelete("a", 5)).isEqualTo(1)
        assertThat(rollup()).containsExactly(row("2026-12-17", "food", 120, 1))
        assertThat(txDao.softDelete("a", 6)).isEqualTo(0) // already deleted: no double subtraction
        assertThat(rollup()).containsExactly(row("2026-12-17", "food", 120, 1))
        txDao.softDelete("b", 7)
        assertThat(rollup()).isEmpty() // empty rows are removed
        txDao.restore("a", 8)
        assertThat(rollup()).containsExactly(row("2026-12-17", "food", 450, 1))
        assertThat(summary.mismatchCount()).isEqualTo(0)
    }

    @Test fun editMovesAmountBetweenBuckets() = runTest {
        txDao.insert(tx("a", "food", 450))
        txDao.update(tx("a", "fuel", 500, date = "2026-12-16"))
        assertThat(rollup()).containsExactly(row("2026-12-16", "fuel", 500, 1))
        txDao.update(tx("a", "fuel", 650, date = "2026-12-16"))
        assertThat(rollup()).containsExactly(row("2026-12-16", "fuel", 650, 1))
        assertThat(summary.mismatchCount()).isEqualTo(0)
    }

    @Test fun noteOnlyEditLeavesRollupUntouched() = runTest {
        txDao.insert(tx("a", "food", 450))
        txDao.update(tx("a", "food", 450, note = "biryani"))
        assertThat(rollup()).containsExactly(row("2026-12-17", "food", 450, 1))
    }

    @Test fun editingATombstoneDoesNothing() = runTest {
        txDao.insert(tx("a", "food", 450, deletedAt = 1))
        txDao.update(tx("a", "fuel", 999, deletedAt = 1))
        assertThat(rollup()).isEmpty()
    }

    @Test fun hardDeleteSubtracts() = runTest {
        txDao.insert(tx("a", "food", 450))
        db.hardDelete("a")
        assertThat(rollup()).isEmpty()
    }

    @Test fun incomeIsKeptSeparateAndExcludedFromExpenseQueries() = runTest {
        txDao.insert(tx("a", "food", 450))
        txDao.insert(tx("i", "salary", 100_000, type = "INCOME"))
        assertThat(rollup()).hasSize(2)
        assertThat(summary.daily(day("2026-12-01"), day("2026-12-31")).map { it.categoryId }).containsExactly("food")
        assertThat(txDao.countActiveExpenses()).isEqualTo(1)
        assertThat(txDao.countAll()).isEqualTo(2)
    }

    @Test fun rebuildMatchesTriggers() = runTest {
        txDao.insert(tx("a", "food", 450))
        txDao.insert(tx("b", "fuel", 3000, date = "2026-11-02"))
        txDao.softDelete("a", 2)
        txDao.insert(tx("c", "food", 50))
        val before = rollup()
        summary.clear()
        assertThat(summary.mismatchCount()).isGreaterThan(0)
        summary.rebuild()
        assertThat(rollup()).isEqualTo(before)
        assertThat(summary.mismatchCount()).isEqualTo(0)
    }

    @Test fun foreignKeysAreEnforced() = runTest {
        val error = runCatching { txDao.insert(tx("x", "no-such-category", 10)) }.exceptionOrNull()
        assertThat(error).isNotNull()
        assertThat(error!!.message.orEmpty().lowercase()).contains("foreign key")
    }

    @Test fun flowsReEmitWhenTriggersChangeTheRollup() = runTest {
        summary.observeByCategory(day("2026-12-01"), day("2026-12-31")).test {
            assertThat(awaitItem()).isEmpty()
            txDao.insert(tx("a", "food", 450))
            assertThat(awaitItem().single().totalMinor).isEqualTo(45_000)
            txDao.softDelete("a", 3)
            assertThat(awaitItem()).isEmpty()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test fun calendarViews() = runTest {
        txDao.insert(tx("a", "food", 450, date = "2026-12-17"))
        txDao.insert(tx("b", "food", 50, date = "2026-11-30"))
        txDao.insert(tx("c", "fuel", 3000, date = "2026-10-01"))
        txDao.insert(tx("i", "salary", 999, type = "INCOME"))
        val monthly = db.query("SELECT month, category_id, total_minor FROM v_monthly_expense ORDER BY month, category_id")
        assertThat(monthly).containsExactly(
            listOf("2026-10", "fuel", "300000"),
            listOf("2026-11", "food", "5000"),
            listOf("2026-12", "food", "45000"),
        ).inOrder()
        val quarterly = db.query("SELECT quarter, SUM(total_minor) FROM v_quarterly_expense GROUP BY quarter")
        assertThat(quarterly).containsExactly(listOf("2026-Q4", "350000"))
        val weekday = db.query("SELECT weekday FROM v_weekday_expense WHERE category_id = 'fuel'")
        assertThat(weekday).containsExactly(listOf("4")) // 2026-10-01 is a Thursday (0 = Sunday)
        val expense = db.query("SELECT day, category_name FROM v_expense ORDER BY day")
        assertThat(expense.first()).isEqualTo(listOf("2026-10-01", "fuel"))
        assertThat(expense).hasSize(3)
    }
}

@RunWith(AndroidJUnit4::class)
class SchemaExtrasTest {
    @Test fun extrasAreInstalledAndSelfHeal() = runTest {
        val db = DatabaseFactory.inMemory(ApplicationProvider.getApplicationContext())
        try {
            db.categoryDao().insert(category("food")) // opens the database
            val names = db.query("SELECT name FROM sqlite_master WHERE type IN ('trigger','view')").map { it[0] }
            assertThat(names).containsAtLeastElementsIn(SchemaExtras.triggerNames + SchemaExtras.viewNames)
            // Simulate a damaged database: drop a trigger, write a row, then repair.
            db.exec("DROP TRIGGER trg_tx_insert")
            db.transactionDao().insert(tx("a", "food", 450))
            assertThat(db.summaryDao().mismatchCount()).isEqualTo(1)
            db.repairExtras()
            assertThat(db.summaryDao().mismatchCount()).isEqualTo(0)
            db.transactionDao().insert(tx("b", "food", 50))
            assertThat(db.summaryDao().all().single().totalMinor).isEqualTo(50_000)
            assertThat(db.query("SELECT version FROM schema_extras_meta")).containsExactly(listOf("${SchemaExtras.VERSION}"))
        } finally {
            db.close()
        }
    }
}
