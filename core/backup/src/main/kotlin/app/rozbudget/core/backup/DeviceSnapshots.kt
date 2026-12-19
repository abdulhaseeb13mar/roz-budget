package app.rozbudget.core.backup

import android.content.Context
import app.rozbudget.core.database.RozBudgetDatabase
import app.rozbudget.core.domain.AppInfo
import app.rozbudget.core.domain.di.ApplicationScope
import app.rozbudget.core.domain.ledger.ChangeReason
import app.rozbudget.core.domain.ledger.LedgerChangeListener
import app.rozbudget.core.domain.time.AppClock
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The files Android Auto Backup carries (see the app's data_extraction_rules.xml): a consistent
 * snapshot of the ledger, never the live database.
 *
 * - `latest.rozbudget`: refreshed a few seconds after every change.
 * - `previous-install.rozbudget`: what Android restored onto a fresh install, set aside before the
 *   first write so that tapping "Start fresh" can never destroy it.
 */
@Singleton
class DeviceSnapshotStore internal constructor(dirProvider: () -> File) {
    // Resolved on first use, off the main thread: Context.getFilesDir() touches the disk.
    @Inject constructor(@ApplicationContext context: Context) : this({ File(context.filesDir, DIR) })

    internal constructor(dir: File) : this({ dir })

    private val dir by lazy(dirProvider)
    private val latest get() = File(dir, LATEST)
    private val previous get() = File(dir, PREVIOUS)

    @Volatile private var latestShaCache: String? = null

    suspend fun latestSha(): String? = latestShaCache ?: withContext(Dispatchers.IO) {
        latest.takeIf { it.isFile }?.let { f -> runCatching { BackupCodec.readManifest(f.readBytes()).dataSha256 }.getOrNull() }
    }?.also { latestShaCache = it }

    suspend fun writeLatest(bytes: ByteArray, sha: String) = withContext(Dispatchers.IO) {
        dir.mkdirs()
        val tmp = File(dir, "$LATEST.tmp")
        tmp.outputStream().use { out ->
            out.write(bytes)
            out.fd.sync()
        }
        check(tmp.renameTo(latest)) { "Could not replace snapshot" }
        latestShaCache = sha
    }

    /** On a fresh install: keep what Android restored aside, out of reach of the next write. */
    suspend fun setAsidePreviousInstall() = withContext(Dispatchers.IO) {
        if (latest.isFile) {
            previous.delete()
            check(latest.renameTo(previous)) { "Could not keep previous snapshot" }
            latestShaCache = null
        }
    }

    suspend fun previousInstall(): ByteArray? = withContext(Dispatchers.IO) { previous.takeIf { it.isFile }?.readBytes() }

    suspend fun deletePreviousInstall() = withContext(Dispatchers.IO) { previous.delete() }

    internal fun latestFile(): File = latest

    companion object {
        const val DIR = "snapshot"
        const val LATEST = "latest.$BACKUP_EXTENSION"
        const val PREVIOUS = "previous-install.$BACKUP_EXTENSION"
    }
}

/** Keeps [DeviceSnapshotStore.latest] current: a few seconds after changes, and at app start. */
@Singleton
class DeviceSnapshotWriter @Inject constructor(
    private val store: DeviceSnapshotStore,
    private val snapshots: LedgerSnapshots,
    private val appInfo: AppInfo,
    private val clock: AppClock,
    @param:ApplicationScope private val scope: CoroutineScope,
) : LedgerChangeListener {
    private val started = CompletableDeferred<Unit>()
    private val requests = Channel<Unit>(Channel.CONFLATED)
    private val mutex = Mutex()

    init {
        scope.launch {
            started.await()
            for (request in requests) {
                delay(DEBOUNCE_MS) // a burst of edits becomes one write
                runCatching { writeIfChanged() }
            }
        }
    }

    override fun onLedgerChanged(reason: ChangeReason) {
        requests.trySend(Unit)
    }

    /** Once per process start, before any write. */
    suspend fun onAppStart() {
        try {
            if (snapshots.isEmpty()) store.setAsidePreviousInstall() else requests.trySend(Unit)
        } finally {
            started.complete(Unit)
        }
    }

    suspend fun awaitStarted() = started.await()

    /** Writes a new snapshot when the data differs from the last one. Never writes an empty ledger. */
    suspend fun writeIfChanged(): Boolean = mutex.withLock {
        if (snapshots.isEmpty()) return false
        val data = snapshots.capture()
        val sha = BackupCodec.sha256(BackupCodec.dataBytes(data))
        if (sha == store.latestSha()) return false
        val bytes = BackupCodec.encode(data, RozBudgetDatabase.VERSION, appInfo.versionName, clock.instant())
        store.writeLatest(bytes, sha)
        true
    }

    private companion object {
        const val DEBOUNCE_MS = 3_000L
    }
}
