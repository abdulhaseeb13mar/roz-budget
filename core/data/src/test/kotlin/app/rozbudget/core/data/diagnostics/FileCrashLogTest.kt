package app.rozbudget.core.data.diagnostics

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.Instant

@RunWith(AndroidJUnit4::class)
class FileCrashLogTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val dir = File(context.filesDir, "crashes")
    private val log = FileCrashLog(context) { "content://test/${it.name}" }
    private val previous = Thread.getDefaultUncaughtExceptionHandler()

    @After fun tearDown() {
        Thread.setDefaultUncaughtExceptionHandler(previous)
        dir.deleteRecursively()
    }

    private fun crash(at: Long, message: String) =
        FileCrashLog.record(dir, "0.4.0 (4)", "main", IllegalStateException(message, RuntimeException("root cause")), Instant.ofEpochMilli(at))

    @Test fun nothingRecordedMeansNothingToShare() = runTest {
        assertThat(log.count()).isEqualTo(0)
        assertThat(log.export()).isNull()
    }

    @Test fun crashesAreKeptAndSharedNewestFirst() = runTest {
        crash(1_000, "older-crash")
        crash(2_000, "newer-crash")

        assertThat(log.count()).isEqualTo(2)
        val shared = log.export()!!
        assertThat(shared.mimeType).isEqualTo("text/plain")
        assertThat(shared.uri).startsWith("content://")
        val text = File(context.cacheDir, "exports/${shared.fileName}").readText()
        assertThat(text).contains("2 crash(es)")
        assertThat(text.indexOf("newer-crash")).isLessThan(text.indexOf("older-crash"))
        assertThat(text).contains("App: Roz Budget 0.4.0 (4)")
        assertThat(text).contains("Caused by: java.lang.RuntimeException: root cause")
    }

    @Test fun onlyTheNewestTenAreKept() = runTest {
        repeat(13) { crash(1_000L * (it + 1), "crash $it") }
        crash(13_000, "same millisecond") // name clash gets a suffix, nothing is overwritten

        assertThat(log.count()).isEqualTo(FileCrashLog.KEEP)
        val text = File(context.cacheDir, "exports/${log.export()!!.fileName}").readText()
        assertThat(text.indexOf("same millisecond")).isLessThan(text.indexOf("crash 12")) // newest of the clash first
        assertThat(text).contains("crash 4\n")
        assertThat(text).doesNotContain("crash 3\n") // the four oldest are gone
    }

    @Test fun clearingDeletesEverything() = runTest {
        crash(1_000, "x")
        log.clear()
        assertThat(log.count()).isEqualTo(0)
    }

    @Test fun theHandlerRecordsThenPassesTheCrashOn() = runTest {
        var passedOn: Throwable? = null
        Thread.setDefaultUncaughtExceptionHandler { _, e -> passedOn = e }
        FileCrashLog.install(context, "0.4.0 (4)")
        val boom = IllegalArgumentException("boom")

        Thread.getDefaultUncaughtExceptionHandler()!!.uncaughtException(Thread.currentThread(), boom)

        assertThat(passedOn).isSameInstanceAs(boom)
        assertThat(log.count()).isEqualTo(1)
    }
}
