package com.kn.explorer.ui.browser

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Computer
import androidx.compose.material.icons.automirrored.outlined.DriveFileMove
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.kn.explorer.ui.theme.knCard
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.kn.explorer.R
import com.kn.explorer.ui.theme.KnColors

@Composable
fun SelectionTopBar(
    count: Int,
    single: Boolean,
    onClose: () -> Unit,
    onSelectAll: () -> Unit,
    onRename: () -> Unit,
    onInfo: () -> Unit,
    onSendToPc: (() -> Unit)? = null,
    onPinToHome: (() -> Unit)? = null,
    onTag: (() -> Unit)? = null,
    onBulkRename: (() -> Unit)? = null,
    onVault: (() -> Unit)? = null,
) {
    var menu by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onClose) { Icon(Icons.Outlined.Close, stringResource(R.string.cancel)) }
        Text(
            stringResource(R.string.n_selected, count),
            style = MaterialTheme.typography.titleLarge,
            color = KnColors.Turquoise,
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = onSelectAll) {
            Icon(Icons.Outlined.SelectAll, stringResource(R.string.select_all), tint = KnColors.Turquoise)
        }
        Box {
            IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, stringResource(R.string.more)) }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, containerColor = KnColors.CardHigh) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.action_rename)) },
                    leadingIcon = { Icon(Icons.Outlined.DriveFileRenameOutline, null) },
                    enabled = single,
                    onClick = { menu = false; onRename() },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.action_properties)) },
                    leadingIcon = { Icon(Icons.Outlined.Info, null) },
                    onClick = { menu = false; onInfo() },
                )
                if (onTag != null) DropdownMenuItem(
                    text = { Text(stringResource(R.string.tag_action)) },
                    leadingIcon = { Icon(Icons.Outlined.Info, null, tint = KnColors.Turquoise) },
                    onClick = { menu = false; onTag() },
                )
                if (onBulkRename != null) DropdownMenuItem(
                    text = { Text(stringResource(R.string.bulk_action)) },
                    leadingIcon = { Icon(Icons.Outlined.DriveFileRenameOutline, null, tint = KnColors.Turquoise) },
                    onClick = { menu = false; onBulkRename() },
                )
                if (onVault != null) DropdownMenuItem(
                    text = { Text(stringResource(R.string.vault_move)) },
                    leadingIcon = { Icon(Icons.Outlined.Info, null, tint = KnColors.Turquoise) },
                    onClick = { menu = false; onVault() },
                )
                if (onPinToHome != null) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.pin_to_home)) },
                        leadingIcon = { Icon(Icons.Outlined.Info, null, tint = KnColors.Turquoise) },
                        onClick = { menu = false; onPinToHome() },
                    )
                }
                if (onSendToPc != null) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.web_send_to_pc)) },
                        leadingIcon = { Icon(Icons.Outlined.Computer, null, tint = KnColors.Turquoise) },
                        onClick = { menu = false; onSendToPc() },
                    )
                }
            }
        }
    }
}

@Composable
fun ActionBar(
    toOtherPane: Boolean,
    onCopy: () -> Unit,
    onMove: () -> Unit,
    onZip: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().knCard(radius = 20.dp, color = KnColors.CardHigh).padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
        // In split screen these send the selection straight to the other pane
        BarAction(
            Icons.Outlined.ContentCopy,
            stringResource(if (toOtherPane) R.string.copy_to_other else R.string.action_copy),
            tint = if (toOtherPane) KnColors.Turquoise else KnColors.Text,
            onClick = onCopy,
        )
        BarAction(
            Icons.AutoMirrored.Outlined.DriveFileMove,
            stringResource(if (toOtherPane) R.string.move_to_other else R.string.action_move),
            tint = if (toOtherPane) KnColors.Turquoise else KnColors.Text,
            onClick = onMove,
        )
        BarAction(Icons.Outlined.FolderZip, stringResource(R.string.action_zip), tint = KnColors.Text, onClick = onZip)
        BarAction(Icons.Outlined.Share, stringResource(R.string.action_share), tint = KnColors.Text, onClick = onShare)
        BarAction(Icons.Outlined.Delete, stringResource(R.string.action_delete), tint = KnColors.Danger, labelColor = KnColors.Danger, onClick = onDelete)
    }
}

@Composable
private fun BarAction(
    icon: ImageVector,
    label: String,
    enabled: Boolean = true,
    tint: Color = KnColors.Turquoise,
    labelColor: Color = KnColors.Text,
    onClick: () -> Unit,
) {
    val alpha by animateFloatAsState(if (enabled) 1f else 0.35f, label = "alpha")
    Column(
        Modifier.clip(RoundedCornerShape(12.dp)).clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp).alpha(alpha),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(22.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = labelColor)
    }
}

@Composable
fun PasteBar(count: Int, cut: Boolean, onPaste: () -> Unit, onCancel: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().knCard(radius = 20.dp, color = KnColors.CardHigh)
            .padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(if (cut) Icons.Outlined.ContentCut else Icons.Outlined.ContentCopy, null, tint = KnColors.Turquoise)
        Spacer(Modifier.width(12.dp))
        Text(
            LocalContext.current.resources.getQuantityString(
                if (cut) R.plurals.paste_move_hint else R.plurals.paste_copy_hint, count, count,
            ),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onCancel) { Text(stringResource(R.string.cancel), color = KnColors.Muted) }
        TextButton(
            onClick = onPaste,
            modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(KnColors.Turquoise),
        ) {
            Icon(Icons.Outlined.ContentPaste, null, tint = KnColors.Background, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.action_paste), color = KnColors.Background)
        }
    }
}
