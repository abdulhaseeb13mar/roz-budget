package app.rozbudget

import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.accessibility.enableAccessibilityChecks
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.tryPerformAccessibilityChecks
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Walks the dev build through its main screens and runs Google's Accessibility Test Framework on
 * each: touch targets, labels, contrast, duplicate descriptions. Emulator only (scripts/a11y-check.sh).
 * Works with an empty Roz Budget (Welcome → Start fresh) or with data.
 */
@RunWith(AndroidJUnit4::class)
class AccessibilityWalkTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private val problems = mutableListOf<String>()

    private fun check(screen: String) {
        compose.waitForIdle()
        try {
            compose.onRoot().tryPerformAccessibilityChecks()
        } catch (e: Throwable) {
            problems += "$screen: ${e.message}"
        }
    }

    private fun has(text: String) = compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    private fun tap(text: String) = compose.onAllNodesWithText(text).onFirst().performClick()

    private fun back() {
        compose.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
    }

    private fun scrollTo(text: String): SemanticsNodeInteraction {
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(text))
        return compose.onNodeWithText(text)
    }

    @Test fun mainScreensPassAccessibilityChecks() {
        compose.enableAccessibilityChecks()
        compose.waitForIdle()
        if (has("Start fresh")) {
            check("Welcome")
            tap("Start fresh")
        }
        check("Home")

        compose.onNodeWithContentDescription("Add expense").performClick()
        check("Add expense")
        back()

        tap("Explore")
        check("Explore")
        tap("Insights")
        check("Insights")
        tap("Home")

        compose.onNodeWithContentDescription("Settings").performClick()
        check("Settings")
        for (screen in listOf("Categories", "Backup & restore", "Delete all data", "Open-source licences")) {
            scrollTo(screen).performClick()
            check(screen)
            back()
        }

        assertTrue("Accessibility problems:\n" + problems.joinToString("\n\n"), problems.isEmpty())
    }
}
