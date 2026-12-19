package app.rozbudget.core.database

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import kotlin.random.Random
import kotlin.time.Duration
import kotlin.time.measureTimedValue

/**
 * PLAN §8: summary queries over 5 years of data within 20 ms. Long ranges are served as a per-day
 * series or per-category totals; the per-day-per-category shape is for ranges up to a year. 50,000 synthetic expenses
 * (≈ 12× the owner's real history) across 60 categories and 5 years, inserted through the triggers.
 * Timings are medians of repeated runs on the JVM (Robolectric's native SQLite); devices are
 * checked separately by the benchmarks.
 */
@RunWith(AndroidJUnit4::class)
class SummaryPerformanceTest {
    private val db = DatabaseFactory.inMemory(ApplicationProvider.getApplicationContext())

    @After fun tearDown() = db.close()

    private suspend fun median(runs: Int = 15, block: suspend () -> Unit): Duration {
        repeat(3) { block() } // warm-up
        return List(runs) { measureTimedValue { block() }.duration }.sorted()[runs / 2]
    }

    @Test fun summaryQueriesStayWithinBudgetOn50kRows() = runTest(timeout = kotlin.time.Duration.parse("5m")) {
        // Timings are only meaningful in isolation: scripts/verify.sh runs this alone with -Prozbudget.perf=true.
        assumeTrue("performance run only", System.getProperty("rozbudget.perf") == "true")
        val random = Random(42)
        val groups = (1..10).map { DbFixtures.category("g$it") }
        val children = (1..50).map { DbFixtures.category("c$it", parent = "g${(it - 1) / 5 + 1}") }
        db.categoryDao().insertAll(groups + children)
        val first = LocalDate.of(2022, 1, 1)
        val days = 5 * 365
        (0 until 50_000).chunked(1_000).forEach { chunk ->
            db.transactionDao().insertAll(
                chunk.map { i ->
                    DbFixtures.tx(
                        id = "t%06d".format(i),
                        category = "c${random.nextInt(1, 51)}",
                        rupees = random.nextLong(50, 20_000),
                        date = first.plusDays(random.nextLong(days.toLong())).toString(),
                    )
                },
            )
        }
        val summaries = db.summaryDao()
        assertThat(summaries.mismatchCount()).isEqualTo(0)

        val month = DbFixtures.day("2026-12-01") to DbFixtures.day("2026-12-31")
        val year = DbFixtures.day("2026-01-01") to DbFixtures.day("2026-12-31")
        val all = DbFixtures.day("2022-01-01") to DbFixtures.day("2026-12-31")

        val results = mapOf(
            "month per day per category" to median { summaries.daily(month.first, month.second) },
            "year per day per category" to median { summaries.daily(year.first, year.second) },
            "5y by category" to median { summaries.observeByCategory(all.first, all.second).first() },
            "5y per day (series)" to median { summaries.dateTotals(all.first, all.second) },
        )
        // Informational only: ~39k rows materialised; no screen asks for this shape.
        val wide = median(runs = 5) { summaries.daily(all.first, all.second) }
        println("SummaryPerformance 5y per day per category (not budgeted): ${wide.inWholeMicroseconds / 1000.0} ms")
        results.forEach { (name, d) -> println("SummaryPerformance $name: ${d.inWholeMicroseconds / 1000.0} ms") }
        results.forEach { (name, d) -> assertWithMessage(name).that(d.inWholeMilliseconds).isAtMost(BUDGET_MS) }
    }

    private companion object {
        const val BUDGET_MS = 20L
    }
}
