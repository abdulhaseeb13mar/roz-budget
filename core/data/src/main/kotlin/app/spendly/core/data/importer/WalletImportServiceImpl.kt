package app.spendly.core.data.importer

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import app.spendly.core.database.SpendlyDatabase
import app.spendly.core.domain.importer.ImportFileException
import app.spendly.core.domain.importer.ImportOutcome
import app.spendly.core.domain.importer.ImportPreview
import app.spendly.core.domain.importer.WalletImportService
import app.spendly.core.domain.repository.SettingsRepository
import app.spendly.core.domain.time.AppClock
import app.spendly.core.domain.wallet.WalletImportPlan
import app.spendly.core.domain.wallet.WalletImportPlanner
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.time.YearMonth
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class WalletImportServiceImpl @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val db: SpendlyDatabase,
    private val importer: WalletImporter,
    private val settings: SettingsRepository,
    private val clock: AppClock,
) : WalletImportService {

    /** The bytes of the last previewed file, so import uses exactly what was previewed. */
    private var pending: Pair<String, ByteArray>? = null

    override suspend fun preview(uri: String): ImportPreview {
        val (name, bytes) = read(Uri.parse(uri))
        val currency = settings.settings.first().moneyFormat.currencyCode
        val plan = try {
            importer.preview(bytes, clock.zone(), currency)
        } catch (e: WalletImportPlanner.NotAWalletExport) {
            throw ImportFileException("This doesn't look like a Wallet export: ${e.message}", e)
        }
        val sha = WalletImporter.sha256(bytes)
        pending = sha to bytes
        val present = plan.transactions.map { it.id }.chunked(CHUNK).sumOf { db.transactionDao().existingIds(it).size }
        return ImportPreview(fileName = name, fileSha256 = sha, plan = plan, alreadyPresent = present)
    }

    override suspend fun import(preview: ImportPreview): ImportOutcome {
        val bytes = pending?.takeIf { it.first == preview.fileSha256 }?.second
        val result = importer.apply(preview.plan, preview.fileName, bytes)
        val (verified, problems) = verify(preview.plan)
        pending = null
        return ImportOutcome(
            batchId = result.batchId,
            inserted = result.inserted,
            alreadyPresent = result.alreadyPresent,
            categoriesCreated = result.categoriesCreated,
            verified = verified,
            total = preview.plan.transactions.size,
            problems = problems,
        )
    }

    override suspend fun undo(batchId: String) {
        importer.undo(batchId)
    }

    /**
     * Re-reads every planned record from the database and compares amount, date and type, then
     * compares per-month expense totals of the file with the same records in the database.
     */
    private suspend fun verify(plan: WalletImportPlan): Pair<Int, List<String>> {
        val rows = plan.transactions.map { it.id }.chunked(CHUNK)
            .flatMap { db.transactionDao().getByIds(it) }
            .associateBy { it.id }
        val problems = ArrayList<String>()
        var verified = 0
        val fileMonths = HashMap<YearMonth, Long>()
        val dbMonths = HashMap<YearMonth, Long>()
        for (t in plan.transactions) {
            val row = rows[t.id]
            if (row == null) {
                problems += "Line ${t.line}: not found after import"
                continue
            }
            if (row.amountMinor != t.amountMinor || row.localDate != t.localDate.toEpochDay() || row.type != t.type.name) {
                problems += "Line ${t.line}: stored values differ from the file"
                continue
            }
            verified++
            if (t.type.name == "EXPENSE" && row.deletedAt == null) {
                val ym = YearMonth.from(t.localDate)
                fileMonths.merge(ym, t.amountMinor, Long::plus)
                dbMonths.merge(ym, row.amountMinor, Long::plus)
            }
        }
        fileMonths.forEach { (ym, total) ->
            if (dbMonths[ym] != total) problems += "$ym: totals differ"
        }
        return verified to problems
    }

    private suspend fun read(uri: Uri): Pair<String?, ByteArray> = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val name = runCatching {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull()
        val bytes = try {
            resolver.openInputStream(uri)?.use { input ->
                val out = java.io.ByteArrayOutputStream()
                val buf = ByteArray(64 * 1024)
                var total = 0L
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    total += n
                    if (total > MAX_BYTES) throw ImportFileException("The file is larger than 50 MB")
                    out.write(buf, 0, n)
                }
                out.toByteArray()
            } ?: throw ImportFileException("Couldn't open the file")
        } catch (e: ImportFileException) {
            throw e
        } catch (e: Exception) {
            throw ImportFileException("Couldn't read the file: ${e.message}", e)
        }
        name to bytes
    }

    private companion object {
        const val CHUNK = 500
        const val MAX_BYTES = 50L * 1024 * 1024
    }
}
