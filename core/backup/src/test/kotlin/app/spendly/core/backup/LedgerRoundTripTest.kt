package app.spendly.core.backup

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.spendly.core.data.importer.WalletImporter
import app.spendly.core.data.repository.RoomCategorySeeder
import app.spendly.core.data.repository.RoomLedgerWriter
import app.spendly.core.data.repository.RoomSummaryRepository
import app.spendly.core.database.DatabaseFactory
import app.spendly.core.database.SpendlyDatabase
import app.spendly.core.domain.AppInfo
import app.spendly.core.domain.backup.BackupException
import app.spendly.core.domain.ledger.ExpenseDraft
import app.spendly.core.domain.time.FixedClock
import app.spendly.core.model.CategoryId
import app.spendly.core.model.ThemeMode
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
import java.time.LocalDateTime
import java.time.ZoneId

@RunWith(AndroidJUnit4::class)
class LedgerRoundTripTest {
    @get:Rule val tmp = TemporaryFolder()

    private val karachi = ZoneId.of("Asia/Karachi")
    private val clock = FixedClock.at(LocalDateTime.of(2026, 12, 17, 13, 5), karachi)
    private val dbs = mutableListOf<SpendlyDatabase>()
    private val info = AppInfo("0.1.0", 1, true, "app.spendly.dev")

    private val csv = """
        account;category;currency;amount;ref_currency_amount;type;payment_type;payment_type_local;note;date;gps_latitude;gps_longitude;gps_accuracy_in_meters;warranty_in_month;transfer;payee;labels;envelope_id;custom_category
        Cash;Fuel;PKR;-5000.00;-5000.00;Expenses;CASH;Cash;;2026-12-01 09:15:00;;;;0;false;Shell;;4001;false
        Cash;Restaurant, fast-food;PKR;-1250.50;-1250.50;Expenses;CASH;Cash;biryani;2026-12-02 13:00:00;;;;0;false;;;1002;false
        Cash;Wage, invoices;PKR;90000.00;90000.00;Income;CASH;Cash;;2026-12-01 10:00:00;;;;0;false;;;10001;false
    """.trimIndent()

    private inner class Install(val settings: FakeSettingsRepository = FakeSettingsRepository()) {
        val db = DatabaseFactory.inMemory(ApplicationProvider.getApplicationContext()).also { dbs += it }
        lateinit var snapshots: LedgerSnapshots
        lateinit var writer: DeviceSnapshotWriter
        val listeners by lazy { setOf(writer) }
        val store = DeviceSnapshotStore(tmp.newFolder())
        val ledger by lazy { RoomLedgerWriter(db.transactionDao(), db.categoryDao(), settings, clock, listeners) }
        val seeder by lazy { RoomCategorySeeder(db, clock, listeners) }
        val wallet by lazy { WalletImporter(db, clock, listeners) }
        val summaries = RoomSummaryRepository(db, db.summaryDao())

        fun build(scope: TestScope) = apply {
            snapshots = LedgerSnapshots(db, settings) { listeners }
            writer = DeviceSnapshotWriter(store, snapshots, info, clock, scope.backgroundScope)
        }
    }

    @After fun tearDown() = dbs.forEach { it.close() }

    private suspend fun Install.populate() {
        wallet.apply(wallet.preview(csv.encodeToByteArray(), karachi, "PKR"), "wallet.csv", csv.encodeToByteArray())
        val fuel = CategoryId(db.categoryDao().getAllIncludingDeleted().first { it.name == "Fuel" }.id)
        val id = ledger.addExpense(ExpenseDraft(30_000, fuel, LocalDateTime.of(2026, 12, 17, 9, 0), karachi, "top-up", TransactionSource.WIDGET))
        ledger.addExpense(ExpenseDraft(7_000, fuel, LocalDateTime.of(2026, 12, 16, 9, 0), karachi, null, TransactionSource.APP))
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
        assertThat(decoded.summary.transactions).isEqualTo(4) // 3 Wallet rows (incl. income) + 1 surviving app expense
        fresh.snapshots.restoreIntoEmpty(decoded.data)
        assertThat(fresh.writer.writeIfChanged()).isTrue()
        assertThat(BackupCodec.decode(fresh.store.latestFile().readBytes()).data).isEqualTo(old.snapshots.capture())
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
