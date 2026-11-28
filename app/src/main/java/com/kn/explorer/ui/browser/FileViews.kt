package com.kn.explorer.ui.browser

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
) {
    val context = LocalContext.current
    Column(modifier) {
        Row(
            Modifier
                .fillMaxWidth()
                .then(if (selected) Modifier.knCard(selected = true, radius = 14.dp) else Modifier.clip(RoundedCornerShape(14.dp)))
                .combinedClickable(onClick = onClick, onLongClick = onLongClick)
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
fun FileGridCell(item: FileItem, selected: Boolean, onClick: () -> Unit, onLongClick: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    Column(
        modifier
            .knCard(selected = selected, radius = 14.dp)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box {
            FileIcon(item, Modifier.fillMaxWidth().aspectRatio(1f), iconSize = 40.dp, corner = 12.dp)
            if (selected) CheckBadge(Modifier.align(Alignment.TopEnd).padding(6.dp).size(24.dp))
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
