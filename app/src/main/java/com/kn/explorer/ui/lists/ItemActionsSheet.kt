package com.kn.explorer.ui.lists

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kn.explorer.R
import com.kn.explorer.data.FileItem
import com.kn.explorer.ui.browser.FileIcon
import com.kn.explorer.ui.theme.KnColors

/** Long-press menu for files shown outside the browser (categories, search, recent). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ItemActionsSheet(
    item: FileItem,
    onShowInFolder: () -> Unit,
    onShare: () -> Unit,
    onInfo: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = KnColors.Sheet,
    ) {
        Column(Modifier.padding(horizontal = 12.dp).navigationBarsPadding().padding(bottom = 12.dp)) {
            Row(Modifier.padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                FileIcon(item, Modifier.size(44.dp), iconSize = 24.dp)
                Spacer(Modifier.width(12.dp))
                Text(item.name, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            SheetAction(Icons.Outlined.FolderOpen, stringResource(R.string.show_in_folder)) { onShowInFolder() }
            if (!item.isDirectory) SheetAction(Icons.Outlined.Share, stringResource(R.string.action_share)) { onShare() }
            if (item.isDirectory) {
                val ctx = androidx.compose.ui.platform.LocalContext.current
                SheetAction(Icons.Outlined.FolderOpen, stringResource(R.string.pin_to_home)) {
                    if (!com.kn.explorer.widget.Shortcuts.pinFolder(ctx, item.file)) android.widget.Toast.makeText(ctx, R.string.widget_pin_manual, android.widget.Toast.LENGTH_LONG).show()
                    onDismiss()
                }
            }
            SheetAction(Icons.Outlined.Info, stringResource(R.string.action_properties)) { onInfo() }
            SheetAction(Icons.Outlined.Delete, stringResource(R.string.move_to_bin), KnColors.Danger) { onDelete() }
        }
    }
}

@Composable
private fun SheetAction(icon: ImageVector, label: String, tint: Color = KnColors.Turquoise, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = tint)
        Spacer(Modifier.width(16.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium)
    }
}
