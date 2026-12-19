package app.rozbudget.benchmark

import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Records the code paths of everyday use (cold start to Home, add an expense, Settings, Quick Add,
 * Explore, Insights) so they ship precompiled. Run with scripts/baseline-profile.sh; output is committed under app/src/main.
 */
@LargeTest
@RunWith(AndroidJUnit4::class)
class BaselineProfileGenerator {
    @get:Rule val rule = BaselineProfileRule()

    @Before fun setUp() = prepareApp()

    @Test fun generate() = rule.collect(packageName = TARGET, includeInStartupProfile = true) {
        pressHome()
        startActivityAndWait()
        addExpense("450", "Office lunch")
        openSettingsAndBack()
        startQuickAdd()
        addQuickExpenseAndFinish()
    }

    /** Explore: precompiled, but kept out of the startup profile so it doesn't crowd start-up's dex layout. */
    @Test fun explore() = rule.collect(packageName = TARGET, includeInStartupProfile = false) {
        pressHome()
        startActivityAndWait()
        openExploreAndBack()
    }

    /** Insights and its screens, on five years of data so every card draws; kept out of the startup profile. */
    @Test fun insights() {
        seedFiveYears()
        try {
            rule.collect(packageName = TARGET, includeInStartupProfile = false) {
                pressHome()
                startActivityAndWait()
                browseInsights()
            }
        } finally {
            clearApp()
        }
    }

    private fun androidx.benchmark.macro.MacrobenchmarkScope.addQuickExpenseAndFinish() {
        val d = device
        "120".forEach { d.wait(androidx.test.uiautomator.Until.findObject(androidx.test.uiautomator.By.text(it.toString())), 5_000)?.click() }
        d.wait(androidx.test.uiautomator.Until.findObject(androidx.test.uiautomator.By.text("Taxi")), 5_000)?.click()
        d.wait(androidx.test.uiautomator.Until.findObject(androidx.test.uiautomator.By.text("Save")), 5_000)?.click()
        d.waitForIdle()
    }
}
