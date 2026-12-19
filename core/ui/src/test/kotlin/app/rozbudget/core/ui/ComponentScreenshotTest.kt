package app.rozbudget.core.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.rozbudget.core.designsystem.theme.AmountStyles
import app.rozbudget.core.designsystem.theme.RozBudgetTheme
import app.rozbudget.core.model.KeypadLayout
import app.rozbudget.core.model.MoneyFormat
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Golden screenshots of core components in light and dark. Record: ./gradlew recordRoborazziDebug */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class ComponentScreenshotTest {
    private val format = MoneyFormat()

    private fun both(name: String, content: @Composable () -> Unit) {
        listOf(false to "light", true to "dark").forEach { (dark, suffix) ->
            captureRoboImage("src/test/screenshots/${name}_$suffix.png") {
                RozBudgetTheme(darkTheme = dark) {
                    Surface(color = MaterialTheme.colorScheme.background) { Column(Modifier.padding(8.dp)) { content() } }
                }
            }
        }
    }

    @Test fun keypadPhoneLayout() = both("keypad_phone") {
        Keypad(KeypadLayout.PHONE, decimalsEnabled = false, saveEnabled = true, saveLabel = "Save", onKey = {}, onSave = {})
    }

    @Test fun keypadDisabledSaveCalculatorLayout() = both("keypad_calculator_disabled") {
        Keypad(KeypadLayout.CALCULATOR, decimalsEnabled = true, saveEnabled = false, saveLabel = "Save", onKey = {}, onSave = {})
    }

    @Test fun transactionRowsAndAmounts() = both("rows") {
        AmountText(15_432_000, format, style = AmountStyles.hero)
        SectionHeader("Today · Rs 800")
        TransactionRow(TransactionRowModel("1", "Home food", "Food & Drinks", "soup_kitchen", "cat_orange", 66_000, "8:35 pm"), format, onClick = {})
        TransactionRow(TransactionRowModel("2", "Pharmacy", "Shopping", "local_pharmacy", "cat_sky", 14_000, "8:35 pm"), format, onClick = {})
        TransactionRow(
            TransactionRowModel(
                "3",
                "A very long category name that should ellipsize nicely",
                "with a note that is also long",
                "volunteer_activism",
                "cat_green",
                500_000,
                "yesterday",
            ),
            format,
            onClick = {},
        )
    }

    @Test fun badgesFabSwitcherEmpty() = both("misc") {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("cat_orange", "cat_sky", "cat_amber", "cat_indigo", "cat_violet", "cat_green", "cat_cyan", "cat_red").forEach {
                CategoryBadge("category", it)
            }
        }
        PeriodSwitcher("December 2026", onPrevious = {}, onNext = {}, nextEnabled = false)
        AddExpenseFab(onClick = {})
        EmptyState("receipt_long", "No expenses yet", "Tap + to add your first expense.", Modifier.width(360.dp))
    }
}
