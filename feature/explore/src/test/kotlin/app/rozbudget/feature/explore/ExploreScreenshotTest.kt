package app.rozbudget.feature.explore

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.rozbudget.core.designsystem.theme.RozBudgetTheme
import app.rozbudget.core.domain.explore.DayFilter
import app.rozbudget.core.domain.explore.ExpenseFilter
import app.rozbudget.core.domain.explore.ExploreView
import app.rozbudget.core.domain.explore.RangeSpec
import app.rozbudget.core.domain.time.RangePreset
import app.rozbudget.core.model.CategoryId
import app.rozbudget.core.ui.CategoryChoice
import app.rozbudget.core.ui.PickerGroup
import app.rozbudget.core.ui.TransactionRowModel
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentSetOf
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class ExploreScreenshotTest {
    private fun row(id: String, title: String, sub: String?, icon: String, color: String, rupees: Long, time: String) =
        TransactionRowModel(id, title, sub, icon, color, rupees * 100, time)

    private val listState = ExploreUiState(
        loading = false,
        title = "December 2026",
        subtitle = "This month",
        totalMinor = 6_800_00,
        count = 3,
        perDayMinor = 377_77,
        days = persistentListOf(
            ExploreDay(
                "2026-12-07",
                "Mon, 7 Dec",
                5_600_00,
                persistentListOf(
                    row("d3", "Restaurants", "Lunch with the team", "restaurant_menu", "cat_orange", 600, "1:00 PM"),
                    row("d2", "Fuel", null, "local_gas_station", "cat_sky", 5_000, "9:00 AM"),
                ),
            ),
            ExploreDay(
                "2026-12-05",
                "Sat, 5 Dec",
                1_200_00,
                persistentListOf(row("d1", "Restaurants", "Biryani", "restaurant_menu", "cat_orange", 1_200, "8:00 PM")),
            ),
        ),
        savedViews = persistentListOf(SavedViewChip("v1", "Food weekends", pinned = true), SavedViewChip("v2", "Fuel this year", pinned = true)),
    )

    private fun bar(key: String, label: String, rupees: Long, count: Int, max: Long) =
        BarRow(key, label, rupees * 100, count, rupees.toFloat() / max, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 31))

    private val monthsState = listState.copy(
        spec = RangeSpec.Preset(RangePreset.THIS_YEAR),
        title = "2026",
        subtitle = "This year",
        view = ExploreView.MONTH,
        totalMinor = 1_126_480_00,
        count = 968,
        perDayMinor = 3_200_00,
        filter = ExpenseFilter(categoryIds = setOf(CategoryId("food")), days = DayFilter.WEEKENDS),
        breakdown = BreakdownUi(
            per = "month",
            averageMinor = 95_830_00,
            averageOfFinished = true,
            highest = "Oct 2026",
            highestMinor = 287_600_00,
            lowest = "Feb 2026",
            lowestMinor = 36_250_00,
            rows = persistentListOf(
                bar("12", "Dec 2026", 72_340, 64, 287_600),
                bar("11", "Nov 2026", 91_580, 81, 287_600),
                bar("10", "Oct 2026", 287_600, 117, 287_600),
                bar("09", "Sep 2026", 203_900, 99, 287_600),
                bar("08", "Aug 2026", 0, 0, 287_600),
            ),
        ),
    )

    private fun capture(name: String, state: ExploreUiState, dark: Boolean = false, query: String = "") = captureRoboImage("src/test/screenshots/$name.png") {
        RozBudgetTheme(darkTheme = dark) {
            Surface(color = MaterialTheme.colorScheme.background) {
                ExploreScreen(state, query, PaddingValues(), ExploreActions(), initialSearchOpen = query.isNotEmpty())
            }
        }
    }

    @Test fun list() {
        capture("explore_list_light", listState)
        capture("explore_list_dark", listState, dark = true)
    }

    @Test fun months() {
        capture("explore_months_light", monthsState)
        capture("explore_months_dark", monthsState, dark = true)
    }

    @Test fun selecting() = capture("explore_selecting_light", listState.copy(selection = persistentSetOf("d1", "d3")))

    @Test fun searchingWithNoResults() = capture(
        "explore_empty_light",
        listState.copy(count = 0, totalMinor = 0, perDayMinor = 0, days = persistentListOf(), filter = ExpenseFilter(text = "pizza")),
        query = "pizza",
    )

    @Test fun deleted() = listOf(false to "light", true to "dark").forEach { (dark, suffix) ->
        val state = DeletedUiState(
            loading = false,
            count = 3,
            days = persistentListOf(
                ExploreDay(
                    "t",
                    "Deleted today",
                    1_800_00,
                    persistentListOf(
                        row("a", "Restaurants", "Biryani · spent Sat, 5 Dec", "restaurant_menu", "cat_orange", 1_200, ""),
                        row("b", "Groceries", "spent yesterday", "grocery", "cat_green", 600, ""),
                    ),
                ),
                ExploreDay(
                    "y",
                    "Deleted on Mon, 7 Dec",
                    5_000_00,
                    persistentListOf(row("c", "Fuel", "spent Mon, 7 Dec", "local_gas_station", "cat_sky", 5_000, "")),
                ),
            ),
        )
        captureRoboImage("src/test/screenshots/recently_deleted_$suffix.png") {
            RozBudgetTheme(darkTheme = dark) { RecentlyDeletedScreen(state, {}, {}, {}, {}, {}, {}) }
        }
    }

    @Test fun filters() = captureRoboImage("src/test/screenshots/explore_filters_light.png") {
        RozBudgetTheme {
            FiltersSheet(
                current = ExpenseFilter(categoryIds = setOf(CategoryId("food")), days = DayFilter.WEEKENDS, minAmountMinor = 50_000, hasNote = true),
                groups = persistentListOf(
                    PickerGroup(
                        CategoryChoice("food", "Food & Drinks", null, "restaurant", "cat_orange"),
                        persistentListOf(
                            CategoryChoice("rest", "Restaurants", "Food & Drinks", "restaurant_menu", "cat_orange"),
                            CategoryChoice("groc", "Groceries", "Food & Drinks", "grocery", "cat_green"),
                        ),
                    ),
                    PickerGroup(
                        CategoryChoice("car", "Vehicle", null, "directions_car", "cat_sky"),
                        persistentListOf(CategoryChoice("fuel", "Fuel", "Vehicle", "local_gas_station", "cat_sky")),
                    ),
                ),
                onApply = {},
                onDismiss = {},
            )
        }
    }
}
