package app.spendly.core.data.importer

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.spendly.core.data.repository.RoomCategoryWriter
import app.spendly.core.data.repository.RoomLedgerWriter
import app.spendly.core.database.DatabaseFactory
import app.spendly.core.database.SpendlyDatabase
import app.spendly.core.domain.ledger.ChangeReason
import app.spendly.core.domain.repository.NewCategory
import app.spendly.core.domain.time.FixedClock
import app.spendly.core.domain.wallet.WalletImportPlanner
import app.spendly.core.model.CategoryId
import app.spendly.core.model.TransactionId
import app.spendly.core.testing.FakeSettingsRepository
import app.spendly.core.testing.RecordingLedgerListener
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDateTime
import java.time.ZoneId

@RunWith(AndroidJUnit4::class)
class WalletImporterTest {
    private val karachi = ZoneId.of("Asia/Karachi")
    private val clock = FixedClock.at(LocalDateTime.of(2026, 12, 18, 9, 0), karachi)
    private val listener = RecordingLedgerListener()
    private lateinit var db: SpendlyDatabase
    private lateinit var importer: WalletImporter

    private val header = "category;currency;amount;type;date;envelope_id;transfer;note;payee"
    private fun row(cat: String, amount: String, date: String, env: String, type: String = "Expenses") = "$cat;PKR;$amount;$type;$date;$env;false;;"

    private val v1 = listOf(
        header,
        row("Fuel", "-500.00", "2026-12-01 10:00:00", "5000"),
        row("Parking", "-30.00", "2026-12-01 10:05:00", "5001"),
        row("Vehicle", "-2000.00", "2026-12-02 11:00:00", "5004"),
        row("Restaurants", "-1500.00", "2026-12-03 21:00:00", "1000"),
        row("Income", "50000.00", "2026-12-01 09:00:00", "10011", type = "Income"),
    )
    private fun plan(lines: List<String>) = WalletImportPlanner.plan(lines.joinToString("\n"), karachi)

    @Before fun setUp() {
        db = DatabaseFactory.inMemory(ApplicationProvider.getApplicationContext())
        importer = WalletImporter(db, clock, setOf(listener))
    }

    @After fun tearDown() = db.close()

    @Test fun importsEverythingAtomicallyAndKeepsRollupExact() = runTest {
        val result = importer.apply(plan(v1), "wallet.csv", v1.joinToString("\n").toByteArray())
        assertThat(result.inserted).isEqualTo(5)
        assertThat(result.alreadyPresent).isEqualTo(0)
        assertThat(result.categoriesCreated).isEqualTo(6) // 3 groups + Fuel, Parking, Restaurants
        assertThat(db.transactionDao().countActiveExpenses()).isEqualTo(4)
        assertThat(db.summaryDao().mismatchCount()).isEqualTo(0)
        val batch = db.importBatchDao().get(result.batchId)!!
        assertThat(batch.status).isEqualTo("DONE")
        assertThat(batch.fileSha256).hasLength(64)
        assertThat(listener.events).containsExactly(ChangeReason.BULK_IMPORT)
    }

    @Test fun reimportingANewerExportAddsOnlyNewRows() = runTest {
        importer.apply(plan(v1), null, null)
        val v2 = v1 + row("Fuel", "-600.00", "2026-12-10 10:00:00", "5000")
        val result = importer.apply(plan(v2), null, null)
        assertThat(result.inserted).isEqualTo(1)
        assertThat(result.alreadyPresent).isEqualTo(5)
        assertThat(result.categoriesCreated).isEqualTo(0)
        assertThat(db.transactionDao().countAll()).isEqualTo(6)
    }

    @Test fun rowsDeletedInSpendlyStayDeletedOnReimport() = runTest {
        importer.apply(plan(v1), null, null)
        val fuelTx = plan(v1).transactions.first()
        val writer = RoomLedgerWriter(db.transactionDao(), db.categoryDao(), FakeSettingsRepository(), clock, emptySet())
        writer.delete(TransactionId(fuelTx.id))
        importer.apply(plan(v1), null, null)
        assertThat(db.transactionDao().get(fuelTx.id)!!.deletedAt).isNotNull()
    }

    @Test fun mergedCategoriesAreFollowed() = runTest {
        importer.apply(plan(v1), null, null)
        val p = plan(v1)
        val parking = p.categories.first { it.name == "Parking" }
        val fuel = p.categories.first { it.name == "Fuel" }
        val dao = db.categoryDao()
        dao.update(dao.get(parking.id)!!.copy(mergedIntoId = fuel.id))
        val result = importer.apply(plan(v1 + row("Parking", "-40.00", "2026-12-11 10:00:00", "5001")), null, null)
        assertThat(result.inserted).isEqualTo(1)
        val newest = db.transactionDao().getAllIncludingDeleted().maxBy { it.occurredAt }
        assertThat(newest.categoryId).isEqualTo(fuel.id)
    }

    @Test fun undoRemovesTransactionsAndUnusedCategoriesOnly() = runTest {
        val first = importer.apply(plan(v1), null, null)
        // The user adds their own category under an imported group and logs an expense in it.
        val vehicleGroup = plan(v1).categories.first { it.name == "Vehicle" }
        val categories = RoomCategoryWriter(db.categoryDao(), clock, emptySet())
        val tolls = categories.create(NewCategory("Tolls", CategoryId(vehicleGroup.id), "toll", "cat_violet"))
        val writer = RoomLedgerWriter(db.transactionDao(), db.categoryDao(), FakeSettingsRepository(), clock, emptySet())
        writer.addExpense(
            app.spendly.core.domain.ledger.ExpenseDraft(
                10_000,
                tolls,
                LocalDateTime.of(2026, 12, 12, 9, 0),
                karachi,
                null,
                app.spendly.core.model.TransactionSource.APP,
            ),
        )
        assertThat(importer.undo(first.batchId)).isEqualTo(5)
        assertThat(db.transactionDao().countAll()).isEqualTo(1)
        val remaining = db.categoryDao().getAllIncludingDeleted().map { it.name }
        assertThat(remaining).containsExactly("Vehicle", "Tolls") // group kept: the user's category lives in it
        assertThat(db.summaryDao().mismatchCount()).isEqualTo(0)
        assertThat(db.importBatchDao().get(first.batchId)!!.status).isEqualTo("UNDONE")
    }

    @Test fun aFailedImportLeavesNothingBehind() = runTest {
        val good = plan(v1)
        // Corrupt one transaction so its category does not exist: the FK fails mid-way.
        val bad = good.copy(transactions = good.transactions + good.transactions.first().copy(id = "x", categoryId = "missing"))
        assertThat(runCatching { importer.apply(bad, null, null) }.isFailure).isTrue()
        assertThat(db.transactionDao().countAll()).isEqualTo(0)
        assertThat(db.categoryDao().getAllIncludingDeleted()).isEmpty()
        assertThat(db.importBatchDao().all()).isEmpty()
        assertThat(listener.events).isEmpty()
    }
}

@RunWith(AndroidJUnit4::class)
class CategorySeederTest {
    @Test fun seedsOnceAndMatchesWalletIds() = runTest {
        val db = DatabaseFactory.inMemory(ApplicationProvider.getApplicationContext())
        try {
            val clock = FixedClock.at(LocalDateTime.of(2026, 12, 18, 9, 0), ZoneId.of("Asia/Karachi"))
            val seeder = app.spendly.core.data.repository.RoomCategorySeeder(db, clock, emptySet())
            val created = seeder.seedDefaultsIfEmpty()
            assertThat(created).isEqualTo(app.spendly.core.domain.wallet.DefaultCategories.all().size)
            assertThat(seeder.seedDefaultsIfEmpty()).isEqualTo(0)
            // A later Wallet import reuses the seeded categories instead of duplicating them.
            val csv = "category;currency;amount;type;date;envelope_id\nFuel;PKR;-500.00;Expenses;2026-12-01 10:00:00;5000"
            val result = WalletImporter(db, clock, emptySet()).apply(WalletImportPlanner.plan(csv, ZoneId.of("Asia/Karachi")), null, null)
            assertThat(result.categoriesCreated).isEqualTo(0)
        } finally {
            db.close()
        }
    }
}
