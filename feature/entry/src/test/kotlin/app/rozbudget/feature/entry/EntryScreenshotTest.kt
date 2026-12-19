package app.rozbudget.feature.entry

import androidx.test.ext.junit.runners.AndroidJUnit4
import app.rozbudget.core.designsystem.theme.RozBudgetTheme
import app.rozbudget.core.ui.CategoryChoice
import app.rozbudget.core.ui.PickerGroup
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.collections.immutable.persistentListOf
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.LocalTime

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class EntryScreenshotTest {
    private val lunch = CategoryChoice("lunch", "Office lunch", "Food & Drinks", "lunch_dining", "cat_orange")
    private val state = EntryUiState(
        loading = false,
        amountText = "450+120",
        amountDisplay = "Rs 570",
        expressionDisplay = "450 + 120",
        hasAmount = true,
        selected = lunch,
        suggestions = persistentListOf(
            lunch,
            CategoryChoice("home", "Home food", "Food & Drinks", "soup_kitchen", "cat_orange"),
            CategoryChoice("fuel", "Fuel", "Vehicle", "local_gas_station", "cat_violet"),
            CategoryChoice("taxi", "Taxi", "Transportation", "local_taxi", "cat_indigo"),
            CategoryChoice("parking", "Parking", "Vehicle", "local_parking", "cat_violet"),
            CategoryChoice("charity", "Charity", "Life & Entertainment", "volunteer_activism", "cat_green"),
        ),
        frequentAmounts = persistentListOf(40_000, 30_000, 50_000),
        date = LocalDate.of(2026, 12, 17),
        dateLabel = "Today",
        isToday = true,
        time = LocalTime.of(13, 5),
        timeLabel = "1:05 pm",
    )

    private fun shot(name: String, s: EntryUiState, fontScale: String = "") = listOf(false to "light", true to "dark").forEach { (dark, suffix) ->
        captureRoboImage("src/test/screenshots/${name}_$suffix.png") {
            RozBudgetTheme(darkTheme = dark) { EntryScreen(s, EntryActions()) }
        }
    }

    @Test fun addFilled() = shot("entry_add", state)

    @Test fun addEmptyKeepAdding() = shot(
        "entry_add_empty",
        state.copy(
            amountText = "",
            amountDisplay = "Rs 0",
            expressionDisplay = null,
            hasAmount = false,
            selected = null,
            frequentAmounts = persistentListOf(),
            keepAdding = true,
            banner = SavedBanner("Saved Rs 30 · Parking", 3, "x"),
        ),
    )

    @Test
    @Config(qualifiers = "w411dp-h891dp-xxhdpi", fontScale = 2.0f)
    fun largeFont() = shot("entry_font200", state)
}
