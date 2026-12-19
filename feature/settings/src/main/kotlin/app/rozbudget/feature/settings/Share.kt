package app.rozbudget.feature.settings

import android.content.ClipData
import android.content.Context
import android.content.Intent
import androidx.core.net.toUri

/** Opens the share sheet for a file Roz Budget made (a backup or the crash log). */
internal fun Context.shareFile(uri: String, fileName: String, mimeType: String, text: String) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = mimeType
        putExtra(Intent.EXTRA_STREAM, uri.toUri())
        putExtra(Intent.EXTRA_SUBJECT, fileName)
        putExtra(Intent.EXTRA_TEXT, text)
        clipData = ClipData.newRawUri(fileName, uri.toUri())
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    startActivity(Intent.createChooser(send, "Save or send $fileName"))
}
