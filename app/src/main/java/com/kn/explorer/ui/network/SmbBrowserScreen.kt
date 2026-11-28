package com.kn.explorer.ui.network

import com.kn.explorer.ui.common.Help
import com.kn.explorer.ui.common.HelpButton
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.OfflinePin
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.FolderShared
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kn.explorer.R
import com.kn.explorer.data.FileItem
import com.kn.explorer.data.NaturalOrder
import com.kn.explorer.data.SharedState
import com.kn.explorer.data.smb.Smb
import com.kn.explorer.data.smb.SmbBookmark
import com.kn.explorer.data.smb.SmbEntry
import com.kn.explorer.data.smb.SmbStore
import com.kn.explorer.data.smb.SmbStreamServer
import com.kn.explorer.data.smb.UploadSource
import com.kn.explorer.data.transfer.OfflineStore
import com.kn.explorer.data.transfer.RemoteClip
import com.kn.explorer.data.transfer.TransferJob
import com.kn.explorer.data.transfer.TransferQueue
import com.kn.explorer.ui.browser.DeleteDialog
import com.kn.explorer.ui.browser.FileRow
import com.kn.explorer.ui.browser.NameDialog
import com.kn.explorer.ui.browser.PasteBar
import com.kn.explorer.ui.browser.ProgressDialog
import com.kn.explorer.ui.theme.KnColors
import com.kn.explorer.ui.theme.knCard
import com.kn.explorer.util.FileOpener
import com.kn.explorer.util.FileKind
import com.kn.explorer.util.FileTypes
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.io.File

/**
 * Browses a Windows/NAS server: its shares, then folders inside a share.
 * Downloads go to the folder open in the Files tab ([filesDir]) or to Download.
 */
@Composable
fun SmbBrowserScreen(
    serverId: String,
    startShare: String?,
    startPath: String,
    filesDir: () -> File,
    onBack: () -> Unit,
    onOpenFolder: (File) -> Unit,
    onView: (route: String) -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { SmbStore.load(context) }
    val servers by SmbStore.servers.collectAsStateWithLifecycle()
    val bookmarks by SmbStore.bookmarks.collectAsStateWithLifecycle()
    val server = servers.firstOrNull { it.id == serverId }
    val clipboard by SharedState.clipboard.collectAsStateWithLifecycle()
    val remoteClip by RemoteClip.clip.collectAsStateWithLifecycle()
    val offlineItems by OfflineStore.items.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { OfflineStore.load() }

    var share by rememberSaveable { mutableStateOf(startShare) }
    var path by rememberSaveable { mutableStateOf(startPath) }
    var reload by remember { mutableIntStateOf(0) }
    var entries by remember { mutableStateOf<List<SmbEntry>?>(null) }
    var shares by remember { mutableStateOf<List<String>?>(null) }
    var sharesUnknown by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var selected by remember { mutableStateOf(setOf<String>()) }
    var menu by remember { mutableStateOf(false) }
    var fabMenu by remember { mutableStateOf(false) }
    var showDelete by remember { mutableStateOf(false) }
    var showNewFolder by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<SmbEntry?>(null) }
    var askDest by remember { mutableStateOf<List<SmbEntry>?>(null) }
    var opLabel by remember { mutableIntStateOf(0) }
    var fraction by remember { mutableFloatStateOf(0f) }
    var job by remember { mutableStateOf<Job?>(null) }
    val selecting = selected.isNotEmpty()

    LaunchedEffect(server?.id, share, path, reload) {
        val s = server ?: return@LaunchedEffect
        error = null
        selected = emptySet()
        if (share == null && s.type != "smb") { share = Smb.ROOT_SHARE; return@LaunchedEffect }
        try {
            if (share == null) {
                entries = null
                val list = Smb.listShares(s)
                if (list == null) {
                    // Some servers don't publish their shares; still check that we can log in
                    Smb.test(s).getOrThrow()
                    sharesUnknown = true
                    shares = bookmarks.filter { it.serverId == s.id }.map { it.share }.distinct()
                } else {
                    sharesUnknown = false
                    shares = list
                }
            } else {
                entries = null
                entries = Smb.list(s, share!!, path)
                    .distinctBy { it.path }
                    .sortedWith(compareByDescending<SmbEntry> { it.isDirectory }.then { a, b -> NaturalOrder.compare(a.name, b.name) })
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Throwable) {
            // Throwable on purpose: a broken network folder must show an error, never close the app
            com.kn.explorer.util.CrashLog.note("SMB list ${share}/${path}", e)
            val local = share?.let { OfflineStore.listLocal(s.id, it, path) }
            if (local != null) {
                entries = local.sortedWith(compareByDescending<SmbEntry> { it.isDirectory }.then { a, b -> NaturalOrder.compare(a.name, b.name) })
            } else error = e.message ?: e.javaClass.simpleName
        }
    }

    fun up() {
        when {
            path.isNotEmpty() -> path = path.substringBeforeLast('/', "")
            share != null && startShare == null && server?.type == "smb" -> share = null
            else -> onBack()
        }
    }
    BackHandler(enabled = !selecting) { up() }
    BackHandler(enabled = selecting) { selected = emptySet() }

    fun runOp(label: Int, block: suspend ((Float) -> Unit) -> Unit) {
        opLabel = label
        fraction = 0f
        job = scope.launch {
            try {
                block { fraction = it }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                Toast.makeText(context, context.getString(R.string.smb_error, e.message ?: ""), Toast.LENGTH_LONG).show()
            } finally {
                opLabel = 0
                reload++
            }
        }
    }

    fun download(list: List<SmbEntry>, dest: File) {
        val s = server ?: return
        val sh = share ?: return
        runOp(R.string.smb_downloading) { onF ->
            val (r, made) = Smb.download(s, sh, list, dest, onF)
            com.kn.explorer.data.FileOps.scan(context, made.map { it.absolutePath })
            SharedState.notifyChanged()
            Toast.makeText(
                context,
                if (r.failed == 0) context.getString(R.string.smb_downloaded, r.ok, dest.name) else context.getString(R.string.op_failed, r.failed),
                Toast.LENGTH_LONG,
            ).show()
        }
    }

    fun upload(sources: List<UploadSource>) {
        val s = server ?: return
        val sh = share ?: return
        runOp(R.string.smb_uploading) { onF ->
            val r = Smb.upload(s, sh, path, sources, context.contentResolver, onF)
            Toast.makeText(
                context,
                if (r.failed == 0) context.getString(R.string.op_done, r.ok) else context.getString(R.string.op_failed, r.failed),
                Toast.LENGTH_SHORT,
            ).show()
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
        if (uris.isNotEmpty()) upload(uris.map { UploadSource.Picked(it) })
    }

    /** "Open with": pick any app. Videos and music are streamed to it, other files are downloaded to a temporary copy first. */
    fun openWith(e: SmbEntry) {
        val s = server ?: return
        val sh = share ?: return
        val mime = FileOpener.mimeOf(File(e.name))
        OfflineStore.localCopy(s.id, sh, e.path)?.let { FileOpener.open(context, it); return }
        val kind = FileTypes.kindOf(FileItem(e.path, e.name, false, e.size, e.mtime, 0, false))
        if (kind == FileKind.VIDEO || kind == FileKind.AUDIO) {
            try {
                context.startActivity(
                    Intent.createChooser(Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse(SmbStreamServer.urlFor(s, sh, e, mime)), mime), context.getString(R.string.open_with))
                )
                return
            } catch (x: Exception) {
                // no app takes a stream: fall through to the download
            }
        }
        val cache = File(context.cacheDir, "smb").apply { deleteRecursively(); mkdirs() }
        runOp(R.string.smb_opening) { onF ->
            val (_, made) = Smb.download(s, sh, listOf(e), cache, onF)
            made.firstOrNull()?.let { FileOpener.open(context, it) }
        }
    }

    /** Videos, music, photos and PDFs open straight from the share; everything else is downloaded to the cache first. */
    fun openEntry(e: SmbEntry) {
        val s = server ?: return
        val sh = share ?: return
        val fake = FileItem(e.path, e.name, false, e.size, e.mtime, 0, false)
        val kind = FileTypes.kindOf(fake)
        val mime = FileOpener.mimeOf(File(e.name))
        if (kind == FileKind.VIDEO || kind == FileKind.AUDIO) {
            // Built-in player: streams from the share, plays the other videos / songs of the folder next
            val same = entries.orEmpty().filter {
                !it.isDirectory && FileTypes.kindOf(FileItem(it.path, it.name, false, it.size, it.mtime, 0, false)) == kind
            }
            val at = same.indexOfFirst { it.path == e.path }
            if (at >= 0) {
                com.kn.explorer.ui.network.SmbPlayerState.apply {
                    this.server = s; this.share = sh; this.items = same; index = at; video = kind == FileKind.VIDEO
                }
                onView("smbplayer")
                return
            }
        }
        // Photos and PDFs open in the built-in viewers and are streamed, not downloaded
        if (kind == FileKind.IMAGE) {
            val images = entries.orEmpty().filter {
                !it.isDirectory && FileTypes.kindOf(FileItem(it.path, it.name, false, it.size, it.mtime, 0, false)) == FileKind.IMAGE
            }
            val at = images.indexOfFirst { it.path == e.path }
            if (at >= 0) {
                com.kn.explorer.ui.network.SmbViewerState.apply { this.server = s; this.share = sh; this.images = images; index = at }
                onView("smbimage")
                return
            }
        }
        if (kind == FileKind.PDF) {
            com.kn.explorer.ui.network.SmbViewerState.apply { this.server = s; this.share = sh; pdf = e }
            onView("smbpdf")
            return
        }
        val cache = File(context.cacheDir, "smb").apply { deleteRecursively(); mkdirs() }
        runOp(R.string.smb_opening) { onF ->
            val (_, made) = Smb.download(s, sh, listOf(e), cache, onF)
            made.firstOrNull()?.let { FileOpener.openExternal(context, it) }
        }
    }

    Column(Modifier.fillMaxSize()) {
        // ---- top bar ----
        Row(
            Modifier.fillMaxWidth().background(KnColors.TopBar).statusBarsPadding().padding(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (selecting) {
                IconButton(onClick = { selected = emptySet() }) { Icon(Icons.Outlined.Close, null) }
                Text(stringResource(R.string.n_selected, selected.size), style = MaterialTheme.typography.titleLarge, color = KnColors.Turquoise, modifier = Modifier.weight(1f))
                IconButton(onClick = { selected = entries?.map { it.path }?.toSet() ?: emptySet() }) {
                    Icon(Icons.Outlined.SelectAll, null, tint = KnColors.Turquoise)
                }
            } else {
                IconButton(onClick = { up() }) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, null) }
                Column(Modifier.weight(1f)) {
                    Text(
                        when {
                            share == null -> server?.title ?: ""
                            path.isEmpty() -> share!!
                            else -> path.substringAfterLast('/')
                        },
                        style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        listOfNotNull(server?.title, share, path.ifEmpty { null }).joinToString(" › "),
                        style = MaterialTheme.typography.bodySmall, color = KnColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                if (share != null) HelpButton(Help.BROWSER)
                if (share != null) {
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, null) }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, containerColor = KnColors.SheetHigh) {
                            val pinned = server != null && SmbStore.isBookmarked(server.id, share!!, path)
                            DropdownMenuItem(
                                text = { Text(stringResource(if (pinned) R.string.smb_unpin else R.string.smb_pin)) },
                                onClick = {
                                    menu = false
                                    server?.let {
                                        val label = if (path.isEmpty()) share!! else path.substringAfterLast('/')
                                        SmbStore.toggleBookmark(context, SmbBookmark(it.id, share!!, path, label))
                                    }
                                },
                            )
                            DropdownMenuItem(text = { Text(stringResource(R.string.refresh)) }, onClick = { menu = false; reload++ })
                        }
                    }
                }
            }
        }

        Box(Modifier.fillMaxSize()) {
            // One stable snapshot: the lazy list must never re-read `entries` (it turns null while a folder loads)
            val shown = entries
            when {
                server == null -> Unit
                error != null -> Column(
                    Modifier.fillMaxSize().padding(32.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(Icons.Outlined.ErrorOutline, null, tint = KnColors.Danger, modifier = Modifier.size(40.dp))
                    Spacer(Modifier.height(10.dp))
                    Text(stringResource(R.string.smb_cant_connect), style = MaterialTheme.typography.titleMedium)
                    Text(error ?: "", style = MaterialTheme.typography.bodySmall, color = KnColors.Muted, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(12.dp))
                    TextButton(onClick = { reload++ }) { Text(stringResource(R.string.smb_retry), color = KnColors.Turquoise) }
                }
                share == null -> SharesList(shares, sharesUnknown) { share = it; path = "" }
                shown == null -> CircularProgressIndicator(color = KnColors.Turquoise, modifier = Modifier.align(Alignment.Center))
                shown.isEmpty() -> Text(
                    stringResource(R.string.empty_folder), color = KnColors.Muted,
                    modifier = Modifier.align(Alignment.Center),
                )
                else -> LazyColumn(contentPadding = PaddingValues(start = 6.dp, end = 6.dp, top = 4.dp, bottom = 96.dp), modifier = Modifier.fillMaxSize()) {
                    items(shown, key = { it.path }) { e ->
                        val item = FileItem(e.path, e.name, e.isDirectory, e.size, e.mtime, -1, false)
                        val isSel = e.path in selected
                        FileRow(
                            item, isSel,
                            onClick = {
                                when {
                                    selecting -> selected = if (isSel) selected - e.path else selected + e.path
                                    e.isDirectory -> path = e.path
                                    else -> openEntry(e)
                                }
                            },
                            onLongClick = { selected = if (isSel) selected - e.path else selected + e.path },
                            modifier = Modifier.animateItem(),
                            onMore = { selected = setOf(e.path) },
                        )
                    }
                }
            }

            // ---- bottom: actions / paste / add ----
            if (share != null && error == null) {
                Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(12.dp)) {
                    val chosen = entries?.filter { it.path in selected } ?: emptyList()
                    when {
                        selecting -> Row(
                            Modifier.fillMaxWidth().knCard(radius = 22.dp, color = KnColors.Overlay).horizontalScroll(rememberScrollState()).padding(vertical = 8.dp, horizontal = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            SmbBarButton(Icons.Outlined.ContentCopy, stringResource(R.string.action_copy), KnColors.Text) {
                                RemoteClip.clip.value = RemoteClip.Clip(server?.id, share!!, chosen, false); selected = emptySet()
                            }
                            SmbBarButton(Icons.Outlined.ContentCut, stringResource(R.string.action_cut), KnColors.Text) {
                                RemoteClip.clip.value = RemoteClip.Clip(server?.id, share!!, chosen, true); selected = emptySet()
                            }
                            val allPinned = server != null && chosen.isNotEmpty() && chosen.all { c -> OfflineStore.isPinned(server.id, share!!, c.path) }
                            SmbBarButton(Icons.Outlined.OfflinePin, stringResource(if (allPinned) R.string.offline_remove else R.string.offline_make), KnColors.Turquoise) {
                                val sv = server
                                if (sv != null) {
                                    if (allPinned) offlineItems.filter { o -> o.serverId == sv.id && o.share == share && chosen.any { c -> c.path == o.path } }.forEach { o -> OfflineStore.unpin(o) }
                                    else OfflineStore.pin(sv.id, share!!, chosen, context.getString(R.string.offline_update_title))
                                    Toast.makeText(context, context.getString(if (allPinned) R.string.offline_removed else R.string.offline_started), Toast.LENGTH_SHORT).show()
                                }
                                selected = emptySet()
                            }
                            SmbBarButton(
                                Icons.AutoMirrored.Outlined.OpenInNew, stringResource(R.string.open_with), KnColors.Text,
                                enabled = chosen.size == 1 && !chosen[0].isDirectory,
                            ) { chosen.firstOrNull()?.let { openWith(it) } }
                            SmbBarButton(Icons.Outlined.Download, stringResource(R.string.smb_download), KnColors.Turquoise) { askDest = chosen }
                            SmbBarButton(Icons.Outlined.DriveFileRenameOutline, stringResource(R.string.action_rename), KnColors.Text, enabled = chosen.size == 1) {
                                renameTarget = chosen.firstOrNull()
                            }
                            SmbBarButton(Icons.Outlined.Delete, stringResource(R.string.action_delete), KnColors.Danger) { showDelete = true }
                        }
                        remoteClip != null -> PasteBar(
                            count = remoteClip!!.items.size,
                            cut = remoteClip!!.move,
                            onPaste = {
                                val c = remoteClip!!
                                val sv = server
                                if (sv != null) {
                                    TransferQueue.enqueue(
                                        TransferJob(
                                            title = context.getString(if (c.move) R.string.job_move else R.string.job_copy, c.items.size),
                                            srcServer = c.serverId, srcShare = c.share, items = c.items,
                                            dstServer = sv.id, dstShare = share!!, dstDir = path, move = c.move,
                                        )
                                    )
                                    Toast.makeText(context, context.getString(R.string.queued_toast), Toast.LENGTH_SHORT).show()
                                }
                                RemoteClip.clip.value = null
                            },
                            onCancel = { RemoteClip.clip.value = null },
                        )
                        clipboard != null -> PasteBar(
                            count = clipboard!!.paths.size,
                            cut = false,
                            onPaste = {
                                val files = clipboard!!.paths.map { File(it) }
                                SharedState.clipboard.value = null
                                upload(files.map { UploadSource.Local(it) })
                            },
                            onCancel = { SharedState.clipboard.value = null },
                        )
                        else -> Box(Modifier.align(Alignment.BottomEnd)) {
                            FloatingActionButton(
                                onClick = { fabMenu = true },
                                containerColor = KnColors.Turquoise,
                                contentColor = KnColors.Background,
                                shape = RoundedCornerShape(18.dp),
                            ) { Icon(Icons.Outlined.Upload, stringResource(R.string.smb_upload)) }
                            DropdownMenu(expanded = fabMenu, onDismissRequest = { fabMenu = false }, containerColor = KnColors.SheetHigh) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.smb_upload_files)) },
                                    leadingIcon = { Icon(Icons.Outlined.Upload, null) },
                                    onClick = { fabMenu = false; picker.launch("*/*") },
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.new_folder)) },
                                    leadingIcon = { Icon(Icons.Outlined.CreateNewFolder, null) },
                                    onClick = { fabMenu = false; showNewFolder = true },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // ---- dialogs ----
    askDest?.let { list ->
        DestinationDialog(
            filesDir = filesDir(),
            onPick = { dest -> askDest = null; selected = emptySet(); download(list, dest) },
            onDismiss = { askDest = null },
        )
    }
    if (showDelete) {
        val list = entries?.filter { it.path in selected } ?: emptyList()
        DeleteDialog(
            count = list.size,
            onConfirm = { _ ->
                showDelete = false
                selected = emptySet()
                val s = server
                val sh = share
                if (s != null && sh != null) runOp(R.string.op_deleting) { Smb.delete(s, sh, list) }
            },
            onDismiss = { showDelete = false },
        )
    }
    renameTarget?.let { e ->
        NameDialog(
            title = stringResource(R.string.action_rename), initial = e.name, isDirectory = e.isDirectory,
            onConfirm = { n ->
                renameTarget = null
                selected = emptySet()
                val s = server
                val sh = share
                if (s != null && sh != null && n.isNotBlank() && n != e.name) runOp(R.string.action_rename) { Smb.rename(s, sh, e, n.trim()) }
            },
            onDismiss = { renameTarget = null },
        )
    }
    if (showNewFolder) {
        NameDialog(
            title = stringResource(R.string.new_folder), initial = stringResource(R.string.new_folder_default), isDirectory = true,
            onConfirm = { n ->
                showNewFolder = false
                val s = server
                val sh = share
                if (s != null && sh != null && n.isNotBlank()) {
                    runOp(R.string.new_folder) { Smb.mkdir(s, sh, if (path.isEmpty()) n.trim() else "$path/${n.trim()}") }
                }
            },
            onDismiss = { showNewFolder = false },
        )
    }
    if (opLabel != 0) {
        ProgressDialog(stringResource(opLabel), fraction) { job?.cancel(); opLabel = 0 }
    }
}

@Composable
private fun SharesList(shares: List<String>?, unknown: Boolean, onOpen: (String) -> Unit) {
    var typed by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        if (shares == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = KnColors.Turquoise) }
            return
        }
        Text(stringResource(R.string.smb_shares), style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        shares.forEach { name ->
            Row(
                Modifier.fillMaxWidth().padding(vertical = 4.dp).knCard(radius = 14.dp).clickable { onOpen(name) }.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.FolderShared, null, tint = KnColors.Turquoise)
                Spacer(Modifier.width(12.dp))
                Text(name, style = MaterialTheme.typography.bodyLarge)
            }
        }
        if (unknown || shares.isEmpty()) {
            Spacer(Modifier.height(12.dp))
            Text(stringResource(R.string.smb_type_share), style = MaterialTheme.typography.bodySmall, color = KnColors.Muted)
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    typed, { typed = it }, singleLine = true, placeholder = { Text("Users, Public, Media…") },
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = KnColors.Turquoise, cursorColor = KnColors.Turquoise),
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { if (typed.isNotBlank()) onOpen(typed.trim().trim('/', '\\')) }) {
                    Text(stringResource(R.string.open_btn), color = KnColors.Turquoise)
                }
            }
        }
    }
}

/** Where downloaded files go. */
@Composable
private fun DestinationDialog(filesDir: File, onPick: (File) -> Unit, onDismiss: () -> Unit) {
    val downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = KnColors.Sheet,
        title = { Text(stringResource(R.string.smb_save_to)) },
        text = {
            Column {
                listOf(filesDir to R.string.smb_dest_files, downloads to R.string.smb_dest_downloads).distinctBy { it.first.absolutePath }.forEach { (dir, label) ->
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(12.dp)).background(KnColors.CardHigh)
                            .clickable { onPick(dir) }.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Outlined.Download, null, tint = KnColors.Turquoise)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(stringResource(label), style = MaterialTheme.typography.bodyMedium)
                            Text(dir.absolutePath.removePrefix(Environment.getExternalStorageDirectory().absolutePath).ifEmpty { "/" }, style = MaterialTheme.typography.bodySmall, color = KnColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel), color = KnColors.Muted) } },
    )
}

@Composable
private fun SmbBarButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: androidx.compose.ui.graphics.Color,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Column(
        Modifier.clip(RoundedCornerShape(12.dp)).clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, tint = if (enabled) tint else KnColors.Muted, modifier = Modifier.size(22.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = if (enabled) KnColors.Text else KnColors.Muted)
    }
}
