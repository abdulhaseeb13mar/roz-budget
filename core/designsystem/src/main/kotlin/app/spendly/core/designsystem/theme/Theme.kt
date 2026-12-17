package app.spendly.core.designsystem.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.unit.dp

private val SpendlyShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

/** Midnight Lime theme. No dynamic colour: the brand palette is the point. */
@Composable
fun SpendlyTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalSpendlyColors provides if (darkTheme) DarkSpendlyColors else LightSpendlyColors) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkColors else LightColors,
            typography = SpendlyTypography,
            shapes = SpendlyShapes,
            content = content,
        )
    }
}

object SpendlyTheme {
    val colors: SpendlyColors
        @Composable @ReadOnlyComposable
        get() = LocalSpendlyColors.current
}
