package app.rozbudget.core.domain.backup.cloud

import kotlinx.coroutines.flow.Flow
import java.time.Duration
import java.time.Instant
import java.time.Period

/**
 * How often automatic backups run (docs/PLAN.md §10.4). Short intervals are exact durations;
 * monthly and longer follow the calendar.
 */
enum class BackupFrequency(val label: String, val duration: Duration? = null, val period: Period? = null) {
    THREE_A_DAY("3 times a day", duration = Duration.ofHours(8)),
    TWICE_A_DAY("Twice a day", duration = Duration.ofHours(12)),
    DAILY("Daily", duration = Duration.ofDays(1)),
    EVERY_3_DAYS("Every 3 days", duration = Duration.ofDays(3)),
    WEEKLY("Weekly", duration = Duration.ofDays(7)),
    EVERY_2_WEEKS("Every 2 weeks", duration = Duration.ofDays(14)),
    MONTHLY("Monthly", period = Period.ofMonths(1)),
    QUARTERLY("Every 3 months", period = Period.ofMonths(3)),
    TWICE_A_YEAR("Every 6 months", period = Period.ofMonths(6)),
    YEARLY("Yearly", period = Period.ofYears(1)),
    ;

    /** A rough length, for scheduling checks and "failing for twice the interval". */
    val approximate: Duration get() = duration ?: Duration.ofDays(period!!.toTotalMonths() * 30)

    companion object {
        val DEFAULT = TWICE_A_DAY
    }
}

/** One backup attempt, kept for the history in Settings. */
data class BackupRun(
    val at: Instant,
    val result: Result,
    /** Bytes uploaded ([Result.UPLOADED]). */
    val sizeBytes: Long? = null,
    /** What went wrong ([Result.FAILED]), written for the user. */
    val message: String? = null,
) {
    enum class Result { UPLOADED, UNCHANGED, FAILED }
}

/** Where automatic Drive backups stand. Nothing here identifies the Google account. */
data class CloudBackupState(
    val connected: Boolean = false,
    val frequency: BackupFrequency = BackupFrequency.DEFAULT,
    /** The last time a backup was uploaded or found unchanged. */
    val lastSuccessAt: Instant? = null,
    /** The content fingerprint of the last upload: an unchanged ledger isn't uploaded again. */
    val lastUploadedSha: String? = null,
    /** Since when every attempt has failed; null after a success. */
    val failingSince: Instant? = null,
    /** Google wants the user to approve Drive access again; backups wait until they do. */
    val needsConsent: Boolean = false,
    /** Newest first, at most [HISTORY]. */
    val history: List<BackupRun> = emptyList(),
) {
    val lastRun: BackupRun? get() = history.firstOrNull()

    companion object {
        const val HISTORY = 20
    }
}

/** A backup file in the Drive folder. */
data class CloudBackupFile(val id: String, val name: String, val createdAt: Instant, val sizeBytes: Long?, val records: Int? = null)

sealed interface ConnectOutcome {
    data object Connected : ConnectOutcome
    data object Cancelled : ConnectOutcome
    data class Failed(val message: String) : ConnectOutcome
}

/** Why a backup runs: scheduled ones respect the frequency, the others run now. */
enum class BackupTrigger { SCHEDULED, CATCH_UP, MANUAL }

sealed interface RunOutcome {
    data class Uploaded(val sizeBytes: Long) : RunOutcome
    data object Unchanged : RunOutcome

    /** Not due yet, or not connected: nothing was attempted. */
    data object Skipped : RunOutcome

    /** [retry]: a passing problem (network, Drive busy) worth trying again soon. */
    data class Failed(val message: String, val retry: Boolean) : RunOutcome
    data object NeedsConsent : RunOutcome
}

/** Automatic backups to the user's Google Drive (P4-02, P4-03). */
interface CloudBackups {
    val state: Flow<CloudBackupState>

    /** Asks Google for Drive access (showing its consent screen if needed), then turns backups on. */
    suspend fun connect(): ConnectOutcome

    /** Stops backups and forgets the access token. Files in Drive stay. */
    suspend fun disconnect()

    suspend fun setFrequency(frequency: BackupFrequency)

    /** Backs up now, whatever the schedule says. */
    suspend fun backUpNow(): RunOutcome

    /** Schedules a prompt backup when the last one is overdue (app opened; T52). */
    suspend fun catchUpIfOverdue()

    /** Backups in the Drive folder, newest first. */
    suspend fun list(): List<CloudBackupFile>

    /** Downloads [file] and returns a local URI that [app.rozbudget.core.domain.backup.BackupService.inspectFile] reads. */
    suspend fun download(file: CloudBackupFile): String
}

/** Persists [CloudBackupState]; the Drive module writes, the UI reads. */
interface CloudBackupStore {
    val state: Flow<CloudBackupState>
    suspend fun update(transform: (CloudBackupState) -> CloudBackupState)
}
