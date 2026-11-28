package com.kn.explorer.widget

import android.os.Environment
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.kn.explorer.R
import com.kn.explorer.ui.theme.KnColors

/** Settings block: add widgets and home-screen shortcuts. */
@Composable
fun WidgetsSection() {
    val context = LocalContext.current
    var picking by remember { mutableStateOf(false) }
    @Composable
    fun Item(label: Int, desc: Int, onClick: () -> Unit) {
        Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(label), style = MaterialTheme.typography.bodyMedium)
                Text(stringResource(desc), style = MaterialTheme.typography.bodySmall, color = KnColors.Muted)
            }
            Text(stringResource(R.string.widget_add), color = KnColors.Turquoise)
        }
    }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(KnColors.Card).padding(horizontal = 16.dp, vertical = 6.dp)) {
        Item(R.string.widget_folder_name, R.string.widget_folder_desc) { Shortcuts.pinWidget(context, FolderWidget::class.java) }
        Item(R.string.widget_recent_name, R.string.widget_recent_desc) { Shortcuts.pinWidget(context, RecentWidget::class.java) }
        Item(R.string.widget_storage_name, R.string.widget_storage_desc) { Shortcuts.pinWidget(context, StorageWidget::class.java) }
        Item(R.string.widget_shortcuts_name, R.string.widget_shortcuts_desc) { Shortcuts.pinWidget(context, ShortcutsWidget::class.java) }
        Item(R.string.shortcut_folder_name, R.string.shortcut_folder_desc) { picking = true }
    }
    if (picking) FolderPickerDialog(
        Environment.getExternalStorageDirectory().absolutePath,
        onPick = { f ->
            picking = false
            if (!Shortcuts.pinFolder(context, f)) Toast.makeText(context, R.string.widget_pin_manual, Toast.LENGTH_LONG).show()
        },
        onDismiss = { picking = false },
    )
}
