package app.rozbudget.widget

import android.content.Context
import android.content.Intent
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.testing.unit.assertHasStartActivityClickAction
import androidx.glance.appwidget.testing.unit.runGlanceAppWidgetUnitTest
import androidx.glance.testing.unit.hasContentDescription
import androidx.glance.testing.unit.hasText
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.rozbudget.core.domain.summary.CategoryShares
import app.rozbudget.core.domain.summary.Slice
import app.rozbudget.core.model.MoneyFormat
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MonthWidgetContentTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val openIntent = Intent("open")
    private val addIntent = Intent("add")
    private val open = actionStartActivity(openIntent)
    private val add = actionStartActivity(addIntent)

    private val slices = listOf(
        Slice("Charity", "cat_rose", 0.32f, 49_382_00),
        Slice("Housing", "cat_indigo", 0.21f, 32_407_00),
        Slice("Food & Drinks", "cat_orange", 0.12f, 18_518_00),
        Slice("Vehicle", "cat_sky", 0.1f, 15_432_00),
        Slice("Shopping", "cat_green", 0.09f, 13_889_00),
        Slice(CategoryShares.OTHER, CategoryShares.OTHER_COLOR, 0.16f, 24_692_00),
    )
    private val december = MonthWidgetState("December", 154_320_00, MoneyFormat(), slices)

    @Test fun squareShowsTheMonthTheCompactTotalAndAdd() = runGlanceAppWidgetUnitTest {
        setContext(context)
        setAppWidgetSize(DpSize(150.dp, 150.dp))
        provideComposable { MonthWidgetContent(december, open, add) }
        onNode(hasText("December")).assertExists()
        onNode(hasText("Rs 154K")).assertExists()
        onNode(hasText("Charity")).assertDoesNotExist()
        onNode(hasContentDescription("Add expense")).assertHasStartActivityClickAction(addIntent)
    }

    @Test fun wideAddsALegendAndTheFullTotal() = runGlanceAppWidgetUnitTest {
        setContext(context)
        setAppWidgetSize(DpSize(300.dp, 150.dp))
        provideComposable { MonthWidgetContent(december, open, add) }
        onNode(hasText("Rs 154,320")).assertExists()
        onNode(hasText("Charity")).assertExists()
        onNode(hasText("32%")).assertExists()
        // 150 dp tall fits four legend lines: three groups, then the rest as "Other".
        onNode(hasText("Food & Drinks")).assertExists()
        onNode(hasText("Vehicle")).assertDoesNotExist()
        onNode(hasText("Other")).assertExists()
        onNode(hasText("35%")).assertExists()
    }

    @Test fun anEmptyMonthSaysSo() = runGlanceAppWidgetUnitTest {
        setContext(context)
        setAppWidgetSize(DpSize(300.dp, 120.dp))
        provideComposable { MonthWidgetContent(MonthWidgetState("January", 0, MoneyFormat(), emptyList()), open, add) }
        onNode(hasText("January")).assertExists()
        onNode(hasText("Rs 0")).assertExists()
        onNode(hasText("Nothing spent yet this month")).assertExists()
        onNode(hasContentDescription("Add expense")).assertHasStartActivityClickAction(addIntent)
    }

    @Test fun theWholeWidgetDescribesItselfAndOpensTheApp() = runGlanceAppWidgetUnitTest {
        setContext(context)
        setAppWidgetSize(DpSize(150.dp, 150.dp))
        provideComposable { MonthWidgetContent(december, open, add) }
        onNode(hasContentDescription("December: Rs 154,320 spent, Charity 32%")).assertHasStartActivityClickAction(openIntent)
    }
}
