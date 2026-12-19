package app.rozbudget.core.domain.summary

import app.rozbudget.core.model.Category
import app.rozbudget.core.model.CategoryId
import app.rozbudget.core.model.CategoryTree
import app.rozbudget.core.model.DailyCategoryTotal
import app.rozbudget.core.model.DateRange
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class CategorySharesTest {
    private val t0 = Instant.EPOCH
    private val december = DateRange(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31))

    private fun cat(id: String, parent: String? = null, color: String = "cat_$id") =
        Category(CategoryId(id), parent?.let(::CategoryId), id.replaceFirstChar { it.uppercase() }, "category", color, 0, createdAt = t0, updatedAt = t0)

    private fun spend(cat: String, rupees: Long, day: Int = 5) = DailyCategoryTotal(LocalDate.of(2026, 12, day), CategoryId(cat), rupees * 100, 1)

    @Test fun nothingSpentGivesNoSlices() {
        assertThat(CategoryShares.of(emptyList(), december, CategoryTree(emptyList()))).isEmpty()
    }

    @Test fun oneCategoryIsTheWholeDonutUnderItsGroup() {
        val tree = CategoryTree(listOf(cat("food"), cat("rest", "food")))
        val slices = CategoryShares.of(listOf(spend("rest", 1_200), spend("rest", 300, day = 30)), december, tree)
        assertThat(slices).containsExactly(Slice("Food", "cat_food", 1f, 1_500_00))
    }

    @Test fun moreThanFiveGroupsFoldIntoOther() {
        val ids = listOf("a", "b", "c", "d", "e", "f", "g")
        val tree = CategoryTree(ids.map { cat(it) })
        val daily = ids.mapIndexed { i, id -> spend(id, (7 - i) * 100L) } + // a=700 … g=100
            DailyCategoryTotal(LocalDate.of(2026, 11, 30), CategoryId("g"), 99_999_00, 1) // outside the month
        val slices = CategoryShares.of(daily, december, tree)
        assertThat(slices.map { it.name }).containsExactly("A", "B", "C", "D", "E", CategoryShares.OTHER).inOrder()
        assertThat(slices.last().totalMinor).isEqualTo(300_00) // f + g
        assertThat(slices.last().colorKey).isEqualTo(CategoryShares.OTHER_COLOR)
        assertThat(slices.sumOf { it.share.toDouble() }).isWithin(1e-6).of(1.0)
    }
}
