package app.spendly.core.designsystem

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import app.spendly.core.designsystem.icon.Symbols
import app.spendly.core.designsystem.theme.DarkColors
import app.spendly.core.designsystem.theme.DarkSpendlyColors
import app.spendly.core.designsystem.theme.LightColors
import app.spendly.core.designsystem.theme.LightSpendlyColors
import app.spendly.core.designsystem.theme.SpendlyColors
import app.spendly.core.domain.wallet.WalletCatalog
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

    private fun textPairs(label: String, s: ColorScheme, x: SpendlyColors) {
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

    @Test fun lightThemeMeetsWcagAa() = textPairs("light", LightColors, LightSpendlyColors)

    @Test fun darkThemeMeetsWcagAa() = textPairs("dark", DarkColors, DarkSpendlyColors)

    @Test fun walletCatalogUsesKnownIconsAndColours() {
        val groups = WalletCatalog.groups + WalletCatalog.other
        groups.forEach { g ->
            assertWithMessage("icon ${g.icon}").that(Symbols.exists(g.icon)).isTrue()
            assertWithMessage("colour ${g.color}").that(LightSpendlyColors.categoryKeys).contains(g.color)
        }
        val names = listOf(
            "Restaurants", "Office lunch", "Home food", "food delivery", "Clothes & shoes", "Jewels, accessories",
            "Health and beauty", "Kids", "Home, garden", "Supermarkets", "Electronics, accessories", "Gifts, joy",
            "Stationery, tools", "Online", "Pharmacy", "Rent", "Energy, utilities", "Services", "Maintenance, repairs",
            "Public transport", "Taxi", "Long distance", "Shipping", "Fuel", "Parking", "Vehicle maintenance",
            "Vehicle insurance", "Health care, doctor", "Wellness, beauty", "Active sport, fitness", "Culture, sport events",
            "Life events", "Hobbies", "Education, development", "Books, audio, subscriptions", "TV, Streaming",
            "Holiday, trips, hotels", "Charity", "Movies", "Phone, cell phone", "Internet", "Online subscriptions",
            "Postal services", "Taxes", "Loan, interests", "Charges, Fees", "Financial investments", "Savings",
            "Pocket money", "Tani support income",
        )
        names.forEach { n ->
            val icon = WalletCatalog.iconFor(n, WalletCatalog.groups.first())
            assertWithMessage("$n → $icon").that(icon).isNotEqualTo(WalletCatalog.DEFAULT_ICON)
            assertWithMessage("$n → $icon exists").that(Symbols.exists(icon)).isTrue()
        }
    }
}
