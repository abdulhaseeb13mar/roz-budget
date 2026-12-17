package app.spendly.core.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.spendly.core.designsystem.icon.SpendlyIcon
import app.spendly.core.designsystem.theme.SpendlyTheme
import app.spendly.core.domain.money.AmountKey
import app.spendly.core.model.KeypadLayout

/**
 * The amount keypad. Three digit columns plus an action column (⌫, +, and a tall Save key at the
 * bottom-right, the easiest spot for a right thumb). Long-press `+` types `−`; long-press ⌫ clears.
 * With decimals off, the decimal key becomes a visible `−`.
 */
@Composable
fun Keypad(
    layout: KeypadLayout,
    decimalsEnabled: Boolean,
    saveEnabled: Boolean,
    saveLabel: String,
    onKey: (AmountKey) -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier,
    keyHeight: Dp = 60.dp,
) {
    val haptics = LocalHapticFeedback.current
    val press: (AmountKey) -> Unit = {
        haptics.performHapticFeedback(HapticFeedbackType.VirtualKey)
        onKey(it)
    }
    val digitRows = when (layout) {
        KeypadLayout.PHONE -> listOf(listOf(1, 2, 3), listOf(4, 5, 6), listOf(7, 8, 9))
        KeypadLayout.CALCULATOR -> listOf(listOf(7, 8, 9), listOf(4, 5, 6), listOf(1, 2, 3))
    }
    val gap = 8.dp
    Row(modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(gap)) {
        Column(Modifier.weight(3f), verticalArrangement = Arrangement.spacedBy(gap)) {
            digitRows.forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                    row.forEach { d -> Key(d.toString(), "$d", keyHeight) { press(AmountKey.Digit(d)) } }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                Key("00", "double zero", keyHeight) { press(AmountKey.DoubleZero) }
                Key("0", "0", keyHeight) { press(AmountKey.Digit(0)) }
                if (decimalsEnabled) {
                    Key(".", "decimal point", keyHeight) { press(AmountKey.Decimal) }
                } else {
                    Key("−", "minus", keyHeight) { press(AmountKey.Minus) }
                }
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(gap)) {
            Row {
                IconKey("backspace", "Delete", keyHeight, onLongClick = { press(AmountKey.Clear) }) { press(AmountKey.Backspace) }
            }
            Row {
                IconKey("add", "Plus; long press for minus", keyHeight, onLongClick = { press(AmountKey.Minus) }) { press(AmountKey.Plus) }
            }
            SaveKey(saveLabel, saveEnabled, keyHeight * 2 + gap) {
                haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                onSave()
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RowScope.Key(
    label: String,
    description: String,
    height: Dp,
    enabled: Boolean = true,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .weight(1f)
            .height(height)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .combinedClickable(enabled = enabled, role = Role.Button, onLongClick = onLongClick, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Text(label, fontSize = 26.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RowScope.IconKey(icon: String, description: String, height: Dp, onLongClick: (() -> Unit)?, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .weight(1f)
            .height(height)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .combinedClickable(role = Role.Button, onLongClick = onLongClick, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        SpendlyIcon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun SaveKey(label: String, enabled: Boolean, height: Dp, onClick: () -> Unit) {
    val colors = SpendlyTheme.colors
    val bg = if (enabled) colors.brand else MaterialTheme.colorScheme.surfaceContainerHigh
    val fg = if (enabled) colors.onBrand else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(20.dp))
            .background(bg)
            .combinedClickableCompat(enabled, onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Text(label, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = fg)
    }
}

@OptIn(ExperimentalFoundationApi::class)
private fun Modifier.combinedClickableCompat(enabled: Boolean, onClick: () -> Unit) =
    this.combinedClickable(enabled = enabled, role = Role.Button, onClick = onClick)

