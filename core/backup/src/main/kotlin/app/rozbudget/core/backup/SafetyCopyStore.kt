package app.rozbudget.core.backup

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The data from before the last Replace restore, kept as a backup file so the restore can be
 * undone. Lives outside `snapshot/`, so Android's own backup doesn't carry it.
 */
@Singleton
class SafetyCopyStore internal constructor(dirProvider: () -> File) {
    // Resolved on first use, off the main thread: Context.getFilesDir() touches the disk.
    @Inject constructor(@ApplicationContext context: Context) : this({ File(context.filesDir, DIR) })

    internal constructor(dir: File) : this({ dir })

    private val dir by lazy(dirProvider)
    private val file get() = File(dir, NAME)

    /** Written in full and synced to disk before it replaces the previous copy. */
    suspend fun write(bytes: ByteArray) = withContext(Dispatchers.IO) {
        dir.mkdirs()
        val tmp = File(dir, "$NAME.tmp")
        tmp.outputStream().use { out ->
            out.write(bytes)
            out.fd.sync()
        }
        check(tmp.renameTo(file)) { "Could not keep the safety copy" }
    }

    suspend fun read(): ByteArray? = withContext(Dispatchers.IO) { file.takeIf { it.isFile }?.readBytes() }

    suspend fun delete() = withContext(Dispatchers.IO) { file.delete() }

    companion object {
        const val DIR = "safety"
        const val NAME = "before-replace.$BACKUP_EXTENSION"
    }
}
