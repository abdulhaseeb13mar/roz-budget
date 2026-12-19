package app.rozbudget.core.backup.di

import app.rozbudget.core.backup.CacheShareableFiles
import app.rozbudget.core.backup.DeviceSnapshotWriter
import app.rozbudget.core.backup.RoomBackupService
import app.rozbudget.core.domain.backup.BackupService
import app.rozbudget.core.domain.export.ShareableFiles
import app.rozbudget.core.domain.ledger.LedgerChangeListener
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
