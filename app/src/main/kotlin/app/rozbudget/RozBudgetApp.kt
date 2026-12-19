package app.rozbudget

import android.app.Activity
import android.app.Application
import android.os.Bundle
import android.os.StrictMode
import android.widget.Toast
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import app.rozbudget.core.backup.DeviceSnapshotWriter
import app.rozbudget.core.data.diagnostics.FileCrashLog
import app.rozbudget.core.domain.backup.cloud.CloudBackups
import app.rozbudget.core.domain.di.ApplicationScope
import app.rozbudget.core.ui.AppMessages
import app.rozbudget.widget.WidgetUpdater
import app.rozbudget.widget.Widgets
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

@HiltAndroidApp
class RozBudgetApp :
    Application(),
    Configuration.Provider {
    @Inject lateinit var messages: AppMessages

    @Inject @ApplicationScope
    lateinit var appScope: CoroutineScope

    @Inject lateinit var snapshotWriter: dagger.Lazy<DeviceSnapshotWriter>

    @Inject lateinit var widgetUpdater: dagger.Lazy<WidgetUpdater>

    @Inject lateinit var workerFactory: dagger.Lazy<HiltWorkerFactory>

    @Inject lateinit var cloudBackups: dagger.Lazy<CloudBackups>

    /** On-demand WorkManager: nothing is initialised at start-up (see the manifest). */
    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(workerFactory.get()).build()

    /** MainActivity instances currently started: they show messages as snackbars themselves. */
    private var visibleMain = 0

    override fun onCreate() {
        // First, so even a crash during start-up is recorded (on this phone only, T18).
        FileCrashLog.install(this, "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})${if (BuildConfig.DEBUG) " debug" else ""}")
        if (BuildConfig.DEBUG) enableStrictMode()
        super.onCreate()
        registerActivityLifecycleCallbacks(MainVisibility())
        // Off the main thread: sets aside a restored snapshot on a fresh install, else refreshes it.
        appScope.launch(Dispatchers.IO) { snapshotWriter.get().onAppStart() }
        // Also reads settings early, off the main thread: Quick Add and Home can then usually draw their
        // content in the first frame instead of a blank one (measured on the emulator, 18 Dec).
        appScope.launch(Dispatchers.Default) { widgetUpdater.get().watchSettings() }
        // Delayed so they stay out of start-up: a Drive backup that Battery Saver held back runs soon
        // after the app is opened (T52), and any widget whose last update was lost is redrawn, at most
        // twice a day (T72, T75).
        appScope.launch(Dispatchers.IO) {
            delay(CATCH_UP_DELAY_MS)
            runCatching { cloudBackups.get().catchUpIfOverdue() }
            runCatching { Widgets.healIfDue(this@RozBudgetApp) }
        }
        // Messages posted while no snackbar can show them (e.g. Quick add just finished) become toasts.
        appScope.launch {
            messages.messages.collect { message ->
                withContext(Dispatchers.Main) {
                    if (visibleMain == 0) Toast.makeText(this@RozBudgetApp, message.text, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun enableStrictMode() {
        StrictMode.setThreadPolicy(StrictMode.ThreadPolicy.Builder().detectAll().penaltyLog().build())
        StrictMode.setVmPolicy(
            StrictMode.VmPolicy.Builder()
                .detectLeakedClosableObjects()
                .detectLeakedSqlLiteObjects()
                .detectActivityLeaks()
                .penaltyLog()
                .build(),
        )
    }

    private inner class MainVisibility : ActivityLifecycleCallbacks {
        override fun onActivityStarted(activity: Activity) {
            if (activity is MainActivity) visibleMain++
        }
        override fun onActivityStopped(activity: Activity) {
            if (activity is MainActivity) visibleMain--
        }
        override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
        override fun onActivityResumed(activity: Activity) = Unit
        override fun onActivityPaused(activity: Activity) = Unit
        override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
        override fun onActivityDestroyed(activity: Activity) = Unit
    }

    private companion object {
        const val CATCH_UP_DELAY_MS = 5_000L
    }
}
