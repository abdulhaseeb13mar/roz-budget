package app.spendly.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.spendly.core.designsystem.icon.SpendlyIcon
import app.spendly.core.designsystem.theme.SpendlyTheme

/** Round category icon on a soft tint of the category colour. */
@Composable
fun CategoryBadge(
    iconKey: String,
    colorKey: String,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
) {
    val color = SpendlyTheme.colors.category(colorKey)
    Box(
        modifier = modifier
            .size(size)
            .background(color.copy(alpha = if (SpendlyTheme.colors.isDark) 0.22f else 0.14f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        SpendlyIcon(key = iconKey, contentDescription = null, tint = color, modifier = Modifier.size(size * 0.55f))
    }
}
