package app.rozbudget.benchmark

import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until

/** The benchmark build of the app (see app/build.gradle.kts): never the real app. */
const val TARGET = "app.rozbudget.bench"

private const val TIMEOUT = 5_000L
private const val FILTER_SETTLE_MS = 400L

private fun UiDevice.waitFor(selector: BySelector) = checkNotNull(wait(Until.findObject(selector), TIMEOUT)) { "Not found on screen: $selector" }

/**
 * Brings the app to an onboarded state with a few expenses, outside any measurement.
 * Idempotent: does nothing when the app is already set up.
 */
fun prepareApp() {
    val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
    device.executeShellCommand("am start -W -n $TARGET/app.rozbudget.MainActivity")
    val fresh = device.wait(Until.findObject(By.text("Start fresh")), TIMEOUT)
    if (fresh != null) {
        fresh.click()
        listOf("450" to "Office lunch", "1200" to "Fuel", "300" to "Taxi").forEach { (amount, category) ->
            device.addExpense(amount, category)
        }
    }
    device.executeShellCommand("am force-stop $TARGET")
}

/** FAB → amount → category (from suggestions, else via search) → Save → back on Home. */
fun UiDevice.addExpense(amount: String, category: String) {
    waitFor(By.desc("Add expense")).click()
    waitFor(By.text("Add expense"))
    amount.forEach { waitFor(By.text(it.toString())).click() }
    val chip = findObject(By.text(category).clazz("android.widget.TextView"))
    if (chip != null) {
        chip.click()
    } else {
        waitFor(By.text("All categories")).click()
        waitFor(By.text("Search categories")).click()
        waitFor(By.clazz("android.widget.EditText")).text = category
        // Let the list re-filter first: clicking a row while it moves can land on empty space.
        waitForIdle()
        SystemClock.sleep(FILTER_SETTLE_MS)
        // The search field now holds the same text; pick the result row, not the field.
        waitFor(By.text(category).clazz("android.widget.TextView")).click()
        check(wait(Until.gone(By.text("Search categories")), TIMEOUT)) { "Category sheet did not close" }
    }
    waitFor(By.text("Save")).click()
    waitFor(By.textStartsWith("Saved Rs"))
}

fun MacrobenchmarkScope.addExpense(amount: String, category: String) = device.addExpense(amount, category)

fun MacrobenchmarkScope.openSettingsAndBack() {
    device.waitFor(By.desc("Settings")).click()
    device.waitFor(By.text("Appearance"))
    device.pressBack()
    device.waitFor(By.desc("Add expense"))
}

/** Home → Explore (list and summary loaded, then a fling through the list) → back to Home. */
fun MacrobenchmarkScope.openExploreAndBack() {
    device.waitFor(By.text("Explore")).click()
    device.waitFor(By.desc("Search"))
    device.waitFor(By.textContains("expenses"))
    device.findObject(By.scrollable(true))?.fling(Direction.DOWN)
    device.waitForIdle()
    device.pressBack()
    device.waitFor(By.desc("Add expense"))
}

fun MacrobenchmarkScope.startQuickAdd() {
    startActivityAndWait(Intent(Intent.ACTION_VIEW, Uri.parse("rozbudget-bench://add")).setPackage(TARGET))
}

private const val SEED_TIMEOUT_MS = 60_000L

/**
 * Wipes the bench app and loads five years of made-up expenses (BenchSeedActivity, bench builds
 * only), outside any measurement. The seeding screen closes itself once the import is verified.
 */
fun seedFiveYears() {
    val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
    device.executeShellCommand("pm clear $TARGET")
    device.executeShellCommand("am start -W -n $TARGET/app.rozbudget.bench.BenchSeedActivity")
    val until = SystemClock.uptimeMillis() + SEED_TIMEOUT_MS
    while ("BenchSeedActivity" in device.executeShellCommand("dumpsys activity activities")) {
        check(SystemClock.uptimeMillis() < until) { "Seeding did not finish" }
        SystemClock.sleep(250)
    }
    device.executeShellCommand("am force-stop $TARGET")
}

/** Leaves the bench app empty again, so other benchmarks set up as usual. */
fun clearApp() {
    UiDevice.getInstance(InstrumentationRegistry.getInstrumentation()).executeShellCommand("pm clear $TARGET")
}

/** Home → Insights, waiting for the cards (not the loading state). */
fun MacrobenchmarkScope.openInsights() {
    device.waitFor(By.text("Insights")).click()
    device.waitFor(By.text("Overview"))
}

/** Insights → a fling to the bottom and back up, then category detail and back. */
fun MacrobenchmarkScope.browseInsights() {
    openInsights()
    val list = device.findObject(By.scrollable(true))
    list?.fling(Direction.DOWN)
    list?.fling(Direction.DOWN)
    device.waitForIdle()
    list?.fling(Direction.UP)
    list?.fling(Direction.UP)
    device.waitForIdle()
    device.findObject(By.text("Categories"))?.let {
        device.findObject(By.textContains("%"))?.click()
        device.waitForIdle()
        device.pressBack()
    }
    device.waitFor(By.desc("Months by year")).click()
    device.waitFor(By.text("Total"))
    device.pressBack()
    device.waitFor(By.desc("Compare two periods")).click()
    device.waitFor(By.text("Against"))
    device.pressBack()
    device.waitFor(By.text("Overview"))
}
