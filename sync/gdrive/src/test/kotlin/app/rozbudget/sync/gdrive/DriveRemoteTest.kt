package app.rozbudget.sync.gdrive

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test

class DriveRemoteTest {
    private val server = MockWebServer()

    private class Tokens(vararg issued: String?) : DriveTokens {
        private val queue = ArrayDeque(issued.toList())
        val cleared = mutableListOf<String>()
        override suspend fun token(): String? = queue.removeFirstOrNull()
        override suspend fun clear(token: String) {
            cleared += token
        }
    }

    @Before fun setUp() = server.start()

    @After fun tearDown() = server.close()

    private fun remote(tokens: DriveTokens) = HttpDriveRemote(tokens, OkHttpClient(), server.url("/"))

    private fun respond(body: String, code: Int = 200) = server.enqueue(MockResponse.Builder().code(code).body(body).build())

    @Test fun uploadsCarryTheAppTagAndFingerprint() = runTest {
        respond("""{"id":"f1","name":"rozbudget-backup-2026-12-18T0930.rozbudget","size":"120","appProperties":{"app":"rozbudget","sha256":"abc"}}""")

        val file = remote(Tokens("t1")).upload(
            "folder-1",
            "rozbudget-backup-2026-12-18T0930.rozbudget",
            byteArrayOf(1, 2, 3),
            mapOf(
                "app" to "rozbudget",
                "sha256" to "abc",
            ),
        )

        assertThat(file.appProperties).containsEntry("sha256", "abc")
        val body = server.takeRequest().body!!.utf8()
        assertThat(body).contains(""""appProperties":{"app":"rozbudget","sha256":"abc"}""")
        assertThat(body).contains("application/zip")
    }

    @Test fun aRefusedTokenIsClearedAndTheCallRetriedOnce() = runTest {
        respond("""{"error":{"code":401}}""", code = 401)
        respond("""{"files":[]}""")
        val tokens = Tokens("t1", "t2")

        assertThat(remote(tokens).list("folder-1")).isEmpty()

        assertThat(tokens.cleared).containsExactly("t1")
        assertThat(server.takeRequest().headers["Authorization"]).isEqualTo("Bearer t1")
        assertThat(server.takeRequest().headers["Authorization"]).isEqualTo("Bearer t2")
    }

    @Test fun aSecondRefusalMeansGoogleWantsConsent() {
        respond("""{"error":{"code":401}}""", code = 401)
        respond("""{"error":{"code":401}}""", code = 401)
        val remote = remote(Tokens("t1", "t2"))

        assertThrows(NeedsConsentException::class.java) { runBlocking { remote.list("folder-1") } }
    }

    @Test fun noSilentTokenMeansConsentWithoutCallingDrive() {
        val remote = remote(Tokens(null))

        assertThrows(NeedsConsentException::class.java) { runBlocking { remote.ensureFolder("Roz Budget Backups") } }
        assertThat(server.requestCount).isEqualTo(0)
    }

    @Test fun theTokenIsReusedAcrossCalls() = runTest {
        respond("""{"files":[]}""")
        respond("""{"files":[]}""")
        val tokens = Tokens("t1", "t2")
        val remote = remote(tokens)

        remote.list("a")
        remote.list("b")

        assertThat(server.takeRequest().headers["Authorization"]).isEqualTo("Bearer t1")
        assertThat(server.takeRequest().headers["Authorization"]).isEqualTo("Bearer t1")
    }
}
