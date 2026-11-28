package com.kn.explorer.ui.browser

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowForward
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DriveFileMove
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.kn.explorer.R
import com.kn.explorer.ui.theme.KnColors

/** Dual-panel control strip: swap panels, mirror the folder, change layout, copy or move to the other panel. */
@Composable
fun DualStrip(
    orient: Int,
    canSend: Boolean,
    onSwap: () -> Unit,
    onSame: () -> Unit,
    onOrient: () -> Unit,
    onCopy: () -> Unit,
    onMove: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Chip(Icons.Outlined.SwapHoriz, stringResource(R.string.dual_swap), true, onSwap)
        Chip(Icons.Outlined.Sync, stringResource(R.string.dual_same), true, onSame)
        Chip(null, stringResource(when (orient) { 1 -> R.string.dual_side; 2 -> R.string.dual_stack; else -> R.string.dual_auto }), true, onOrient)
        Row(Modifier.weight(1f)) {}
        Chip(Icons.Outlined.ContentCopy, stringResource(R.string.dual_copy_to), canSend, onCopy, accent = true)
        Chip(Icons.Outlined.DriveFileMove, stringResource(R.string.dual_move_to), canSend, onMove, accent = true)
    }
}

@Composable
private fun Chip(icon: ImageVector?, label: String, enabled: Boolean, onClick: () -> Unit, accent: Boolean = false) {
    val tint = if (!enabled) KnColors.Muted.copy(alpha = 0.5f) else if (accent) KnColors.Turquoise else KnColors.Text
    Row(
        Modifier.clip(RoundedCornerShape(12.dp))
            .background(if (accent && enabled) KnColors.TurquoiseDim else KnColors.Card)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) Icon(icon, label, tint = tint, modifier = Modifier.size(16.dp))
        Text(label, color = tint, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(start = if (icon != null) 6.dp else 0.dp))
        if (accent) Icon(Icons.Outlined.ArrowForward, null, tint = tint, modifier = Modifier.padding(start = 4.dp).size(14.dp))
    }
}
