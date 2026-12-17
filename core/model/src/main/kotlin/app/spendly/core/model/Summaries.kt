package app.spendly.core.model

import java.time.LocalDate

/** Expense total of one category on one local date (a row of the daily rollup). */
data class DailyCategoryTotal(
    val date: LocalDate,
    val categoryId: CategoryId,
    val totalMinor: Long,
    val count: Int,
)

data class Totals(
    val totalMinor: Long,
    val count: Int,
    val dayCount: Long,
) {
    val averagePerDayMinor: Long get() = if (dayCount <= 0) 0 else totalMinor / dayCount

    companion object {
        val ZERO = Totals(0, 0, 0)
    }
}

data class PeriodTotal(
    val range: DateRange,
    val totalMinor: Long,
    val count: Int,
)

data class CategoryTotal(
    val categoryId: CategoryId,
    val totalMinor: Long,
    val count: Int,
) {
    fun share(of: Long): Double = if (of <= 0) 0.0 else totalMinor.toDouble() / of
}
