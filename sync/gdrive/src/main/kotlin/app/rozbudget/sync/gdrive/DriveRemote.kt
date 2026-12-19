package app.rozbudget.sync.gdrive

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.OkHttpClient
import javax.inject.Inject

/** Google wants the user to approve Drive access (again). Backups wait until they do. */
class NeedsConsentException : Exception("Google needs you to approve Drive access again")

/** Short-lived Drive access tokens. Null: Google wants consent first. */
interface DriveTokens {
    suspend fun token(): String?
    suspend fun clear(token: String)
}

class GoogleDriveTokens @Inject constructor(private val authorizer: DriveAuthorizer) : DriveTokens {
    override suspend fun token(): String? = authorizer.silentToken()
    override suspend fun clear(token: String) = authorizer.clearToken(token)
}

/** The Drive operations backups need. Tokens are handled inside; see [HttpDriveRemote]. */
interface DriveRemote {
    suspend fun findFolder(name: String): String?
    suspend fun ensureFolder(name: String): String
    suspend fun upload(folderId: String, name: String, bytes: ByteArray, properties: Map<String, String>): DriveFile
    suspend fun list(folderId: String): List<DriveFile>
    suspend fun download(fileId: String): ByteArray
    suspend fun delete(fileId: String)
}

/**
 * [DriveClient] with token handling: a token is fetched silently and reused; when Drive refuses it
 * (401) it is cleared and the call retried once with a fresh one. No token, or a second refusal,
 * means the user must approve again: [NeedsConsentException].
 */
class HttpDriveRemote(private val tokens: DriveTokens, http: OkHttpClient, baseUrl: okhttp3.HttpUrl = DriveClient.GOOGLE_APIS) : DriveRemote {
    @Inject constructor(tokens: DriveTokens, http: OkHttpClient) : this(tokens, http, DriveClient.GOOGLE_APIS)

    private val mutex = Mutex()
    private var current: String? = null
    private val client = DriveClient(http, token = { current ?: fresh() }, baseUrl = baseUrl)

    private suspend fun fresh(): String = mutex.withLock {
        current ?: (tokens.token() ?: throw NeedsConsentException()).also { current = it }
    }

    private suspend fun <T> withToken(call: suspend DriveClient.() -> T): T = try {
        client.call()
    } catch (_: DriveAuthException) {
        mutex.withLock {
            current?.let { runCatching { tokens.clear(it) } }
            current = null
        }
        try {
            client.call()
        } catch (_: DriveAuthException) {
            throw NeedsConsentException()
        }
    }

    override suspend fun findFolder(name: String) = withToken { findFolder(name) }
    override suspend fun ensureFolder(name: String) = withToken { ensureFolder(name) }
    override suspend fun upload(folderId: String, name: String, bytes: ByteArray, properties: Map<String, String>) =
        withToken { upload(folderId, name, bytes, BACKUP_MIME, properties) }
    override suspend fun list(folderId: String) = withToken { list(folderId) }
    override suspend fun download(fileId: String) = withToken { download(fileId) }
    override suspend fun delete(fileId: String) = withToken { delete(fileId) }

    companion object {
        /** Backups are ZIP files; Drive previews them as such. */
        const val BACKUP_MIME = "application/zip"
    }
}
