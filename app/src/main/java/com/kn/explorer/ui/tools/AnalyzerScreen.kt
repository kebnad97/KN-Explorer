package com.kn.explorer.ui.tools

import android.os.Environment
import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.InsertDriveFile
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kn.explorer.R
import com.kn.explorer.data.FileOps
import com.kn.explorer.ui.common.Help
import com.kn.explorer.ui.theme.KnColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Which folders use the most space; tap a folder to look inside it. */
@Composable
fun AnalyzerScreen(onBack: () -> Unit, onOpenFolder: (File) -> Unit) {
    val context = LocalContext.current
    val root = remember { Environment.getExternalStorageDirectory() }
    var dir by remember { mutableStateOf(root) }
    var sizes by remember { mutableStateOf<List<Pair<File, Long>>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }

    LaunchedEffect(dir) {
        loading = true; sizes = emptyList()
        val kids = withContext(Dispatchers.IO) { dir.listFiles()?.toList().orEmpty() }
        val acc = ArrayList<Pair<File, Long>>()
        for (k in kids) {
            val s = withContext(Dispatchers.IO) { runCatching { FileOps.sizeOf(k) }.getOrDefault(0L) }
            acc += k to s
            sizes = acc.sortedByDescending { it.second }
        }
        loading = false
    }
    BackHandler(enabled = dir.absolutePath != root.absolutePath) { dir = dir.parentFile ?: root }

    val total = sizes.sumOf { it.second }.coerceAtLeast(1L)
    Column(Modifier.fillMaxSize()) {
        ToolHeader(stringResource(R.string.analyzer_title), Help.ANALYZER, { if (dir.absolutePath != root.absolutePath) dir = dir.parentFile ?: root else onBack() })
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(dir.absolutePath.removePrefix(root.absolutePath).ifEmpty { "/" }, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
                Text(Formatter.formatShortFileSize(context, sizes.sumOf { it.second }), color = KnColors.Muted, style = MaterialTheme.typography.bodySmall)
            }
            Text(stringResource(R.string.analyzer_open), color = KnColors.Turquoise, modifier = Modifier.clickable { onOpenFolder(dir) }.padding(8.dp))
        }
        if (loading) LinearProgressIndicator(color = KnColors.Turquoise, trackColor = KnColors.Track, modifier = Modifier.fillMaxWidth().height(2.dp))
        LazyColumn(Modifier.fillMaxSize()) {
            items(sizes, key = { it.first.absolutePath }) { (f, s) ->
                val share = (s.toFloat() / total).coerceIn(0f, 1f)
                Column(Modifier.fillMaxWidth().clickable(enabled = f.isDirectory) { dir = f }.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(if (f.isDirectory) Icons.Outlined.Folder else Icons.Outlined.Description, null, tint = if (f.isDirectory) KnColors.Turquoise else KnColors.Muted)
                        Text(f.name, Modifier.weight(1f).padding(start = 10.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(Formatter.formatShortFileSize(context, s) + "  " + (share * 100).toInt() + "%", color = KnColors.Muted, style = MaterialTheme.typography.labelMedium)
                    }
                    Box(Modifier.padding(top = 6.dp).fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(KnColors.Track)) {
                        Box(Modifier.fillMaxWidth(share.coerceAtLeast(0.01f)).fillMaxHeight().background(KnColors.Turquoise))
                    }
                }
            }
        }
    }
}
