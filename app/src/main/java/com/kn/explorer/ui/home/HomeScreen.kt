package com.kn.explorer.ui.home

import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.CompareArrows
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PieChart
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.runtime.key
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.OfflinePin
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material3.TextButton
import com.kn.explorer.data.HomePrefs
import android.os.Environment
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Android
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kn.explorer.R
import com.kn.explorer.data.Category
import com.kn.explorer.data.FileItem
import com.kn.explorer.data.RecycleBin
import com.kn.explorer.data.StorageStats
import com.kn.explorer.data.StorageStatsLoader
import com.kn.explorer.data.smb.SmbStore
import androidx.compose.material.icons.outlined.FolderShared
import androidx.compose.material.icons.outlined.Lan
import com.kn.explorer.data.UserStore
import com.kn.explorer.ui.browser.FileRow
import com.kn.explorer.ui.browser.PropertiesSheet
import com.kn.explorer.ui.lists.ItemActionsSheet
import com.kn.explorer.ui.theme.KnColors
import com.kn.explorer.ui.theme.knCard
import com.kn.explorer.ui.theme.tint
import com.kn.explorer.ui.web.rememberWebAccessStarter
import com.kn.explorer.util.FileOpener
import com.kn.explorer.web.WebAccess
import com.kn.explorer.util.StorageInfo
import com.kn.explorer.util.formatSize
import kotlinx.coroutines.launch
import java.io.File

private enum class Tile(@StringRes val label: Int, val icon: ImageVector, val color: Color) {
    IMAGES(R.string.cat_images, Icons.Outlined.Image, KnColors.Blue),
    VIDEOS(R.string.cat_videos, Icons.Outlined.Movie, KnColors.Purple),
    AUDIO(R.string.cat_audio, Icons.Outlined.MusicNote, KnColors.Indigo),
    DOCS(R.string.cat_docs, Icons.Outlined.Description, KnColors.Green),
    DOWNLOADS(R.string.cat_downloads, Icons.Outlined.Download, KnColors.Turquoise),
    ARCHIVES(R.string.cat_archives, Icons.Outlined.FolderZip, KnColors.Amber),
    APPS(R.string.cat_apps, Icons.Outlined.Android, KnColors.Lime),
    BIN(R.string.cat_bin, Icons.Outlined.Delete, KnColors.Red);

    fun size(s: StorageStats): Long = when (this) {
        IMAGES -> s.images
        VIDEOS -> s.videos
        AUDIO -> s.audio
        DOCS -> s.docs
        DOWNLOADS -> s.downloads
        ARCHIVES -> s.archives
        APPS -> s.apps
        BIN -> s.bin
    }
}

@Composable
fun HomeScreen(
    onOpenFolder: (File) -> Unit,
    onOpenBin: () -> Unit,
    onOpenCategory: (Category) -> Unit,
    onSearch: () -> Unit,
    onOpenApps: () -> Unit,
    onOpenWebAccess: () -> Unit,
    onOpenNetwork: () -> Unit,
    onOpenSmb: (serverId: String, share: String, path: String) -> Unit,
    onOpenTransfers: (tab: Int) -> Unit = {},
    onOpenRoute: (String) -> Unit = {},
    onMenu: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val bookmarks by remember { UserStore.bookmarks(context) }.collectAsStateWithLifecycle(emptyList())
    val recents by remember { UserStore.recents(context) }.collectAsStateWithLifecycle(emptyList())

    var refreshKey by remember { mutableIntStateOf(0) }
    var stats by remember { mutableStateOf<StorageStats?>(null) }
    LifecycleEventEffect(Lifecycle.Event.ON_START) { refreshKey++ }
    LaunchedEffect(refreshKey) { stats = StorageStatsLoader.load(context) }

    var showAllRecents by remember { mutableStateOf(false) }
    val existingRecents = remember(recents, refreshKey) { recents.map { File(it) }.filter { it.isFile } }
    var actionsFor by remember { mutableStateOf<FileItem?>(null) }
    var propsFor by remember { mutableStateOf<File?>(null) }
    var menu by remember { mutableStateOf(false) }
    var customize by remember { mutableStateOf(false) }
    val order by HomePrefs.order.collectAsStateWithLifecycle()
    val hidden by HomePrefs.hidden.collectAsStateWithLifecycle()
    val hiddenTiles by HomePrefs.hiddenTiles.collectAsStateWithLifecycle()

    val comingSoon: (Int) -> Unit = { phase ->
        Toast.makeText(context, context.getString(R.string.coming_soon, phase), Toast.LENGTH_SHORT).show()
    }

    Column(Modifier.fillMaxSize()) {
        // Header band
        Row(
            Modifier.fillMaxWidth().background(KnColors.TopBar).statusBarsPadding()
                .padding(start = 4.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onMenu) { Icon(Icons.Outlined.Menu, stringResource(R.string.sidebar_open)) }
            Text(
                buildAnnotatedString {
                    append("KN ")
                    withStyle(SpanStyle(color = KnColors.Turquoise)) { append("Explorer") }
                },
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = onSearch) { Icon(Icons.Outlined.Search, stringResource(R.string.search)) }
            IconButton(onClick = { customize = true }) { Icon(Icons.Outlined.Tune, stringResource(R.string.home_customize)) }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, stringResource(R.string.more)) }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, containerColor = KnColors.SheetHigh) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.refresh)) },
                        onClick = { menu = false; refreshKey++ },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.nav_settings)) },
                        leadingIcon = { Icon(Icons.Outlined.Settings, null) },
                        onClick = { menu = false; onOpenSettings() },
                    )
                }
            }
        }

        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        ) {
            Spacer(Modifier.height(16.dp))
            order.filter { it !in hidden }.forEach { sec ->
                key(sec) {
                    when (sec) {
                        "storage" -> {
                    StorageCard(stats, onManage = { onOpenFolder(Environment.getExternalStorageDirectory()) })

                        }
                        "categories" -> {
                    SectionTitle(stringResource(R.string.categories))
                    Tile.entries.filter { it.name !in hiddenTiles }.chunked(4).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(bottom = 10.dp)) {
                            row.forEach { tile ->
                                CategoryTile(tile, stats?.let { tile.size(it) }, Modifier.weight(1f)) {
                                    when (tile) {
                                        Tile.IMAGES -> onOpenCategory(Category.IMAGES)
                                        Tile.VIDEOS -> onOpenCategory(Category.VIDEOS)
                                        Tile.AUDIO -> onOpenCategory(Category.AUDIO)
                                        Tile.DOCS -> onOpenCategory(Category.DOCS)
                                        Tile.ARCHIVES -> onOpenCategory(Category.ARCHIVES)
                                        Tile.DOWNLOADS -> onOpenFolder(
                                            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                                        )
                                        Tile.BIN -> onOpenBin()
                                        Tile.APPS -> onOpenApps()
                                    }
                                }
                            }
                            repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                        }
                        "web" -> {
                    val web by WebAccess.status.collectAsStateWithLifecycle()
                    val startWeb = rememberWebAccessStarter()
                    WebAccessCard(
                        running = web.running,
                        url = web.localUrl ?: web.url,
                        pin = web.pin,
                        onOpen = onOpenWebAccess,
                        onToggle = { on -> if (on) startWeb() else WebAccess.stop(context) },
                    )

                        }
                        "network" -> {
                    NetworkCard(onOpen = onOpenNetwork, onOpenSmb = onOpenSmb)

                        }
                        "tools" -> ToolsCard(onOpenNetwork, onOpenTransfers)
                        "utils" -> UtilsCard(onOpenRoute)
                        "bookmarks" -> {
                    if (bookmarks.isNotEmpty()) {
                        SectionTitle(stringResource(R.string.bookmarks))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(bookmarks, key = { it }) { path ->
                                BookmarkChip(
                                    name = File(path).name.ifEmpty { path },
                                    onClick = { onOpenFolder(File(path)) },
                                    onLongClick = {
                                        UserStore.toggleBookmark(context, path)
                                        Toast.makeText(context, R.string.bookmark_removed, Toast.LENGTH_SHORT).show()
                                    },
                                )
                            }
                        }
                    }

                        }
                        "recents" -> {
                    Row(Modifier.padding(top = 22.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.recent_files), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        if (existingRecents.size > 3) {
                            Row(
                                Modifier.clip(RoundedCornerShape(8.dp)).clickable { showAllRecents = !showAllRecents }.padding(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    stringResource(if (showAllRecents) R.string.show_less else R.string.view_all),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = KnColors.Turquoise,
                                )
                                Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, tint = KnColors.Turquoise, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                    if (existingRecents.isEmpty()) {
                        Text(
                            stringResource(R.string.recent_empty),
                            style = MaterialTheme.typography.bodySmall,
                            color = KnColors.Muted,
                            modifier = Modifier.padding(vertical = 12.dp),
                        )
                    } else {
                        existingRecents.take(if (showAllRecents) 20 else 3).forEach { f ->
                            val item = remember(f) { FileItem(f.absolutePath, f.name, false, f.length(), f.lastModified(), 0, false) }
                            FileRow(
                                item, false,
                                onClick = { FileOpener.open(context, f) },
                                onLongClick = { actionsFor = item },
                                onMore = { actionsFor = item },
                            )
                        }
                    }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    actionsFor?.let { item ->
        ItemActionsSheet(
            item = item,
            onShowInFolder = { actionsFor = null; item.file.parentFile?.let(onOpenFolder) },
            onShare = { actionsFor = null; FileOpener.share(context, listOf(item.file)) },
            onInfo = { actionsFor = null; propsFor = item.file },
            onDelete = {
                actionsFor = null
                scope.launch { RecycleBin.moveToBin(listOf(item.file)) {}; refreshKey++ }
            },
            onDismiss = { actionsFor = null },
        )
    }
    propsFor?.let { f -> PropertiesSheet(listOf(f)) { propsFor = null } }
    if (customize) HomeCustomizeDialog { customize = false }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 22.dp, bottom = 12.dp))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StorageCard(stats: StorageStats?, onManage: () -> Unit) {
    val context = LocalContext.current
    val basic = remember { StorageInfo.internal() }
    val total = (stats?.total ?: basic.totalBytes).coerceAtLeast(1L)
    val free = stats?.free ?: basic.freeBytes

    Column(Modifier.fillMaxWidth().knCard().clickable(onClick = onManage).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.storage_internal), style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(R.string.storage_used, context.formatSize(total - free), context.formatSize(total)),
                    style = MaterialTheme.typography.bodySmall,
                    color = KnColors.Muted,
                )
            }
            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, tint = KnColors.Muted)
        }
        Spacer(Modifier.height(14.dp))

        // Segmented bar: apps · media · docs · other · free
        val segments = listOf(
            KnColors.SegApps to (stats?.apps ?: 0L),
            KnColors.SegMedia to (stats?.media ?: 0L),
            KnColors.SegDocs to (stats?.docs ?: 0L),
            KnColors.SegOther to (stats?.other ?: 0L),
        )
        Row(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(KnColors.Track)) {
            segments.forEach { (color, bytes) ->
                val target = bytes.toFloat() / total
                val f by animateFloatAsState(target, tween(900, easing = FastOutSlowInEasing), label = "seg")
                if (f > 0.002f) {
                    Box(Modifier.weight(f).height(8.dp).background(color))
                    Spacer(Modifier.width(2.dp))
                }
            }
            val usedShown = segments.sumOf { it.second }.toFloat() / total
            Spacer(Modifier.weight((1f - usedShown).coerceAtLeast(0.001f)))
        }
        Spacer(Modifier.height(10.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Legend(KnColors.SegApps, stringResource(R.string.legend_apps))
            Legend(KnColors.SegMedia, stringResource(R.string.legend_media))
            Legend(KnColors.SegDocs, stringResource(R.string.cat_docs))
            Legend(KnColors.SegOther, stringResource(R.string.legend_other))
            Legend(KnColors.Track, stringResource(R.string.legend_free))
        }
        Spacer(Modifier.height(10.dp))
        Text(
            stringResource(R.string.storage_available, context.formatSize(free)),
            style = MaterialTheme.typography.bodySmall,
            color = KnColors.Muted,
        )
    }
}

@Composable
private fun Legend(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(5.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = KnColors.Muted)
    }
}

@Composable
private fun CategoryTile(tile: Tile, size: Long?, modifier: Modifier, onClick: () -> Unit) {
    val context = LocalContext.current
    Column(
        modifier
            .knCard(radius = 14.dp)
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(38.dp).clip(RoundedCornerShape(10.dp)).background(tile.color.tint()),
            contentAlignment = Alignment.Center,
        ) { Icon(tile.icon, null, tint = tile.color, modifier = Modifier.size(22.dp)) }
        Spacer(Modifier.height(6.dp))
        Text(stringResource(tile.label), style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            size?.let { context.formatSize(it) } ?: "…",
            style = MaterialTheme.typography.labelSmall,
            color = KnColors.Muted,
            maxLines = 1,
        )
    }
}

@Composable
private fun WebAccessCard(running: Boolean, url: String?, pin: String, onOpen: () -> Unit, onToggle: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(KnColors.TurquoiseDim)
            .border(1.dp, KnColors.TurquoiseBorder, RoundedCornerShape(16.dp))
            .clickable(onClick = onOpen)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(42.dp).clip(RoundedCornerShape(12.dp)).background(KnColors.Turquoise.tint()),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Outlined.Wifi, null, tint = KnColors.Turquoise) }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.web_access), style = MaterialTheme.typography.titleMedium)
            if (running && url != null) {
                Text(url, style = MaterialTheme.typography.bodySmall, color = KnColors.Turquoise)
                Text(stringResource(R.string.web_pin_line, pin), style = MaterialTheme.typography.bodySmall, color = KnColors.Muted)
            } else {
                Text(stringResource(R.string.web_access_sub), style = MaterialTheme.typography.bodySmall, color = KnColors.Muted)
            }
        }
        Switch(
            checked = running,
            onCheckedChange = onToggle,
            colors = SwitchDefaults.colors(
                checkedTrackColor = KnColors.Turquoise,
                checkedThumbColor = KnColors.Background,
                uncheckedTrackColor = KnColors.Track,
                uncheckedThumbColor = KnColors.Muted,
                uncheckedBorderColor = KnColors.Border,
            ),
        )
    }
}

/** Windows / NAS shares: opens the Network screen; pinned network folders open directly. */
@Composable
private fun NetworkCard(onOpen: () -> Unit, onOpenSmb: (String, String, String) -> Unit) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { SmbStore.load(context) }
    val servers by SmbStore.servers.collectAsStateWithLifecycle()
    val pins by SmbStore.bookmarks.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxWidth().knCard().clickable(onClick = onOpen).padding(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(42.dp).clip(RoundedCornerShape(12.dp)).background(KnColors.Blue.tint()),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Outlined.Lan, null, tint = KnColors.Blue) }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.smb_title), style = MaterialTheme.typography.titleMedium)
                Text(
                    if (servers.isEmpty()) stringResource(R.string.smb_home_empty)
                    else context.resources.getQuantityString(R.plurals.smb_servers_count, servers.size, servers.size),
                    style = MaterialTheme.typography.bodySmall, color = KnColors.Muted,
                )
            }
            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, tint = KnColors.Muted)
        }
        if (pins.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(pins, key = { it.serverId + it.share + it.path }) { b ->
                    Row(
                        Modifier.clip(RoundedCornerShape(12.dp)).background(KnColors.CardHigh)
                            .clickable { onOpenSmb(b.serverId, b.share, b.path) }.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Outlined.FolderShared, null, tint = KnColors.Blue, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(b.label, style = MaterialTheme.typography.bodySmall, maxLines = 1)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BookmarkChip(name: String, onClick: () -> Unit, onLongClick: () -> Unit) {
    Row(
        Modifier
            .knCard(radius = 14.dp)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.Bookmark, null, tint = KnColors.Turquoise, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(name, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Quick doors to cloud drives, the copy queue, folder sync and offline files. */
@Composable
private fun ToolsCard(onNetwork: () -> Unit, onTransfers: (Int) -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        SectionTitle(stringResource(R.string.home_tools))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ToolTile(Icons.Outlined.Cloud, stringResource(R.string.tool_cloud), KnColors.Blue, Modifier.weight(1f), onNetwork)
            ToolTile(Icons.Outlined.SwapVert, stringResource(R.string.tab_queue), KnColors.Turquoise, Modifier.weight(1f)) { onTransfers(0) }
            ToolTile(Icons.Outlined.Sync, stringResource(R.string.tab_sync), KnColors.Green, Modifier.weight(1f)) { onTransfers(1) }
            ToolTile(Icons.Outlined.OfflinePin, stringResource(R.string.tab_offline), KnColors.Amber, Modifier.weight(1f)) { onTransfers(2) }
        }
    }
}

@Composable
private fun ToolTile(icon: ImageVector, label: String, color: Color, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier.knCard(radius = 14.dp).clickable(onClick = onClick).padding(vertical = 12.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(38.dp).clip(RoundedCornerShape(10.dp)).background(color.tint()), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = color, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.height(6.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

private fun sectionLabel(id: String): Int = when (id) {
    "storage" -> R.string.home_sec_storage
    "categories" -> R.string.categories
    "web" -> R.string.web_access
    "network" -> R.string.home_sec_network
    "tools" -> R.string.home_tools
    "utils" -> R.string.home_utils
    "bookmarks" -> R.string.bookmarks
    else -> R.string.recent_files
}

/** Choose which Home sections and category tiles show, and their order. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HomeCustomizeDialog(onDismiss: () -> Unit) {
    val order by HomePrefs.order.collectAsStateWithLifecycle()
    val hidden by HomePrefs.hidden.collectAsStateWithLifecycle()
    val hiddenTiles by HomePrefs.hiddenTiles.collectAsStateWithLifecycle()
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss, containerColor = KnColors.Sheet,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.home_customize), modifier = Modifier.weight(1f))
                com.kn.explorer.ui.common.HelpButton(com.kn.explorer.ui.common.Help.HOME, dp = 36)
            }
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                order.forEachIndexed { i, id ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Switch(
                            checked = id !in hidden, onCheckedChange = { HomePrefs.setVisible(id, it) },
                            colors = SwitchDefaults.colors(checkedTrackColor = KnColors.Turquoise, checkedThumbColor = KnColors.Background),
                        )
                        Text(stringResource(sectionLabel(id)), modifier = Modifier.weight(1f).padding(start = 12.dp))
                        IconButton(onClick = { HomePrefs.move(id, -1) }, enabled = i > 0) { Icon(Icons.Outlined.KeyboardArrowUp, null) }
                        IconButton(onClick = { HomePrefs.move(id, 1) }, enabled = i < order.lastIndex) { Icon(Icons.Outlined.KeyboardArrowDown, null) }
                    }
                }
                Text(stringResource(R.string.home_tiles), style = MaterialTheme.typography.labelMedium, color = KnColors.Muted, modifier = Modifier.padding(top = 12.dp, bottom = 6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Tile.entries.forEach { t ->
                        val on = t.name !in hiddenTiles
                        Text(
                            stringResource(t.label), style = MaterialTheme.typography.labelMedium,
                            color = if (on) KnColors.Background else KnColors.Text,
                            modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(if (on) KnColors.Turquoise else KnColors.CardHigh)
                                .clickable { HomePrefs.setTileVisible(t.name, !on) }.padding(horizontal = 12.dp, vertical = 7.dp),
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.help_close), color = KnColors.Turquoise) } },
        dismissButton = { TextButton(onClick = { HomePrefs.reset() }) { Text(stringResource(R.string.home_reset), color = KnColors.Muted) } },
    )
}

/** Cleaner, storage analyzer, vault, folder compare and tags. */
@Composable
private fun UtilsCard(go: (String) -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        SectionTitle(stringResource(R.string.home_utils))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ToolTile(Icons.Outlined.CleaningServices, stringResource(R.string.cleaner_title), KnColors.Amber, Modifier.weight(1f)) { go("cleaner") }
            ToolTile(Icons.Outlined.PieChart, stringResource(R.string.analyzer_short), KnColors.Blue, Modifier.weight(1f)) { go("analyzer") }
            ToolTile(Icons.Outlined.Lock, stringResource(R.string.vault_title), KnColors.Purple, Modifier.weight(1f)) { go("vault") }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ToolTile(Icons.Outlined.CompareArrows, stringResource(R.string.compare_title), KnColors.Green, Modifier.weight(1f)) { go("compare") }
            ToolTile(Icons.Outlined.Bookmark, stringResource(R.string.tags_title), KnColors.Red, Modifier.weight(1f)) { go("tags") }
            ToolTile(Icons.Outlined.AutoFixHigh, stringResource(R.string.org_short), KnColors.Indigo, Modifier.weight(1f)) { go("organize") }
        }
    }
}
