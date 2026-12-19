package app.rozbudget.core.domain.diagnostics

/** A file ready for the share sheet. [uri] is a content:// URI. */
data class SharedFile(val uri: String, val fileName: String, val mimeType: String)

/**
 * Crashes recorded on this phone only (T18): no crash service, nothing leaves the phone unless the
 * user shares the log themselves.
 */
interface CrashLog {
    suspend fun count(): Int

    /** All recorded crashes in one text file, newest first; null when there are none. */
    suspend fun export(): SharedFile?

    suspend fun clear()
}

data class OpenSourceLibrary(val name: String, val version: String?, val licences: List<String>, val website: String?)

/** The open-source libraries in this build, listed at build time. */
interface OpenSourceLicences {
    suspend fun libraries(): List<OpenSourceLibrary>
}

/**
 * Removes everything Roz Budget keeps on this phone (data, settings, Drive connection, logs), as if it
 * had just been installed. The app closes; backups in Drive and saved files stay where they are.
 */
interface DataEraser {
    suspend fun eraseEverything()
}
