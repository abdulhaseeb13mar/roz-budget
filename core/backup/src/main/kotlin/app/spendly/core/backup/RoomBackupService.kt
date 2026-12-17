package app.spendly.core.backup

import android.content.Context
import androidx.core.content.FileProvider
import app.spendly.core.database.SpendlyDatabase
import app.spendly.core.domain.AppInfo
import app.spendly.core.domain.backup.BackupException
import app.spendly.core.domain.backup.BackupService
import app.spendly.core.domain.backup.BackupSummary
import app.spendly.core.domain.backup.ExportedBackup
import app.spendly.core.domain.backup.RestoreOutcome
import app.spendly.core.domain.repository.SummaryRepository
import app.spendly.core.domain.time.AppClock
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import javax.inject.Inject

class RoomBackupService @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val snapshots: LedgerSnapshots,
    private val store: DeviceSnapshotStore,
    private val writer: DeviceSnapshotWriter,
    private val summaries: SummaryRepository,
    private val appInfo: AppInfo,
    private val clock: AppClock,
) : BackupService {

    override suspend fun exportForSharing(): ExportedBackup {
        val data = snapshots.capture()
        val now = clock.instant()
        val bytes = BackupCodec.encode(data, SpendlyDatabase.VERSION, appInfo.versionName, now)
        val name = "spendly-backup-${LocalDateTime.ofInstant(now, clock.zone()).format(FILE_TIME)}.$BACKUP_EXTENSION"
        val file = withContext(Dispatchers.IO) {
            val dir = File(context.cacheDir, EXPORTS).apply { mkdirs() }
            dir.listFiles()?.forEach { it.delete() } // only the newest export is kept
            File(dir, name).apply { writeBytes(bytes) }
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.backupfiles", file)
        return ExportedBackup(uri.toString(), name, bytes.size.toLong(), BackupCodec.readManifest(bytes).toSummary())
    }

    override suspend fun previousInstallSnapshot(): BackupSummary? {
        writer.awaitStarted()
        if (snapshots.hasTransactions()) return null
        val bytes = store.previousInstall() ?: return null
        return runCatching { BackupCodec.readManifest(bytes).toSummary() }.getOrNull()?.takeIf { it.categories > 0 }
    }

    override suspend fun restorePreviousInstall(): RestoreOutcome {
        writer.awaitStarted()
        val bytes = store.previousInstall() ?: throw BackupException("No device backup was found")
        val decoded = withContext(Dispatchers.Default) { BackupCodec.decode(bytes) }
        snapshots.restoreIntoEmpty(decoded.data)
        val verified = summaries.verify()
        // The restored data now lives in the database and the next snapshot; the old file can go.
        if (writer.writeIfChanged() || store.latestSha() != null) store.deletePreviousInstall()
        return RestoreOutcome(decoded.summary.categories, decoded.summary.transactions, verified)
    }

    private companion object {
        const val EXPORTS = "exports"
        val FILE_TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HHmm")
    }
}
