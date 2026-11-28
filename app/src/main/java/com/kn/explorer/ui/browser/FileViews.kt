package com.kn.explorer.ui.browser

import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.collectAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material.icons.outlined.Label
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kn.explorer.data.Tags
import android.content.Context
import android.text.format.DateFormat
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.offset
import androidx.compose.material3.IconButton
import com.kn.explorer.ui.theme.knCard
import com.kn.explorer.ui.theme.tint
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.kn.explorer.R
import com.kn.explorer.data.FileItem
import com.kn.explorer.ui.theme.KnColors
import com.kn.explorer.util.FileKind
import com.kn.explorer.util.FileTypes
import com.kn.explorer.util.formatSize
import java.util.Date

fun Context.subtitleFor(item: FileItem): String =
    if (item.isDirectory && item.childCount < 0) {
        // Network folders: the item count isn't known without opening them
        DateFormat.getMediumDateFormat(this).format(Date(item.lastModified))
    } else if (item.isDirectory) {
        resources.getQuantityString(R.plurals.items_count, item.childCount, item.childCount)
    } else {
        "${formatSize(item.size)} · ${DateFormat.getMediumDateFormat(this).format(Date(item.lastModified))}"
    }

@Composable
fun FileIcon(item: FileItem, modifier: Modifier, iconSize: Dp, corner: Dp = 10.dp) {
    val kind = FileTypes.kindOf(item)
    Box(
        modifier.clip(RoundedCornerShape(corner)).background(kind.color.tint()),
        contentAlignment = Alignment.Center,
    ) {
        Icon(kind.icon, null, tint = kind.color, modifier = Modifier.size(iconSize))
        if (kind.hasThumbnail && item.file.isAbsolute) {
            AsyncImage(
                model = item.file,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/** Small turquoise check shown on the icon of a selected item. */
@Composable
fun CheckBadge(modifier: Modifier) {
    Box(
        modifier.clip(CircleShape).background(KnColors.Turquoise).border(2.dp, KnColors.Background, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Outlined.Check, null, tint = KnColors.Background, modifier = Modifier.fillMaxSize(0.65f))
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FileRow(
    item: FileItem,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    secondLine: String? = null,
    onMore: (() -> Unit)? = null,
    drag: DragHooks? = null,
    dropPane: Int = -1,
) {
    val context = LocalContext.current
    val gate = remember { DragGate() }
    val isDrop = dropPane >= 0 && item.isDirectory
    val tgt = if (isDrop) PaneDrag.target.value else null
    val dropHere = tgt != null && tgt.pane == dropPane && tgt.folder == item.path
    Column(modifier) {
        Row(
            Modifier
                .fillMaxWidth()
                .then(if (selected) Modifier.knCard(selected = true, radius = 14.dp) else Modifier.clip(RoundedCornerShape(14.dp)))
                .then(if (dropHere) Modifier.background(KnColors.TurquoiseDim).border(1.5.dp, KnColors.Turquoise, RoundedCornerShape(14.dp)) else Modifier)
                .then(if (isDrop) Modifier.dropSlot(dropPane, item.path) else Modifier)
                .paneDrag(drag, gate)
                .combinedClickable(
                    onClick = { if (gate.suppress) gate.suppress = false else onClick() },
                    onLongClick = if (drag == null) onLongClick else null,
                )
                .padding(start = 10.dp, end = 2.dp, top = 9.dp, bottom = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box {
                FileIcon(item, Modifier.size(42.dp), iconSize = 22.dp)
                if (selected) CheckBadge(Modifier.align(Alignment.BottomEnd).offset(4.dp, 4.dp).size(18.dp))
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(item.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(context.subtitleFor(item), style = MaterialTheme.typography.bodySmall, color = KnColors.Muted, maxLines = 1)
                if (secondLine != null) {
                    Text(
                        secondLine,
                        style = MaterialTheme.typography.labelSmall,
                        color = KnColors.Muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            TagDots(item.path, Modifier.padding(start = 6.dp))
            if (onMore != null) {
                IconButton(onClick = onMore) { Icon(Icons.Outlined.MoreVert, null, tint = KnColors.Muted) }
            } else {
                Spacer(Modifier.width(8.dp))
            }
        }
        if (!selected) {
            HorizontalDivider(color = KnColors.Divider, thickness = 0.5.dp, modifier = Modifier.padding(start = 66.dp, end = 8.dp))
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FileGridCell(
    item: FileItem, selected: Boolean, onClick: () -> Unit, onLongClick: () -> Unit,
    modifier: Modifier = Modifier, drag: DragHooks? = null, dropPane: Int = -1,
) {
    val context = LocalContext.current
    val gate = remember { DragGate() }
    val isDrop = dropPane >= 0 && item.isDirectory
    val tgt = if (isDrop) PaneDrag.target.value else null
    val dropHere = tgt != null && tgt.pane == dropPane && tgt.folder == item.path
    Column(
        modifier
            .knCard(selected = selected || dropHere, radius = 14.dp)
            .then(if (isDrop) Modifier.dropSlot(dropPane, item.path) else Modifier)
            .paneDrag(drag, gate)
            .combinedClickable(
                onClick = { if (gate.suppress) gate.suppress = false else onClick() },
                onLongClick = if (drag == null) onLongClick else null,
            )
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box {
            FileIcon(item, Modifier.fillMaxWidth().aspectRatio(1f), iconSize = 40.dp, corner = 12.dp)
            if (selected) CheckBadge(Modifier.align(Alignment.TopEnd).padding(6.dp).size(24.dp))
            TagDots(item.path, Modifier.align(Alignment.TopStart).padding(6.dp))
        }
        Spacer(Modifier.height(6.dp))
        Text(
            item.name,
            style = MaterialTheme.typography.labelMedium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
        Text(
            context.subtitleFor(item),
            style = MaterialTheme.typography.labelSmall,
            color = KnColors.Muted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Colored dots for the tags on a file (set from the Tags screen or the selection menu). */
@Composable
fun TagDots(path: String, modifier: Modifier = Modifier) {
    val version by Tags.version.collectAsState()
    val ids = remember(path, version) { Tags.of(path) }
    if (ids.isEmpty()) return
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
        ids.sorted().forEach { i ->
            val c = Tags.COLORS.getOrNull(i) ?: return@forEach
            Box(Modifier.size(9.dp).clip(CircleShape).background(Color(c)).border(0.75.dp, KnColors.Background, CircleShape))
        }
    }
}

/** One small button: choose a tag to show only the files that carry it. */
@Composable
fun TagFilterButton(vm: BrowserViewModel) {
    val tf by vm.tagFilter.collectAsStateWithLifecycle()
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }, modifier = Modifier.size(36.dp)) {
            Icon(
                Icons.Outlined.Label, stringResource(R.string.tag_filter),
                tint = tf?.let { Tags.COLORS.getOrNull(it)?.let { c -> Color(c) } } ?: KnColors.Muted,
                modifier = Modifier.size(20.dp),
            )
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, containerColor = KnColors.SheetHigh) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.tag_filter_all)) },
                onClick = { vm.setTagFilter(null); open = false },
            )
            Tags.NAMES.forEachIndexed { i, name ->
                DropdownMenuItem(
                    leadingIcon = { Box(Modifier.size(12.dp).clip(CircleShape).background(Color(Tags.COLORS[i]))) },
                    text = { Text(stringResource(name)) },
                    onClick = { vm.setTagFilter(i); open = false },
                )
            }
        }
    }
}
