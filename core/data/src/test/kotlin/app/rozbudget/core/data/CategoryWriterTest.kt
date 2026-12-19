package app.rozbudget.core.data

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.rozbudget.core.data.mapper.toModel
import app.rozbudget.core.data.repository.RoomCategoryWriter
import app.rozbudget.core.data.repository.RoomLedgerWriter
import app.rozbudget.core.database.DatabaseFactory
import app.rozbudget.core.database.RozBudgetDatabase
import app.rozbudget.core.domain.ledger.ChangeReason
import app.rozbudget.core.domain.ledger.ExpenseDraft
import app.rozbudget.core.domain.ledger.LedgerError
import app.rozbudget.core.domain.repository.CategoryError
import app.rozbudget.core.domain.repository.NewCategory
import app.rozbudget.core.domain.time.FixedClock
import app.rozbudget.core.model.Category
import app.rozbudget.core.model.CategoryId
import app.rozbudget.core.model.TransactionId
import app.rozbudget.core.model.TransactionSource
import app.rozbudget.core.testing.FakeSettingsRepository
import app.rozbudget.core.testing.RecordingLedgerListener
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDateTime
import java.time.ZoneId

@RunWith(AndroidJUnit4::class)
class CategoryWriterTest {
    private lateinit var db: RozBudgetDatabase
    private val karachi = ZoneId.of("Asia/Karachi")
    private val clock = FixedClock.at(LocalDateTime.of(2026, 12, 18, 12, 0), karachi)
    private val listener = RecordingLedgerListener()
    private lateinit var writer: RoomCategoryWriter
    private lateinit var ledger: RoomLedgerWriter

    private var food = CategoryId("")
    private var restaurants = CategoryId("")
    private var cafe = CategoryId("")
    private var transport = CategoryId("")
    private var fuel = CategoryId("")
    private var taxi = CategoryId("")

    @Before fun setUp() = runTest {
        db = DatabaseFactory.inMemory(ApplicationProvider.getApplicationContext())
        writer = RoomCategoryWriter(db, clock, setOf(listener))
        ledger = RoomLedgerWriter(db, FakeSettingsRepository(), clock, setOf(listener))
        food = writer.create(NewCategory("Food & Drinks", null, "restaurant", "cat_orange"))
        restaurants = writer.create(NewCategory("Restaurants", food, "restaurant", "cat_orange"))
        cafe = writer.create(NewCategory("Cafe", food, "local_cafe", "cat_amber"))
        transport = writer.create(NewCategory("Transport", null, "commute", "cat_sky"))
        fuel = writer.create(NewCategory("Fuel", transport, "local_gas_station", "cat_sky"))
        taxi = writer.create(NewCategory("Taxi", transport, "local_taxi", "cat_sky"))
        listener.events.clear()
    }

    @After fun tearDown() = db.close()

    private suspend fun add(category: CategoryId, rupees: Long = 100, day: Int = 10): TransactionId = ledger.addExpense(
        ExpenseDraft(rupees * 100, category, LocalDateTime.of(2026, 12, day, 13, 0), karachi, null, TransactionSource.APP),
    )

    private suspend fun cat(id: CategoryId): Category = db.categoryDao().get(id.value)!!.toModel()
    private suspend fun categoryOf(id: TransactionId) = CategoryId(db.transactionDao().get(id.value)!!.categoryId)
    private suspend fun summariesExact() = assertThat(db.summaryDao().mismatchCount()).isEqualTo(0)

    // ---- create / edit ---------------------------------------------------------------------

    @Test fun namesAreUniqueWithinAGroupIgnoringCaseAndSpaces() = runTest {
        assertThrows(CategoryError.DuplicateName::class.java) { kotlinx.coroutines.runBlocking { writer.create(NewCategory("  cafe ", food, "x", "y")) } }
        // The same name in another group is fine.
        writer.create(NewCategory("Cafe", transport, "local_cafe", "cat_amber"))
        assertThrows(CategoryError.DuplicateName::class.java) { kotlinx.coroutines.runBlocking { writer.edit(cafe, "RESTAURANTS", "x", "y") } }
    }

    @Test fun editChangesNameIconAndColourAndSkipsNoOps() = runTest {
        writer.edit(cafe, " Coffee   shops ", "coffee", "cat_red")
        val c = cat(cafe)
        assertThat(c.name).isEqualTo("Coffee shops")
        assertThat(c.iconKey).isEqualTo("coffee")
        assertThat(c.colorKey).isEqualTo("cat_red")
        assertThat(listener.events).containsExactly(ChangeReason.CATEGORIES_CHANGED)
        writer.edit(cafe, "Coffee shops", "coffee", "cat_red")
        assertThat(listener.events).hasSize(1)
    }

    @Test fun aSubcategoryCannotHaveChildren() = runTest {
        assertThrows(CategoryError.TooDeep::class.java) { kotlinx.coroutines.runBlocking { writer.create(NewCategory("Espresso", cafe, "x", "y")) } }
    }

    // ---- move / reorder --------------------------------------------------------------------

    @Test fun movingACategoryTakesItsHistoryAndUndoPutsItBack() = runTest {
        val tx = add(cafe)
        val undo = writer.move(cafe, transport)
        assertThat(cat(cafe).parentId).isEqualTo(transport)
        assertThat(cat(cafe).sortOrder).isEqualTo(2)
        assertThat(categoryOf(tx)).isEqualTo(cafe)
        writer.undo(undo)
        assertThat(cat(cafe).parentId).isEqualTo(food)
        assertThat(cat(cafe).sortOrder).isEqualTo(1)
    }

    @Test fun aCategoryMovedToTheTopBecomesAGroup() = runTest {
        writer.move(fuel, null)
        assertThat(cat(fuel).isGroup).isTrue()
    }

    @Test fun aGroupWithCategoriesCannotGoInsideAnotherGroup() = runTest {
        assertThrows(CategoryError.InvalidMove::class.java) { kotlinx.coroutines.runBlocking { writer.move(transport, food) } }
        assertThrows(CategoryError.InvalidMove::class.java) { kotlinx.coroutines.runBlocking { writer.move(cafe, restaurants) } }
        assertThrows(CategoryError.InvalidMove::class.java) { kotlinx.coroutines.runBlocking { writer.move(food, food) } }
    }

    @Test fun anEmptyGroupMovesWithItsHiddenRowsSoNothingIsThreeLevelsDeep() = runTest {
        val pets = writer.create(NewCategory("Pets", null, "pets", "cat_teal"))
        val vet = writer.create(NewCategory("Vet", pets, "pets", "cat_teal"))
        writer.delete(vet) // a tombstone still has pets as its parent
        writer.move(pets, food)
        assertThat(cat(pets).parentId).isEqualTo(food)
        assertThat(cat(vet).parentId).isEqualTo(food)
        val all = db.categoryDao().getAllIncludingDeleted()
        val parents = all.associate { it.id to it.parentId }
        assertThat(all.filter { c -> c.parentId != null && parents[c.parentId] != null }).isEmpty()
    }

    @Test fun movingIntoAGroupWithTheSameNameIsRefused() = runTest {
        writer.create(NewCategory("Cafe", transport, "local_cafe", "cat_amber"))
        assertThrows(CategoryError.DuplicateName::class.java) { kotlinx.coroutines.runBlocking { writer.move(cafe, transport) } }
    }

    @Test fun reorderSetsTheOrderOfSiblings() = runTest {
        writer.reorder(food, listOf(cafe, restaurants))
        assertThat(cat(cafe).sortOrder).isEqualTo(0)
        assertThat(cat(restaurants).sortOrder).isEqualTo(1)
        writer.reorder(null, listOf(transport, food))
        assertThat(cat(transport).sortOrder).isEqualTo(0)
    }

    // ---- merge -----------------------------------------------------------------------------

    @Test fun mergeMovesEveryRecordAndKeepsSummariesExact() = runTest {
        val a = add(cafe, 300)
        val b = add(cafe, 200, day = 11)
        ledger.delete(b) // a deleted record follows too, so restoring it later lands in the target
        val c = add(restaurants, 1_000)
        val result = writer.merge(cafe, restaurants)
        assertThat(result.movedRecords).isEqualTo(2)
        assertThat(categoryOf(a)).isEqualTo(restaurants)
        assertThat(categoryOf(b)).isEqualTo(restaurants)
        assertThat(categoryOf(c)).isEqualTo(restaurants)
        assertThat(cat(cafe).mergedIntoId).isEqualTo(restaurants)
        assertThat(cat(cafe).isPickable).isFalse()
        summariesExact()
        // A retired name can be used again.
        writer.create(NewCategory("Cafe", food, "local_cafe", "cat_amber"))
    }

    @Test fun undoMergePutsCategoriesAndRecordsBackExactly() = runTest {
        val a = add(cafe, 300)
        val before = cat(cafe)
        val result = writer.merge(cafe, restaurants)
        writer.undo(result.undo)
        assertThat(categoryOf(a)).isEqualTo(cafe)
        val after = cat(cafe)
        assertThat(after.copy(updatedAt = before.updatedAt)).isEqualTo(before)
        assertThat(after.updatedAt).isAtLeast(before.updatedAt)
        summariesExact()
    }

    @Test fun undoMergeLeavesRecordsEditedSinceAlone() = runTest {
        val a = add(cafe, 300)
        val b = add(cafe, 400)
        val result = writer.merge(cafe, restaurants)
        ledger.recategorize(listOf(b), fuel)
        writer.undo(result.undo)
        assertThat(categoryOf(a)).isEqualTo(cafe)
        assertThat(categoryOf(b)).isEqualTo(fuel)
    }

    @Test fun mergingAGroupMovesItsCategoriesAndMergesSameNamedOnes() = runTest {
        val eatingOut = writer.create(NewCategory("Eating out", null, "restaurant", "cat_red"))
        val eoCafe = writer.create(NewCategory("cafe", eatingOut, "local_cafe", "cat_red"))
        val street = writer.create(NewCategory("Street food", eatingOut, "fastfood", "cat_red"))
        val x = add(eoCafe, 150)
        val y = add(eatingOut, 50)
        val result = writer.merge(eatingOut, food)
        assertThat(result.movedCategories).isEqualTo(2)
        assertThat(categoryOf(x)).isEqualTo(cafe) // merged into the same-named category
        assertThat(categoryOf(y)).isEqualTo(food)
        assertThat(cat(eoCafe).mergedIntoId).isEqualTo(cafe)
        assertThat(cat(street).parentId).isEqualTo(food)
        assertThat(cat(eatingOut).mergedIntoId).isEqualTo(food)
        summariesExact()
        writer.undo(result.undo)
        assertThat(cat(street).parentId).isEqualTo(eatingOut)
        assertThat(cat(eoCafe).mergedIntoId).isNull()
        assertThat(categoryOf(x)).isEqualTo(eoCafe)
        assertThat(categoryOf(y)).isEqualTo(eatingOut)
        summariesExact()
    }

    @Test fun mergesThatWouldBreakTheTreeAreRefused() = runTest {
        assertThrows(CategoryError.InvalidMerge::class.java) { kotlinx.coroutines.runBlocking { writer.merge(cafe, cafe) } }
        assertThrows(CategoryError.InvalidMerge::class.java) { kotlinx.coroutines.runBlocking { writer.merge(food, cafe) } }
        assertThrows(CategoryError.HasChildren::class.java) { kotlinx.coroutines.runBlocking { writer.merge(food, fuel) } }
        writer.merge(cafe, restaurants)
        assertThrows(CategoryError.NotFound::class.java) { kotlinx.coroutines.runBlocking { writer.merge(fuel, cafe) } }
    }

    @Test fun aCategoryCanMergeIntoItsOwnGroup() = runTest {
        val a = add(taxi)
        writer.merge(taxi, transport)
        assertThat(categoryOf(a)).isEqualTo(transport)
        summariesExact()
    }

    // ---- delete ----------------------------------------------------------------------------

    @Test fun onlyUnusedCategoriesCanBeDeleted() = runTest {
        add(cafe)
        add(cafe)
        val inUse = assertThrows(CategoryError.InUse::class.java) { kotlinx.coroutines.runBlocking { writer.delete(cafe) } }
        assertThat(inUse.expenses).isEqualTo(2)
        assertThrows(CategoryError.HasChildren::class.java) { kotlinx.coroutines.runBlocking { writer.delete(transport) } }
        writer.merge(taxi, fuel)
        assertThrows(CategoryError.InUse::class.java) { kotlinx.coroutines.runBlocking { writer.delete(fuel) } }

        val undo = writer.delete(restaurants)
        assertThat(cat(restaurants).isDeleted).isTrue()
        writer.create(NewCategory("Restaurants", food, "restaurant", "cat_orange")) // name free again
        writer.delete(CategoryId(db.categoryDao().getActive().single { it.name == "Restaurants" }.id))
        writer.undo(undo)
        assertThat(cat(restaurants).isDeleted).isFalse()
    }

    @Test fun restoringARecordBringsBackItsDeletedCategory() = runTest {
        val pets = writer.create(NewCategory("Pets", null, "pets", "cat_teal"))
        val vet = writer.create(NewCategory("Vet", pets, "pets", "cat_teal"))
        val tx = add(vet)
        ledger.delete(tx)
        writer.delete(vet) // allowed: its only record is deleted
        writer.delete(pets)
        ledger.restore(tx)
        assertThat(cat(vet).isDeleted).isFalse()
        assertThat(cat(pets).isDeleted).isFalse()
        summariesExact()
    }

    // ---- bulk edits ------------------------------------------------------------------------

    @Test fun bulkRecategorizeMovesOnlyLiveRecordsAndUndoes() = runTest {
        val a = add(cafe, 100)
        val b = add(restaurants, 200)
        val c = add(fuel, 300)
        val gone = add(cafe, 400)
        ledger.delete(gone)
        listener.events.clear()
        val moves = ledger.recategorize(listOf(a, b, c, gone, a), taxi)
        assertThat(moves.map { it.id }).containsExactly(a, b, c)
        assertThat(listOf(a, b, c).map { categoryOf(it) }).containsExactly(taxi, taxi, taxi)
        assertThat(categoryOf(gone)).isEqualTo(cafe)
        assertThat(listener.events).containsExactly(ChangeReason.EXPENSE_UPDATED)
        summariesExact()
        ledger.undoRecategorize(moves)
        assertThat(listOf(a, b, c).map { categoryOf(it) }).containsExactly(cafe, restaurants, fuel).inOrder()
        summariesExact()
    }

    @Test fun bulkRecategorizeIntoAnArchivedCategoryIsRefused() = runTest {
        val a = add(cafe)
        writer.archive(taxi)
        assertThrows(LedgerError.CategoryNotPickable::class.java) { kotlinx.coroutines.runBlocking { ledger.recategorize(listOf(a), taxi) } }
    }

    @Test fun bulkDeleteAndRestoreCountOnlyRealChanges() = runTest {
        val ids = (1..5).map { add(cafe, it.toLong(), day = it) }
        assertThat(ledger.deleteAll(ids.take(3))).isEqualTo(3)
        assertThat(ledger.deleteAll(ids)).isEqualTo(2)
        assertThat(db.transactionDao().countActiveExpenses()).isEqualTo(0)
        summariesExact()
        assertThat(ledger.restoreAll(ids.take(4))).isEqualTo(4)
        assertThat(db.transactionDao().countActiveExpenses()).isEqualTo(4)
        summariesExact()
    }

    @Test fun manyRecordsMoveInChunks() = runTest {
        val ids = (1..1_200).map { add(cafe, it.toLong(), day = 1 + it % 28) }
        val moves = ledger.recategorize(ids, fuel)
        assertThat(moves).hasSize(1_200)
        val result = writer.merge(fuel, taxi)
        assertThat(result.movedRecords).isEqualTo(1_200)
        writer.undo(result.undo)
        ledger.undoRecategorize(moves)
        assertThat(db.transactionDao().countActiveInCategory(cafe.value)).isEqualTo(1_200)
        summariesExact()
    }
}
