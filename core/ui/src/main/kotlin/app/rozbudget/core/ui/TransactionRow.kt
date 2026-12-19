package app.rozbudget.core.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.rozbudget.core.designsystem.icon.RozBudgetIcon
import app.rozbudget.core.model.MoneyFormat

/** Everything a list row needs, precomputed off the main thread. */
@Immutable
data class TransactionRowModel(
    val id: String,
    val title: String,
    val subtitle: String?,
    val iconKey: String,
    val colorKey: String,
    val amountMinor: Long,
    val timeLabel: String,
)

/**
 * One expense. With [onLongClick] the row supports selection (bulk edit); a [selected] row shows a
 * check in place of its category badge.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TransactionRow(
    model: TransactionRowModel,
    format: MoneyFormat,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    selected: Boolean = false,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .background(if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick, onLongClickLabel = onLongClick?.let { "Select" })
            .semantics { if (onLongClick != null) this.selected = selected }
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (selected) {
            Box(
                Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center,
            ) { RozBudgetIcon("check", contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary) }
        } else {
            CategoryBadge(model.iconKey, model.colorKey)
        }
        Column(Modifier.weight(1f)) {
            Text(model.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val secondary = listOfNotNull(model.subtitle, model.timeLabel.takeIf { it.isNotEmpty() }).joinToString(" · ")
            if (secondary.isNotEmpty()) {
                Text(
                    secondary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.width(4.dp))
        AmountText(model.amountMinor, format)
    }
}
