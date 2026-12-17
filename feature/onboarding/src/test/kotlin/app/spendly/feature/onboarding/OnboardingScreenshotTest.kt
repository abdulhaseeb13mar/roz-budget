package app.spendly.feature.onboarding

import androidx.compose.runtime.Composable
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.spendly.core.designsystem.theme.SpendlyTheme
import app.spendly.core.domain.importer.ImportOutcome
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.collections.immutable.persistentListOf
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class OnboardingScreenshotTest {
    private fun shot(name: String, content: @Composable () -> Unit) = listOf(false to "light", true to "dark").forEach { (dark, suffix) ->
        captureRoboImage("src/test/screenshots/${name}_$suffix.png") { SpendlyTheme(darkTheme = dark) { content() } }
    }

    @Test fun welcome() = shot("welcome") { WelcomeScreen(onImport = {}, onStartFresh = {}) }

    @Test fun welcomeBack() = shot("welcome_restore") {
        WelcomeScreen(onImport = {}, onStartFresh = {}, offer = DeviceBackupOffer.Available("Backup from 17 Dec 2026, 9:30 PM · 4,058 records"))
    }

    @Test fun preview() = shot("import_preview") {
        ImportScreen(
            state = ImportUiState.Preview(
                PreviewModel(
                    fileName = "wallet-export.csv",
                    timeZone = "Pakistan Time (UTC+05:00)",
                    rows = 1_250,
                    dateRange = "1 Mar 2022 – 16 Dec 2026",
                    expenses = 1_230,
                    expenseTotal = "Rs 2,345,600",
                    hiddenIncome = 20,
                    groups = persistentListOf(
                        GroupSummary("Food & Drinks", "Restaurants, Office lunch, Home food"),
                        GroupSummary("Vehicle", "Fuel, Parking"),
                    ),
                    categoryCount = 5,
                    warnings = persistentListOf("Line 88: amount is not a number"),
                    warningCount = 1,
                    alreadyPresent = 0,
                    newRows = 1_249,
                ),
            ),
            onBack = {},
            onPick = {},
            onImport = {},
            onUndo = {},
            onRetry = {},
            onFinished = {},
        )
    }

    @Test fun done() = shot("import_done") {
        ImportScreen(
            state = ImportUiState.Done(ImportOutcome("b1", 1_249, 0, 7, 1_249, 1_249, emptyList())),
            onBack = {},
            onPick = {},
            onImport = {},
            onUndo = {},
            onRetry = {},
            onFinished = {},
        )
    }
}
