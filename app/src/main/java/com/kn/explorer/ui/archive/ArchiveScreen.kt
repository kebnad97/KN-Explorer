package com.kn.explorer.ui.archive

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Unarchive
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kn.explorer.R
import com.kn.explorer.data.ArchiveEntryInfo
import com.kn.explorer.data.Archives
import com.kn.explorer.data.FileItem
import com.kn.explorer.data.FileOps
import com.kn.explorer.data.PasswordRequired
import com.kn.explorer.data.SharedState
import com.kn.explorer.data.UnsupportedArchive
import com.kn.explorer.data.WrongPassword
import com.kn.explorer.ui.browser.FileRow
import com.kn.explorer.ui.browser.PasswordDialog
import com.kn.explorer.ui.browser.ProgressDialog
import com.kn.explorer.ui.theme.KnColors
import com.kn.explorer.util.formatSize
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.io.File

/** One row inside the archive at the current level: a sub-folder or a file. */
private data class Node(val name: String, val path: String, val isDirectory: Boolean, val size: Long, val time: Long, val children: Int)

/** Children of [prefix] ("" = root, otherwise "folder/sub/"). Folders are derived from file paths. */
private fun childrenOf(entries: List<ArchiveEntryInfo>, prefix: String): List<Node> {
    val dirs = LinkedHashMap<String, Int>()
    val files = ArrayList<Node>()
    for (e in entries) {
        val p = e.path.trimEnd('/')
        if (!p.startsWith(prefix) || p.length == prefix.length) continue
        val rest = p.substring(prefix.length)
        val slash = rest.indexOf('/')
        if (slash >= 0) {
            val d = rest.substring(0, slash)
            dirs[d] = (dirs[d] ?: 0) + 1
        } else if (e.isDirectory) {
            dirs.putIfAbsent(rest, 0)
        } else {
            files.add(Node(rest, p, false, e.size, e.time, 0))
        }
    }
    val dirNodes = dirs.map { (name, count) -> Node(name, prefix + name, true, 0L, 0L, count) }
        .sortedBy { it.name.lowercase() }
    return dirNodes + files.sortedBy { it.name.lowercase() }
}

@Composable
fun ArchiveScreen(path: String, onBack: () -> Unit, onOpenFolder: (File) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val archive = remember(path) { File(path) }

    var password by remember { mutableStateOf<String?>(null) }
    var askPassword by remember { mutableStateOf(false) }
    var wrongPassword by remember { mutableStateOf(false) }
    var entries by remember { mutableStateOf<List<ArchiveEntryInfo>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var prefix by remember { mutableStateOf("") }
    var loadKey by remember { mutableIntStateOf(0) }

    var extracting by remember { mutableStateOf(false) }
    var fraction by remember { mutableFloatStateOf(0f) }
    var job by remember { mutableStateOf<Job?>(null) }

    LaunchedEffect(loadKey) {
        error = null
        try {
            entries = Archives.list(archive, password)
        } catch (e: PasswordRequired) {
            askPassword = true
        } catch (e: WrongPassword) {
            wrongPassword = true
            askPassword = true
        } catch (e: UnsupportedArchive) {
            error = if (e.message == "RAR5") context.getString(R.string.archive_rar5) else context.getString(R.string.archive_unsupported)
        } catch (e: Exception) {
            error = context.getString(R.string.archive_unsupported)
        }
    }

    // Back walks up inside the archive first
    BackHandler(enabled = prefix.isNotEmpty()) {
        prefix = prefix.trimEnd('/').substringBeforeLast('/', "").let { if (it.isEmpty()) "" else "$it/" }
    }

    fun extract(intoNewFolder: Boolean) {
        val parent = archive.parentFile ?: return
        val dest = if (intoNewFolder) FileOps.uniqueTarget(parent, Archives.baseName(archive), true) else parent
        extracting = true
        fraction = 0f
        job = scope.launch {
            try {
                val r = Archives.extract(archive, dest, password) { fraction = it }
                FileOps.scan(context, listOf(dest.absolutePath))
                SharedState.notifyChanged()
                val msg = if (r.failed == 0) context.getString(R.string.archive_extracted, r.ok)
                else context.getString(R.string.op_failed, r.failed)
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                extracting = false
                onOpenFolder(dest)
            } catch (e: WrongPassword) {
                extracting = false
                wrongPassword = true
                askPassword = true
            } catch (e: kotlinx.coroutines.CancellationException) {
                extracting = false
                throw e
            } catch (e: Exception) {
                extracting = false
                Toast.makeText(context, R.string.archive_unsupported, Toast.LENGTH_SHORT).show()
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxWidth().background(KnColors.TopBar).statusBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, null) }
                Column(Modifier.weight(1f)) {
                    Text(archive.name, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    entries?.let { list ->
                        val files = list.filter { !it.isDirectory }
                        Text(
                            context.resources.getQuantityString(R.plurals.files_count, files.size, files.size) +
                                " · " + context.formatSize(files.sumOf { it.size.coerceAtLeast(0L) }) +
                                " · " + context.formatSize(archive.length()),
                            style = MaterialTheme.typography.bodySmall,
                            color = KnColors.Muted,
                        )
                    }
                }
            }
            if (prefix.isNotEmpty()) {
                Text(
                    "/" + prefix,
                    style = MaterialTheme.typography.bodySmall,
                    color = KnColors.Turquoise,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
                )
            }
        }

        Box(Modifier.weight(1f).fillMaxWidth()) {
            val list = entries
            when {
                error != null -> Column(
                    Modifier.fillMaxSize().padding(32.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(Icons.Outlined.ErrorOutline, null, tint = KnColors.Danger, modifier = Modifier.size(40.dp))
                    Spacer(Modifier.height(12.dp))
                    Text(error ?: "", color = KnColors.Muted, textAlign = TextAlign.Center)
                }
                list == null -> if (!askPassword) {
                    CircularProgressIndicator(color = KnColors.Turquoise, modifier = Modifier.align(Alignment.Center))
                }
                else -> {
                    val nodes = remember(list, prefix) { childrenOf(list, prefix) }
                    LazyColumn(contentPadding = PaddingValues(6.dp), modifier = Modifier.fillMaxSize()) {
                        items(nodes, key = { it.path + it.isDirectory }) { n ->
                            val item = FileItem(n.path, n.name, n.isDirectory, n.size.coerceAtLeast(0L), n.time, n.children, false)
                            FileRow(
                                item, false,
                                onClick = { if (n.isDirectory) prefix = n.path + "/" },
                                onLongClick = {},
                                modifier = Modifier.animateItem(),
                            )
                        }
                    }
                }
            }
        }

        if (entries != null) {
            Row(
                Modifier.fillMaxWidth().background(KnColors.TopBar).navigationBarsPadding().padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = { extract(intoNewFolder = false) },
                    modifier = Modifier.weight(1f).height(48.dp),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Icon(Icons.Outlined.Unarchive, null, tint = KnColors.Turquoise)
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.extract_here), color = KnColors.Text)
                }
                Button(
                    onClick = { extract(intoNewFolder = true) },
                    modifier = Modifier.weight(1f).height(48.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = KnColors.Turquoise, contentColor = KnColors.Background),
                ) {
                    Icon(Icons.Outlined.FolderOpen, null)
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.extract_to_folder), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }

    if (askPassword) {
        PasswordDialog(
            wrong = wrongPassword,
            onConfirm = {
                password = it
                askPassword = false
                wrongPassword = false
                if (entries == null) loadKey++ else Unit
            },
            onDismiss = { askPassword = false; if (entries == null) onBack() },
        )
    }
    if (extracting) {
        ProgressDialog(stringResource(R.string.op_extracting), fraction) {
            job?.cancel()
            extracting = false
        }
    }
}
