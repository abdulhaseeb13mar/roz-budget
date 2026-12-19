package app.rozbudget.core.data.di

import app.rozbudget.core.data.repository.RoomCategoryRepository
import app.rozbudget.core.data.repository.RoomCategorySeeder
import app.rozbudget.core.data.repository.RoomCategoryWriter
import app.rozbudget.core.data.repository.RoomLedgerWriter
import app.rozbudget.core.data.repository.RoomSummaryRepository
import app.rozbudget.core.data.repository.RoomTransactionRepository
import app.rozbudget.core.data.repository.RoomUsageRepository
import app.rozbudget.core.domain.category.CategorySeeder
import app.rozbudget.core.domain.di.ApplicationScope
import app.rozbudget.core.domain.di.ComputeDispatcher
import app.rozbudget.core.domain.ledger.LedgerChangeListener
import app.rozbudget.core.domain.ledger.LedgerWriter
import app.rozbudget.core.domain.repository.CategoryRepository
import app.rozbudget.core.domain.repository.CategoryWriter
import app.rozbudget.core.domain.repository.SummaryRepository
import app.rozbudget.core.domain.repository.TransactionRepository
import app.rozbudget.core.domain.repository.UsageRepository
import app.rozbudget.core.domain.time.AppClock
import app.rozbudget.core.domain.time.SystemClock
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.Multibinds
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class DataModule {
    @Binds abstract fun categoryRepository(impl: RoomCategoryRepository): CategoryRepository

    @Binds abstract fun transactionRepository(impl: RoomTransactionRepository): TransactionRepository

    @Binds abstract fun summaryRepository(impl: RoomSummaryRepository): SummaryRepository

    @Binds abstract fun usageRepository(impl: RoomUsageRepository): UsageRepository

    @Binds abstract fun ledgerWriter(impl: RoomLedgerWriter): LedgerWriter

    @Binds abstract fun crashLog(impl: app.rozbudget.core.data.diagnostics.FileCrashLog): app.rozbudget.core.domain.diagnostics.CrashLog

    @Binds abstract fun dataEraser(impl: app.rozbudget.core.data.diagnostics.AppDataEraser): app.rozbudget.core.domain.diagnostics.DataEraser

    @Binds abstract fun categoryWriter(impl: RoomCategoryWriter): CategoryWriter

    @Binds abstract fun categorySeeder(impl: RoomCategorySeeder): CategorySeeder

    @Multibinds abstract fun ledgerChangeListeners(): Set<LedgerChangeListener>

    companion object {
        @Provides fun clock(): AppClock = SystemClock

        @Provides @ComputeDispatcher
        fun computeDispatcher(): CoroutineDispatcher = Dispatchers.Default

        @Provides @Singleton @ApplicationScope
        fun applicationScope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    }
}
