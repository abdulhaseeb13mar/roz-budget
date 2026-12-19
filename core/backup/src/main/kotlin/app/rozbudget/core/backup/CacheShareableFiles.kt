package app.rozbudget.core.backup

import android.content.Context
import androidx.core.content.FileProvider
import app.rozbudget.core.domain.export.ShareableFiles
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/** Shared files live in the cache (`exports/text/`), served by the app's FileProvider. */
@Singleton
class CacheShareableFiles @Inject constructor(@ApplicationContext private val context: Context) : ShareableFiles {

    override suspend fun writeText(fileName: String, text: String, withBom: Boolean): String {
        require(fileName.isNotBlank() && '/' !in fileName && !fileName.startsWith(".")) { "Bad file name" }
        val file = withContext(Dispatchers.IO) {
            val dir = File(context.cacheDir, "${RoomBackupService.EXPORTS}/text").apply { mkdirs() }
            dir.listFiles()?.forEach { it.delete() }
            File(dir, fileName).apply {
                outputStream().buffered().use { out ->
                    if (withBom) out.write(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()))
                    out.write(text.toByteArray(Charsets.UTF_8))
                }
            }
        }
        return FileProvider.getUriForFile(context, "${context.packageName}.backupfiles", file).toString()
    }
}
