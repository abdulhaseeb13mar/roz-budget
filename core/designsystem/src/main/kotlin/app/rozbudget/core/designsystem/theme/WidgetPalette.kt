package app.rozbudget.core.designsystem.theme

import androidx.compose.ui.graphics.Color

/**
 * Midnight Lime as plain values, for surfaces drawn outside the app's Compose UI (home-screen
 * widgets): one instance per theme, so a widget can hand both to the launcher.
 */
class WidgetPalette private constructor(
    val surface: Color,
    val onSurface: Color,
    val onSurfaceVariant: Color,
    /** The empty ring behind a donut. */
    val track: Color,
    val brand: Color,
    val onBrand: Color,
    private val colors: RozBudgetColors,
) {
    fun category(colorKey: String): Color = colors.category(colorKey)

    companion object {
        val Light = with(MidnightLime.Light) { WidgetPalette(Surface, TextPrimary, TextSecondary, SurfaceHighest, Brand, OnBrand, LightRozBudgetColors) }
        val Dark = with(MidnightLime.Dark) { WidgetPalette(Surface, TextPrimary, TextSecondary, SurfaceHighest, Brand, OnBrand, DarkRozBudgetColors) }
    }
}
