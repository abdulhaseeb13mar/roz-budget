package app.spendly.core.data.di

import app.spendly.core.data.importer.WalletImportServiceImpl
import app.spendly.core.data.repository.RoomCategoryRepository
import app.spendly.core.data.repository.RoomCategorySeeder
import app.spendly.core.data.repository.RoomCategoryWriter
import app.spendly.core.data.repository.RoomLedgerWriter
import app.spendly.core.data.repository.RoomSummaryRepository
import app.spendly.core.data.repository.RoomTransactionRepository
import app.spendly.core.data.repository.RoomUsageRepository
import app.spendly.core.domain.importer.CategorySeeder
import app.spendly.core.domain.importer.WalletImportService
import app.spendly.core.domain.ledger.LedgerChangeListener
import app.spendly.core.domain.ledger.LedgerWriter
import app.spendly.core.domain.repository.CategoryRepository
import app.spendly.core.domain.repository.CategoryWriter
import app.spendly.core.domain.repository.SummaryRepository
import app.spendly.core.domain.repository.TransactionRepository
import app.spendly.core.domain.repository.UsageRepository
import app.spendly.core.domain.time.AppClock
import app.spendly.core.domain.time.SystemClock
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.Multibinds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import javax.inject.Qualifier
import javax.inject.Singleton

/** Application-lifetime scope for fire-and-forget work that must outlive a screen. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class ApplicationScope

@Module
@InstallIn(SingletonComponent::class)
abstract class DataModule {
    @Binds abstract fun categoryRepository(impl: RoomCategoryRepository): CategoryRepository
    @Binds abstract fun transactionRepository(impl: RoomTransactionRepository): TransactionRepository
    @Binds abstract fun summaryRepository(impl: RoomSummaryRepository): SummaryRepository
    @Binds abstract fun usageRepository(impl: RoomUsageRepository): UsageRepository
    @Binds abstract fun ledgerWriter(impl: RoomLedgerWriter): LedgerWriter
    @Binds abstract fun categoryWriter(impl: RoomCategoryWriter): CategoryWriter
    @Binds abstract fun categorySeeder(impl: RoomCategorySeeder): CategorySeeder
    @Binds abstract fun walletImportService(impl: WalletImportServiceImpl): WalletImportService

    @Multibinds abstract fun ledgerChangeListeners(): Set<LedgerChangeListener>

    companion object {
        @Provides fun clock(): AppClock = SystemClock

        @Provides @Singleton @ApplicationScope
        fun applicationScope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    }
}
