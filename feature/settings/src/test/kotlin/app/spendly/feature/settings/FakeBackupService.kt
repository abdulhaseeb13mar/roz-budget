package app.spendly.feature.settings

import app.spendly.core.domain.backup.BackupImportOutcome
import app.spendly.core.domain.backup.BackupImportPreview
import app.spendly.core.domain.backup.BackupService
import app.spendly.core.domain.backup.BackupSummary
import app.spendly.core.domain.backup.CreatedBackup
import app.spendly.core.domain.backup.ExportedBackup
import app.spendly.core.domain.backup.RestoreOutcome
import java.time.Instant

internal class FakeBackupService(var safety: BackupSummary? = null) : BackupService {
    override suspend fun exportForSharing() =
        ExportedBackup("content://x/spendly-backup.spendly", "spendly-backup.spendly", 10, BackupSummary(Instant.EPOCH, "0.1.0", 3, 42))
    override suspend fun createBackup(): CreatedBackup = error("unused")
    override suspend fun previousInstallSnapshot(): BackupSummary? = null
    override suspend fun restorePreviousInstall(): RestoreOutcome = error("unused")
    override suspend fun inspectFile(uri: String): BackupImportPreview = error("unused")
    override suspend fun importFile(preview: BackupImportPreview, replace: Boolean): BackupImportOutcome = error("unused")
    override suspend fun safetyCopy(): BackupSummary? = safety
    override suspend fun undoReplace(): BackupImportOutcome = error("unused")
}

internal class FakeCrashLog(var crashes: Int = 0) : app.spendly.core.domain.diagnostics.CrashLog {
    override suspend fun count() = crashes
    override suspend fun export() = if (crashes ==
        0
    ) {
        null
    } else {
        app.spendly.core.domain.diagnostics.SharedFile("content://x/log.txt", "spendly-crash-log.txt", "text/plain")
    }
    override suspend fun clear() {
        crashes = 0
    }
}

internal class FakeEraser : app.spendly.core.domain.diagnostics.DataEraser {
    var erased = false
    override suspend fun eraseEverything() {
        erased = true
    }
}
