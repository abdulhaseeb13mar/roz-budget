package app.rozbudget.sync.gdrive

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test

class DriveClientTest {
    private val server = MockWebServer()
    private var tokens = 0
    private lateinit var drive: DriveClient

    @Before
    fun setUp() {
        server.start()
        drive = DriveClient(
            http = OkHttpClient(),
            token = { "token-${++tokens}" },
            baseUrl = server.url("/"),
            io = Dispatchers.Unconfined,
        )
    }

    @After
    fun tearDown() = server.close()

    private fun respond(body: String, code: Int = 200) = server.enqueue(MockResponse.Builder().code(code).body(body).build())

    private fun next(): RecordedRequest = server.takeRequest()

    @Test
    fun findsTheExistingFolderWithoutCreatingAnother() = runTest {
        respond("""{"files":[{"id":"folder-1","name":"Roz Budget Backups"}]}""")

        assertThat(drive.ensureFolder("Roz Budget Backups")).isEqualTo("folder-1")

        val request = next()
        assertThat(request.method).isEqualTo("GET")
        assertThat(request.url.encodedPath).isEqualTo("/drive/v3/files")
        assertThat(request.url.queryParameter("q")).isEqualTo(
            "name = 'Roz Budget Backups' and mimeType = 'application/vnd.google-apps.folder' " +
                "and 'root' in parents and trashed = false",
        )
        assertThat(request.headers["Authorization"]).isEqualTo("Bearer token-1")
        assertThat(server.requestCount).isEqualTo(1)
    }

    @Test
    fun createsTheFolderWhenMissing() = runTest {
        respond("""{"files":[]}""")
        respond("""{"id":"folder-9"}""")

        assertThat(drive.ensureFolder("Roz Budget Backups")).isEqualTo("folder-9")

        next()
        val create = next()
        assertThat(create.method).isEqualTo("POST")
        assertThat(create.url.queryParameter("fields")).isEqualTo("id")
        assertThat(create.body!!.utf8())
            .isEqualTo("""{"name":"Roz Budget Backups","mimeType":"application/vnd.google-apps.folder"}""")
    }

    @Test
    fun uploadsMetadataAndBytesInOneMultipartRequest() = runTest {
        respond("""{"id":"f1","name":"b.rozbudget","size":"5","createdTime":"2026-12-18T10:00:00Z","extra":1}""")

        val file = drive.upload("folder-1", "b.rozbudget", "hello".toByteArray(), "application/zip")

        assertThat(file.id).isEqualTo("f1")
        assertThat(file.bytes).isEqualTo(5)
        val request = next()
        assertThat(request.url.encodedPath).isEqualTo("/upload/drive/v3/files")
        assertThat(request.url.queryParameter("uploadType")).isEqualTo("multipart")
        assertThat(request.headers["Content-Type"]).startsWith("multipart/related; boundary=")
        val body = request.body!!.utf8()
        assertThat(body).contains("""{"name":"b.rozbudget","parents":["folder-1"]}""")
        assertThat(body).contains("Content-Type: application/zip")
        assertThat(body).contains("hello")
        assertThat(body.indexOf("parents")).isLessThan(body.indexOf("hello"))
    }

    @Test
    fun listFollowsEveryPage() = runTest {
        respond("""{"nextPageToken":"p2","files":[{"id":"a"},{"id":"b"}]}""")
        respond("""{"files":[{"id":"c"}]}""")

        assertThat(drive.list("folder-1").map { it.id }).containsExactly("a", "b", "c").inOrder()

        val first = next()
        assertThat(first.url.queryParameter("q")).isEqualTo("'folder-1' in parents and trashed = false")
        assertThat(first.url.queryParameter("orderBy")).isEqualTo("createdTime desc")
        assertThat(first.url.queryParameter("pageToken")).isNull()
        assertThat(next().url.queryParameter("pageToken")).isEqualTo("p2")
    }

    @Test
    fun downloadsAndDeletes() = runTest {
        respond("zip-bytes")
        respond("", code = 204)

        assertThat(drive.download("f1").decodeToString()).isEqualTo("zip-bytes")
        drive.delete("f1")

        val get = next()
        assertThat(get.url.encodedPath).isEqualTo("/drive/v3/files/f1")
        assertThat(get.url.queryParameter("alt")).isEqualTo("media")
        val delete = next()
        assertThat(delete.method).isEqualTo("DELETE")
        assertThat(delete.url.encodedPath).isEqualTo("/drive/v3/files/f1")
    }

    @Test
    fun askedForAFreshTokenOnEveryCall() = runTest {
        respond("""{"files":[]}""")
        respond("""{"files":[]}""")

        drive.list("x")
        drive.list("y")

        assertThat(next().headers["Authorization"]).isEqualTo("Bearer token-1")
        assertThat(next().headers["Authorization"]).isEqualTo("Bearer token-2")
    }

    @Test
    fun aRefusedTokenIsAnAuthError() = runTest {
        respond("""{"error":{"code":401}}""", code = 401)

        assertThrows(DriveAuthException::class.java) { kotlinx.coroutines.runBlocking { drive.list("x") } }
    }

    @Test
    fun otherFailuresCarryOnlyStatusAndReason() = runTest {
        respond(
            """{"error":{"code":403,"errors":[{"reason":"storageQuotaExceeded","message":"secret detail"}]}}""",
            code = 403,
        )

        val e = assertThrows(DriveHttpException::class.java) { kotlinx.coroutines.runBlocking { drive.list("x") } }

        assertThat(e.code).isEqualTo(403)
        assertThat(e.message).isEqualTo("Drive call failed: 403 storageQuotaExceeded")
    }

    @Test
    fun quotesInNamesAreEscaped() {
        assertThat(DriveClient.escape("""It's \ here""")).isEqualTo("""It\'s \\ here""")
    }
}
