package com.kn.explorer.ui.tools

import android.os.Environment
import android.text.format.Formatter
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kn.explorer.R
import com.kn.explorer.ui.common.Help
import com.kn.explorer.ui.theme.KnColors
import com.kn.explorer.widget.FolderPickerDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private class Diff(val onlyA: List<String>, val onlyB: List<String>, val aNewer: List<String>, val bNewer: List<String>, val same: Int)

private fun relFiles(root: File): Map<String, File> {
    val m = HashMap<String, File>()
    fun walk(d: File) {
        d.listFiles()?.forEach { f -> if (f.isDirectory) walk(f) else m[f.absolutePath.removePrefix(root.absolutePath)] = f }
    }
    walk(root)
    return m
}

private suspend fun compare(a: File, b: File): Diff = withContext(Dispatchers.IO) {
    val ma = relFiles(a); val mb = relFiles(b)
    val onlyA = ma.keys.filter { it !in mb }.sorted()
    val onlyB = mb.keys.filter { it !in ma }.sorted()
    val aNewer = ArrayList<String>(); val bNewer = ArrayList<String>(); var same = 0
    for ((k, fa) in ma) {
        val fb = mb[k] ?: continue
        val sameSize = fa.length() == fb.length()
        val dt = fa.lastModified() - fb.lastModified()
        when {
            sameSize && kotlin.math.abs(dt) < 3000 -> same++
            sameSize -> same++
            dt >= 0 -> aNewer += k
            else -> bNewer += k
        }
    }
    Diff(onlyA, onlyB, aNewer.sorted(), bNewer.sorted(), same)
}

/** Pick two folders, see what differs, copy only what is missing or newer. */
@Composable
fun CompareScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var a by remember { mutableStateOf<File?>(null) }
    var b by remember { mutableStateOf<File?>(null) }
    var picking by remember { mutableIntStateOf(0) }
    var diff by remember { mutableStateOf<Diff?>(null) }
    var busy by remember { mutableStateOf(false) }
    var key by remember { mutableIntStateOf(0) }
    val start = Environment.getExternalStorageDirectory().absolutePath

    LaunchedEffect(a, b, key) {
        val x = a; val y = b
        diff = null
        if (x != null && y != null) { busy = true; diff = compare(x, y); busy = false }
    }
    fun copy(from: File, to: File, rels: List<String>) {
        busy = true
        scope.launch {
            withContext(Dispatchers.IO) {
                rels.forEach { r -> runCatching { File(from, r).copyTo(File(to, r).also { it.parentFile?.mkdirs() }, overwrite = true) } }
            }
            busy = false; key++
        }
    }

    Column(Modifier.fillMaxSize()) {
        ToolHeader(stringResource(R.string.compare_title), Help.COMPARE, onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            @Composable
            fun Slot(label: String, f: File?, n: Int) {
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(KnColors.Card).clickable { picking = n }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(label, color = KnColors.Turquoise, modifier = Modifier.padding(end = 12.dp))
                    Text(f?.absolutePath?.removePrefix(start)?.ifEmpty { "/" } ?: stringResource(R.string.compare_pick), maxLines = 1, overflow = TextOverflow.Ellipsis, color = if (f == null) KnColors.Muted else KnColors.Text)
                }
            }
            Slot("A", a, 1)
            Slot("B", b, 2)
            if (busy) LinearProgressIndicator(color = KnColors.Turquoise, trackColor = KnColors.Track, modifier = Modifier.fillMaxWidth().height(2.dp))
            val d = diff
            val fa = a; val fb = b
            if (d != null && fa != null && fb != null) {
                Text(stringResource(R.string.compare_same, d.same), color = KnColors.Muted)
                @Composable
                fun Block(title: Int, list: List<String>, action: Int, run: () -> Unit) {
                    if (list.isEmpty()) return
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(KnColors.Card).padding(14.dp)) {
                        Text(stringResource(title, list.size), style = MaterialTheme.typography.titleSmall)
                        list.take(8).forEach { Text(it, maxLines = 1, overflow = TextOverflow.Ellipsis, color = KnColors.Muted, style = MaterialTheme.typography.bodySmall) }
                        if (list.size > 8) Text("+${list.size - 8}", color = KnColors.Muted, style = MaterialTheme.typography.bodySmall)
                        Text(stringResource(action), color = KnColors.Turquoise, modifier = Modifier.clickable(enabled = !busy, onClick = run).padding(top = 10.dp))
                    }
                }
                Block(R.string.compare_only_a, d.onlyA, R.string.compare_copy_ab) { copy(fa, fb, d.onlyA) }
                Block(R.string.compare_only_b, d.onlyB, R.string.compare_copy_ba) { copy(fb, fa, d.onlyB) }
                Block(R.string.compare_a_newer, d.aNewer, R.string.compare_update_b) { copy(fa, fb, d.aNewer) }
                Block(R.string.compare_b_newer, d.bNewer, R.string.compare_update_a) { copy(fb, fa, d.bNewer) }
                if (d.onlyA.isEmpty() && d.onlyB.isEmpty() && d.aNewer.isEmpty() && d.bNewer.isEmpty())
                    Text(stringResource(R.string.compare_identical), color = KnColors.Turquoise)
            }
        }
    }
    if (picking != 0) FolderPickerDialog(
        (if (picking == 1) a else b)?.absolutePath ?: start,
        onPick = { f -> if (picking == 1) a = f else b = f; picking = 0 },
        onDismiss = { picking = 0 },
    )
}
