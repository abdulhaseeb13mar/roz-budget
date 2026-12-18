package app.spendly.core.backup

import android.net.Uri
import androidx.room3.immediateTransaction
import androidx.room3.useWriterConnection
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.spendly.core.data.repository.RoomCategorySeeder
import app.spendly.core.data.repository.RoomLedgerWriter
import app.spendly.core.data.repository.RoomSummaryRepository
import app.spendly.core.database.DatabaseFactory
import app.spendly.core.database.SpendlyDatabase
import app.spendly.core.database.entity.CategoryEntity
import app.spendly.core.database.entity.ImportBatchEntity
import app.spendly.core.database.entity.TransactionEntity
import app.spendly.core.domain.AppInfo
import app.spendly.core.domain.backup.BackupException
import app.spendly.core.domain.backup.ImportMode
import app.spendly.core.domain.ledger.ExpenseDraft
import app.spendly.core.domain.time.FixedClock
import app.spendly.core.model.CategoryId
import app.spendly.core.model.ThemeMode
import app.spendly.core.model.TransactionId
import app.spendly.core.model.TransactionSource
import app.spendly.core.testing.FakeSettingsRepository
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

@RunWith(AndroidJUnit4::class)
class LedgerRoundTripTest {
    @get:Rule val tmp = TemporaryFolder()

    private val karachi = ZoneId.of("Asia/Karachi")
    private val clock = FixedClock.at(LocalDateTime.of(2026, 12, 17, 13, 5), karachi)
    private val dbs = mutableListOf<SpendlyDatabase>()
    private val info = AppInfo("0.1.0", 1, true, "app.spendly.dev")

    private inner class Install(val settings: FakeSettingsRepository = FakeSettingsRepository()) {
        val db = DatabaseFactory.inMemory(ApplicationProvider.getApplicationContext()).also { dbs += it }
        lateinit var snapshots: LedgerSnapshots
        lateinit var writer: DeviceSnapshotWriter
        val listeners by lazy { setOf(writer) }
        val store = DeviceSnapshotStore(tmp.newFolder())
        val ledger by lazy { RoomLedgerWriter(db.transactionDao(), db.categoryDao(), settings, clock, listeners) }
        val seeder by lazy { RoomCategorySeeder(db, clock, listeners) }
        val summaries = RoomSummaryRepository(db, db.summaryDao())

        fun build(scope: TestScope) = apply {
            snapshots = LedgerSnapshots(db, settings) { listeners }
            writer = DeviceSnapshotWriter(store, snapshots, info, clock, scope.backgroundScope)
        }

        fun service() = RoomBackupService(ApplicationProvider.getApplicationContext(), snapshots, store, writer, summaries, info, clock)

        suspend fun category(name: String) = db.categoryDao().getAllIncludingDeleted().first { it.name == name }

        suspend fun expense(amountMinor: Long, category: String, at: LocalDateTime, note: String? = null): TransactionId =
            ledger.addExpense(ExpenseDraft(amountMinor, CategoryId(category(category).id), at, karachi, note, TransactionSource.APP))

        suspend fun row(id: TransactionId) = db.transactionDao().get(id.value)!!
    }

    private fun later(minutes: Long = 60) {
        clock.fixedInstant = clock.fixedInstant.plusSeconds(minutes * 60)
    }

    @After fun tearDown() = dbs.forEach { it.close() }

    /** Starter categories, an earlier file import (with a hidden income record), app expenses and a delete. */
    private suspend fun Install.populate() {
        seeder.seedDefaultsIfEmpty()
        val fuel = category("Fuel").id
        val day = LocalDate.of(2026, 12, 1)
        db.importBatchDao().insert(ImportBatchEntity("batch-1", "CSV", "expenses.csv", "abc", 1, 2, 2, 2, 0, 0, 0, "DONE", null))
        val at = LocalDateTime.of(2026, 12, 1, 9, 15).atZone(karachi).toInstant().toEpochMilli()
        db.transactionDao().insertAll(
            listOf(
                TransactionEntity("imp-1", "EXPENSE", 500_000, "PKR", fuel, at, 300, day.toEpochDay(), "Shell", "IMPORT", "batch-1", null, 1, 1, null),
                TransactionEntity(
                    "imp-2", "INCOME", 9_000_000, "PKR",
                    category(
                        "Savings",
                    ).id,
                    at, 300, day.toEpochDay(), null, "IMPORT", "batch-1", null, 1, 1, null,
                ),
            ),
        )
        expense(125_050, "Restaurants", LocalDateTime.of(2026, 12, 2, 13, 0), "biryani")
        val id = ledger.addExpense(ExpenseDraft(30_000, CategoryId(fuel), LocalDateTime.of(2026, 12, 17, 9, 0), karachi, "top-up", TransactionSource.WIDGET))
        expense(7_000, "Fuel", LocalDateTime.of(2026, 12, 16, 9, 0))
        ledger.delete(id)
        settings.update { it.copy(themeMode = ThemeMode.DARK, onboardingCompleted = true) }
    }

    @Test fun fullRoundTripIntoAFreshInstall() = runTest {
        val source = Install().build(this)
        source.populate()
        val bytes = BackupCodec.encode(source.snapshots.capture(), SpendlyDatabase.VERSION, "0.1.0", clock.instant())

        val target = Install().build(this)
        target.snapshots.restoreIntoEmpty(BackupCodec.decode(bytes).data)

        val before = source.snapshots.capture()
        val after = target.snapshots.capture()
        assertThat(after.categories).isEqualTo(before.categories)
        assertThat(after.transactions).isEqualTo(before.transactions) // tombstones, offsets, provenance, batch links
        assertThat(after.importBatches).isEqualTo(before.importBatches)
        assertThat(after.transactions.count { it.deletedAt != null }).isEqualTo(1)
        assertThat(target.summaries.verify()).isTrue()
        assertThat(target.db.summaryDao().all()).isEqualTo(source.db.summaryDao().all())
        assertThat(target.settings.state.value.themeMode).isEqualTo(ThemeMode.DARK)
        assertThat(target.settings.state.value.onboardingCompleted).isTrue()
    }

    @Test fun restoreReplacesUnusedStarterCategories() = runTest {
        val source = Install().build(this)
        source.populate()
        val data = source.snapshots.capture()
        val target = Install().build(this)
        target.seeder.seedDefaultsIfEmpty()
        target.snapshots.restoreIntoEmpty(data)
        assertThat(target.snapshots.capture().categories).isEqualTo(data.categories)
    }

    @Test fun restoreRefusesWhenExpensesExistAndChangesNothing() = runTest {
        val source = Install().build(this)
        source.populate()
        val data = source.snapshots.capture()
        val target = Install().build(this)
        target.populate()
        val before = target.snapshots.capture()
        val e = assertThrows(BackupException::class.java) { kotlinx.coroutines.runBlocking { target.snapshots.restoreIntoEmpty(data) } }
        assertThat(e.message).contains("already has expenses")
        assertThat(target.snapshots.capture()).isEqualTo(before)
    }

    @Test fun failedRestoreRollsBack() = runTest {
        val source = Install().build(this)
        source.populate()
        val good = source.snapshots.capture()
        // Valid by the format's rules, but violates the database's: a category id repeated across groups is fine,
        // a transaction id colliding inside one insert batch is not. Force a mid-restore failure:
        val broken = good.copy(transactions = good.transactions + good.transactions.first().copy(id = good.transactions.first().id))
        val target = Install().build(this)
        target.seeder.seedDefaultsIfEmpty()
        val seeded = target.snapshots.capture()
        assertThrows(Exception::class.java) { kotlinx.coroutines.runBlocking { target.snapshots.restoreIntoEmpty(broken) } }
        assertThat(target.snapshots.capture().categories).isEqualTo(seeded.categories)
        assertThat(target.snapshots.capture().transactions).isEmpty()
    }

    @Test fun snapshotWriterNeverOverwritesAPreviousInstall() = runTest {
        // Fresh install where Android restored a snapshot file.
        val old = Install().build(this)
        old.populate()
        val restoredByAndroid = BackupCodec.encode(old.snapshots.capture(), 1, "0.1.0", clock.instant())

        val fresh = Install().build(this)
        fresh.store.writeLatest(restoredByAndroid, "from-android")
        fresh.writer.onAppStart()
        assertThat(fresh.writer.writeIfChanged()).isFalse() // empty ledger: nothing written
        fresh.seeder.seedDefaultsIfEmpty() // "Start fresh"
        assertThat(fresh.writer.writeIfChanged()).isTrue()
        assertThat(fresh.store.previousInstall()).isEqualTo(restoredByAndroid)
        assertThat(fresh.writer.writeIfChanged()).isFalse() // unchanged data: no rewrite
    }

    @Test fun serviceStyleRestoreFromPreviousInstall() = runTest {
        val old = Install().build(this)
        old.populate()
        val restoredByAndroid = BackupCodec.encode(old.snapshots.capture(), 1, "0.1.0", clock.instant())
        val fresh = Install().build(this)
        fresh.store.writeLatest(restoredByAndroid, "from-android")
        fresh.writer.onAppStart()
        val decoded = BackupCodec.decode(fresh.store.previousInstall()!!)
        assertThat(decoded.summary.transactions).isEqualTo(4) // 2 imported (incl. income) + 2 app expenses; 1 deleted
        fresh.snapshots.restoreIntoEmpty(decoded.data)
        assertThat(fresh.writer.writeIfChanged()).isTrue()
        assertThat(BackupCodec.decode(fresh.store.latestFile().readBytes()).data).isEqualTo(old.snapshots.capture())
    }

    // ---- Merge (docs/PLAN.md §10.5) ----

    @Test fun mergeAddsTheFileAndKeepsEverythingHere() = runTest {
        val a = Install().build(this).apply { populate() }
        val file = a.snapshots.capture()
        val b = Install().build(this).apply { seeder.seedDefaultsIfEmpty() }
        b.expense(45_000, "Taxi", LocalDateTime.of(2026, 12, 10, 18, 0))
        b.settings.update { it.copy(themeMode = ThemeMode.LIGHT) }
        val before = b.snapshots.capture()

        val plan = b.snapshots.merge(file)

        assertThat(plan.categoryInserts).isEmpty() // both started fresh: same starter categories
        assertThat(plan.transactionInserts).hasSize(file.transactions.size)
        val after = b.snapshots.capture()
        assertThat(after.transactions).containsAtLeastElementsIn(before.transactions)
        assertThat(after.transactions).containsAtLeastElementsIn(file.transactions) // identical rows, tombstone included
        assertThat(after.importBatches).isEqualTo(file.importBatches)
        assertThat(b.summaries.verify()).isTrue()
        assertThat(b.settings.state.value.themeMode).isEqualTo(ThemeMode.LIGHT) // a merge never changes settings
    }

    @Test fun mergingTheSameFileTwiceChangesNothing() = runTest {
        val a = Install().build(this).apply { populate() }
        val file = a.snapshots.capture()
        val b = Install().build(this).apply { seeder.seedDefaultsIfEmpty() }
        b.expense(45_000, "Taxi", LocalDateTime.of(2026, 12, 10, 18, 0))
        b.snapshots.merge(file)
        val once = b.snapshots.capture()
        val summariesOnce = b.db.summaryDao().all()

        val again = b.snapshots.merge(file)

        assertThat(again.isEmpty).isTrue()
        assertThat(again.transactionsUnchanged).isEqualTo(file.transactions.size)
        assertThat(b.snapshots.capture()).isEqualTo(once)
        assertThat(b.db.summaryDao().all()).isEqualTo(summariesOnce)
    }

    @Test fun theNewerEditWinsOnEitherSide() = runTest {
        val a = Install().build(this).apply { populate() }
        val b = Install().build(this)
        b.snapshots.restoreIntoEmpty(a.snapshots.capture())
        val lunch = TransactionId(a.snapshots.capture().transactions.first { it.note == "biryani" }.id)
        val fuel = TransactionId(a.snapshots.capture().transactions.first { it.amountMinor == 7_000L }.id)

        later()
        a.ledger.updateExpense(
            lunch,
            ExpenseDraft(200_000, CategoryId(a.category("Restaurants").id), LocalDateTime.of(2026, 12, 2, 13, 0), karachi, "biryani", TransactionSource.APP),
        )
        a.ledger.updateExpense(
            fuel,
            ExpenseDraft(8_000, CategoryId(a.category("Fuel").id), LocalDateTime.of(2026, 12, 16, 9, 0), karachi, null, TransactionSource.APP),
        )
        later()
        b.ledger.updateExpense(
            fuel,
            ExpenseDraft(9_000, CategoryId(b.category("Fuel").id), LocalDateTime.of(2026, 12, 16, 9, 0), karachi, null, TransactionSource.APP),
        )

        val plan = b.snapshots.merge(a.snapshots.capture())

        assertThat(plan.transactionUpdates.map { it.id }).containsExactly(lunch.value)
        assertThat(b.row(lunch).amountMinor).isEqualTo(200_000) // the file's edit was newer
        assertThat(b.row(fuel).amountMinor).isEqualTo(9_000) // this phone's edit was newer
        assertThat(b.summaries.verify()).isTrue()
    }

    @Test fun deletesAreRespectedAndBothSidesConverge() = runTest {
        val a = Install().build(this).apply { populate() }
        val b = Install().build(this)
        b.snapshots.restoreIntoEmpty(a.snapshots.capture())
        val lunch = TransactionId(a.snapshots.capture().transactions.first { it.note == "biryani" }.id)
        val fuel = TransactionId(a.snapshots.capture().transactions.first { it.amountMinor == 7_000L }.id)

        later()
        a.ledger.delete(lunch)
        later()
        b.ledger.delete(fuel)
        b.snapshots.merge(a.snapshots.capture())
        a.snapshots.merge(b.snapshots.capture())

        assertThat(b.row(lunch).deletedAt).isNotNull()
        assertThat(a.row(fuel).deletedAt).isNotNull()
        assertThat(a.snapshots.capture().transactions).isEqualTo(b.snapshots.capture().transactions)
        assertThat(a.db.summaryDao().all()).isEqualTo(b.db.summaryDao().all())
    }

    @Test fun anOlderFileNeverBringsBackSomethingDeletedHere() = runTest {
        val a = Install().build(this).apply { populate() }
        val oldFile = a.snapshots.capture()
        val lunch = TransactionId(oldFile.transactions.first { it.note == "biryani" }.id)
        later()
        a.ledger.delete(lunch)
        a.snapshots.merge(oldFile)
        assertThat(a.row(lunch).deletedAt).isNotNull()
    }

    @Test fun aCategoryNamedLikeYoursMapsOntoYours() = runTest {
        fun groceries(id: String, group: String) = CategoryEntity(id, group, "Groceries", "grocery", "cat_orange", 5, null, null, "USER", null, 1, 1, null)
        val a = Install().build(this).apply { seeder.seedDefaultsIfEmpty() }
        a.db.categoryDao().insert(groceries("a-groceries", a.category("Food & Drinks").id))
        a.expense(250_000, "Groceries", LocalDateTime.of(2026, 12, 5, 19, 0))
        val b = Install().build(this).apply { seeder.seedDefaultsIfEmpty() }
        b.db.categoryDao().insert(groceries("b-groceries", b.category("Food & Drinks").id).copy(name = "  groceries "))

        val plan = b.snapshots.merge(a.snapshots.capture())

        assertThat(plan.categoryInserts).isEmpty()
        assertThat(plan.transactionInserts.single().categoryId).isEqualTo("b-groceries")
        assertThat(b.db.categoryDao().getAllIncludingDeleted().count { it.name.trim().equals("groceries", true) }).isEqualTo(1)
    }

    @Test fun newCategoriesArriveWithTheirGroup() = runTest {
        val a = Install().build(this).apply { seeder.seedDefaultsIfEmpty() }
        a.db.categoryDao().insert(CategoryEntity("pets", null, "Pets", "pets", "cat_green", 20, null, null, "USER", null, 1, 1, null))
        a.db.categoryDao().insert(CategoryEntity("vet", "pets", "Vet", "medical_services", "cat_green", 1, null, null, "USER", null, 1, 1, null))
        a.expense(300_000, "Vet", LocalDateTime.of(2026, 12, 6, 11, 0))
        val b = Install().build(this).apply { seeder.seedDefaultsIfEmpty() }

        val plan = b.snapshots.merge(a.snapshots.capture())

        assertThat(plan.categoryInserts.map { it.id }).containsExactly("pets", "vet").inOrder() // group first
        assertThat(b.category("Vet").parentId).isEqualTo("pets")
        assertThat(b.summaries.verify()).isTrue()
    }

    @Test fun recordsFollowCategoryMergesMadeHere() = runTest {
        val a = Install().build(this).apply { seeder.seedDefaultsIfEmpty() }
        a.expense(60_000, "Taxi", LocalDateTime.of(2026, 12, 7, 22, 0))
        val b = Install().build(this).apply { seeder.seedDefaultsIfEmpty() }
        val taxi = b.category("Taxi")
        val transport = b.category("Public transport")
        b.db.categoryDao().update(taxi.copy(mergedIntoId = transport.id, updatedAt = clock.instant().toEpochMilli()))

        val plan = b.snapshots.merge(a.snapshots.capture())

        assertThat(plan.transactionInserts.single().categoryId).isEqualTo(transport.id)
    }

    @Test fun mergeOrderDoesNotMatterForSeparateData() = runTest {
        val a = Install().build(this).apply { populate() }
        val b = Install().build(this).apply { seeder.seedDefaultsIfEmpty() }
        b.expense(45_000, "Taxi", LocalDateTime.of(2026, 12, 10, 18, 0))
        b.expense(99_900, "Online", LocalDateTime.of(2026, 12, 11, 20, 30), "headphones")
        val fileA = a.snapshots.capture()
        val fileB = b.snapshots.capture()
        val c1 = Install().build(this).apply { seeder.seedDefaultsIfEmpty() }
        val c2 = Install().build(this).apply { seeder.seedDefaultsIfEmpty() }

        c1.snapshots.merge(fileA)
        c1.snapshots.merge(fileB)
        c2.snapshots.merge(fileB)
        c2.snapshots.merge(fileA)

        assertThat(c1.snapshots.capture().transactions).isEqualTo(c2.snapshots.capture().transactions)
        assertThat(c1.db.summaryDao().all()).isEqualTo(c2.db.summaryDao().all())
    }

    @Test fun aFailedMergeChangesNothing() = runTest {
        val a = Install().build(this).apply { populate() }
        val file = a.snapshots.capture()
        val b = Install().build(this).apply { seeder.seedDefaultsIfEmpty() }
        b.expense(45_000, "Taxi", LocalDateTime.of(2026, 12, 10, 18, 0))
        val before = b.snapshots.capture()
        val summaries = b.db.summaryDao().all()
        // The database refuses the file's last record, after the import batch and every other record went in.
        val last = file.transactions.maxOf { it.id }
        b.db.useWriterConnection { c ->
            c.immediateTransaction {
                usePrepared("CREATE TRIGGER refuse BEFORE INSERT ON transactions WHEN NEW.id = '$last' BEGIN SELECT RAISE(ABORT, 'refused'); END") { it.step() }
            }
        }

        val e = assertThrows(Exception::class.java) { kotlinx.coroutines.runBlocking { b.snapshots.merge(file) } }

        assertThat(e.message).contains("refused")
        assertThat(b.snapshots.capture()).isEqualTo(before)
        assertThat(b.db.summaryDao().all()).isEqualTo(summaries)
    }

    // ---- Import through the service, as the app does ----

    @Test fun importingIntoAnEmptySpendlyRestoresEverything() = runTest {
        val a = Install().build(this).apply { populate() }
        val file = tmp.newFile("backup.spendly").apply {
            writeBytes(BackupCodec.encode(a.snapshots.capture(), SpendlyDatabase.VERSION, "0.1.0", clock.instant()))
        }
        val b = Install().build(this).apply { seeder.seedDefaultsIfEmpty() } // "Start fresh", nothing added yet

        val preview = b.service().inspectFile(Uri.fromFile(file).toString())
        assertThat(preview.mode).isEqualTo(ImportMode.RESTORE)
        assertThat(preview.expenses).isEqualTo(3)
        assertThat(preview.expenseTotalMinor).isEqualTo(500_000L + 125_050 + 7_000)
        assertThat(preview.hiddenIncome).isEqualTo(1)
        assertThat(preview.firstDate).isEqualTo(LocalDate.of(2026, 12, 1))
        assertThat(preview.lastDate).isEqualTo(LocalDate.of(2026, 12, 16))
        assertThat(preview.groups.first().name).isEqualTo("Food & Drinks")
        assertThat(b.snapshots.capture().transactions).isEmpty() // a preview writes nothing

        val outcome = b.service().importFile(preview)
        assertThat(outcome.mode).isEqualTo(ImportMode.RESTORE)
        assertThat(outcome.fullyVerified).isTrue()
        assertThat(b.snapshots.capture().transactions).isEqualTo(a.snapshots.capture().transactions)
        assertThat(b.settings.state.value.themeMode).isEqualTo(ThemeMode.DARK)
    }

    @Test fun importingIntoExistingDataMerges() = runTest {
        val a = Install().build(this).apply { populate() }
        val file = tmp.newFile("backup.spendly").apply {
            writeBytes(BackupCodec.encode(a.snapshots.capture(), SpendlyDatabase.VERSION, "0.1.0", clock.instant()))
        }
        val b = Install().build(this).apply { seeder.seedDefaultsIfEmpty() }
        b.expense(45_000, "Taxi", LocalDateTime.of(2026, 12, 10, 18, 0))

        val preview = b.service().inspectFile(Uri.fromFile(file).toString())
        assertThat(preview.mode).isEqualTo(ImportMode.MERGE)
        assertThat(preview.newRecords).isEqualTo(5)
        assertThat(preview.newCategories).isEqualTo(0)

        val outcome = b.service().importFile(preview)
        assertThat(outcome.inserted).isEqualTo(5)
        assertThat(outcome.fullyVerified).isTrue()
        assertThat(b.service().inspectFile(Uri.fromFile(file).toString()).changes).isEqualTo(0)
    }

    @Test fun aFileChangedAfterThePreviewIsRefused() = runTest {
        val a = Install().build(this).apply { populate() }
        val file = tmp.newFile("backup.spendly").apply {
            writeBytes(BackupCodec.encode(a.snapshots.capture(), SpendlyDatabase.VERSION, "0.1.0", clock.instant()))
        }
        val b = Install().build(this).apply { seeder.seedDefaultsIfEmpty() }
        val preview = b.service().inspectFile(Uri.fromFile(file).toString())
        a.expense(1_000, "Taxi", LocalDateTime.of(2026, 12, 12, 8, 0))
        file.writeBytes(BackupCodec.encode(a.snapshots.capture(), SpendlyDatabase.VERSION, "0.1.0", clock.instant()))

        val e = assertThrows(BackupException::class.java) { kotlinx.coroutines.runBlocking { b.service().importFile(preview) } }
        assertThat(e.message).contains("changed")
        assertThat(b.snapshots.capture().transactions).isEmpty()
    }

    @Test fun somethingThatIsNotABackupIsRefusedPlainly() = runTest {
        val b = Install().build(this).apply { seeder.seedDefaultsIfEmpty() }
        val csv = tmp.newFile("expenses.csv").apply { writeText("date;amount\n2026-12-01;100\n") }
        val e = assertThrows(BackupException::class.java) { kotlinx.coroutines.runBlocking { b.service().inspectFile(Uri.fromFile(csv).toString()) } }
        assertThat(e.message).isEqualTo("This file isn't a Spendly backup")
    }

    @Test fun goldenV1FileStillReads() {
        val golden = javaClass.classLoader!!.getResourceAsStream("golden/backup-v1.spendly")
        if (golden == null) {
            val out = java.io.File("src/test/resources/golden/backup-v1.spendly")
            out.writeBytes(BackupCodec.encode(Samples.data, 1, "0.1.0", java.time.Instant.parse("2026-12-18T04:30:00Z")))
            error("Golden file was missing and has been written to $out; commit it and rerun")
        }
        val decoded = BackupCodec.decode(golden.readBytes())
        assertThat(decoded.manifest.formatVersion).isEqualTo(1)
        assertThat(decoded.data).isEqualTo(Samples.data.canonical())
    }
}
