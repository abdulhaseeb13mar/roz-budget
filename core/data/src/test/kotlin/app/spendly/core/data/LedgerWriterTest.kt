package app.spendly.core.data

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.spendly.core.data.repository.RoomCategoryWriter
import app.spendly.core.data.repository.RoomLedgerWriter
import app.spendly.core.data.repository.RoomSummaryRepository
import app.spendly.core.data.repository.RoomTransactionRepository
import app.spendly.core.data.repository.RoomUsageRepository
import app.spendly.core.database.DatabaseFactory
import app.spendly.core.database.SpendlyDatabase
import app.spendly.core.domain.ledger.ChangeReason
import app.spendly.core.domain.ledger.ExpenseDraft
import app.spendly.core.domain.ledger.LedgerError
import app.spendly.core.domain.repository.CategoryError
import app.spendly.core.domain.repository.NewCategory
import app.spendly.core.domain.time.FixedClock
import app.spendly.core.model.CategoryId
import app.spendly.core.model.DateRange
import app.spendly.core.model.TransactionId
import app.spendly.core.model.TransactionSource
import app.spendly.core.testing.FakeSettingsRepository
import app.spendly.core.testing.RecordingLedgerListener
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

@RunWith(AndroidJUnit4::class)
class LedgerWriterTest {
    private lateinit var db: SpendlyDatabase
    private val karachi = ZoneId.of("Asia/Karachi")
    private val clock = FixedClock.at(LocalDateTime.of(2026, 12, 17, 13, 5), karachi)
    private val listener = RecordingLedgerListener()
    private lateinit var writer: RoomLedgerWriter
    private lateinit var categories: RoomCategoryWriter
    private lateinit var txRepo: RoomTransactionRepository
    private var food = CategoryId("")
    private var fuel = CategoryId("")

    @Before fun setUp() = runTest {
        db = DatabaseFactory.inMemory(ApplicationProvider.getApplicationContext())
        writer = RoomLedgerWriter(db.transactionDao(), db.categoryDao(), FakeSettingsRepository(), clock, setOf(listener))
        categories = RoomCategoryWriter(db.categoryDao(), clock, setOf(listener))
        txRepo = RoomTransactionRepository(db.transactionDao())
        val group = categories.create(NewCategory("Food & Drinks", null, "restaurant", "cat_orange"))
        food = categories.create(NewCategory("Restaurant", group, "restaurant", "cat_orange"))
        fuel = categories.create(NewCategory("Fuel", null, "local_gas_station", "cat_blue"))
        listener.events.clear()
    }

    @After fun tearDown() = db.close()

    private fun draft(
        rupees: Long = 450,
        category: CategoryId = food,
        at: LocalDateTime = LocalDateTime.of(2026, 12, 17, 13, 0),
        zone: ZoneId = karachi,
        note: String? = null,
    ) = ExpenseDraft(rupees * 100, category, at, zone, note, TransactionSource.APP)

    @Test fun addStampsIdsTimesAndOffset() = runTest {
        val id = writer.addExpense(draft(note = "  chicken   karahi "))
        val tx = txRepo.get(id)!!
        assertThat(tx.amountMinor).isEqualTo(45_000)
        assertThat(tx.currency).isEqualTo("PKR")
        assertThat(tx.utcOffsetMinutes).isEqualTo(300)
        assertThat(tx.localDate).isEqualTo(LocalDate.of(2026, 12, 17))
        assertThat(tx.occurredAt).isEqualTo(Instant.parse("2026-12-17T08:00:00Z"))
        assertThat(tx.note).isEqualTo("chicken karahi")
        assertThat(tx.createdAt).isEqualTo(clock.instant())
        assertThat(tx.source).isEqualTo(TransactionSource.APP)
        assertThat(java.util.UUID.fromString(id.value).version()).isEqualTo(7)
        assertThat(listener.events).containsExactly(ChangeReason.EXPENSE_ADDED)
    }

    @Test fun localDateFollowsTheZoneWhereItHappened() = runTest {
        // 00:30 in Dubai on the 18th is still the 18th locally, even though it is the 17th in UTC.
        val id = writer.addExpense(draft(at = LocalDateTime.of(2026, 12, 18, 0, 30), zone = ZoneId.of("Asia/Dubai")))
        val tx = txRepo.get(id)!!
        assertThat(tx.localDate).isEqualTo(LocalDate.of(2026, 12, 18))
        assertThat(tx.utcOffsetMinutes).isEqualTo(240)
        assertThat(tx.localDateTime).isEqualTo(LocalDateTime.of(2026, 12, 18, 0, 30))
    }

    @Test fun rejectsInvalidInput() = runTest {
        assertThat(runCatching { writer.addExpense(draft(rupees = 0)) }.exceptionOrNull()).isInstanceOf(LedgerError.InvalidAmount::class.java)
        assertThat(runCatching { writer.addExpense(draft(category = CategoryId("nope"))) }.exceptionOrNull())
            .isInstanceOf(LedgerError.UnknownCategory::class.java)
        assertThat(runCatching { writer.addExpense(draft(note = "x".repeat(501))) }.exceptionOrNull())
            .isInstanceOf(LedgerError.NoteTooLong::class.java)
        assertThat(txRepo.countAll()).isEqualTo(0)
        assertThat(listener.events).isEmpty()
    }

    @Test fun archivedCategoryCannotBeUsedForNewExpensesButEditsMayKeepIt() = runTest {
        val id = writer.addExpense(draft(category = fuel))
        categories.archive(fuel)
        assertThat(runCatching { writer.addExpense(draft(category = fuel)) }.exceptionOrNull())
            .isInstanceOf(LedgerError.CategoryNotPickable::class.java)
        writer.updateExpense(id, draft(category = fuel, rupees = 600)) // keeps its archived category
        assertThat(txRepo.get(id)!!.amountMinor).isEqualTo(60_000)
    }

    @Test fun updateKeepsCreationMetadataAndUpdatesRollup() = runTest {
        val id = writer.addExpense(draft())
        val created = txRepo.get(id)!!
        clock.fixedInstant = clock.fixedInstant.plusSeconds(60)
        writer.updateExpense(id, draft(rupees = 500, category = fuel, at = LocalDateTime.of(2026, 12, 16, 21, 0)))
        val updated = txRepo.get(id)!!
        assertThat(updated.createdAt).isEqualTo(created.createdAt)
        assertThat(updated.updatedAt).isEqualTo(clock.instant())
        assertThat(updated.source).isEqualTo(created.source)
        val summary = RoomSummaryRepository(db, db.summaryDao())
        val daily = summary.daily(DateRange(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31)))
        assertThat(daily.single().categoryId).isEqualTo(fuel)
        assertThat(daily.single().date).isEqualTo(LocalDate.of(2026, 12, 16))
        assertThat(summary.verify()).isTrue()
    }

    @Test fun deleteAndRestoreAreIdempotent() = runTest {
        val id = writer.addExpense(draft())
        writer.delete(id)
        writer.delete(id)
        assertThat(txRepo.get(id)!!.isDeleted).isTrue()
        assertThat(runCatching { writer.updateExpense(id, draft()) }.exceptionOrNull()).isInstanceOf(LedgerError.NotFound::class.java)
        writer.restore(id)
        writer.restore(id)
        assertThat(txRepo.get(id)!!.isDeleted).isFalse()
        assertThat(listener.events).containsExactly(
            ChangeReason.EXPENSE_ADDED,
            ChangeReason.EXPENSE_DELETED,
            ChangeReason.EXPENSE_RESTORED,
        ).inOrder()
        assertThat(runCatching { writer.delete(TransactionId("missing")) }.exceptionOrNull()).isInstanceOf(LedgerError.NotFound::class.java)
    }

    @Test fun usageSamplesUseLocalWallClock() = runTest {
        writer.addExpense(draft(at = LocalDateTime.of(2026, 12, 17, 23, 45)))
        val samples = RoomUsageRepository(db.transactionDao()).samplesSince(LocalDate.of(2026, 1, 1))
        assertThat(samples.single().at).isEqualTo(LocalDateTime.of(2026, 12, 17, 23, 45))
    }

    @Test fun categoryRules() = runTest {
        val group = categories.create(NewCategory("Transport", null, "commute", "cat_blue"))
        categories.create(NewCategory("Parking", group, "local_parking", "cat_blue"))
        assertThat(runCatching { categories.create(NewCategory(" parking ", group, "x", "y")) }.exceptionOrNull())
            .isInstanceOf(CategoryError.DuplicateName::class.java)
        // Same name under a different parent is fine.
        categories.create(NewCategory("Parking", fuel, "local_parking", "cat_blue"))
        val child = categories.create(NewCategory("Taxi", group, "local_taxi", "cat_blue"))
        assertThat(runCatching { categories.create(NewCategory("Too deep", child, "x", "y")) }.exceptionOrNull())
            .isInstanceOf(CategoryError.TooDeep::class.java)
        assertThat(runCatching { categories.create(NewCategory("   ", null, "x", "y")) }.exceptionOrNull())
            .isInstanceOf(CategoryError.BlankName::class.java)
        assertThat(runCatching { categories.rename(child, "parking") }.exceptionOrNull())
            .isInstanceOf(CategoryError.DuplicateName::class.java)
        categories.rename(child, "Careem")
        assertThat(db.categoryDao().get(child.value)!!.name).isEqualTo("Careem")
    }
}
