package com.kn.explorer.ui.bin

import androidx.compose.runtime.mutableIntStateOf
import com.kn.explorer.ui.tools.Pill
import com.kn.explorer.ui.common.Help
import com.kn.explorer.ui.common.HelpButton
import android.text.format.DateFormat
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kn.explorer.R
import com.kn.explorer.data.BinEntry
import com.kn.explorer.data.FileItem
import com.kn.explorer.data.RecycleBin
import com.kn.explorer.ui.browser.FileIcon
import com.kn.explorer.ui.theme.KnColors
import com.kn.explorer.util.formatSize
import kotlinx.coroutines.launch
import java.util.Date

@Composable
fun BinScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var entries by remember { mutableStateOf<List<BinEntry>?>(null) }
    var confirmEmpty by remember { mutableStateOf(false) }

    suspend fun reload() { entries = RecycleBin.list() }
    LaunchedEffect(Unit) { reload() }

    fun toast(id: Int, n: Int) = Toast.makeText(context, context.getString(id, n), Toast.LENGTH_SHORT).show()

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, null) }
            Text(stringResource(R.string.cat_bin), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            HelpButton(Help.BIN)
            if (!entries.isNullOrEmpty()) {
                TextButton(onClick = { confirmEmpty = true }) {
                    Icon(Icons.Outlined.DeleteSweep, null, tint = KnColors.Danger)
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.bin_empty_action), color = KnColors.Danger)
                }
            }
        }
        Text(
            stringResource(R.string.bin_hint),
            style = MaterialTheme.typography.bodySmall,
            color = KnColors.Muted,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        )
        var keep by remember { mutableIntStateOf(RecycleBin.keepDays) }
        Text(
            stringResource(R.string.bin_keep),
            style = MaterialTheme.typography.labelMedium, color = KnColors.Muted,
            modifier = Modifier.padding(start = 16.dp, top = 6.dp, bottom = 4.dp),
        )
        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            RecycleBin.DAY_CHOICES.forEach { d ->
                Pill(
                    if (d == 0) stringResource(R.string.bin_keep_never) else stringResource(R.string.bin_keep_days, d),
                    d == keep,
                ) { keep = d; RecycleBin.keepDays = d }
            }
        }
        Spacer(Modifier.height(6.dp))

        val list = entries
        when {
            list == null -> Unit
            list.isEmpty() -> Column(
                Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier.size(72.dp).background(KnColors.Card, RoundedCornerShape(22.dp)),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Outlined.Restore, null, tint = KnColors.Muted, modifier = Modifier.size(34.dp)) }
                Spacer(Modifier.height(12.dp))
                Text(stringResource(R.string.bin_is_empty), color = KnColors.Muted, style = MaterialTheme.typography.bodyMedium)
            }
            else -> LazyColumn(contentPadding = PaddingValues(8.dp)) {
                items(list, key = { it.id }) { e ->
                    BinRow(
                        e,
                        onRestore = {
                            scope.launch {
                                val r = RecycleBin.restore(setOf(e.id))
                                toast(if (r.failed == 0) R.string.bin_restored else R.string.op_failed, if (r.failed == 0) r.ok else r.failed)
                                reload()
                            }
                        },
                        onDelete = {
                            scope.launch { RecycleBin.deleteForever(setOf(e.id)); reload() }
                        },
                        modifier = Modifier.animateItem(),
                    )
                }
            }
        }
    }

    if (confirmEmpty) {
        AlertDialog(
            onDismissRequest = { confirmEmpty = false },
            containerColor = KnColors.Sheet,
            title = { Text(stringResource(R.string.bin_empty_confirm)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmEmpty = false
                    scope.launch { RecycleBin.empty(); reload() }
                }) { Text(stringResource(R.string.bin_empty_action), color = KnColors.Danger) }
            },
            dismissButton = {
                TextButton(onClick = { confirmEmpty = false }) { Text(stringResource(R.string.cancel), color = KnColors.Muted) }
            },
        )
    }
}

@Composable
private fun BinRow(e: BinEntry, onRestore: () -> Unit, onDelete: () -> Unit, modifier: Modifier) {
    val context = LocalContext.current
    val asItem = FileItem(e.originalPath, e.name, e.isDirectory, e.size, e.deletedAt, 0, false)
    Column(modifier) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            FileIcon(asItem.copy(path = RecycleBin.fileOf(e).absolutePath), Modifier.size(40.dp), iconSize = 22.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(e.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    "${context.formatSize(e.size)} · ${DateFormat.getMediumDateFormat(context).format(Date(e.deletedAt))}",
                    style = MaterialTheme.typography.bodySmall, color = KnColors.Muted,
                )
                Text(
                    e.originalPath.substringBeforeLast('/'),
                    style = MaterialTheme.typography.labelSmall, color = KnColors.Muted,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = onRestore) {
                Icon(Icons.Outlined.Restore, stringResource(R.string.bin_restore), tint = KnColors.Turquoise)
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Outlined.DeleteForever, stringResource(R.string.bin_delete_forever), tint = KnColors.Danger)
            }
        }
        HorizontalDivider(color = KnColors.Divider, thickness = 0.5.dp, modifier = Modifier.padding(start = 60.dp))
    }
}
