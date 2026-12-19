package app.rozbudget.core.database.di

import android.content.Context
import app.rozbudget.core.database.DatabaseFactory
import app.rozbudget.core.database.RozBudgetDatabase
import app.rozbudget.core.database.dao.CategoryDao
import app.rozbudget.core.database.dao.ImportBatchDao
import app.rozbudget.core.database.dao.SummaryDao
import app.rozbudget.core.database.dao.TransactionDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides @Singleton
    fun database(@ApplicationContext context: Context): RozBudgetDatabase = DatabaseFactory.create(context)

    @Provides fun categoryDao(db: RozBudgetDatabase): CategoryDao = db.categoryDao()

    @Provides fun transactionDao(db: RozBudgetDatabase): TransactionDao = db.transactionDao()

    @Provides fun summaryDao(db: RozBudgetDatabase): SummaryDao = db.summaryDao()

    @Provides fun importBatchDao(db: RozBudgetDatabase): ImportBatchDao = db.importBatchDao()
}
