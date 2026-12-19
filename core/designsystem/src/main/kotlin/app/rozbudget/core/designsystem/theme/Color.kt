package app.rozbudget.core.designsystem.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

internal val LightColors: ColorScheme = with(MidnightLime.Light) {
    lightColorScheme(
        primary = Primary, onPrimary = Color.White,
        primaryContainer = Brand, onPrimaryContainer = OnBrand,
        inversePrimary = Brand,
        secondary = Secondary, onSecondary = Color.White,
        secondaryContainer = PrimarySoft, onSecondaryContainer = Secondary,
        tertiary = SecondarySoft, onTertiary = Color.White,
        tertiaryContainer = SurfaceHigh, onTertiaryContainer = TextPrimary,
        background = Background, onBackground = TextPrimary,
        surface = Surface, onSurface = TextPrimary,
        surfaceVariant = SurfaceAlt, onSurfaceVariant = TextSecondary,
        surfaceTint = Primary,
        inverseSurface = InverseSurface, inverseOnSurface = InverseOnSurface,
        error = Error, onError = Color.White,
        errorContainer = Color(0xFFFEE2E2), onErrorContainer = Color(0xFF7F1D1D),
        outline = TextMuted, outlineVariant = Border,
        scrim = Color.Black,
        surfaceBright = Surface, surfaceDim = SurfaceHighest,
        surfaceContainerLowest = Surface, surfaceContainerLow = Background,
        surfaceContainer = SurfaceAlt, surfaceContainerHigh = SurfaceHigh, surfaceContainerHighest = SurfaceHighest,
    )
}

internal val DarkColors: ColorScheme = with(MidnightLime.Dark) {
    darkColorScheme(
        primary = Primary, onPrimary = OnBrand,
        primaryContainer = PrimarySoft, onPrimaryContainer = Brand,
        inversePrimary = Color(0xFF4D7C0F),
        secondary = Secondary, onSecondary = Color(0xFF111827),
        secondaryContainer = PrimarySoft, onSecondaryContainer = TextPrimary,
        tertiary = SecondarySoft, onTertiary = OnBrand,
        tertiaryContainer = SurfaceHigh, onTertiaryContainer = TextPrimary,
        background = Background, onBackground = TextPrimary,
        surface = Surface, onSurface = TextPrimary,
        surfaceVariant = SurfaceAlt, onSurfaceVariant = TextSecondary,
        surfaceTint = Primary,
        inverseSurface = TextPrimary, inverseOnSurface = Color(0xFF111827),
        error = Error, onError = OnBrand,
        errorContainer = Color(0xFF450A0A), onErrorContainer = Color(0xFFFECACA),
        outline = TextMuted, outlineVariant = Border,
        scrim = Color.Black,
        surfaceBright = SurfaceHighest, surfaceDim = Background,
        surfaceContainerLowest = Background, surfaceContainerLow = Surface,
        surfaceContainer = SurfaceAlt, surfaceContainerHigh = SurfaceHigh, surfaceContainerHighest = SurfaceHighest,
    )
}

/** Colours outside the Material scheme: the lime brand fill, status colours, charts, categories. */
@Immutable
data class RozBudgetColors(
    val brand: Color,
    val onBrand: Color,
    val brandPressed: Color,
    val success: Color,
    val warning: Color,
    val info: Color,
    val chart: List<Color>,
    private val categories: Map<String, Color>,
    val categoryFallback: Color,
    val isDark: Boolean,
) {
    fun category(colorKey: String): Color = categories[colorKey] ?: categoryFallback
    val categoryKeys: Set<String> get() = categories.keys
}

internal val LightRozBudgetColors = with(MidnightLime.Light) {
    RozBudgetColors(
        brand = Brand, onBrand = OnBrand, brandPressed = BrandPressed,
        success = Success, warning = Warning, info = Info, chart = Chart,
        categories = MidnightLime.categoryLight, categoryFallback = MidnightLime.categoryLight.getValue("cat_slate"),
        isDark = false,
    )
}

internal val DarkRozBudgetColors = with(MidnightLime.Dark) {
    RozBudgetColors(
        brand = Brand, onBrand = OnBrand, brandPressed = BrandPressed,
        success = Success, warning = Warning, info = Info, chart = Chart,
        categories = MidnightLime.categoryDark, categoryFallback = MidnightLime.categoryDark.getValue("cat_slate"),
        isDark = true,
    )
}

val LocalRozBudgetColors = staticCompositionLocalOf { LightRozBudgetColors }
