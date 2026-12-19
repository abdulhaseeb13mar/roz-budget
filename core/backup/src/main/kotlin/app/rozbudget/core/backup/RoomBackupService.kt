package app.rozbudget.core.backup

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import app.rozbudget.core.database.RozBudgetDatabase
import app.rozbudget.core.domain.AppInfo
import app.rozbudget.core.domain.backup.BackupException
import app.rozbudget.core.domain.backup.BackupGroup
import app.rozbudget.core.domain.backup.BackupImportOutcome
import app.rozbudget.core.domain.backup.BackupImportPreview
import app.rozbudget.core.domain.backup.BackupService
import app.rozbudget.core.domain.backup.BackupSummary
import app.rozbudget.core.domain.backup.CreatedBackup
import app.rozbudget.core.domain.backup.ExportedBackup
import app.rozbudget.core.domain.backup.ImportMode
import app.rozbudget.core.domain.backup.RestoreOutcome
import app.rozbudget.core.domain.repository.SummaryRepository
import app.rozbudget.core.domain.time.AppClock
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import javax.inject.Inject

class RoomBackupService @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val snapshots: LedgerSnapshots,
    private val store: DeviceSnapshotStore,
    private val writer: DeviceSnapshotWriter,
    private val safety: SafetyCopyStore,
    private val summaries: SummaryRepository,
    private val appInfo: AppInfo,
    private val clock: AppClock,
) : BackupService {

    override suspend fun exportForSharing(): ExportedBackup {
        val backup = createBackup()
        val file = withContext(Dispatchers.IO) {
            val dir = File(context.cacheDir, EXPORTS).apply { mkdirs() }
            dir.listFiles()?.forEach { it.delete() } // only the newest export is kept
            File(dir, backup.fileName).apply { writeBytes(backup.bytes) }
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.backupfiles", file)
        return ExportedBackup(uri.toString(), backup.fileName, backup.bytes.size.toLong(), backup.summary)
    }

    override suspend fun createBackup(): CreatedBackup {
        val data = snapshots.capture()
        val now = clock.instant()
        val bytes = withContext(Dispatchers.Default) { BackupCodec.encode(data, RozBudgetDatabase.VERSION, appInfo.versionName, now) }
        val manifest = BackupCodec.readManifest(bytes)
        val name = "$BACKUP_FILE_PREFIX${LocalDateTime.ofInstant(now, clock.zone()).format(FILE_TIME)}.$BACKUP_EXTENSION"
        return CreatedBackup(bytes, name, manifest.dataSha256, manifest.toSummary())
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

    override suspend fun inspectFile(uri: String): BackupImportPreview {
        val (name, bytes) = read(uri)
        val decoded = withContext(Dispatchers.Default) { BackupCodec.decode(bytes) }
        val data = decoded.data
        val restore = !snapshots.hasTransactions()
        val plan = if (restore) null else snapshots.planMerge(data)

        val live = data.transactions.filter { it.deletedAt == null }
        val expenses = live.filter { it.type == EXPENSE }
        val categories = data.categories.filter { it.deletedAt == null && it.mergedIntoId == null }
        val groups = categories.filter { it.parentId == null }.sortedWith(compareBy({ it.sortOrder }, { it.name.lowercase() })).map { g ->
            BackupGroup(g.name, categories.filter { it.parentId == g.id }.sortedWith(compareBy({ it.sortOrder }, { it.name.lowercase() })).map { it.name })
        }
        return BackupImportPreview(
            uri = uri,
            fileName = name,
            fingerprint = decoded.manifest.dataSha256,
            summary = decoded.summary,
            expenses = expenses.size,
            expenseTotalMinor = expenses.sumOf { it.amountMinor },
            hiddenIncome = live.count { it.type != EXPENSE },
            firstDate = expenses.minOfOrNull { it.localDate }?.let(LocalDate::ofEpochDay),
            lastDate = expenses.maxOfOrNull { it.localDate }?.let(LocalDate::ofEpochDay),
            groups = groups,
            categoryCount = categories.count { it.parentId != null },
            mode = if (restore) ImportMode.RESTORE else ImportMode.MERGE,
            newRecords = plan?.transactionInserts?.size ?: data.transactions.size,
            updatedRecords = plan?.transactionUpdates?.size ?: 0,
            unchangedRecords = plan?.transactionsUnchanged ?: 0,
            newCategories = plan?.categoryInserts?.size ?: data.categories.size,
            currentExpenses = if (restore) 0 else snapshots.activeExpenses(),
        )
    }

    override suspend fun importFile(preview: BackupImportPreview, replace: Boolean): BackupImportOutcome {
        val (_, bytes) = read(preview.uri)
        val decoded = withContext(Dispatchers.Default) { BackupCodec.decode(bytes) }
        if (decoded.manifest.dataSha256 != preview.fingerprint) {
            throw BackupException("The file changed after it was checked. Choose it again.")
        }
        val data = decoded.data
        return if (!snapshots.hasTransactions()) {
            snapshots.restoreIntoEmpty(data)
            wholeOutcome(ImportMode.RESTORE, data)
        } else if (replace) {
            keepSafetyCopy()
            snapshots.replaceAll(data)
            wholeOutcome(ImportMode.REPLACE, data)
        } else {
            val plan = snapshots.merge(data)
            val written = (plan.transactionInserts + plan.transactionUpdates).mapTo(HashSet()) { it.id }
            BackupImportOutcome(
                mode = ImportMode.MERGE,
                inserted = plan.transactionInserts.size,
                updated = plan.transactionUpdates.size,
                unchanged = plan.transactionsUnchanged,
                categoriesAdded = plan.categoryInserts.size,
                records = data.transactions.size,
                verified = snapshots.verifyRecords(data, written),
                summariesVerified = summaries.verify(),
            )
        }
    }

    override suspend fun safetyCopy(): BackupSummary? = safety.read()?.let { runCatching { BackupCodec.readManifest(it).toSummary() }.getOrNull() }

    override suspend fun undoReplace(): BackupImportOutcome {
        val bytes = safety.read() ?: throw BackupException("There is nothing to put back")
        val data = withContext(Dispatchers.Default) { BackupCodec.decode(bytes) }.data
        snapshots.replaceAll(data)
        val outcome = wholeOutcome(ImportMode.REPLACE, data)
        if (outcome.fullyVerified) safety.delete()
        return outcome
    }

    /** The current data as a backup file, on disk before anything is replaced. */
    private suspend fun keepSafetyCopy() {
        try {
            val bytes = BackupCodec.encode(snapshots.capture(), RozBudgetDatabase.VERSION, appInfo.versionName, clock.instant())
            safety.write(bytes)
        } catch (e: Exception) {
            throw BackupException("Couldn't keep a copy of your current data, so nothing was changed", e)
        }
    }

    private suspend fun wholeOutcome(mode: ImportMode, data: BackupData) = BackupImportOutcome(
        mode = mode,
        inserted = data.transactions.size,
        updated = 0,
        unchanged = 0,
        categoriesAdded = data.categories.size,
        records = data.transactions.size,
        verified = snapshots.verifyRecords(data, data.transactions.mapTo(HashSet()) { it.id }),
        summariesVerified = summaries.verify(),
    )

    /** The picked file's name and bytes. Backups are small (5 years ≈ 200 KB), so 50 MB is a generous cap. */
    private suspend fun read(uri: String): Pair<String?, ByteArray> = withContext(Dispatchers.IO) {
        val parsed = Uri.parse(uri)
        val resolver = context.contentResolver
        val name = runCatching {
            resolver.query(parsed, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull() ?: parsed.lastPathSegment
        val bytes = try {
            resolver.openInputStream(parsed)?.use { input ->
                val out = ByteArrayOutputStream()
                val buffer = ByteArray(64 * 1024)
                var total = 0L
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    total += n
                    if (total > MAX_FILE_BYTES) throw BackupException("This file is too large to be a Roz Budget backup")
                    out.write(buffer, 0, n)
                }
                out.toByteArray()
            } ?: throw BackupException("Couldn't open the file")
        } catch (e: BackupException) {
            throw e
        } catch (e: Exception) {
            throw BackupException("Couldn't read the file", e)
        }
        name to bytes
    }

    internal companion object {
        const val EXPENSE = "EXPENSE"
        const val MAX_FILE_BYTES = 50L * 1024 * 1024
        const val EXPORTS = "exports"
        val FILE_TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HHmm")
    }
}
