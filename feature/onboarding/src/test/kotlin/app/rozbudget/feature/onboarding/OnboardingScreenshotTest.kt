package app.rozbudget.feature.onboarding

import androidx.compose.runtime.Composable
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.rozbudget.core.designsystem.theme.RozBudgetTheme
import app.rozbudget.core.domain.backup.BackupImportOutcome
import app.rozbudget.core.domain.backup.ImportMode
import app.rozbudget.core.model.MoneyFormat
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
        captureRoboImage("src/test/screenshots/${name}_$suffix.png") { RozBudgetTheme(darkTheme = dark) { content() } }
    }

    @Test fun welcome() = shot("welcome") {
        WelcomeScreen(onImport = {}, onStartFresh = {}, money = MoneyFormat("USD", "$", showDecimals = true))
    }

    @Test fun welcomeBack() = shot("welcome_restore") {
        WelcomeScreen(onImport = {}, onStartFresh = {}, offer = DeviceBackupOffer.Available("Backup from 17 Dec 2026, 9:30 PM · 3,912 records"))
    }

    private fun model(merging: Boolean) = PreviewModel(
        fileName = "rozbudget-backup-2026-12-18T0948.rozbudget",
        madeOn = "18 Dec 2026, 9:48 am",
        records = 1_250,
        dateRange = "1 Mar 2022 – 16 Dec 2026",
        expenses = 1_230,
        expenseTotal = "Rs 2,345,600",
        hiddenIncome = 20,
        groups = persistentListOf(
            GroupSummary("Food & Drinks", "Restaurants, Office lunch, Home food"),
            GroupSummary("Vehicle", "Fuel, Parking"),
        ),
        categoryCount = 5,
        merging = merging,
        newRecords = if (merging) 42 else 1_250,
        updatedRecords = if (merging) 3 else 0,
        unchangedRecords = if (merging) 1_205 else 0,
        newCategories = if (merging) 1 else 7,
        currentExpenses = if (merging) 830 else 0,
    )

    @Test fun preview() = shot("import_preview") {
        ImportScreen(state = ImportUiState.Preview(model(merging = false)), onBack = {
        }, onPick = {}, onReplaceChosen = {}, onImport = {}, onUndo = {}, onRetry = {}, onFinished = {})
    }

    @Test fun mergePreview() = shot("import_merge") {
        ImportScreen(state = ImportUiState.Preview(model(merging = true)), onBack = {
        }, onPick = {}, onReplaceChosen = {}, onImport = {}, onUndo = {}, onRetry = {}, onFinished = {})
    }

    @Test fun replacePreview() = shot("import_replace") {
        ImportScreen(
            state = ImportUiState.Preview(model(merging = true), replace = true),
            onBack = {},
            onPick = {},
            onReplaceChosen = {},
            onImport = {},
            onUndo = {},
            onRetry = {},
            onFinished = {},
        )
    }

    @Test fun replaceDone() = shot("import_replace_done") {
        ImportScreen(
            state = ImportUiState.Done(BackupImportOutcome(ImportMode.REPLACE, 1_250, 0, 0, 7, 1_250, 1_250, summariesVerified = true)),
            onBack = {},
            onPick = {},
            onReplaceChosen = {},
            onImport = {},
            onUndo = {},
            onRetry = {},
            onFinished = {},
        )
    }

    @Test fun done() = shot("import_done") {
        ImportScreen(
            state = ImportUiState.Done(BackupImportOutcome(ImportMode.RESTORE, 1_250, 0, 0, 7, 1_250, 1_250, summariesVerified = true)),
            onBack = {},
            onPick = {},
            onReplaceChosen = {},
            onImport = {},
            onUndo = {},
            onRetry = {},
            onFinished = {},
        )
    }
}
