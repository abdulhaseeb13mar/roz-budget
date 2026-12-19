package app.rozbudget.benchmark

import androidx.benchmark.macro.BaselineProfileMode
import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.ExperimentalMetricApi
import androidx.benchmark.macro.FrameTimingMetric
import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.TraceSectionMetric
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.Until
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Insights with five years of made-up data (P3-08 budget: open ≤ 300 ms). "InsightsOpen" is an
 * async trace section from the tab tap to the first frame after the cards are composed.
 */
@RunWith(AndroidJUnit4::class)
@OptIn(ExperimentalMetricApi::class)
class InsightsBenchmark {
    @get:Rule val rule = MacrobenchmarkRule()

    @Before fun setUp() = seedFiveYears()

    @After fun tearDown() = clearApp()

    /**
     * The first open after a cold start: nothing cached, the data is read and summarised from
     * scratch. (Cold mode kills the app after the setup block, so the app starts here; only the
     * trace section, tap to drawn, is measured.)
     */
    @Test fun openInsights() = rule.measureRepeated(
        packageName = TARGET,
        metrics = listOf(TraceSectionMetric("InsightsOpen", TraceSectionMetric.Mode.First, targetPackageOnly = false)),
        compilationMode = CompilationMode.Partial(BaselineProfileMode.UseIfAvailable),
        iterations = 10,
        startupMode = StartupMode.COLD,
        setupBlock = { pressHome() },
    ) {
        startActivityAndWait()
        device.wait(Until.findObject(By.desc("Add expense")), 5_000)
        openInsights()
    }

    /** Smoothness while scrolling through every card. */
    @Test fun scrollInsights() = rule.measureRepeated(
        packageName = TARGET,
        metrics = listOf(FrameTimingMetric()),
        compilationMode = CompilationMode.Partial(BaselineProfileMode.UseIfAvailable),
        iterations = 5,
        startupMode = StartupMode.WARM,
        setupBlock = {
            pressHome()
            startActivityAndWait()
            openInsights()
        },
    ) {
        val list = device.findObject(By.scrollable(true))
        repeat(3) { list.fling(Direction.DOWN) }
        device.waitForIdle()
    }
}
