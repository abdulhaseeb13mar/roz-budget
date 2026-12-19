package app.rozbudget.sync.gdrive

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response

/** A file Roz Budget created in Drive. Drive sends sizes as strings (int64). */
@Serializable
data class DriveFile(
    val id: String,
    val name: String = "",
    val size: String? = null,
    val createdTime: String? = null,
    val md5Checksum: String? = null,
    /** Private key-value pairs only Roz Budget sees (its tag and the data fingerprint). */
    val appProperties: Map<String, String>? = null,
) {
    val bytes: Long? get() = size?.toLongOrNull()
}

/** Drive refused the token: it expired or access was revoked. Get a fresh one (and ask again if needed). */
class DriveAuthException(message: String) : Exception(message)

/** Any other failed call. [code] is the HTTP status. */
class DriveHttpException(val code: Int, message: String) : Exception(message)

/**
 * The few Drive REST v3 calls backups need, on plain OkHttp (decision T13: no Google client libraries).
 * With the `drive.file` scope Drive shows Roz Budget only the files and folders Roz Budget created.
 *
 * [token] supplies a current OAuth access token. It is called per request and never logged.
 */
class DriveClient(
    private val http: OkHttpClient,
    private val token: suspend () -> String,
    private val baseUrl: HttpUrl = GOOGLE_APIS,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    /** The id of the folder called [name] in My Drive, creating it if Roz Budget hasn't yet. */
    suspend fun ensureFolder(name: String): String = findFolder(name) ?: createFolder(name)

    suspend fun findFolder(name: String): String? {
        val q = "name = '${escape(name)}' and mimeType = '$FOLDER_MIME' and 'root' in parents and trashed = false"
        return query(q, orderBy = "createdTime").firstOrNull()?.id
    }

    suspend fun createFolder(name: String): String {
        val body = json.encodeToString(Metadata(name = name, mimeType = FOLDER_MIME)).toRequestBody(JSON)
        val url = files().addQueryParameter("fields", "id").build()
        return call(Request.Builder().url(url).post(body)) { json.decodeFromString<DriveFile>(it).id }
    }

    /** Uploads [content] as a new file in [folderId] (one multipart request: metadata, then bytes). */
    suspend fun upload(folderId: String, name: String, content: ByteArray, mimeType: String, appProperties: Map<String, String> = emptyMap()): DriveFile {
        val metadata = json.encodeToString(Metadata(name = name, parents = listOf(folderId), appProperties = appProperties.ifEmpty { null }))
        val body = MultipartBody.Builder()
            .setType(MULTIPART_RELATED)
            .addPart(metadata.toRequestBody(JSON))
            .addPart(content.toRequestBody(mimeType.toMediaType()))
            .build()
        val url = baseUrl.newBuilder().addPathSegments("upload/drive/v3/files")
            .addQueryParameter("uploadType", "multipart")
            .addQueryParameter("fields", FILE_FIELDS)
            .build()
        return call(Request.Builder().url(url).post(body)) { json.decodeFromString<DriveFile>(it) }
    }

    /** Every file in [folderId], newest first. */
    suspend fun list(folderId: String): List<DriveFile> = query("'${escape(folderId)}' in parents and trashed = false", orderBy = "createdTime desc")

    suspend fun download(fileId: String): ByteArray {
        val url = files().addPathSegment(fileId).addQueryParameter("alt", "media").build()
        return callBytes(Request.Builder().url(url).get())
    }

    /** Deletes for good (not to the bin): backups pruned by retention shouldn't fill the user's bin. */
    suspend fun delete(fileId: String) {
        val url = files().addPathSegment(fileId).build()
        call(Request.Builder().url(url).delete()) { }
    }

    private suspend fun query(q: String, orderBy: String): List<DriveFile> {
        val all = mutableListOf<DriveFile>()
        var page: String? = null
        do {
            val url = files()
                .addQueryParameter("q", q)
                .addQueryParameter("spaces", "drive")
                .addQueryParameter("orderBy", orderBy)
                .addQueryParameter("pageSize", "1000")
                .addQueryParameter("fields", "nextPageToken,files($FILE_FIELDS)")
                .apply { page?.let { addQueryParameter("pageToken", it) } }
                .build()
            val list = call(Request.Builder().url(url).get()) { json.decodeFromString<FileList>(it) }
            all += list.files
            page = list.nextPageToken
        } while (page != null)
        return all
    }

    private fun files() = baseUrl.newBuilder().addPathSegments("drive/v3/files")

    private suspend fun <T> call(request: Request.Builder, parse: (String) -> T): T = execute(request) { parse(it.body.string()) }

    private suspend fun callBytes(request: Request.Builder): ByteArray = execute(request) { it.body.bytes() }

    private suspend fun <T> execute(request: Request.Builder, read: (Response) -> T): T {
        val bearer = token()
        return withContext(io) {
            http.newCall(request.header("Authorization", "Bearer $bearer").build()).execute().use { response ->
                when {
                    response.isSuccessful -> read(response)
                    response.code == 401 -> throw DriveAuthException("Drive refused the access token (401)")
                    else -> throw DriveHttpException(response.code, "Drive call failed: ${response.code} ${reason(response)}")
                }
            }
        }
    }

    /** Drive's error reason ("storageQuotaExceeded", "notFound", ...), never the whole body. */
    private fun reason(response: Response): String {
        val text = runCatching { response.peekBody(MAX_ERROR_BYTES).string() }.getOrDefault("")
        return REASON.find(text)?.groupValues?.get(1) ?: response.message
    }

    @Serializable
    private data class Metadata(
        val name: String,
        val mimeType: String? = null,
        val parents: List<String>? = null,
        val appProperties: Map<String, String>? = null,
    )

    @Serializable
    private data class FileList(val files: List<DriveFile> = emptyList(), @SerialName("nextPageToken") val nextPageToken: String? = null)

    companion object {
        val GOOGLE_APIS = "https://www.googleapis.com/".toHttpUrl()
        const val FOLDER_MIME = "application/vnd.google-apps.folder"
        const val FILE_FIELDS = "id,name,size,createdTime,md5Checksum,appProperties"
        private const val MAX_ERROR_BYTES = 4_096L
        private val JSON = "application/json; charset=UTF-8".toMediaType()
        private val MULTIPART_RELATED = "multipart/related".toMediaType()
        private val REASON = Regex("\"reason\"\\s*:\\s*\"([A-Za-z]+)\"")
        private val json = Json {
            ignoreUnknownKeys = true
            explicitNulls = false
        }

        /** Drive query strings quote with single quotes; backslash escapes both. */
        internal fun escape(value: String) = value.replace("\\", "\\\\").replace("'", "\\'")
    }
}
