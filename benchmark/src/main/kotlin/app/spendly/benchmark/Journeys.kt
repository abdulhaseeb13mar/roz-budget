package app.spendly.benchmark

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
const val TARGET = "app.spendly.bench"

private const val TIMEOUT = 5_000L
private const val FILTER_SETTLE_MS = 400L

private fun UiDevice.waitFor(selector: BySelector) = checkNotNull(wait(Until.findObject(selector), TIMEOUT)) { "Not found on screen: $selector" }

/**
 * Brings the app to an onboarded state with a few expenses, outside any measurement.
 * Idempotent: does nothing when the app is already set up.
 */
fun prepareApp() {
    val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
    device.executeShellCommand("am start -W -n $TARGET/app.spendly.MainActivity")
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
    startActivityAndWait(Intent(Intent.ACTION_VIEW, Uri.parse("spendly-bench://add")).setPackage(TARGET))
}
