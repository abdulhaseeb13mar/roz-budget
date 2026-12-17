package app.spendly.core.designsystem.icon

import androidx.annotation.DrawableRes
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource

/** Material Symbols Rounded icons bundled with the app, addressed by their symbol name. */
object Symbols {
    const val FALLBACK = "category"

    @DrawableRes
    fun drawable(key: String, filled: Boolean = false): Int =
        (if (filled) SymbolRegistry.filled[key] else null)
            ?: SymbolRegistry.drawables[key]
            ?: SymbolRegistry.drawables.getValue(FALLBACK)

    fun exists(key: String): Boolean = key in SymbolRegistry.drawables

    val allKeys: Set<String> get() = SymbolRegistry.drawables.keys

    /** Sections for the category icon picker. */
    val pickerSections: List<Pair<String, List<String>>> get() = SymbolRegistry.pickerSections
}

@Composable
fun SpendlyIcon(
    key: String,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    filled: Boolean = false,
    tint: Color = LocalContentColor.current,
) {
    Icon(
        painter = painterResource(Symbols.drawable(key, filled)),
        contentDescription = contentDescription,
        modifier = modifier,
        tint = tint,
    )
}
