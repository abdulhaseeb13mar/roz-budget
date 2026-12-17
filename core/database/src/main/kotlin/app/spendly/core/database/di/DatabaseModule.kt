package app.spendly.core.database.di

import android.content.Context
import app.spendly.core.database.DatabaseFactory
import app.spendly.core.database.SpendlyDatabase
import app.spendly.core.database.dao.CategoryDao
import app.spendly.core.database.dao.ImportBatchDao
import app.spendly.core.database.dao.SummaryDao
import app.spendly.core.database.dao.TransactionDao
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
    fun database(@ApplicationContext context: Context): SpendlyDatabase = DatabaseFactory.create(context)

    @Provides fun categoryDao(db: SpendlyDatabase): CategoryDao = db.categoryDao()

    @Provides fun transactionDao(db: SpendlyDatabase): TransactionDao = db.transactionDao()

    @Provides fun summaryDao(db: SpendlyDatabase): SummaryDao = db.summaryDao()

    @Provides fun importBatchDao(db: SpendlyDatabase): ImportBatchDao = db.importBatchDao()
}
