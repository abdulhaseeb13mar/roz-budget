package app.rozbudget.core.ui

import android.os.Build
import android.os.SystemClock
import android.os.Trace
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos

/**
 * "Tap → content on screen" as an async trace section, which the macrobenchmarks read
 * (TraceSectionMetric). Costs nothing unless a trace is being recorded.
 *
 * On a phone, without tools: `adb shell setprop log.tag.RozBudgetPerf DEBUG`, then each open logs
 * "InsightsOpen 123 ms". Off by default, so the release app logs nothing.
 */
object OpenTrace {
    const val INSIGHTS = "InsightsOpen"

    private const val COOKIE = 0x5370
    private const val TAG = "RozBudgetPerf"
    private val started = HashMap<String, Long>()

    fun begin(name: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) Trace.beginAsyncSection(name, COOKIE)
        if (Log.isLoggable(TAG, Log.DEBUG)) started[name] = SystemClock.uptimeMillis()
    }

    fun end(name: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) Trace.endAsyncSection(name, COOKIE)
        started.remove(name)?.let { Log.d(TAG, "$name ${SystemClock.uptimeMillis() - it} ms") }
    }
}

/** Ends [name] once [ready] content has been drawn: the frame after the one that composed it. */
@Composable
fun EndOpenTraceWhen(name: String, ready: Boolean) {
    LaunchedEffect(name, ready) {
        if (ready) {
            withFrameNanos { }
            OpenTrace.end(name)
        }
    }
}
