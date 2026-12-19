package app.rozbudget.core.domain.summary

import app.rozbudget.core.model.CategoryTree
import app.rozbudget.core.model.DailyCategoryTotal
import app.rozbudget.core.model.DateRange

/** One slice of a month donut: a group (or an ungrouped category), or "Other". */
data class Slice(val name: String, val colorKey: String, val share: Float, val totalMinor: Long)

/** The month donut on Home and on the widget: the top groups by spend plus "Other". */
object CategoryShares {
    const val OTHER = "Other"
    const val OTHER_COLOR = "cat_slate"

    fun of(daily: List<DailyCategoryTotal>, range: DateRange, tree: CategoryTree, keep: Int = 5): List<Slice> {
        val groups = SummaryCalculator.rollUpToGroups(SummaryCalculator.byCategory(daily, range), tree)
        val total = groups.sumOf { it.totalMinor }
        if (total <= 0) return emptyList()
        val (top, other) = SummaryCalculator.topWithOther(groups, keep)
        return buildList {
            top.forEach { t ->
                val c = tree[t.categoryId]
                add(Slice(c?.name ?: "?", c?.colorKey ?: OTHER_COLOR, t.share(total).toFloat(), t.totalMinor))
            }
            if (other > 0) add(Slice(OTHER, OTHER_COLOR, (other.toDouble() / total).toFloat(), other))
        }
    }
}
