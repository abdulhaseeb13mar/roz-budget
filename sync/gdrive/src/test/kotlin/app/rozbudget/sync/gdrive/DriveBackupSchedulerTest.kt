package app.rozbudget.sync.gdrive

import android.content.Context
import android.util.Log
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.Configuration
import androidx.work.NetworkType
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.WorkManagerTestInitHelper
import app.rozbudget.core.domain.backup.cloud.BackupFrequency
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Duration

@RunWith(AndroidJUnit4::class)
class DriveBackupSchedulerTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val scheduler = DriveBackupScheduler(context)
    private val work get() = WorkManager.getInstance(context)

    @Before fun setUp() {
        val config = Configuration.Builder().setMinimumLoggingLevel(Log.WARN).setExecutor(SynchronousExecutor()).build()
        WorkManagerTestInitHelper.initializeTestWorkManager(context, config)
    }

    private fun periodic() = work.getWorkInfosForUniqueWork(DriveBackupScheduler.PERIODIC).get().filter { !it.state.isFinished }

    @Test fun checksAsOftenAsTheFrequencyButAtLeastDaily() {
        assertThat(DriveBackupScheduler.checkInterval(BackupFrequency.THREE_A_DAY)).isEqualTo(Duration.ofHours(8))
        assertThat(DriveBackupScheduler.checkInterval(BackupFrequency.TWICE_A_DAY)).isEqualTo(Duration.ofHours(12))
        assertThat(DriveBackupScheduler.checkInterval(BackupFrequency.YEARLY)).isEqualTo(Duration.ofDays(1))
    }

    @Test fun schedulesOnePeriodicCheckNeedingANetworkAndBattery() {
        scheduler.schedule(BackupFrequency.TWICE_A_DAY, replace = true)
        scheduler.schedule(BackupFrequency.TWICE_A_DAY, replace = false)

        val info = periodic().single()
        assertThat(info.periodicityInfo!!.repeatIntervalMillis).isEqualTo(Duration.ofHours(12).toMillis())
        assertThat(info.constraints.requiredNetworkType).isEqualTo(NetworkType.CONNECTED)
        assertThat(info.constraints.requiresBatteryNotLow()).isTrue()
    }

    @Test fun keepingTheScheduleDoesNotRestartIt() {
        scheduler.schedule(BackupFrequency.TWICE_A_DAY, replace = true)
        val id = periodic().single().id
        scheduler.schedule(BackupFrequency.TWICE_A_DAY, replace = false)
        assertThat(periodic().single().id).isEqualTo(id)

        scheduler.schedule(BackupFrequency.THREE_A_DAY, replace = true)
        val replaced = periodic().single()
        assertThat(replaced.id).isNotEqualTo(id)
        assertThat(replaced.periodicityInfo!!.repeatIntervalMillis).isEqualTo(Duration.ofHours(8).toMillis())
    }

    @Test fun cancellingStopsEverything() {
        scheduler.schedule(BackupFrequency.DAILY, replace = true)
        scheduler.catchUp()
        scheduler.cancel()

        assertThat(periodic()).isEmpty()
        assertThat(work.getWorkInfosForUniqueWork(DriveBackupScheduler.CATCH_UP).get().map { it.state }).doesNotContain(WorkInfo.State.ENQUEUED)
    }
}
