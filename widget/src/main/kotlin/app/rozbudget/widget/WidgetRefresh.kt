package app.rozbudget.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.updateAll
import app.rozbudget.core.domain.di.ApplicationScope
import app.rozbudget.core.domain.ledger.ChangeReason
import app.rozbudget.core.domain.ledger.LedgerChangeListener
import app.rozbudget.core.domain.repository.SettingsRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.ZonedDateTime
import javax.inject.Inject
import javax.inject.Singleton

class MonthWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = MonthWidget()

    /** First month widget placed: start following the clock. */
    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        WidgetClock.start(context)
    }

    /** Last month widget removed: stop waking for it. */
    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        WidgetClock.stop(context)
    }
}

class QuickAddWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = QuickAddWidget()
}

/**
 * Redraws every Roz Budget widget. A widget leaves its loading layout only when the app answers an
 * update; if the process dies first (seen when the app was restarted during an install), Quick Add had
 * nothing else to redraw it and its + did nothing. Runs shortly after each app start and with the
 * daily clock refresh.
 */
object Widgets {
    /** At most this often, an app start redraws the widgets in case an update was lost (T72, T75). */
    const val HEAL_INTERVAL_MS = 12 * 60 * 60 * 1000L
    private const val PREFS = "widget_heal"
    private const val LAST_HEAL = "last_heal_at"

    suspend fun refreshAll(context: Context) {
        MonthWidget().updateAll(context)
        QuickAddWidget().updateAll(context)
    }

    /**
     * Redraws the widgets if the last healing redraw is older than [HEAL_INTERVAL_MS]. Each redraw keeps
     * Glance's session worker, and so the process, alive for up to a minute, so not on every app start.
     * Writes and the midnight alarm still redraw at once. Call off the main thread (reads preferences).
     */
    suspend fun healIfDue(context: Context, now: Long = System.currentTimeMillis()) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (!isHealDue(prefs.getLong(LAST_HEAL, 0L), now)) return
        prefs.edit().putLong(LAST_HEAL, now).apply()
        refreshAll(context)
    }

    /** Due when never healed, after [HEAL_INTERVAL_MS], or when the clock went backwards. */
    fun isHealDue(lastHealAt: Long, now: Long): Boolean = lastHealAt == 0L || now - lastHealAt !in 0 until HEAL_INTERVAL_MS
}

/**
 * Keeps the month widget on the right day: a refresh just after midnight (which also rolls the
 * month over) and after a reboot, time change or time-zone change. The midnight alarms are inexact
 * and don't wake the phone: they fire the next time the phone is in use, which is when a widget can
 * be seen.
 */
object WidgetClock {
    internal const val ACTION_MIDNIGHT = "app.rozbudget.widget.action.MIDNIGHT"
    private const val WINDOW_MS = 10 * 60_000L
    private const val PRECISE = 0
    private const val SAVER_PROOF = 1

    /** Time from [now] until 00:01 the next day, in [now]'s zone (DST-safe). */
    fun untilNextRefresh(now: ZonedDateTime): Duration = Duration.between(now, now.toLocalDate().plusDays(1).atTime(0, 1).atZone(now.zone))

    fun start(context: Context) {
        setReceiverEnabled(context, true)
        schedule(context)
    }

    fun stop(context: Context) {
        setReceiverEnabled(context, false)
        val alarms = context.getSystemService(AlarmManager::class.java) ?: return
        alarms.cancel(midnightIntent(context, PRECISE))
        alarms.cancel(midnightIntent(context, SAVER_PROOF))
    }

    /** Called on every render: re-arms the alarms if the process or the device restarted. */
    fun ensureScheduled(context: Context) = schedule(context)

    internal fun schedule(context: Context) {
        val alarms = context.getSystemService(AlarmManager::class.java) ?: return
        val at = System.currentTimeMillis() + untilNextRefresh(ZonedDateTime.now()).toMillis()
        // Within 10 minutes (the shortest window allowed) rather than the default hour, so the 1st of
        // the month never shows last month for long.
        alarms.setWindow(AlarmManager.RTC, at, WINDOW_MS, midnightIntent(context, PRECISE))
        // Battery Saver, including the Adaptive Battery Saver Pixels turn on by themselves for much of
        // the day, holds ordinary alarms of background apps until the app is opened or the phone
        // charges. An allow-while-idle alarm still fires, within the hour. Whichever fires first
        // re-arms both for the next night, replacing the other.
        alarms.setAndAllowWhileIdle(AlarmManager.RTC, at, midnightIntent(context, SAVER_PROOF))
    }

    private fun midnightIntent(context: Context, requestCode: Int): PendingIntent = PendingIntent.getBroadcast(
        context,
        requestCode,
        Intent(context, WidgetClockReceiver::class.java).setAction(ACTION_MIDNIGHT),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun setReceiverEnabled(context: Context, enabled: Boolean) {
        context.packageManager.setComponentEnabledSetting(
            ComponentName(context, WidgetClockReceiver::class.java),
            if (enabled) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
            PackageManager.DONT_KILL_APP,
        )
    }
}

/** Midnight alarm, reboot, time and time-zone changes: redraw the month widget and re-arm. */
class WidgetClockReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        val pending = goAsync()
        // Off the main thread: Glance opens its state file on first use (StrictMode flagged it).
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            try {
                WidgetClock.schedule(app)
                DayChanges.bump()
                Widgets.refreshAll(app)
            } finally {
                pending.finish()
            }
        }
    }
}

/**
 * Redraws the month widget shortly after any ledger change, or a change to a setting it shows (money
 * format, month start). Bursts collapse into one redraw.
 */
@Singleton
class WidgetUpdater @Inject constructor(
    @param:ApplicationContext private val context: Context,
    @param:ApplicationScope private val scope: CoroutineScope,
    private val settings: SettingsRepository,
) : LedgerChangeListener {
    private var pending: Job? = null

    /** Once per process start: settings writes don't notify ledger listeners. */
    suspend fun watchSettings() {
        settings.settings
            .map { it.moneyFormat to it.periodConfig }
            .distinctUntilChanged()
            .drop(1)
            .collect { redraw() }
    }

    override fun onLedgerChanged(reason: ChangeReason) = redraw()

    private fun redraw() {
        synchronized(this) {
            pending?.cancel()
            pending = scope.launch {
                delay(DEBOUNCE_MS)
                MonthWidget().updateAll(context)
            }
        }
    }

    companion object {
        const val DEBOUNCE_MS = 250L
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class WidgetModule {
    @Binds
    @IntoSet
    abstract fun widgetUpdater(updater: WidgetUpdater): LedgerChangeListener
}
