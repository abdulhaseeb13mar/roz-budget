package app.rozbudget.feature.categories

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

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class CategoriesScreenshotTest {
    private fun item(id: String, name: String, icon: String, color: String, count: Int, total: Long, group: Boolean = false, archived: Boolean = false) =
        CategoryItem(id, name, icon, color, group, archived, count, total * 100)

    private val list = CategoriesUiState(
        loading = false,
        period = UsagePeriod.ALL_TIME,
        sections = persistentListOf(
            GroupSection(
                item("food", "Food & Drinks", "restaurant", "cat_orange", 12, 2_400, group = true),
                persistentListOf(
                    item("rest", "Restaurants", "restaurant_menu", "cat_orange", 214, 412_300),
                    item("groc", "Groceries", "grocery", "cat_green", 160, 286_150),
                    item("cafe", "Cafe", "local_cafe", "cat_amber", 0, 0, archived = true),
                ),
                count = 386,
                totalMinor = 70_085_000,
            ),
            GroupSection(
                item("car", "Vehicle", "directions_car", "cat_sky", 0, 0, group = true),
                persistentListOf(item("fuel", "Fuel", "local_gas_station", "cat_sky", 96, 318_000)),
                count = 96,
                totalMinor = 31_800_000,
            ),
        ),
    )

    @Test fun categories() = listOf(false to "light", true to "dark").forEach { (dark, suffix) ->
        captureRoboImage("src/test/screenshots/categories_$suffix.png") {
            RozBudgetTheme(darkTheme = dark) { CategoriesScreen(list, CategoriesActions()) }
        }
    }

    @Test fun edit() = listOf(false to "light", true to "dark").forEach { (dark, suffix) ->
        val state = CategoryEditUiState(
            loading = false,
            isNew = false,
            name = "Restaurants",
            iconKey = "restaurant_menu",
            colorKey = "cat_orange",
            parentId = "food",
            parentName = "Food & Drinks",
            expenseCount = 214,
            mergeTargets = persistentListOf(PickerGroup(CategoryChoice("food", "Food & Drinks", null, "restaurant", "cat_orange"), persistentListOf())),
        )
        captureRoboImage("src/test/screenshots/category_edit_$suffix.png") {
            RozBudgetTheme(darkTheme = dark) { CategoryEditScreen(state, CategoryEditActions()) }
        }
    }

    @Test fun reorder() {
        val state = ReorderUiState(loading = false, title = "Groups", items = list.sections.map { it.group }.let { persistentListOf(*it.toTypedArray()) })
        captureRoboImage("src/test/screenshots/category_reorder_light.png") {
            RozBudgetTheme(darkTheme = false) { CategoryReorderScreen(state, onMove = { _, _ -> }, onDone = {}, onClose = {}) }
        }
    }
}
