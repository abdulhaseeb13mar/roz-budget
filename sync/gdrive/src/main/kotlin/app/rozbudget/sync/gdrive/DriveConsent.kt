package app.rozbudget.sync.gdrive

import android.app.Activity
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CompletableDeferred
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Shows Google's consent screen from anywhere (a view model has no activity to start it from) and
 * hands back the result: [DriveConsentActivity] starts it and reports here.
 */
@Singleton
class DriveConsent @Inject constructor(@param:ApplicationContext private val context: Context) {
    private var pending: CompletableDeferred<Intent?>? = null

    /** The consent result's data, or null when the user backed out. */
    suspend fun request(consent: PendingIntent): Intent? {
        val result = CompletableDeferred<Intent?>()
        pending?.complete(null) // a newer request replaces an abandoned one
        pending = result
        context.startActivity(
            Intent(context, DriveConsentActivity::class.java)
                .putExtra(DriveConsentActivity.EXTRA_CONSENT, consent)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
        return result.await()
    }

    internal fun deliver(data: Intent?) {
        pending?.complete(data)
        pending = null
    }
}

/** No UI of its own: launches the consent [PendingIntent] it is given and reports the result to [DriveConsent]. */
@AndroidEntryPoint
class DriveConsentActivity : ComponentActivity() {
    @Inject lateinit var consent: DriveConsent

    private var delivered = false

    private val launcher = registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        deliver(if (result.resultCode == Activity.RESULT_OK) result.data ?: Intent() else null)
        finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null) return // the consent screen is already showing
        val pending = consentExtra()
        if (pending == null) {
            deliver(null)
            finish()
            return
        }
        launcher.launch(IntentSenderRequest.Builder(pending).build())
    }

    override fun onDestroy() {
        if (isFinishing) deliver(null) // never leave the caller waiting
        super.onDestroy()
    }

    private fun deliver(data: Intent?) {
        if (delivered) return
        delivered = true
        consent.deliver(data)
    }

    private fun consentExtra(): PendingIntent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        intent.getParcelableExtra(EXTRA_CONSENT, PendingIntent::class.java)
    } else {
        @Suppress("DEPRECATION")
        intent.getParcelableExtra(EXTRA_CONSENT)
    }

    internal companion object {
        const val EXTRA_CONSENT = "app.rozbudget.sync.gdrive.CONSENT"
    }
}
