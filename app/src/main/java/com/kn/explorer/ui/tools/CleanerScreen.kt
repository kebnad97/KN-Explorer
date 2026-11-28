package com.kn.explorer.ui.tools

import android.os.Environment
import android.text.format.Formatter
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kn.explorer.R
import com.kn.explorer.data.RecycleBin
import com.kn.explorer.ui.common.Help
import com.kn.explorer.ui.theme.KnColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.RandomAccessFile
import java.security.MessageDigest

private class Found(val dups: List<List<File>>, val large: List<File>, val old: List<File>)

private fun quickHash(f: File): String {
    val md = MessageDigest.getInstance("SHA-1")
    val buf = ByteArray(1 shl 16)
    RandomAccessFile(f, "r").use { r ->
        val len = r.length()
        if (len <= 32L shl 20) {
            while (true) { val n = r.read(buf); if (n <= 0) break; md.update(buf, 0, n) }
        } else {
            // Big files: first and last MB plus the size is enough to tell copies apart
            val chunk = 1 shl 20
            val b = ByteArray(chunk)
            r.seek(0); md.update(b, 0, r.read(b).coerceAtLeast(0))
            r.seek(len - chunk); md.update(b, 0, r.read(b).coerceAtLeast(0))
        }
    }
    return md.digest().joinToString("") { "%02x".format(it) }
}

private suspend fun scan(onProgress: (Int) -> Unit): Found = withContext(Dispatchers.IO) {
    val root = Environment.getExternalStorageDirectory()
    val all = ArrayList<File>()
    fun walk(d: File) {
        val list = d.listFiles() ?: return
        for (f in list) {
            if (f.name.startsWith(".")) continue
            if (f.isDirectory) { if (f.absolutePath != File(root, "Android").absolutePath) walk(f) }
            else { all += f; if (all.size % 500 == 0) onProgress(all.size) }
        }
    }
    walk(root)
    val bySize = all.filter { it.length() >= 4096 }.groupBy { it.length() }.filter { it.value.size > 1 }
    val dups = ArrayList<List<File>>()
    for ((_, g) in bySize) {
        val byHash = g.groupBy { runCatching { quickHash(it) }.getOrDefault(it.absolutePath) }
        byHash.values.filter { it.size > 1 }.forEach { dups += it.sortedBy { f -> f.lastModified() } }
    }
    dups.sortByDescending { it[0].length() * (it.size - 1) }
    val large = all.filter { it.length() >= 50L shl 20 }.sortedByDescending { it.length() }.take(200)
    val cutoff = System.currentTimeMillis() - 90L * 24 * 3600 * 1000
    val dl = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS).absolutePath
    val old = all.filter { it.absolutePath.startsWith(dl) && it.lastModified() < cutoff }.sortedByDescending { it.length() }.take(300)
    Found(dups, large, old)
}

@Composable
fun CleanerScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var found by remember { mutableStateOf<Found?>(null) }
    var seen by remember { mutableIntStateOf(0) }
    var key by remember { mutableIntStateOf(0) }
    var chosen by remember { mutableStateOf(setOf<String>()) }
    var busy by remember { mutableStateOf(false) }

    LaunchedEffect(key) {
        found = null; chosen = emptySet()
        found = scan { seen = it }
    }
    fun size(paths: Set<String>) = paths.sumOf { File(it).length() }

    Column(Modifier.fillMaxSize()) {
        ToolHeader(stringResource(R.string.cleaner_title), Help.CLEANER, onBack)
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill(stringResource(R.string.cleaner_dups), tab == 0) { tab = 0; chosen = emptySet() }
            Pill(stringResource(R.string.cleaner_large), tab == 1) { tab = 1; chosen = emptySet() }
            Pill(stringResource(R.string.cleaner_old), tab == 2) { tab = 2; chosen = emptySet() }
        }
        val f = found
        if (f == null) {
            LinearProgressIndicator(color = KnColors.Turquoise, trackColor = KnColors.Track, modifier = Modifier.fillMaxWidth().height(2.dp))
            Text(stringResource(R.string.cleaner_scanning, seen), color = KnColors.Muted, modifier = Modifier.padding(16.dp))
        } else {
            val rows: List<Pair<File?, File>> = when (tab) {
                0 -> f.dups.flatMap { g -> g.mapIndexed { i, x -> (if (i == 0) g[0] else null) to x } }
                1 -> f.large.map { null to it }
                else -> f.old.map { null to it }
            }
            if (tab == 0 && f.dups.isNotEmpty()) {
                Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.cleaner_sel_extras), color = KnColors.Turquoise, style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.clickable { chosen = f.dups.flatMap { it.drop(1) }.map { it.absolutePath }.toSet() }.padding(8.dp),
                    )
                }
            }
            if (rows.isEmpty()) Text(stringResource(R.string.cleaner_none), color = KnColors.Muted, modifier = Modifier.padding(16.dp))
            LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
                items(rows, key = { it.second.absolutePath }) { (head, file) ->
                    val p = file.absolutePath
                    Row(
                        Modifier.fillMaxWidth().clickable { chosen = if (p in chosen) chosen - p else chosen + p }.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = p in chosen, onCheckedChange = null, colors = CheckboxDefaults.colors(checkedColor = KnColors.Turquoise, checkmarkColor = KnColors.Background))
                        Column(Modifier.weight(1f).padding(start = 8.dp)) {
                            Text(file.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                            Text(file.parent.orEmpty().removePrefix(Environment.getExternalStorageDirectory().absolutePath), maxLines = 1, overflow = TextOverflow.Ellipsis, color = KnColors.Muted, style = MaterialTheme.typography.bodySmall)
                        }
                        Text(Formatter.formatShortFileSize(context, file.length()), color = KnColors.Muted, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
            Button(
                onClick = {
                    busy = true
                    scope.launch {
                        RecycleBin.moveToBin(chosen.map { File(it) }) {}
                        busy = false; key++
                    }
                },
                enabled = chosen.isNotEmpty() && !busy,
                colors = ButtonDefaults.buttonColors(containerColor = KnColors.Turquoise, contentColor = KnColors.Background),
                modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp).height(52.dp),
            ) { Text(stringResource(R.string.cleaner_delete, chosen.size, Formatter.formatShortFileSize(context, size(chosen)))) }
        }
    }
}
