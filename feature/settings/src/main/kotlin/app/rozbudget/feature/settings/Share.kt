package app.rozbudget.feature.settings

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.net.toUri
import app.rozbudget.core.domain.AppInfo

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

/** Opens the user's email app with a feedback draft; false when the phone has no email app. */
internal fun Context.sendFeedback(app: AppInfo): Boolean {
    val email = Intent(Intent.ACTION_SENDTO, "mailto:".toUri()).apply {
        putExtra(Intent.EXTRA_EMAIL, arrayOf(Feedback.ADDRESS))
        putExtra(Intent.EXTRA_SUBJECT, Feedback.subject(app))
        putExtra(Intent.EXTRA_TEXT, Feedback.body(app, Build.VERSION.RELEASE, Build.VERSION.SDK_INT))
    }
    return try {
        startActivity(email)
        true
    } catch (_: ActivityNotFoundException) {
        false
    }
}
