package app.rozbudget.core.designsystem

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import app.rozbudget.core.designsystem.icon.Symbols
import app.rozbudget.core.designsystem.theme.DarkColors
import app.rozbudget.core.designsystem.theme.DarkRozBudgetColors
import app.rozbudget.core.designsystem.theme.LightColors
import app.rozbudget.core.designsystem.theme.LightRozBudgetColors
import app.rozbudget.core.designsystem.theme.RozBudgetColors
import app.rozbudget.core.domain.category.StarterCategories
import com.google.common.truth.Truth.assertWithMessage
import org.junit.Test
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/** WCAG 2.x contrast checks for every foreground/background pair the UI uses. */
class ContrastTest {
    private fun channel(c: Float) = if (c <= 0.03928f) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
    private fun luminance(c: Color) = 0.2126 * channel(c.red) + 0.7152 * channel(c.green) + 0.0722 * channel(c.blue)
    private fun contrast(a: Color, b: Color): Double {
        val la = luminance(a)
        val lb = luminance(b)
        return (max(la, lb) + 0.05) / (min(la, lb) + 0.05)
    }

    private fun check(name: String, fg: Color, bg: Color, min: Double) {
        val ratio = contrast(fg, bg)
        assertWithMessage("$name: %.2f:1 < %.1f:1".format(ratio, min)).that(ratio).isAtLeast(min)
    }

    private fun textPairs(label: String, s: ColorScheme, x: RozBudgetColors) {
        val text = 4.5
        val ui = 3.0
        check("$label onBackground/background", s.onBackground, s.background, text)
        check("$label onSurface/surface", s.onSurface, s.surface, text)
        check("$label onSurfaceVariant/surface", s.onSurfaceVariant, s.surface, text)
        check("$label onSurfaceVariant/surfaceVariant", s.onSurfaceVariant, s.surfaceVariant, text)
        check("$label onSurface/surfaceContainerHighest", s.onSurface, s.surfaceContainerHighest, text)
        check("$label primary/surface (text accents)", s.primary, s.surface, text)
        check("$label primary/background", s.primary, s.background, text)
        check("$label onPrimary/primary", s.onPrimary, s.primary, text)
        check("$label onPrimaryContainer/primaryContainer", s.onPrimaryContainer, s.primaryContainer, text)
        check("$label onSecondaryContainer/secondaryContainer", s.onSecondaryContainer, s.secondaryContainer, text)
        check("$label onBrand/brand (FAB, Save)", x.onBrand, x.brand, text)
        check("$label error/surface", s.error, s.surface, text)
        check("$label onError/error", s.onError, s.error, text)
        check("$label inverseOnSurface/inverseSurface (snackbar)", s.inverseOnSurface, s.inverseSurface, text)
        check("$label inversePrimary/inverseSurface (snackbar action)", s.inversePrimary, s.inverseSurface, text)
        check("$label success/surface", x.success, s.surface, text)
        check("$label warning/surface", x.warning, s.surface, text)
        check("$label info/surface", x.info, s.surface, text)
        check("$label outline/surface (borders, inputs)", s.outline, s.surface, ui)
        x.categoryKeys.forEach { key ->
            check("$label category $key/surface (icons)", x.category(key), s.surface, ui)
        }
    }

    @Test fun lightThemeMeetsWcagAa() = textPairs("light", LightColors, LightRozBudgetColors)

    @Test fun darkThemeMeetsWcagAa() = textPairs("dark", DarkColors, DarkRozBudgetColors)

    @Test fun starterCategoriesUseKnownIconsAndColours() {
        StarterCategories.all().forEach { c ->
            assertWithMessage("${c.name}: icon ${c.iconKey}").that(Symbols.exists(c.iconKey)).isTrue()
            assertWithMessage("${c.name}: colour ${c.colorKey}").that(LightRozBudgetColors.categoryKeys).contains(c.colorKey)
        }
    }
}
