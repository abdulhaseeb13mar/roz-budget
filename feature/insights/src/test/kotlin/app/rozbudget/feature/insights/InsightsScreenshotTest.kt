package app.rozbudget.feature.insights

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.rozbudget.core.designsystem.theme.RozBudgetTheme
import app.rozbudget.core.domain.explore.RangeSpec
import app.rozbudget.core.model.CategoryId
import app.rozbudget.core.model.Granularity
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

/** Golden screenshots from the made-up [InsightsFixture]. Record: ./gradlew :feature:insights:recordRoborazziDebug */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class InsightsScreenshotTest {
    private val state = InsightsPresenter.present(InsightsFixture.data(), InsightsOptions())

    private fun shot(name: String, dark: Boolean = false, content: @Composable () -> Unit) {
        captureRoboImage("src/test/screenshots/${name}_${if (dark) "dark" else "light"}.png") {
            RozBudgetTheme(darkTheme = dark) { Surface(color = MaterialTheme.colorScheme.background) { content() } }
        }
    }

    private fun both(name: String, content: @Composable () -> Unit) {
        shot(name, dark = false, content)
        shot(name, dark = true, content)
    }

    @Composable
    private fun Cards(content: @Composable () -> Unit) = Column(Modifier.verticalScroll(rememberScrollState())) { content() }

    @Test fun dashboardTop() = both("insights_top") { InsightsScreen(state, PaddingValues(), InsightsActions()) }

    @Test fun paceAndCategories() = shot("insights_pace_categories") {
        Cards {
            PaceCard(state.pace!!, state.format)
            CategoriesCard(state.categories!!, state.format, {}, {})
        }
    }

    @Test fun trend() = both("insights_trend") {
        Cards { TrendCard(state.trend!!, state.format, {}, {}) }
    }

    @Test fun patternsAndTop() = shot("insights_patterns") {
        Cards {
            PatternsCard(state.patterns!!, state.format)
            TopExpensesCard(state.top, state.format, {})
        }
    }

    @Test fun emptyRange() = shot("insights_empty") {
        val empty = InsightsPresenter.present(InsightsFixture.data(RangeSpec.Period(Granularity.MONTH, LocalDate.of(2025, 6, 1))), InsightsOptions())
        InsightsScreen(empty, PaddingValues(), InsightsActions())
    }

    @Test fun categoryDetail() = both("insights_category") {
        CategoryInsightScreen(CategoryInsightViewModel.present(InsightsFixture.data(), CategoryId("food")), {}, {}, {}, {}, {}, {})
    }

    @Test fun compare() = shot("insights_compare") {
        CompareScreen(CompareViewModel.present(InsightsFixture.data(), CompareOptions()), CompareActions())
    }

    @Test fun yearTable() = both("insights_years") {
        YearTableScreen(YearTableViewModel.present(InsightsFixture.data()), {}, {})
    }
}
