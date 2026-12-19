package app.rozbudget.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import app.rozbudget.core.designsystem.icon.Symbols
import app.rozbudget.core.designsystem.theme.WidgetPalette
import app.rozbudget.core.domain.money.MoneyFormatter
import dagger.hilt.android.EntryPointAccessors
import kotlin.math.roundToInt

/** Day/night colour from the widget palette: the launcher picks per theme, no redraw needed. */
internal fun themed(pick: (WidgetPalette) -> Color): ColorProvider = ColorProvider(day = pick(WidgetPalette.Light), night = pick(WidgetPalette.Dark))

/** This month's donut (top groups + Other) and a `+`; 2×2 shows the total, wider sizes add a legend. */
class MonthWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val deps = EntryPointAccessors.fromApplication(context, WidgetEntryPoint::class.java)
        val source = deps.monthSource()
        val initial = source.load()
        WidgetClock.ensureScheduled(context)
        val open = actionStartActivity(deps.launches().home(context))
        val add = actionStartActivity(deps.launches().addExpense(context))
        provideContent {
            val flow = remember { source.observe() }
            val state by flow.collectAsState(initial)
            MonthWidgetContent(state, open, add)
        }
    }
}

internal const val WIDE_MIN_WIDTH_DP = 220

@Composable
internal fun MonthWidgetContent(state: MonthWidgetState, open: Action, add: Action) {
    val size = LocalSize.current
    val wide = size.width >= WIDE_MIN_WIDTH_DP.dp
    val total = MoneyFormatter.format(state.totalMinor, state.format)
    val summary = buildString {
        append("${state.title}: $total spent")
        state.slices.forEach { append(", ${it.name} ${percent(it.share)}") }
    }
    Box(
        modifier = GlanceModifier.fillMaxSize().appWidgetBackground().cornerRadius(24.dp)
            .background(themed { it.surface }).clickable(open).padding(12.dp)
            .semantics { contentDescription = summary },
    ) {
        if (wide) WideLayout(state, size.height, add) else SquareLayout(state, size.width, size.height, add)
    }
}

@Composable
private fun SquareLayout(state: MonthWidgetState, width: Dp, height: Dp, add: Action) {
    // Title (~18 dp) and the total row (~40 dp) take the rest of the height around the donut.
    val donut = min(width - 24.dp, height - 24.dp - 18.dp - 44.dp).coerceIn(36.dp, 140.dp)
    Column(modifier = GlanceModifier.fillMaxSize()) {
        Text(state.title, style = label(13.sp), maxLines = 1)
        Box(modifier = GlanceModifier.fillMaxWidth().defaultWeight(), contentAlignment = Alignment.Center) {
            Donut(state, donut)
        }
        Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                MoneyFormatter.formatCompact(state.totalMinor, state.format),
                style = TextStyle(color = themed { it.onSurface }, fontSize = 18.sp, fontWeight = FontWeight.Bold),
                maxLines = 1,
                modifier = GlanceModifier.defaultWeight(),
            )
            AddButton(add, 40.dp)
        }
    }
}

@Composable
private fun WideLayout(state: MonthWidgetState, height: Dp, add: Action) {
    val donut = (height - 24.dp).coerceIn(48.dp, 150.dp)
    // Legend rows that fit under the title (~22 dp each row incl. spacing).
    val rows = ((height - 24.dp - 26.dp) / 22.dp).toInt().coerceIn(1, 6)
    Row(modifier = GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
        Donut(state, donut)
        Spacer(GlanceModifier.width(14.dp))
        Column(modifier = GlanceModifier.defaultWeight().fillMaxHeight()) {
            Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(state.title, style = label(13.sp), maxLines = 1, modifier = GlanceModifier.defaultWeight())
                Text(
                    MoneyFormatter.format(state.totalMinor, state.format),
                    style = TextStyle(color = themed { it.onSurface }, fontSize = 15.sp, fontWeight = FontWeight.Bold),
                    maxLines = 1,
                )
            }
            Spacer(GlanceModifier.height(6.dp))
            if (state.slices.isEmpty()) {
                Text("Nothing spent yet this month", style = label(13.sp), maxLines = 2)
            } else {
                legend(state, rows).forEach { item -> LegendRow(item) }
            }
        }
        Spacer(GlanceModifier.width(8.dp))
        Column(modifier = GlanceModifier.fillMaxHeight(), verticalAlignment = Alignment.Bottom) {
            AddButton(add, 40.dp)
        }
    }
}

/** Legend entries for [rows] lines: when slices don't fit, the last line sums the rest as "Other". */
internal fun legend(state: MonthWidgetState, rows: Int): List<LegendItem> {
    val all = state.slices.map { LegendItem(it.name, it.colorKey, it.share) }
    if (all.size <= rows) return all
    val shown = all.take(rows - 1)
    val rest = all.drop(rows - 1)
    return shown + LegendItem("Other", "cat_slate", rest.sumOf { it.share.toDouble() }.toFloat())
}

internal data class LegendItem(val name: String, val colorKey: String, val share: Float)

internal fun percent(share: Float): String {
    val p = (share * 100).roundToInt()
    return if (p == 0 && share > 0f) "<1%" else "$p%"
}

@Composable
private fun LegendRow(item: LegendItem) {
    Row(modifier = GlanceModifier.fillMaxWidth().height(22.dp), verticalAlignment = Alignment.CenterVertically) {
        Image(
            provider = ImageProvider(R.drawable.widget_circle),
            contentDescription = null,
            modifier = GlanceModifier.size(8.dp),
            colorFilter = ColorFilter.tint(themed { it.category(item.colorKey) }),
        )
        Spacer(GlanceModifier.width(8.dp))
        Text(item.name, style = TextStyle(color = themed { it.onSurface }, fontSize = 13.sp), maxLines = 1, modifier = GlanceModifier.defaultWeight())
        Text(percent(item.share), style = label(13.sp), maxLines = 1)
    }
}

@Composable
private fun Donut(state: MonthWidgetState, size: Dp) {
    val context = LocalContext.current
    val px = (size.value * context.resources.displayMetrics.density).roundToInt().coerceIn(48, 480)
    val arcs = remember(state.slices) { DonutGeometry.arcs(state.slices.map { it.share }) }
    val masks = remember(arcs, px) { if (arcs.isEmpty()) listOf(DonutMasks.ring(px)) else DonutMasks.segments(arcs, px) }
    Box(modifier = GlanceModifier.size(size), contentAlignment = Alignment.Center) {
        masks.forEachIndexed { i, mask ->
            val tint = if (arcs.isEmpty()) themed { it.track } else themed { it.category(state.slices[i].colorKey) }
            Image(
                provider = ImageProvider(mask),
                contentDescription = null,
                modifier = GlanceModifier.size(size),
                colorFilter = ColorFilter.tint(tint),
            )
        }
    }
}

@Composable
internal fun AddButton(add: Action, size: Dp, modifier: GlanceModifier = GlanceModifier) {
    Box(
        modifier = modifier.size(size).clickable(add).semantics { contentDescription = "Add expense" },
        contentAlignment = Alignment.Center,
    ) {
        Image(
            provider = ImageProvider(R.drawable.widget_circle),
            contentDescription = null,
            modifier = GlanceModifier.size(size),
            colorFilter = ColorFilter.tint(themed { it.brand }),
        )
        Image(
            provider = ImageProvider(Symbols.drawable("add")),
            contentDescription = null,
            modifier = GlanceModifier.size(size * 0.55f),
            colorFilter = ColorFilter.tint(themed { it.onBrand }),
        )
    }
}

private fun label(size: TextUnit) = TextStyle(color = themed { it.onSurfaceVariant }, fontSize = size, fontWeight = FontWeight.Medium)

/** A 1×1 widget that is just the `+`. */
class QuickAddWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Single

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val launches = EntryPointAccessors.fromApplication(context, WidgetEntryPoint::class.java).launches()
        val add = actionStartActivity(launches.addExpense(context))
        provideContent {
            Box(modifier = GlanceModifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                AddButton(add, 52.dp)
            }
        }
    }
}
