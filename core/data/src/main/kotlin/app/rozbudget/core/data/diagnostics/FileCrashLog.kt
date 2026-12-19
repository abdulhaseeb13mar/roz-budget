package app.rozbudget.core.data.diagnostics

import android.content.Context
import android.os.Build
import androidx.core.content.FileProvider
import app.rozbudget.core.domain.diagnostics.CrashLog
import app.rozbudget.core.domain.diagnostics.SharedFile
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import javax.inject.Inject

/**
 * Crashes as text files in `files/crashes/` (newest [KEEP] kept). [install] records them; the rest
 * reads them for Settings › About. Nothing is sent anywhere (T18).
 */
class FileCrashLog internal constructor(private val context: Context, private val uriFor: (File) -> String) : CrashLog {

    /** Shared through the backup files provider (declared by `core:backup`; its exports folder only). */
    @Inject constructor(@ApplicationContext context: Context) :
        this(context, { file -> FileProvider.getUriForFile(context, "${context.packageName}.backupfiles", file).toString() })

    override suspend fun count(): Int = withContext(Dispatchers.IO) { files(dir(context)).size }

    override suspend fun export(): SharedFile? = withContext(Dispatchers.IO) {
        val crashes = files(dir(context))
        if (crashes.isEmpty()) return@withContext null
        val out = File(context.cacheDir, EXPORTS).apply { mkdirs() }.resolve(EXPORT_NAME)
        out.writeText(
            crashes.joinToString("\n\n" + "=".repeat(60) + "\n\n", prefix = "Roz Budget crash log · ${crashes.size} crash(es), newest first\n\n") {
                it.readText()
            },
        )
        SharedFile(uriFor(out), EXPORT_NAME, "text/plain")
    }

    override suspend fun clear() = withContext(Dispatchers.IO) {
        files(dir(context)).forEach { it.delete() }
    }

    companion object {
        const val KEEP = 10
        private const val DIR = "crashes"
        private const val EXPORTS = "exports"
        private const val EXPORT_NAME = "rozbudget-crash-log.txt"

        private fun dir(context: Context) = File(context.filesDir, DIR)

        private val NAME = Regex("""^crash-(\d+)(?:-(\d+))?\.txt$""")

        /** Newest first: by time, then by the counter that separates crashes in the same millisecond. */
        private fun files(dir: File): List<File> = dir.listFiles().orEmpty()
            .mapNotNull { f -> NAME.matchEntire(f.name)?.let { m -> Triple(f, m.groupValues[1].toLong(), m.groupValues[2].toIntOrNull() ?: 0) } }
            .sortedWith(compareByDescending<Triple<File, Long, Int>> { it.second }.thenByDescending { it.third })
            .map { it.first }

        /**
         * Records uncaught exceptions, then hands them on (the system still ends the app as usual).
         * Touches no disk until a crash happens, so it is free at start-up.
         */
        fun install(context: Context, appVersion: String) {
            val previous = Thread.getDefaultUncaughtExceptionHandler()
            val app = context.applicationContext
            Thread.setDefaultUncaughtExceptionHandler { thread, error ->
                runCatching { record(dir(app), appVersion, thread.name, error, Instant.now()) }
                previous?.uncaughtException(thread, error)
            }
        }

        internal fun record(dir: File, appVersion: String, threadName: String, error: Throwable, at: Instant) {
            dir.mkdirs()
            val stack = StringWriter().also { error.printStackTrace(PrintWriter(it)) }.toString()
            val text = buildString {
                appendLine("Time: ${DateTimeFormatter.ISO_OFFSET_DATE_TIME.format(at.atZone(ZoneId.systemDefault()))}")
                appendLine("App: Roz Budget $appVersion")
                appendLine("Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) · ${Build.MANUFACTURER} ${Build.MODEL}")
                appendLine("Thread: $threadName")
                appendLine()
                append(stack)
            }
            // Millis plus a counter keep names unique and sortable by time.
            var file = File(dir, "crash-${at.toEpochMilli()}.txt")
            var n = 1
            while (file.exists()) file = File(dir, "crash-${at.toEpochMilli()}-${n++}.txt")
            file.writeText(text)
            files(dir).drop(KEEP).forEach { it.delete() }
        }
    }
}
