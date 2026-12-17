package app.spendly.core.ui

import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import app.spendly.core.designsystem.theme.AmountStyles
import app.spendly.core.domain.money.MoneyFormatter
import app.spendly.core.model.MoneyFormat

/** A money amount in tabular figures, e.g. "Rs 1,250". */
@Composable
fun AmountText(
    amountMinor: Long,
    format: MoneyFormat,
    modifier: Modifier = Modifier,
    style: TextStyle = AmountStyles.row,
    color: Color = LocalContentColor.current,
    compact: Boolean = false,
) {
    val text = remember(amountMinor, format, compact) {
        if (compact) MoneyFormatter.formatCompact(amountMinor, format) else MoneyFormatter.format(amountMinor, format)
    }
    Text(text = text, modifier = modifier, style = style, color = color, maxLines = 1, overflow = TextOverflow.Clip)
}
