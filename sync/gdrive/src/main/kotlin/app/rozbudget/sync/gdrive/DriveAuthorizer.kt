package app.rozbudget.sync.gdrive

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.ClearTokenRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Task
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.suspendCancellableCoroutine
import javax.inject.Inject
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** The outcome of asking Google for Drive access. */
sealed interface DriveAccess {
    /** Access granted: a short-lived (about 1 hour) token. Ask again for a fresh one rather than storing it. */
    data class Granted(val token: String) : DriveAccess

    /** The user must approve (first time, or after revoking): start [consent] from an activity. */
    data class NeedsConsent(val consent: PendingIntent) : DriveAccess
}

/**
 * Drive access through Google Identity's AuthorizationClient (play-services-auth), with only the
 * `drive.file` scope: Roz Budget sees just the files it created. After one approval, later calls return a
 * token silently, including from background work (proven on the phone 25 hours after consent, P2-01).
 */
class DriveAuthorizer @Inject constructor(@param:ApplicationContext private val context: Context) {
    private val client get() = Identity.getAuthorizationClient(context)

    suspend fun authorize(): DriveAccess {
        val request = AuthorizationRequest.builder().setRequestedScopes(listOf(Scope(DRIVE_FILE))).build()
        val result = client.authorize(request).await()
        val consent = result.pendingIntent
        return when {
            result.hasResolution() && consent != null -> DriveAccess.NeedsConsent(consent)
            result.accessToken != null -> DriveAccess.Granted(checkNotNull(result.accessToken))
            else -> error("Google returned neither a token nor a consent screen")
        }
    }

    /** Reads the result of the consent screen started from [DriveAccess.NeedsConsent]. */
    fun accessFromConsent(data: Intent?): DriveAccess.Granted {
        val token = client.getAuthorizationResultFromIntent(data).accessToken
        return DriveAccess.Granted(checkNotNull(token) { "Consent finished without a token" })
    }

    /** A token for background work, or null when the user has to approve again (shown as a notification). */
    suspend fun silentToken(): String? = (authorize() as? DriveAccess.Granted)?.token

    /** Forgets a token Drive refused (401), so the next [authorize] fetches a fresh one. */
    suspend fun clearToken(token: String) {
        client.clearToken(ClearTokenRequest.builder().setToken(token).build()).await()
    }

    companion object {
        const val DRIVE_FILE = "https://www.googleapis.com/auth/drive.file"
    }
}

internal suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { cont ->
    addOnSuccessListener { cont.resume(it) }
    addOnFailureListener { cont.resumeWithException(it) }
    addOnCanceledListener { cont.cancel() }
}
