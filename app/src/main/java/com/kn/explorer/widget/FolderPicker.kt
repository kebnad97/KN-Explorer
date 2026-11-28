package com.kn.explorer.widget

import android.os.Environment
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kn.explorer.R
import com.kn.explorer.ui.theme.KnColors
import java.io.File

/** Small folder browser: tap to enter, "Use this folder" to choose. */
@Composable
fun FolderPickerDialog(start: String, onPick: (File) -> Unit, onDismiss: () -> Unit) {
    val root = Environment.getExternalStorageDirectory()
    var dir by remember { mutableStateOf(File(start).takeIf { it.isDirectory } ?: root) }
    val subs = remember(dir) {
        dir.listFiles()?.filter { it.isDirectory && !it.name.startsWith(".") }?.sortedBy { it.name.lowercase() }.orEmpty()
    }
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = KnColors.Sheet,
        title = { Text(dir.name.ifEmpty { "/" }, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        text = {
            LazyColumn(Modifier.heightIn(max = 340.dp)) {
                if (dir.absolutePath != root.absolutePath && dir.parentFile != null) item {
                    Row(Modifier.fillMaxWidth().clickable { dir = dir.parentFile ?: root }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.ArrowUpward, null, tint = KnColors.Muted, modifier = Modifier.size(22.dp))
                        Text("..", modifier = Modifier.padding(start = 12.dp))
                    }
                }
                items(subs, key = { it.absolutePath }) { f ->
                    Row(Modifier.fillMaxWidth().clickable { dir = f }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Folder, null, tint = KnColors.Turquoise, modifier = Modifier.size(22.dp))
                        Text(f.name, modifier = Modifier.padding(start = 12.dp), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onPick(dir) }) { Text(stringResource(R.string.widget_use_folder), color = KnColors.Turquoise) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel), color = KnColors.Muted) } },
    )
}
