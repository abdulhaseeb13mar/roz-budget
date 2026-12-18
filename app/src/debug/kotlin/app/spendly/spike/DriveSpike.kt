package app.spendly.spike

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.spendly.core.designsystem.theme.SpendlyTheme
import app.spendly.sync.gdrive.DriveAccess
import app.spendly.sync.gdrive.DriveAuthException
import app.spendly.sync.gdrive.DriveAuthorizer
import app.spendly.sync.gdrive.DriveClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.io.File
import java.time.Duration
import java.time.OffsetDateTime
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

/**
 * P2-01 Drive spike, dev builds only. Started over adb (the DUMP permission keeps other apps out):
 * `am start -n app.spendly.dev/app.spendly.spike.DriveSpikeActivity`.
 *
 * 1. Connect: the one consent tap. 2. Round trip: folder, upload, list, download, delete.
 * 3. Background checks: the same round trip from WorkManager with a silent token, now, after 70 min
 * (the 1-hour access token has expired, so a fresh one is needed) and after 25 h.
 * Every step is appended to a log file in app storage, which this screen shows.
 */
class DriveSpikeActivity : ComponentActivity() {
    private val authorizer by lazy { DriveAuthorizer(applicationContext) }
    private var log by mutableStateOf("")

    private val consent = registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        lifecycleScope.launch {
            runCatching { authorizer.accessFromConsent(result.data) }
                .onSuccess { note("consent: granted") }
                .onFailure { note("consent: failed (${it.javaClass.simpleName}: ${it.message})") }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            SpendlyTheme {
                Surface(Modifier.fillMaxSize()) {
                    Column(
                        Modifier.safeDrawingPadding().padding(16.dp).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text("Drive spike (dev)", style = MaterialTheme.typography.titleLarge)
                        Button(onClick = ::connect) { Text("Connect Drive") }
                        Button(onClick = ::roundTrip) { Text("Round trip") }
                        Button(onClick = { schedule(Duration.ZERO) }) { Text("Background check now") }
                        Button(onClick = { schedule(Duration.ofMinutes(70)) }) { Text("Background check in 70 min") }
                        Button(onClick = { schedule(Duration.ofHours(25)) }) { Text("Background check in 25 h") }
                        Button(onClick = ::cleanUp) { Text("Clean up") }
                        Text(log, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
        lifecycleScope.launch { log = SpikeLog.read(applicationContext) }
    }

    private fun connect() = lifecycleScope.launch {
        runCatching { authorizer.authorize() }
            .onSuccess { access ->
                when (access) {
                    is DriveAccess.Granted -> note("connect: granted silently")

                    is DriveAccess.NeedsConsent -> {
                        note("connect: needs consent, showing Google's screen")
                        consent.launch(IntentSenderRequest.Builder(access.consent.intentSender).build())
                    }
                }
            }
            .onFailure { note("connect: failed (${it.javaClass.simpleName}: ${it.message})") }
    }

    private fun roundTrip() = lifecycleScope.launch {
        SpikeLog.roundTrip(applicationContext, "foreground", authorizer)
        log = SpikeLog.read(applicationContext)
    }

    private fun cleanUp() = lifecycleScope.launch {
        runCatching {
            val drive = SpikeLog.client(SpikeLog.Tokens(authorizer))
            drive.findFolder(SpikeLog.FOLDER)?.let { drive.delete(it) }
        }.onSuccess { note("clean up: folder deleted") }
            .onFailure { note("clean up: failed (${it.javaClass.simpleName}: ${it.message})") }
    }

    private fun schedule(delay: Duration) {
        val request = OneTimeWorkRequestBuilder<DriveSpikeWorker>()
            .setInitialDelay(delay.toMillis(), TimeUnit.MILLISECONDS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(applicationContext).enqueue(request)
        lifecycleScope.launch { note("scheduled a background check in ${delay.toMinutes()} min") }
    }

    private suspend fun note(line: String) {
        SpikeLog.append(applicationContext, line)
        log = SpikeLog.read(applicationContext)
    }
}

/** The spike's background half: a silent token and a round trip, with no activity around. */
class DriveSpikeWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        SpikeLog.roundTrip(applicationContext, "background", DriveAuthorizer(applicationContext))
        return Result.success()
    }
}

internal object SpikeLog {
    const val FOLDER = "Spendly Backups (dev spike)"
    private const val FILE = "drive-spike.log"

    /** Silent tokens, remembering the last one so a refused token can be cleared. */
    class Tokens(val authorizer: DriveAuthorizer) {
        var last: String? = null
        suspend fun next(): String = (authorizer.silentToken() ?: error("no silent token: Google wants consent"))
            .also { last = it }
    }

    fun client(tokens: Tokens) = DriveClient(
        http = OkHttpClient.Builder().callTimeout(60, TimeUnit.SECONDS).build(),
        token = tokens::next,
    )

    /** Folder, upload, list, download, delete. A refused token is cleared and the trip retried once. */
    suspend fun roundTrip(context: Context, label: String, authorizer: DriveAuthorizer) {
        val tokens = Tokens(authorizer)
        val first = runCatching { trip(context, label, tokens) }
        val refused = first.exceptionOrNull() as? DriveAuthException ?: return
        append(context, "$label: token refused (${refused.message}); clearing it and retrying")
        runCatching { tokens.last?.let { authorizer.clearToken(it) } }
            .onFailure { append(context, "$label: clearing failed: ${it.javaClass.simpleName}: ${it.message}") }
        runCatching { trip(context, label, tokens) }
    }

    private suspend fun trip(context: Context, label: String, tokens: Tokens) {
        val started = System.nanoTime()
        fun ms() = (System.nanoTime() - started) / 1_000_000
        runCatching {
            val drive = client(tokens)
            val folder = drive.ensureFolder(FOLDER)
            val name = "spike-${ZonedDateTime.now().toLocalDateTime().withNano(0)}.txt"
            val content = "Spendly Drive spike, $label".toByteArray()
            val uploaded = drive.upload(folder, name, content, "text/plain")
            val listed = drive.list(folder)
            val back = drive.download(uploaded.id)
            drive.delete(uploaded.id)
            val after = drive.list(folder)
            check(listed.any { it.id == uploaded.id }) { "uploaded file missing from the list" }
            check(back.contentEquals(content)) { "downloaded bytes differ" }
            check(after.none { it.id == uploaded.id }) { "deleted file still listed" }
            "ok: folder, upload ${content.size} B, list ${listed.size}, download, delete (${ms()} ms)"
        }.fold(
            onSuccess = { append(context, "$label round trip $it") },
            onFailure = {
                append(context, "$label round trip FAILED after ${ms()} ms: ${it.javaClass.simpleName}: ${it.message}")
                throw it
            },
        )
    }

    suspend fun append(context: Context, line: String) = withContext(Dispatchers.IO) {
        File(context.filesDir, FILE).appendText("${OffsetDateTime.now().withNano(0)}  $line\n")
    }

    suspend fun read(context: Context): String = withContext(Dispatchers.IO) {
        File(context.filesDir, FILE).takeIf { it.exists() }?.readText().orEmpty()
    }
}
