package app.rozbudget.core.backup

import android.net.Uri
import androidx.room3.immediateTransaction
import androidx.room3.useWriterConnection
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.rozbudget.core.data.repository.RoomCategorySeeder
import app.rozbudget.core.data.repository.RoomLedgerWriter
import app.rozbudget.core.data.repository.RoomSummaryRepository
import app.rozbudget.core.database.DatabaseFactory
import app.rozbudget.core.database.RozBudgetDatabase
import app.rozbudget.core.database.entity.CategoryEntity
import app.rozbudget.core.database.entity.ImportBatchEntity
import app.rozbudget.core.database.entity.TransactionEntity
import app.rozbudget.core.domain.AppInfo
import app.rozbudget.core.domain.backup.BackupException
import app.rozbudget.core.domain.backup.ImportMode
import app.rozbudget.core.domain.explore.ExpenseFilter
import app.rozbudget.core.domain.explore.ExploreView
import app.rozbudget.core.domain.explore.RangeSpec
import app.rozbudget.core.domain.explore.SavedView
import app.rozbudget.core.domain.ledger.ExpenseDraft
import app.rozbudget.core.domain.time.FixedClock
import app.rozbudget.core.domain.time.RangePreset
import app.rozbudget.core.model.CategoryId
import app.rozbudget.core.model.ThemeMode
import app.rozbudget.core.model.TransactionId
import app.rozbudget.core.model.TransactionSource
import app.rozbudget.core.testing.FakeSavedViewRepository
import app.rozbudget.core.testing.FakeSettingsRepository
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
    private val dbs = mutableListOf<RozBudgetDatabase>()
    private val info = AppInfo("0.1.0", 1, true, "app.rozbudget.dev")

    private inner class Install(
        val settings: FakeSettingsRepository = FakeSettingsRepository(),
        val safety: SafetyCopyStore = SafetyCopyStore(tmp.newFolder()),
    ) {
        val views = FakeSavedViewRepository()
        val db = DatabaseFactory.inMemory(ApplicationProvider.getApplicationContext()).also { dbs += it }
        lateinit var snapshots: LedgerSnapshots
        lateinit var writer: DeviceSnapshotWriter
        val listeners by lazy { setOf(writer) }
        val store = DeviceSnapshotStore(tmp.newFolder())
        val ledger by lazy { RoomLedgerWriter(db, settings, clock, listeners) }
        val seeder by lazy { RoomCategorySeeder(db, clock, listeners) }
        val summaries = RoomSummaryRepository(db, db.summaryDao())

        fun build(scope: TestScope) = apply {
            snapshots = LedgerSnapshots(db, settings, views) { listeners }
            writer = DeviceSnapshotWriter(store, snapshots, info, clock, scope.backgroundScope)
        }

        fun service() = RoomBackupService(ApplicationProvider.getApplicationContext(), snapshots, store, writer, safety, summaries, info, clock)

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
        val bytes = BackupCodec.encode(source.snapshots.capture(), RozBudgetDatabase.VERSION, "0.1.0", clock.instant())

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

    @Test fun importingIntoAnEmptyRozBudgetRestoresEverything() = runTest {
        val a = Install().build(this).apply { populate() }
        val file = tmp.newFile("backup.rozbudget").apply {
            writeBytes(BackupCodec.encode(a.snapshots.capture(), RozBudgetDatabase.VERSION, "0.1.0", clock.instant()))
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
        val file = tmp.newFile("backup.rozbudget").apply {
            writeBytes(BackupCodec.encode(a.snapshots.capture(), RozBudgetDatabase.VERSION, "0.1.0", clock.instant()))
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
        val file = tmp.newFile("backup.rozbudget").apply {
            writeBytes(BackupCodec.encode(a.snapshots.capture(), RozBudgetDatabase.VERSION, "0.1.0", clock.instant()))
        }
        val b = Install().build(this).apply { seeder.seedDefaultsIfEmpty() }
        val preview = b.service().inspectFile(Uri.fromFile(file).toString())
        a.expense(1_000, "Taxi", LocalDateTime.of(2026, 12, 12, 8, 0))
        file.writeBytes(BackupCodec.encode(a.snapshots.capture(), RozBudgetDatabase.VERSION, "0.1.0", clock.instant()))

        val e = assertThrows(BackupException::class.java) { kotlinx.coroutines.runBlocking { b.service().importFile(preview) } }
        assertThat(e.message).contains("changed")
        assertThat(b.snapshots.capture().transactions).isEmpty()
    }

    @Test fun somethingThatIsNotABackupIsRefusedPlainly() = runTest {
        val b = Install().build(this).apply { seeder.seedDefaultsIfEmpty() }
        val csv = tmp.newFile("expenses.csv").apply { writeText("date;amount\n2026-12-01;100\n") }
        val e = assertThrows(BackupException::class.java) { kotlinx.coroutines.runBlocking { b.service().inspectFile(Uri.fromFile(csv).toString()) } }
        assertThat(e.message).isEqualTo("This file isn't a Roz Budget backup")
    }

    @Test fun goldenV1FileStillReads() {
        val golden = javaClass.classLoader!!.getResourceAsStream("golden/backup-v1.rozbudget")
        if (golden == null) {
            val out = java.io.File("src/test/resources/golden/backup-v1.rozbudget")
            out.writeBytes(BackupCodec.encode(Samples.data, 1, "0.1.0", java.time.Instant.parse("2026-12-18T04:30:00Z")))
            error("Golden file was missing and has been written to $out; commit it and rerun")
        }
        val decoded = BackupCodec.decode(golden.readBytes())
        assertThat(decoded.manifest.formatVersion).isEqualTo(1)
        assertThat(decoded.data).isEqualTo(Samples.data.canonical())
    }

    // ---- Replace (P4-01) ----

    private suspend fun fileOf(install: Install, name: String = "backup.rozbudget") = tmp.newFile(name).also {
        it.writeBytes(BackupCodec.encode(install.snapshots.capture(), RozBudgetDatabase.VERSION, "0.1.0", clock.instant()))
    }

    @Test fun replaceKeepsASafetyCopyAndCanBeUndone() = runTest {
        val a = Install().build(this).apply { populate() }
        val file = fileOf(a)
        val b = Install().build(this).apply { seeder.seedDefaultsIfEmpty() }
        b.expense(45_000, "Taxi", LocalDateTime.of(2026, 12, 10, 18, 0))
        b.expense(9_900, "Restaurants", LocalDateTime.of(2026, 12, 11, 19, 0))
        val before = b.snapshots.capture()
        val summariesBefore = b.db.summaryDao().all()

        val preview = b.service().inspectFile(Uri.fromFile(file).toString())
        assertThat(preview.mode).isEqualTo(ImportMode.MERGE)
        assertThat(preview.currentExpenses).isEqualTo(2)
        assertThat(b.service().safetyCopy()).isNull()

        val outcome = b.service().importFile(preview, replace = true)

        assertThat(outcome.mode).isEqualTo(ImportMode.REPLACE)
        assertThat(outcome.fullyVerified).isTrue()
        val after = b.snapshots.capture()
        assertThat(after.transactions).isEqualTo(a.snapshots.capture().transactions) // b's own two are gone
        assertThat(after.categories).isEqualTo(a.snapshots.capture().categories)
        assertThat(after.importBatches).isEqualTo(a.snapshots.capture().importBatches)
        assertThat(b.db.summaryDao().all()).isEqualTo(a.db.summaryDao().all())
        assertThat(b.settings.state.value.themeMode).isEqualTo(ThemeMode.DARK)
        assertThat(b.service().safetyCopy()!!.transactions).isEqualTo(2)

        val undone = b.service().undoReplace()

        assertThat(undone.fullyVerified).isTrue()
        assertThat(b.snapshots.capture()).isEqualTo(before)
        assertThat(b.db.summaryDao().all()).isEqualTo(summariesBefore)
        assertThat(b.service().safetyCopy()).isNull()
    }

    @Test fun withoutASafetyCopyNothingIsReplaced() = runTest {
        val a = Install().build(this).apply { populate() }
        val file = fileOf(a)
        val unwritable = SafetyCopyStore(tmp.newFile("not-a-folder"))
        val b = Install(safety = unwritable).build(this).apply { seeder.seedDefaultsIfEmpty() }
        b.expense(45_000, "Taxi", LocalDateTime.of(2026, 12, 10, 18, 0))
        val before = b.snapshots.capture()
        val preview = b.service().inspectFile(Uri.fromFile(file).toString())

        val e = assertThrows(BackupException::class.java) { kotlinx.coroutines.runBlocking { b.service().importFile(preview, replace = true) } }

        assertThat(e.message).contains("nothing was changed")
        assertThat(b.snapshots.capture()).isEqualTo(before)
    }

    @Test fun replaceIntoAnEmptyRozBudgetIsAPlainRestore() = runTest {
        val a = Install().build(this).apply { populate() }
        val file = fileOf(a)
        val b = Install().build(this).apply { seeder.seedDefaultsIfEmpty() }

        val preview = b.service().inspectFile(Uri.fromFile(file).toString())
        val outcome = b.service().importFile(preview, replace = true)

        assertThat(outcome.mode).isEqualTo(ImportMode.RESTORE)
        assertThat(preview.currentExpenses).isEqualTo(0)
        assertThat(b.service().safetyCopy()).isNull() // nothing was there to keep
    }

    // ---- Saved views in backups ----

    private fun view(id: String, vararg categories: String) = SavedView(
        id = id,
        name = "View $id",
        range = RangeSpec.Preset(RangePreset.THIS_MONTH),
        view = ExploreView.LIST,
        filter = ExpenseFilter(categoryIds = categories.mapTo(LinkedHashSet()) { CategoryId(it) }),
    )

    private suspend fun Install.addPets(id: String) {
        val fuel = category("Fuel")
        db.categoryDao().insertAll(listOf(fuel.copy(id = id, name = "Pets", sortOrder = 99)))
    }

    @Test fun savedViewsTravelAndFollowCategoriesOnMerge() = runTest {
        val a = Install().build(this).apply { populate() }
        a.addPets("pets-a")
        a.views.save(view("v1", "pets-a"))
        val file = fileOf(a)
        val b = Install().build(this).apply { seeder.seedDefaultsIfEmpty() }
        b.addPets("pets-b") // same name, same group: the file's Pets maps onto this one
        b.expense(45_000, "Taxi", LocalDateTime.of(2026, 12, 10, 18, 0))
        b.views.save(view("mine"))

        b.service().importFile(b.service().inspectFile(Uri.fromFile(file).toString()))

        assertThat(b.views.state.value.map { it.id }).containsExactly("mine", "v1").inOrder()
        assertThat(b.views.state.value.last().filter.categoryIds).containsExactly(CategoryId("pets-b"))
    }

    @Test fun aBackupWithoutViewsKeepsItsBytesAndLeavesViewsAlone() = runTest {
        val a = Install().build(this).apply { populate() }
        assertThat(a.snapshots.capture().savedViews).isNull()
        val file = fileOf(a)
        val b = Install().build(this).apply { seeder.seedDefaultsIfEmpty() }
        b.expense(45_000, "Taxi", LocalDateTime.of(2026, 12, 10, 18, 0))
        b.views.save(view("mine"))

        b.service().importFile(b.service().inspectFile(Uri.fromFile(file).toString()), replace = true)

        assertThat(b.views.state.value.map { it.id }).containsExactly("mine")
    }

    @Test fun savedViewsRoundTripThroughAFile() = runTest {
        val a = Install().build(this).apply { populate() }
        a.views.save(view("v1", a.category("Fuel").id))
        a.views.save(view("v2"))
        val bytes = BackupCodec.encode(a.snapshots.capture(), RozBudgetDatabase.VERSION, "0.1.0", clock.instant())

        val target = Install().build(this)
        target.snapshots.restoreIntoEmpty(BackupCodec.decode(bytes).data)

        assertThat(target.views.state.value).isEqualTo(a.views.state.value)
    }

    // ---- Merge properties over random ledgers (PLAN §10.5) ----

    @Test fun mergePropertiesHoldForRandomLedgers() = runTest {
        val template = Install().build(this).apply { seeder.seedDefaultsIfEmpty() }.snapshots.capture()
        val leaves = template.categories.filter { it.parentId != null }.map { it.id }
        val day = LocalDate.of(2026, 1, 1).toEpochDay()
        repeat(25) { seed ->
            val rnd = kotlin.random.Random(seed)
            fun record(id: String) = TransactionRecord(
                id = id, type = "EXPENSE", amountMinor = rnd.nextLong(1, 1_000_000), currency = "PKR",
                categoryId = leaves.random(rnd), occurredAt = 1_767_225_600_000L + rnd.nextLong(0, 300) * 86_400_000L,
                utcOffsetMin = 300, localDate = day + rnd.nextLong(0, 300), note = if (rnd.nextBoolean()) "n$id" else null,
                source = "APP", createdAt = 1, updatedAt = rnd.nextLong(2, 50), deletedAt = if (rnd.nextInt(5) == 0) 60 else null,
            )
            val ids = (0 until 40).map { "t$it" }
            val local = ids.filter { rnd.nextInt(3) != 0 }.map(::record)
            val incoming = ids.filter { rnd.nextInt(3) != 0 }.map(::record)
            val here = Install().build(this)
            here.snapshots.restoreIntoEmpty(template.copy(transactions = local))
            val file = template.copy(transactions = incoming)

            here.snapshots.merge(file)

            val after = here.snapshots.capture().transactions.associateBy { it.id }
            val mine = local.associateBy { it.id }
            val theirs = incoming.associateBy { it.id }
            assertThat(after.keys).isEqualTo(mine.keys + theirs.keys) // nothing lost, nothing invented
            for (id in after.keys) {
                val m = mine[id]
                val t = theirs[id]
                val expected = if (m == null || (t != null && t.updatedAt > m.updatedAt)) t else m // a tie keeps this phone's
                assertThat(after.getValue(id)).isEqualTo(expected)
            }
            assertThat(here.snapshots.planMerge(file).isEmpty).isTrue() // a second merge changes nothing
            assertThat(here.summaries.verify()).isTrue()
        }
    }
}
