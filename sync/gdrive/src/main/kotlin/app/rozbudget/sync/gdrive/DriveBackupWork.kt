package app.rozbudget.sync.gdrive

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.hilt.work.HiltWorker
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import app.rozbudget.core.domain.backup.cloud.BackupFrequency
import app.rozbudget.core.domain.backup.cloud.BackupTrigger
import app.rozbudget.core.domain.backup.cloud.RunOutcome
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/** Runs one backup for WorkManager. Passing failures are retried with backoff; the schedule carries on either way. */
@HiltWorker
class DriveBackupWorker @AssistedInject constructor(@Assisted context: Context, @Assisted params: WorkerParameters, private val runner: DriveBackupRunner) :
    CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val trigger = inputData.getString(KEY_TRIGGER)?.let { name -> BackupTrigger.entries.firstOrNull { it.name == name } } ?: BackupTrigger.SCHEDULED
        val outcome = runner.run(trigger)
        return if (outcome is RunOutcome.Failed && outcome.retry && runAttemptCount < MAX_RETRIES) Result.retry() else Result.success()
    }

    /** Expedited work runs as a foreground service before Android 12; this is its notification. */
    override suspend fun getForegroundInfo(): ForegroundInfo {
        BackupNotifications.ensureChannel(applicationContext)
        val notification = NotificationCompat.Builder(applicationContext, BackupNotifications.CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_backup)
            .setContentTitle("Backing up to Google Drive")
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .build()
        return ForegroundInfo(BackupNotifications.ID_PROGRESS, notification)
    }

    companion object {
        const val KEY_TRIGGER = "trigger"
        const val MAX_RETRIES = 5
    }
}

/** Schedules backups: a periodic check gated by the frequency, plus prompt catch-ups. */
@Singleton
class DriveBackupScheduler @Inject constructor(@param:ApplicationContext private val context: Context) {
    private val work get() = WorkManager.getInstance(context)

    /** [replace]: the frequency changed, so restart the period now; otherwise keep any existing schedule. */
    fun schedule(frequency: BackupFrequency, replace: Boolean) {
        val request = PeriodicWorkRequestBuilder<DriveBackupWorker>(checkInterval(frequency))
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).setRequiresBatteryNotLow(true).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.MINUTES)
            .setInputData(workDataOf(DriveBackupWorker.KEY_TRIGGER to BackupTrigger.SCHEDULED.name))
            .build()
        work.enqueueUniquePeriodicWork(PERIODIC, if (replace) ExistingPeriodicWorkPolicy.CANCEL_AND_REENQUEUE else ExistingPeriodicWorkPolicy.KEEP, request)
    }

    /** A prompt one-off backup, expedited so Battery Saver doesn't hold it for hours (T52). */
    fun catchUp() {
        val request = OneTimeWorkRequestBuilder<DriveBackupWorker>()
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.MINUTES)
            .setInputData(workDataOf(DriveBackupWorker.KEY_TRIGGER to BackupTrigger.CATCH_UP.name))
            .build()
        work.enqueueUniqueWork(CATCH_UP, ExistingWorkPolicy.KEEP, request)
    }

    fun cancel() {
        work.cancelUniqueWork(PERIODIC)
        work.cancelUniqueWork(CATCH_UP)
    }

    companion object {
        const val PERIODIC = "drive-backup"
        const val CATCH_UP = "drive-backup-now"

        /** As often as the frequency, at least daily: longer intervals are gated by the schedule's `isDue`. */
        fun checkInterval(frequency: BackupFrequency): Duration = minOf(frequency.approximate, Duration.ofDays(1))
    }
}

/** Backup alerts as notifications. Tapping one opens Roz Budget's backup settings. */
@Singleton
class BackupNotifications @Inject constructor(@param:ApplicationContext private val context: Context) : BackupAlerts {

    override fun needsConsent() = post(
        ID_ALERT,
        "Reconnect Google Drive",
        "Google wants you to approve Roz Budget's access to Drive again. Backups wait until you do.",
    )

    override fun failing(since: Instant, message: String) {
        val day = DateTimeFormatter.ofPattern("d MMM, h:mm a", Locale.ENGLISH).format(since.atZone(ZoneId.systemDefault()))
        post(ID_ALERT, "Backups aren't working", "None has succeeded since $day. $message.")
    }

    override fun clear() = NotificationManagerCompat.from(context).cancel(ID_ALERT)

    private fun post(id: Int, title: String, text: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return // Settings shows the same status
        }
        ensureChannel(context)
        val open = context.packageManager.getLaunchIntentForPackage(context.packageName)
            ?.putExtra(EXTRA_OPEN, OPEN_BACKUP)
            ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val tap = open?.let { PendingIntent.getActivity(context, id, it, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT) }
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_backup)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(tap)
            .setAutoCancel(true)
            .build()
        @Suppress("MissingPermission") // checked above
        NotificationManagerCompat.from(context).notify(id, notification)
    }

    companion object {
        const val CHANNEL = "backups"
        const val ID_ALERT = 4101
        const val ID_PROGRESS = 4102

        /** Launch extra asking the app to open its backup settings. */
        const val EXTRA_OPEN = "app.rozbudget.OPEN"
        const val OPEN_BACKUP = "backup"

        fun ensureChannel(context: Context) {
            val manager = context.getSystemService(NotificationManager::class.java)
            if (manager.getNotificationChannel(CHANNEL) == null) {
                manager.createNotificationChannel(NotificationChannel(CHANNEL, "Backups", NotificationManager.IMPORTANCE_DEFAULT))
            }
        }
    }
}
