package app.spendly.core.backup.di

import app.spendly.core.backup.CacheShareableFiles
import app.spendly.core.backup.DeviceSnapshotWriter
import app.spendly.core.backup.RoomBackupService
import app.spendly.core.domain.backup.BackupService
import app.spendly.core.domain.export.ShareableFiles
import app.spendly.core.domain.ledger.LedgerChangeListener
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

@Module
@InstallIn(SingletonComponent::class)
abstract class BackupModule {
    @Binds
    abstract fun shareableFiles(impl: CacheShareableFiles): ShareableFiles

    @Binds
    abstract fun backupService(impl: RoomBackupService): BackupService

    @Binds
    @IntoSet
    abstract fun snapshotWriter(writer: DeviceSnapshotWriter): LedgerChangeListener
}
