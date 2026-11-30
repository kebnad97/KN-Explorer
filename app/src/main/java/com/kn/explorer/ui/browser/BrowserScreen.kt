package com.kn.explorer.ui.browser

import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.foundation.layout.offset
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import com.kn.explorer.data.FileOps
import kotlinx.coroutines.launch
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.FolderOff
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.VerticalSplit
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kn.explorer.R
import com.kn.explorer.data.Archives
import com.kn.explorer.data.FileItem
import com.kn.explorer.ui.archive.LocalArchiveOpener
import com.kn.explorer.data.SortBy
import com.kn.explorer.data.SortOrder
import com.kn.explorer.data.UserStore
import com.kn.explorer.data.ViewMode
import com.kn.explorer.ui.theme.KnColors
import com.kn.explorer.util.FileOpener
import com.kn.explorer.web.LiveHub
import com.kn.explorer.web.WebAccess
import kotlinx.coroutines.flow.merge
import java.io.File

/**
 * The Files tab: tabs, optional split screen (two panes), and the actions for the active pane.
 * [owner] is the activity, so every tab keeps its own BrowserViewModel while the app is open.
 */
@Composable
fun FilesScreen(owner: ViewModelStoreOwner, tabsVm: TabsViewModel, onSearch: (File) -> Unit, onSettings: () -> Unit = {}, onHome: () -> Unit = {}, onMenu: () -> Unit = {}) {
    val context = LocalContext.current
    val tabs by tabsVm.tabs.collectAsStateWithLifecycle()
    val paneTabs by tabsVm.paneTabs.collectAsStateWithLifecycle()
    val activeTab by tabsVm.active.collectAsStateWithLifecycle()
    val split by tabsVm.split.collectAsStateWithLifecycle()
    val activePane by tabsVm.activePane.collectAsStateWithLifecycle()
    val orient by tabsVm.orient.collectAsStateWithLifecycle()

    val vmA = remember(paneTabs[0]) { TabsViewModel.browserVm(owner, TabsViewModel.tabKey(paneTabs[0])) }
    val vmB = remember(paneTabs[1]) { TabsViewModel.browserVm(owner, TabsViewModel.tabKey(paneTabs[1])) }
    val vm = if (split && activePane == 1) vmB else vmA
    val otherVm = if (split) (if (activePane == 1) vmA else vmB) else null

    val prefs by vm.prefs.collectAsStateWithLifecycle()
    val dir by vm.dir.collectAsStateWithLifecycle()
    val selected by vm.selected.collectAsStateWithLifecycle()
    val clipboard by vm.clipboard.collectAsStateWithLifecycle()
    val opA by vmA.op.collectAsStateWithLifecycle()
    val opB by vmB.op.collectAsStateWithLifecycle()
    val bookmarks by remember { UserStore.bookmarks(context) }.collectAsStateWithLifecycle(emptyList())
    val webStatus by WebAccess.status.collectAsStateWithLifecycle()
    val atRoot = dir.absolutePath == vm.root.absolutePath
    val selecting = selected.isNotEmpty()
    val sort = prefs.sortFor(dir.absolutePath)

    var showSort by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }
    var showDelete by remember { mutableStateOf(false) }
    var showNewFolder by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<File?>(null) }
    var propsFor by remember { mutableStateOf<List<File>?>(null) }
    var showCompress by remember { mutableStateOf(false) }
    var tagTargets by remember { mutableStateOf<List<File>?>(null) }
    var dropReq by remember { mutableStateOf<DropReq?>(null) }
    var drawerOpen by remember { mutableStateOf(false) }
    val tabsStyle by com.kn.explorer.data.HomePrefs.tabsStyle.collectAsStateWithLifecycle()
    val screenW = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp
    val rail = tabsStyle == 2 || (tabsStyle == 0 && screenW >= 600)
    var rootOrigin by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    var bulkTargets by remember { mutableStateOf<List<File>?>(null) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()

    val wide = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp >= 840
    LaunchedEffect(wide) {
        if (wide && !tabsVm.autoSplitDone && com.kn.explorer.data.HomePrefs.tabletSplit && !com.kn.explorer.data.HomePrefs.dualChosen) {
            tabsVm.autoSplitDone = true
            if (!split) {
                val id = tabsVm.autoSplit()
                if (id >= 0) TabsViewModel.browserVm(owner, TabsViewModel.tabKey(id)).open(vmA.dir.value)
            }
        }
    }
    LaunchedEffect(vmA, vmB) {
        (if (vmA === vmB) vmA.events else merge(vmA.events, vmB.events)).collect { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        vmA.refresh()
        if (split) vmB.refresh()
    }
    BackHandler(enabled = !atRoot) { vm.up() }
    // Registered last, so it wins: back first leaves selection mode
    BackHandler(enabled = selecting) { vm.clearSelection() }
    BackHandler(enabled = drawerOpen) { drawerOpen = false }

    val paneHeader: @Composable (BrowserViewModel, Int) -> Unit = { v, i ->
        PaneBar(
            tag = "${i + 1}",
            highlighted = activePane == i,
            vm = v,
            onTabs = { drawerOpen = true },
            onSearch = { onSearch(v.dir.value) },
        ) {
            PaneMenu(v, tabsVm, owner, if (v === vmA) vmB else vmA, orient, compact = true, onSort = { showSort = true }, onSettings = onSettings)
        }
    }

    Box(Modifier.fillMaxSize()) {
    Row(Modifier.fillMaxSize()) {
        if (rail) {
            TabRail(
                owner = owner, tabs = tabs, paneTabs = paneTabs, split = split, activeTab = activeTab,
                onSelect = { tabsVm.select(it) },
                onNew = { val here = dir; val id = tabsVm.newTab(); TabsViewModel.browserVm(owner, TabsViewModel.tabKey(id)).open(here) },
                onExpand = { drawerOpen = true },
            )
        }
    Column(Modifier.weight(1f).fillMaxHeight()) {
        // ---------- Top bar ----------
        Column(Modifier.fillMaxWidth().background(KnColors.TopBar).statusBarsPadding()) {
            if (selecting) {
                SelectionTopBar(
                    count = selected.size,
                    single = selected.size == 1,
                    onClose = { vm.clearSelection() },
                    onSelectAll = { vm.selectAll() },
                    onRename = { renameTarget = vm.selectedFiles().firstOrNull() },
                    onInfo = { propsFor = vm.selectedFiles() },
                    onPinToHome = vm.selectedFiles().singleOrNull()?.takeIf { it.isDirectory }?.let { dir ->
                        {
                            if (!com.kn.explorer.widget.Shortcuts.pinFolder(context, dir)) Toast.makeText(context, R.string.widget_pin_manual, Toast.LENGTH_LONG).show()
                            vm.clearSelection()
                        }
                    },
                    onTag = { tagTargets = vm.selectedFiles() },
                    onBulkRename = if (selected.size > 1) { { bulkTargets = vm.selectedFiles() } } else null,
                    onVault = {
                        val fs = vm.selectedFiles()
                        scope.launch {
                            val n = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { com.kn.explorer.data.Vault.add(fs) }
                            Toast.makeText(context, context.getString(R.string.vault_moved, n), Toast.LENGTH_SHORT).show()
                            vm.clearSelection(); vm.refresh()
                        }
                    },
                    onSendToPc = if (webStatus.running) {
                        {
                            LiveHub.sendToPc(vm.selectedFiles())
                            vm.clearSelection()
                            Toast.makeText(context, R.string.web_sent_to_pc, Toast.LENGTH_SHORT).show()
                        }
                    } else null,
                )
            } else if (split) {
                Row(
                    Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onMenu, modifier = Modifier.size(40.dp)) { Icon(Icons.Outlined.Menu, stringResource(R.string.sidebar_open)) }
                    IconButton(onClick = onHome, modifier = Modifier.size(40.dp)) {
                        Icon(Icons.Outlined.Home, stringResource(R.string.nav_home), tint = KnColors.Turquoise)
                    }
                    Spacer(Modifier.weight(1f))
                    SplitExitButton { tabsVm.toggleSplit() }
                }
            } else {
                Row(
                    Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onMenu, modifier = Modifier.size(40.dp)) { Icon(Icons.Outlined.Menu, stringResource(R.string.sidebar_open)) }
                    if (!atRoot) {
                        IconButton(onClick = { vm.up() }, modifier = Modifier.size(40.dp)) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, null) }
                    }
                    IconButton(onClick = onHome, modifier = Modifier.size(40.dp)) {
                        Icon(Icons.Outlined.Home, stringResource(R.string.nav_home), tint = KnColors.Turquoise)
                    }
                    // The path replaces the old title: one row instead of two
                    Box(Modifier.weight(1f)) { Breadcrumbs(vm.breadcrumbs(dir), vm.root, onClick = { vm.open(it) }) }
                    IconButton(onClick = { onSearch(dir) }, modifier = Modifier.size(40.dp)) {
                        Icon(Icons.Outlined.Search, stringResource(R.string.search))
                    }
                    if (!rail && tabsStyle == 1) TabsButton(tabs.size) { drawerOpen = true }
                    IconButton(modifier = Modifier.size(40.dp), onClick = {
                        val id = tabsVm.toggleSplit()
                        if (id >= 0) TabsViewModel.browserVm(owner, TabsViewModel.tabKey(id)).open(vmA.dir.value)
                    }) {
                        Icon(
                            Icons.Outlined.VerticalSplit,
                            stringResource(R.string.split_screen),
                            tint = if (split) KnColors.Turquoise else KnColors.Text,
                        )
                    }
                    PaneMenu(vm, tabsVm, owner, null, orient, compact = true, onSort = { showSort = true }, onSettings = onSettings)
                }
            }
        }

        // ---------- Panes ----------
        Box(Modifier.fillMaxSize().onGloballyPositioned { rootOrigin = it.positionInWindow() }) {
            if (split) {
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    val side = when (orient) { 1 -> true; 2 -> false; else -> maxWidth > maxHeight }
                    if (side) {
                        Row(Modifier.fillMaxSize()) {
                            Pane(vmA, compact = true, tag = "1", header = { paneHeader(vmA, 0) }, highlighted = activePane == 0, onActivate = { tabsVm.setActivePane(0) }, onDrop = { f, t, folder -> dropReq = DropReq(f, t, folder) }, modifier = Modifier.weight(1f).fillMaxHeight())
                            Pane(vmB, compact = true, tag = "2", header = { paneHeader(vmB, 1) }, highlighted = activePane == 1, onActivate = { tabsVm.setActivePane(1) }, onDrop = { f, t, folder -> dropReq = DropReq(f, t, folder) }, modifier = Modifier.weight(1f).fillMaxHeight())
                        }
                    } else {
                        Column(Modifier.fillMaxSize()) {
                            Pane(vmA, compact = true, tag = "1", header = { paneHeader(vmA, 0) }, highlighted = activePane == 0, onActivate = { tabsVm.setActivePane(0) }, onDrop = { f, t, folder -> dropReq = DropReq(f, t, folder) }, modifier = Modifier.weight(1f).fillMaxWidth())
                            Pane(vmB, compact = true, tag = "2", header = { paneHeader(vmB, 1) }, highlighted = activePane == 1, onActivate = { tabsVm.setActivePane(1) }, onDrop = { f, t, folder -> dropReq = DropReq(f, t, folder) }, modifier = Modifier.weight(1f).fillMaxWidth())
                        }
                    }
                }
            } else {
                Pane(vmA, compact = false, highlighted = false, onActivate = {}, modifier = Modifier.fillMaxSize())
            }

            // The chip that follows the finger while dragging files to the other panel
            if (PaneDrag.active.value) {
                val p = PaneDrag.pos.value - rootOrigin
                Text(
                    context.resources.getQuantityString(R.plurals.dual_drag_items, PaneDrag.count.intValue, PaneDrag.count.intValue),
                    style = MaterialTheme.typography.labelLarge,
                    color = KnColors.Background,
                    modifier = Modifier
                        .offset { androidx.compose.ui.unit.IntOffset(p.x.toInt() - 40, p.y.toInt() - 90) }
                        .clip(RoundedCornerShape(20.dp))
                        .background(KnColors.Turquoise)
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                )
            }

            // Undo bar after a delete, move or rename (sits above the action bar / new-folder button)
            UndoBar(Modifier.align(Alignment.BottomCenter).padding(start = 12.dp, end = 12.dp, bottom = 92.dp))

            // Bottom overlay: actions, paste bar or new-folder button
            Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(12.dp)) {
                when {
                    selecting -> ActionBar(
                        toOtherPane = otherVm != null,
                        onCopy = {
                            if (otherVm != null) vm.sendSelectionTo(otherVm.dir.value, move = false)
                            else vm.copySelection(cut = false)
                        },
                        onMove = {
                            if (otherVm != null) vm.sendSelectionTo(otherVm.dir.value, move = true)
                            else vm.copySelection(cut = true)
                        },
                        onZip = { showCompress = true },
                        onShare = { FileOpener.share(context, vm.selectedFiles()) },
                        onDelete = { showDelete = true },
                    )
                    clipboard != null -> PasteBar(
                        count = clipboard!!.paths.size,
                        cut = clipboard!!.cut,
                        onPaste = { vm.paste() },
                        onCancel = { vm.cancelClipboard() },
                    )
                    else -> FloatingActionButton(
                        onClick = { showNewFolder = true },
                        containerColor = KnColors.Turquoise,
                        contentColor = KnColors.Background,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.align(Alignment.BottomEnd),
                    ) { Icon(Icons.Outlined.CreateNewFolder, stringResource(R.string.new_folder)) }
                }
            }
        }
    }
    }
    if (drawerOpen) {
        TabsDrawer(
            owner = owner, tabs = tabs, paneTabs = paneTabs, split = split, activeTab = activeTab,
            onSelect = { tabsVm.select(it); drawerOpen = false },
            onClose = { tabsVm.close(it) },
            onNew = {
                val here = dir
                val id = tabsVm.newTab()
                TabsViewModel.browserVm(owner, TabsViewModel.tabKey(id)).open(here)
            },
            onToggleSplit = {
                val id = tabsVm.toggleSplit()
                if (id >= 0) TabsViewModel.browserVm(owner, TabsViewModel.tabKey(id)).open(vmA.dir.value)
            },
            onCloseOthers = { tabsVm.closeOthers(); drawerOpen = false },
            onFold = { com.kn.explorer.data.HomePrefs.setTabsStyle(2); drawerOpen = false },
            onSettings = { drawerOpen = false; onSettings() },
            onDismiss = { drawerOpen = false },
        )
    }
    }

    // ---------- Dialogs (for the active pane) ----------
    if (showDelete) {
        DeleteDialog(
            count = selected.size,
            onConfirm = { permanent -> vm.deleteSelection(permanent); showDelete = false },
            onDismiss = { showDelete = false },
        )
    }
    renameTarget?.let { target ->
        NameDialog(
            title = stringResource(R.string.action_rename),
            initial = target.name,
            isDirectory = target.isDirectory,
            onConfirm = { vm.rename(target, it); renameTarget = null },
            onDismiss = { renameTarget = null },
        )
    }
    if (showNewFolder) {
        NameDialog(
            title = stringResource(R.string.new_folder),
            initial = stringResource(R.string.new_folder_default),
            isDirectory = true,
            onConfirm = { vm.createFolder(it); showNewFolder = false },
            onDismiss = { showNewFolder = false },
        )
    }
    tagTargets?.let { com.kn.explorer.ui.tools.TagDialog(it) { tagTargets = null } }
    bulkTargets?.let { fs ->
        com.kn.explorer.ui.tools.BulkRenameDialog(fs, onConfirm = { plan ->
            bulkTargets = null
            scope.launch {
                plan.forEach { (f, n) -> FileOps.rename(f, n) }
                vm.clearSelection(); vm.refresh()
            }
        }, onDismiss = { bulkTargets = null })
    }
    propsFor?.let { files -> PropertiesSheet(files) { propsFor = null } }
    if (showCompress) {
        val first = vm.selectedFiles().firstOrNull()
        val defaultName = when {
            selected.size == 1 && first != null -> if (first.isDirectory) first.name else first.nameWithoutExtension
            else -> if (atRoot) "Archive" else dir.name
        }
        CreateArchiveDialog(
            defaultName = defaultName,
            onConfirm = { name, format, password -> vm.compressSelection(name, format, password); showCompress = false },
            onDismiss = { showCompress = false },
        )
    }
    dropReq?.let { req ->
        val src = if (req.from == 0) vmA else vmB
        val dst = if (req.to == 0) vmA else vmB
        val destDir = req.folder?.let { File(it) } ?: dst.dir.value
        val n = src.selected.collectAsStateWithLifecycle().value.size
        AlertDialog(
            onDismissRequest = { dropReq = null },
            containerColor = KnColors.Sheet,
            title = { Text(stringResource(R.string.dual_drop_title)) },
            text = { Text(stringResource(R.string.dual_drop_text, n, destDir.name.ifEmpty { "/" })) },
            confirmButton = {
                Row {
                    TextButton(onClick = { dropReq = null }) { Text(stringResource(R.string.cancel), color = KnColors.Muted) }
                    TextButton(onClick = { src.sendSelectionTo(destDir, move = true); dropReq = null }) { Text(stringResource(R.string.action_move), color = KnColors.Turquoise) }
                    TextButton(onClick = { src.sendSelectionTo(destDir, move = false); dropReq = null }) { Text(stringResource(R.string.action_copy), color = KnColors.Turquoise) }
                }
            },
        )
    }
    (opA ?: opB)?.let { op ->
        ProgressDialog(stringResource(op.label), op.fraction) { if (opA != null) vmA.cancelOp() else vmB.cancelOp() }
    }
    if (showSort) {
        SortSheet(
            order = sort,
            foldersFirst = prefs.foldersFirst,
            onOrder = { vm.setSort(it) },
            onFoldersFirst = { vm.setFoldersFirst(it) },
            onApplyToAll = { vm.applySortToAll(sort); showSort = false },
            onDismiss = { showSort = false },
        )
    }
}

/** A pending drag-and-drop: files from panel [from] to panel [to], or into [folder] inside it. */
private data class DropReq(val from: Int, val to: Int, val folder: String?)

/** One folder view. In split screen it is [compact] and shows a turquoise frame when [highlighted]. */
@Composable
private fun Pane(
    vm: BrowserViewModel,
    compact: Boolean,
    highlighted: Boolean,
    onActivate: () -> Unit,
    modifier: Modifier,
    tag: String? = null,
    header: (@Composable () -> Unit)? = null,
    onDrop: (Int, Int, String?) -> Unit = { _, _, _ -> },
) {
    val context = LocalContext.current
    val paneIdx = tag?.toIntOrNull()?.minus(1) ?: -1
    val hover = PaneDrag.hover
    val openArchive = LocalArchiveOpener.current
    val state by vm.state.collectAsStateWithLifecycle()
    val prefs by vm.prefs.collectAsStateWithLifecycle()
    val dir by vm.dir.collectAsStateWithLifecycle()
    val selected by vm.selected.collectAsStateWithLifecycle()
    val sort = prefs.sortFor(dir.absolutePath)
    val selecting = selected.isNotEmpty()

    // Scroll position remembered per folder
    val listStates = remember(vm) { mutableMapOf<String, LazyListState>() }
    val gridStates = remember(vm) { mutableMapOf<String, LazyGridState>() }

    val onItemClick: (FileItem) -> Unit = { item ->
        when {
            selecting -> vm.toggleSelect(item.path)
            item.isDirectory -> vm.open(item.file)
            Archives.isArchive(item.file) -> openArchive(item.file)
            else -> FileOpener.open(context, item.file)
        }
    }

    val activate by rememberUpdatedState(onActivate)
    val frame = if (compact) {
        Modifier
            .padding(4.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (hover == paneIdx && paneIdx >= 0) KnColors.TurquoiseDim else androidx.compose.ui.graphics.Color.Transparent)
            .border(
                if (highlighted || hover == paneIdx) 1.5.dp else 1.dp,
                if (highlighted || hover == paneIdx) KnColors.TurquoiseBorder else KnColors.Border,
                RoundedCornerShape(14.dp),
            )
    } else Modifier

    // One drag source per item: long-press and move to the other panel (only in split screen)
    val dragFor: (FileItem) -> DragHooks? = { item ->
        if (paneIdx < 0) null else DragHooks(
            onStart = { at ->
                if (item.path !in vm.selected.value) vm.toggleSelect(item.path)
                PaneDrag.begin(paneIdx, vm.selected.value, at)
            },
            onMove = { d -> PaneDrag.pos.value = PaneDrag.pos.value + d },
            onEnd = {
                val t = PaneDrag.target.value
                PaneDrag.end()
                if (t != null) onDrop(paneIdx, t.pane, t.folder)
            },
        )
    }

    Column(
        modifier
            .onGloballyPositioned { if (paneIdx >= 0) PaneDrag.bounds[paneIdx] = it.boundsInWindow() }
            .then(frame)
            // Any touch inside makes this the active pane (the touch still reaches the list)
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        awaitPointerEvent(PointerEventPass.Initial)
                        activate()
                    }
                }
            }
    ) {
        if (compact) Spacer(Modifier.height(2.dp)) else Spacer(Modifier.height(6.dp))
        header?.invoke()
        Row(verticalAlignment = Alignment.CenterVertically) {
            // Split screen: the path sits here. Single panel: the path is in the top bar, so the sort chips take its place
            Box(Modifier.weight(1f)) {
                if (compact) Breadcrumbs(vm.breadcrumbs(dir), vm.root, onClick = { vm.open(it) })
                else SortChips(sort) { vm.setSort(it) }
            }
            TagFilterButton(vm)
        }

        Box(Modifier.fillMaxSize()) {
            val current = state
            if (current == null) {
                CircularProgressIndicator(color = KnColors.Turquoise, modifier = Modifier.align(Alignment.Center))
            } else {
                AnimatedContent(
                    targetState = current,
                    contentKey = { it.dir.absolutePath },
                    transitionSpec = {
                        if (targetState.dir == initialState.dir) {
                            EnterTransition.None togetherWith ExitTransition.None
                        } else {
                            val forward = targetState.depth >= initialState.depth
                            val dirSign = if (forward) 1 else -1
                            (slideInHorizontally(tween(260)) { w -> dirSign * w / 4 } + fadeIn(tween(260))) togetherWith
                                (slideOutHorizontally(tween(220)) { w -> -dirSign * w / 4 } + fadeOut(tween(160)))
                        }
                    },
                    label = "folder",
                ) { ds ->
                    val key = ds.dir.absolutePath
                    when {
                        ds.items.isEmpty() -> EmptyFolder()
                        prefs.viewMode == ViewMode.LIST -> LazyColumn(
                            state = listStates.getOrPut(key) { LazyListState() },
                            contentPadding = PaddingValues(start = 6.dp, end = 6.dp, bottom = 96.dp),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            items(ds.items, key = { it.path }) { item ->
                                FileRow(
                                    item, item.path in selected, { onItemClick(item) }, { vm.toggleSelect(item.path) }, Modifier.animateItem(),
                                    drag = dragFor(item), dropPane = paneIdx,
                                    onMore = {
                                        // ⋮ selects just this item and shows the action bar
                                        vm.clearSelection()
                                        vm.toggleSelect(item.path)
                                    },
                                )
                            }
                        }
                        else -> LazyVerticalGrid(
                            columns = GridCells.Adaptive(if (compact) 92.dp else 104.dp),
                            state = gridStates.getOrPut(key) { LazyGridState() },
                            contentPadding = PaddingValues(start = 10.dp, end = 10.dp, top = 4.dp, bottom = 96.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            items(ds.items, key = { it.path }) { item ->
                                FileGridCell(item, item.path in selected, { onItemClick(item) }, { vm.toggleSelect(item.path) }, Modifier.animateItem(), drag = dragFor(item), dropPane = paneIdx)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Top bar of one panel in split screen: panel badge, tabs, title, search and its own menu. */
@Composable
private fun PaneBar(
    tag: String,
    highlighted: Boolean,
    vm: BrowserViewModel,
    onTabs: () -> Unit,
    onSearch: () -> Unit,
    menu: @Composable () -> Unit,
) {
    val dir by vm.dir.collectAsStateWithLifecycle()
    val atRoot = dir.absolutePath == vm.root.absolutePath
    Row(Modifier.fillMaxWidth().height(44.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            tag, style = MaterialTheme.typography.labelMedium,
            color = if (highlighted) KnColors.Background else KnColors.Muted,
            modifier = Modifier.padding(start = 4.dp).clip(RoundedCornerShape(8.dp))
                .background(if (highlighted) KnColors.Turquoise else KnColors.CardHigh).padding(horizontal = 8.dp, vertical = 2.dp),
        )
        IconButton(onClick = onTabs, modifier = Modifier.size(36.dp)) { Icon(Icons.Outlined.Menu, stringResource(R.string.tabs_expand)) }
        Text(
            if (atRoot) stringResource(R.string.storage_root) else dir.name,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = onSearch, modifier = Modifier.size(36.dp)) { Icon(Icons.Outlined.Search, stringResource(R.string.search)) }
        menu()
    }
}

/** The ⋮ menu of one panel (or of the single panel when not split). */
@Composable
private fun PaneMenu(
    vm: BrowserViewModel,
    tabsVm: TabsViewModel,
    owner: ViewModelStoreOwner,
    other: BrowserViewModel?,
    orient: Int,
    compact: Boolean,
    onSort: () -> Unit,
    onSettings: () -> Unit,
) {
    val context = LocalContext.current
    val prefs by vm.prefs.collectAsStateWithLifecycle()
    val dir by vm.dir.collectAsStateWithLifecycle()
    val bookmarks by remember { UserStore.bookmarks(context) }.collectAsStateWithLifecycle(emptyList())
    var show by remember { mutableStateOf(false) }
    val split = other != null
    Box {
        IconButton(onClick = { show = true }, modifier = if (compact) Modifier.size(36.dp) else Modifier) {
            Icon(Icons.Outlined.MoreVert, stringResource(R.string.more))
        }
        DropdownMenu(expanded = show, onDismissRequest = { show = false }, containerColor = KnColors.SheetHigh) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.new_tab)) },
                leadingIcon = { Icon(Icons.Outlined.Add, null) },
                onClick = {
                    show = false
                    val here = dir
                    val id = tabsVm.newTab()
                    TabsViewModel.browserVm(owner, TabsViewModel.tabKey(id)).open(here)
                },
            )
            if (other != null) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.dual_swap)) },
                    onClick = { show = false; val a = vm.dir.value; val b = other.dir.value; vm.open(b); other.open(a) },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.dual_same)) },
                    onClick = { show = false; other.open(vm.dir.value) },
                )
                DropdownMenuItem(
                    text = {
                        Text(stringResource(R.string.split_layout, stringResource(when (orient) { 1 -> R.string.dual_side; 2 -> R.string.dual_stack; else -> R.string.dual_auto })))
                    },
                    onClick = { tabsVm.cycleOrient() },
                )
            }
            DropdownMenuItem(
                text = { Text(stringResource(R.string.sort_by)) },
                onClick = { show = false; onSort() },
            )
            CheckMenuItem(stringResource(R.string.grid_view), prefs.viewMode == ViewMode.GRID) { vm.toggleViewMode() }
            CheckMenuItem(stringResource(R.string.bookmark_folder), dir.absolutePath in bookmarks) {
                UserStore.toggleBookmark(context, dir.absolutePath)
            }
            CheckMenuItem(stringResource(R.string.show_hidden), prefs.showHidden) { vm.setShowHidden(it) }
            CheckMenuItem(stringResource(R.string.folders_first), prefs.foldersFirst) { vm.setFoldersFirst(it) }
            DropdownMenuItem(
                text = { Text(stringResource(R.string.refresh)) },
                onClick = { show = false; vm.refresh() },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.nav_settings)) },
                leadingIcon = { Icon(Icons.Outlined.Settings, null) },
                onClick = { show = false; onSettings() },
            )
            if (split) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.split_close)) },
                    leadingIcon = { Icon(Icons.Outlined.VerticalSplit, null) },
                    onClick = { show = false; tabsVm.toggleSplit() },
                )
            }
        }
    }
}

@Composable
private fun CheckMenuItem(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    DropdownMenuItem(
        text = { Text(label) },
        trailingIcon = {
            Checkbox(
                checked = checked,
                onCheckedChange = null,
                colors = CheckboxDefaults.colors(checkedColor = KnColors.Turquoise, checkmarkColor = KnColors.Background),
            )
        },
        onClick = { onChange(!checked) },
    )
}

@Composable
private fun Breadcrumbs(path: List<File>, root: File, onClick: (File) -> Unit) {
    val listState = rememberLazyListState()
    LaunchedEffect(path.size, path.lastOrNull()) {
        if (path.isNotEmpty()) listState.animateScrollToItem(path.lastIndex)
    }
    val rootLabel = stringResource(R.string.storage_root)
    LazyRow(
        state = listState,
        contentPadding = PaddingValues(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().height(32.dp),
    ) {
        itemsIndexed(path, key = { _, f -> f.absolutePath }) { index, f ->
            val last = index == path.lastIndex
            if (index > 0) {
                Icon(Icons.Outlined.ChevronRight, null, tint = KnColors.Muted, modifier = Modifier.size(16.dp))
            }
            Text(
                if (f.absolutePath == root.absolutePath) rootLabel else f.name,
                style = MaterialTheme.typography.bodySmall,
                color = if (last) KnColors.Turquoise else KnColors.Muted,
                modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable(enabled = !last) { onClick(f) }
                    .padding(horizontal = 4.dp, vertical = 4.dp),
            )
        }
    }
}

@Composable
fun SortChips(order: SortOrder, onOrder: (SortOrder) -> Unit) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        items(SortBy.entries) { by ->
            val selected = order.by == by
            val label = stringResource(by.labelRes()) + if (selected) (if (order.ascending) " ↑" else " ↓") else ""
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) KnColors.Turquoise else KnColors.Text,
                modifier = Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .background(if (selected) KnColors.TurquoiseDim else KnColors.Background)
                    .border(1.dp, if (selected) KnColors.TurquoiseBorder else KnColors.Border, RoundedCornerShape(16.dp))
                    .clickable {
                        onOrder(if (selected) order.copy(ascending = !order.ascending) else SortOrder.defaultFor(by))
                    }
                    .padding(horizontal = 14.dp, vertical = 7.dp),
            )
        }
    }
}

@Composable
private fun EmptyFolder() {
    Column(
        Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(72.dp).background(KnColors.Card, RoundedCornerShape(22.dp)),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Outlined.FolderOff, null, tint = KnColors.Muted, modifier = Modifier.size(34.dp)) }
        Spacer(Modifier.height(12.dp))
        Text(stringResource(R.string.empty_folder), style = MaterialTheme.typography.bodyMedium, color = KnColors.Muted)
    }
}
