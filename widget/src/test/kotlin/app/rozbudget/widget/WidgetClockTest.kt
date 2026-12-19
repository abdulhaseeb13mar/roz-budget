package app.rozbudget.widget

import android.app.AlarmManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf

@RunWith(AndroidJUnit4::class)
class WidgetClockTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val alarms = shadowOf(context.getSystemService(AlarmManager::class.java))

    @Test fun armsAPreciseAlarmAndOneThatBatterySaverLetsThrough() {
        WidgetClock.start(context)

        val (saverProof, precise) = alarms.scheduledAlarms.partition { it.isAllowWhileIdle }
        assertThat(precise).hasSize(1)
        assertThat(saverProof).hasSize(1)
        assertThat(precise.single().type).isEqualTo(AlarmManager.RTC)
        assertThat(precise.single().windowLengthMs).isEqualTo(10 * 60_000L)
        assertThat(saverProof.single().type).isEqualTo(AlarmManager.RTC)
        assertThat(saverProof.single().triggerAtMs).isEqualTo(precise.single().triggerAtMs)
    }

    @Test fun rearmingOnEveryRenderReplacesBothAlarms() {
        WidgetClock.start(context)
        WidgetClock.ensureScheduled(context)
        WidgetClock.ensureScheduled(context)

        assertThat(alarms.scheduledAlarms).hasSize(2)
    }

    @Test fun removingTheLastWidgetCancelsBothAlarmsAndTheClockReceiver() {
        WidgetClock.start(context)
        WidgetClock.stop(context)

        assertThat(alarms.scheduledAlarms).isEmpty()
        val receiver = ComponentName(context, WidgetClockReceiver::class.java)
        assertThat(context.packageManager.getComponentEnabledSetting(receiver))
            .isEqualTo(PackageManager.COMPONENT_ENABLED_STATE_DISABLED)
    }
}
