package com.kn.explorer.ui.browser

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
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.FolderOff
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.ViewList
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kn.explorer.R
import com.kn.explorer.data.FileItem
import com.kn.explorer.data.UserStore
import com.kn.explorer.data.SortBy
import com.kn.explorer.data.SortOrder
import com.kn.explorer.data.ViewMode
import com.kn.explorer.ui.theme.KnColors
import com.kn.explorer.util.FileOpener
import java.io.File

@Composable
fun BrowserScreen(vm: BrowserViewModel, onSearch: (File) -> Unit) {
    val context = LocalContext.current
    val bookmarks by remember { UserStore.bookmarks(context) }.collectAsStateWithLifecycle(emptyList())
    val state by vm.state.collectAsStateWithLifecycle()
    val prefs by vm.prefs.collectAsStateWithLifecycle()
    val dir by vm.dir.collectAsStateWithLifecycle()
    val atRoot = dir.absolutePath == vm.root.absolutePath
    val sort = prefs.sortFor(dir.absolutePath)

    val selected by vm.selected.collectAsStateWithLifecycle()
    val clipboard by vm.clipboard.collectAsStateWithLifecycle()
    val op by vm.op.collectAsStateWithLifecycle()
    val selecting = selected.isNotEmpty()

    var showSort by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }
    var showDelete by remember { mutableStateOf(false) }
    var showNewFolder by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<File?>(null) }
    var propsFor by remember { mutableStateOf<List<File>?>(null) }

    LaunchedEffect(Unit) {
        vm.events.collect { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() }
    }

    // Scroll position remembered per folder
    val listStates = remember { mutableMapOf<String, LazyListState>() }
    val gridStates = remember { mutableMapOf<String, LazyGridState>() }

    BackHandler(enabled = !atRoot) { vm.up() }
    // Registered last, so it wins: back first leaves selection mode
    BackHandler(enabled = selecting) { vm.clearSelection() }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.refresh() }

    val onItemClick: (FileItem) -> Unit = { item ->
        when {
            selecting -> vm.toggleSelect(item.path)
            item.isDirectory -> vm.open(item.file)
            else -> FileOpener.open(context, item.file)
        }
    }
    val onItemLongClick: (FileItem) -> Unit = { item -> vm.toggleSelect(item.path) }

    Column(Modifier.fillMaxSize()) {
      Column(Modifier.fillMaxWidth().background(KnColors.TopBar).statusBarsPadding()) {
        if (selecting) {
            SelectionTopBar(
                count = selected.size,
                single = selected.size == 1,
                onClose = { vm.clearSelection() },
                onSelectAll = { vm.selectAll() },
                onRename = { renameTarget = vm.selectedFiles().firstOrNull() },
                onInfo = { propsFor = vm.selectedFiles() },
            )
        } else Row(
            Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (!atRoot) {
                IconButton(onClick = { vm.up() }) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, null) }
            } else {
                Spacer(Modifier.size(12.dp))
            }
            Text(
                if (atRoot) stringResource(R.string.storage_root) else dir.name,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = { onSearch(dir) }) {
                Icon(Icons.Outlined.Search, stringResource(R.string.search), tint = KnColors.Text)
            }
            IconButton(onClick = { showSort = true }) {
                Icon(Icons.AutoMirrored.Outlined.Sort, stringResource(R.string.sort_by), tint = KnColors.Text)
            }
            Box {
                IconButton(onClick = { showMenu = true }) {
                    Icon(Icons.Outlined.MoreVert, stringResource(R.string.more), tint = KnColors.Text)
                }
                DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }, containerColor = KnColors.CardHigh) {
                    CheckMenuItem(stringResource(R.string.grid_view), prefs.viewMode == ViewMode.GRID) { vm.toggleViewMode() }
                    CheckMenuItem(stringResource(R.string.bookmark_folder), dir.absolutePath in bookmarks) {
                        UserStore.toggleBookmark(context, dir.absolutePath)
                    }
                    CheckMenuItem(stringResource(R.string.show_hidden), prefs.showHidden) { vm.setShowHidden(it) }
                    CheckMenuItem(stringResource(R.string.folders_first), prefs.foldersFirst) { vm.setFoldersFirst(it) }
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.refresh)) },
                        onClick = { showMenu = false; vm.refresh() },
                    )
                }
            }
        }

      }
        Spacer(Modifier.height(6.dp))
        Breadcrumbs(vm.breadcrumbs(dir), vm.root, onClick = { vm.open(it) })
        SortChips(sort) { vm.setSort(it) }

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
                            contentPadding = PaddingValues(start = 8.dp, end = 8.dp, bottom = 96.dp),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            items(ds.items, key = { it.path }) { item ->
                                FileRow(
                                    item, item.path in selected, { onItemClick(item) }, { onItemLongClick(item) }, Modifier.animateItem(),
                                    onMore = {
                                        // ⋮ selects just this item and shows the action bar
                                        vm.clearSelection()
                                        vm.toggleSelect(item.path)
                                    },
                                )
                            }
                        }
                        else -> LazyVerticalGrid(
                            columns = GridCells.Adaptive(104.dp),
                            state = gridStates.getOrPut(key) { LazyGridState() },
                            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 96.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            items(ds.items, key = { it.path }) { item ->
                                FileGridCell(item, item.path in selected, { onItemClick(item) }, { onItemLongClick(item) }, Modifier.animateItem())
                            }
                        }
                    }
                }
            }

            // Bottom overlay: actions, paste bar or new-folder button
            Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(12.dp)) {
                when {
                    selecting -> ActionBar(
                        onCopy = { vm.copySelection(cut = false) },
                        onMove = { vm.copySelection(cut = true) },
                        onZip = { Toast.makeText(context, context.getString(R.string.coming_soon, 6), Toast.LENGTH_SHORT).show() },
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
    propsFor?.let { files -> PropertiesSheet(files) { propsFor = null } }
    op?.let { ProgressDialog(stringResource(it.label), it.fraction) { vm.cancelOp() } }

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
