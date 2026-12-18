package app.spendly.core.data.repository

import app.spendly.core.data.mapper.toModel
import app.spendly.core.data.mapper.toSample
import app.spendly.core.database.SpendlyDatabase
import app.spendly.core.database.dao.CategoryDao
import app.spendly.core.database.dao.SummaryDao
import app.spendly.core.database.dao.TransactionDao
import app.spendly.core.database.repairExtras
import app.spendly.core.domain.repository.CategoryRepository
import app.spendly.core.domain.repository.SummaryRepository
import app.spendly.core.domain.repository.TransactionRepository
import app.spendly.core.domain.repository.UsageRepository
import app.spendly.core.domain.suggest.UsageSample
import app.spendly.core.model.Category
import app.spendly.core.model.CategoryId
import app.spendly.core.model.CategoryTotal
import app.spendly.core.model.DailyCategoryTotal
import app.spendly.core.model.DateRange
import app.spendly.core.model.Transaction
import app.spendly.core.model.TransactionId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import javax.inject.Inject

class RoomCategoryRepository @Inject constructor(private val dao: CategoryDao) : CategoryRepository {
    override fun observeAll(): Flow<List<Category>> = dao.observeActive().map { list -> list.map { it.toModel() } }
    override suspend fun getAll(): List<Category> = dao.getActive().map { it.toModel() }
    override suspend fun get(id: CategoryId): Category? = dao.get(id.value)?.toModel()
}

class RoomTransactionRepository @Inject constructor(private val dao: TransactionDao) : TransactionRepository {
    override fun observeExpensesSince(since: LocalDate): Flow<List<Transaction>> =
        dao.observeExpensesSince(since.toEpochDay()).map { list -> list.map { it.toModel() } }

    override fun observeExpenses(range: DateRange): Flow<List<Transaction>> =
        dao.observeExpensesBetween(range.start.toEpochDay(), range.endInclusive.toEpochDay())
            .map { list -> list.map { it.toModel() } }

    override suspend fun expensesSince(since: LocalDate): List<Transaction> = dao.expensesSince(since.toEpochDay()).map { it.toModel() }

    override suspend fun get(id: TransactionId): Transaction? = dao.get(id.value)?.toModel()

    override fun observeDeletedExpenses(): Flow<List<Transaction>> = dao.observeDeletedExpenses().map { list -> list.map { it.toModel() } }
    override fun observe(id: TransactionId): Flow<Transaction?> = dao.observe(id.value).map { it?.toModel() }
    override suspend fun countAll(): Int = dao.countAll()

    override suspend fun expenseDateBounds(): DateRange? {
        val b = dao.expenseDateBounds()
        val first = b.firstDate ?: return null
        val last = b.lastDate ?: return null
        return DateRange(LocalDate.ofEpochDay(first), LocalDate.ofEpochDay(last))
    }
}

class RoomSummaryRepository @Inject constructor(private val db: SpendlyDatabase, private val dao: SummaryDao) : SummaryRepository {
    override fun observeDaily(range: DateRange): Flow<List<DailyCategoryTotal>> =
        dao.observeDaily(range.start.toEpochDay(), range.endInclusive.toEpochDay()).map { rows -> rows.map { it.toModel() } }

    override suspend fun daily(range: DateRange): List<DailyCategoryTotal> =
        dao.daily(range.start.toEpochDay(), range.endInclusive.toEpochDay()).map { it.toModel() }

    override fun observeByCategory(range: DateRange): Flow<List<CategoryTotal>> =
        dao.observeByCategory(range.start.toEpochDay(), range.endInclusive.toEpochDay()).map { rows -> rows.map { it.toModel() } }

    override suspend fun rebuild(): Int = db.repairExtras()
    override suspend fun verify(): Boolean = dao.mismatchCount() == 0
}

class RoomUsageRepository @Inject constructor(private val dao: TransactionDao) : UsageRepository {
    override suspend fun samplesSince(since: LocalDate): List<UsageSample> = dao.usageSince(since.toEpochDay()).map { it.toSample() }
}
