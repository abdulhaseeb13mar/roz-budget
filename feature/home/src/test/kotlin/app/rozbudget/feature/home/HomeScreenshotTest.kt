package app.rozbudget.feature.home

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.rozbudget.core.designsystem.theme.RozBudgetTheme
import app.rozbudget.core.ui.TransactionRowModel
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.collections.immutable.persistentListOf
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class HomeScreenshotTest {
    private val sample = HomeUiState(
        loading = false,
        periodLabel = "December 2026",
        totalMinor = 15_432_000,
        comparison = Comparison(12, up = true, label = "vs Nov"),
        perDayMinor = 907_700,
        todayMinor = 80_000,
        weekMinor = 1_240_000,
        shares = persistentListOf(
            CategoryShare("Food & Drinks", "cat_orange", 0.38f, 0),
            CategoryShare("Housing", "cat_amber", 0.22f, 0),
            CategoryShare("Vehicle", "cat_violet", 0.18f, 0),
            CategoryShare("Shopping", "cat_sky", 0.12f, 0),
            CategoryShare("Other", "cat_slate", 0.10f, 0),
        ),
        days = persistentListOf(
            DaySection(
                "2026-12-17",
                "Today",
                80_000,
                persistentListOf(
                    TransactionRowModel("1", "Home food", "Food & Drinks", "soup_kitchen", "cat_orange", 66_000, "8:35 pm"),
                    TransactionRowModel("2", "Pharmacy", "Shopping", "local_pharmacy", "cat_sky", 14_000, "8:35 pm"),
                ),
            ),
            DaySection(
                "2026-12-16",
                "Yesterday",
                500_000,
                persistentListOf(TransactionRowModel("3", "Charity", "Life & Entertainment", "volunteer_activism", "cat_green", 500_000, "9:10 pm")),
            ),
        ),
    )

    private fun shot(name: String, state: HomeUiState) = listOf(false to "light", true to "dark").forEach { (dark, suffix) ->
        captureRoboImage("src/test/screenshots/${name}_$suffix.png") {
            RozBudgetTheme(darkTheme = dark) {
                Surface(color = MaterialTheme.colorScheme.background) {
                    HomeScreen(state, PaddingValues(), {}, {}, {}, {}, {}, {})
                }
            }
        }
    }

    @Test fun home() = shot("home", sample)

    @Test fun homeEmpty() = shot("home_empty", HomeUiState(loading = false, periodLabel = "December 2026"))
}
