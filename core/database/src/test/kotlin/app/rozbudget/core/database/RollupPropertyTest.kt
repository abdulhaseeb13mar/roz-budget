package app.rozbudget.core.database

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.rozbudget.core.database.DbFixtures.category
import app.rozbudget.core.database.DbFixtures.tx
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.random.Random

/** Random operation sequences must always leave the rollup equal to a full recomputation. */
@RunWith(AndroidJUnit4::class)
class RollupPropertyTest {
    @Test fun randomOperationsKeepRollupExact() = runTest {
        val db = DatabaseFactory.inMemory(ApplicationProvider.getApplicationContext())
        try {
            val cats = listOf("food", "fuel", "rent", "salary")
            db.categoryDao().insertAll(cats.map { category(it) })
            val dates = (1..12).map { "2026-12-%02d".format(it) }
            val dao = db.transactionDao()
            repeat(SEEDS) { seed ->
                val rnd = Random(seed)
                val ids = mutableListOf<String>()
                repeat(OPS) { step ->
                    val op = if (ids.isEmpty()) 0 else rnd.nextInt(5)
                    when (op) {
                        0 -> {
                            val id = "s$seed-$step"
                            dao.insert(
                                tx(
                                    id,
                                    cats.random(rnd),
                                    rnd.nextLong(1, 5_000),
                                    dates.random(rnd),
                                    type = if (rnd.nextInt(10) == 0) "INCOME" else "EXPENSE",
                                    deletedAt = if (rnd.nextInt(10) == 0) 1L else null,
                                ),
                            )
                            ids += id
                        }

                        1 -> {
                            val current = dao.get(ids.random(rnd))!!
                            dao.update(
                                current.copy(
                                    amountMinor = if (rnd.nextBoolean()) rnd.nextLong(1, 500_000) else current.amountMinor,
                                    categoryId = if (rnd.nextBoolean()) cats.random(rnd) else current.categoryId,
                                    localDate = if (rnd.nextBoolean()) DbFixtures.day(dates.random(rnd)) else current.localDate,
                                    note = if (rnd.nextBoolean()) "n$step" else current.note,
                                ),
                            )
                        }

                        2 -> dao.softDelete(ids.random(rnd), step.toLong())

                        3 -> dao.restore(ids.random(rnd), step.toLong())

                        4 -> {
                            val id = ids.random(rnd)
                            db.hardDelete(id)
                            ids -= id
                        }
                    }
                }
                assertThat(db.summaryDao().mismatchCount()).isEqualTo(0)
                // No zero or negative rows linger.
                assertThat(db.summaryDao().all().none { it.txCount <= 0 }).isTrue()
            }
        } finally {
            db.close()
        }
    }

    private companion object {
        const val SEEDS = 10
        const val OPS = 300
    }
}
