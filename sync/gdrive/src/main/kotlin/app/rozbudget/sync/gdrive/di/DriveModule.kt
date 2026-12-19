package app.rozbudget.sync.gdrive.di

import app.rozbudget.core.domain.AppInfo
import app.rozbudget.core.domain.backup.cloud.CloudBackups
import app.rozbudget.core.domain.ledger.LedgerChangeListener
import app.rozbudget.sync.gdrive.BackupAlerts
import app.rozbudget.sync.gdrive.BackupNotifications
import app.rozbudget.sync.gdrive.CatchUpOnChange
import app.rozbudget.sync.gdrive.DriveFolderName
import app.rozbudget.sync.gdrive.DriveRemote
import app.rozbudget.sync.gdrive.DriveTokens
import app.rozbudget.sync.gdrive.GoogleDriveBackups
import app.rozbudget.sync.gdrive.GoogleDriveTokens
import app.rozbudget.sync.gdrive.HttpDriveRemote
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class DriveModule {
    @Binds abstract fun cloudBackups(impl: GoogleDriveBackups): CloudBackups

    @Binds abstract fun remote(impl: HttpDriveRemote): DriveRemote

    @Binds abstract fun tokens(impl: GoogleDriveTokens): DriveTokens

    @Binds abstract fun alerts(impl: BackupNotifications): BackupAlerts

    @Binds @IntoSet
    abstract fun catchUpOnChange(impl: CatchUpOnChange): LedgerChangeListener

    companion object {
        @Provides @Singleton
        fun http(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .callTimeout(3, TimeUnit.MINUTES)
            .build()

        /** The real app writes to "Roz Budget Backups"; every other build to its own folder, so tests never touch real backups. */
        @Provides
        fun folder(app: AppInfo): DriveFolderName = DriveFolderName(if (app.applicationId == REAL_APP) "Roz Budget Backups" else "Roz Budget Backups (dev)")

        private const val REAL_APP = "app.rozbudget"
    }
}
