package com.kn.explorer.ui.lists

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.automirrored.outlined.ViewList
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.kn.explorer.R
import com.kn.explorer.data.Category
import com.kn.explorer.data.FileItem
import com.kn.explorer.data.MediaQuery
import com.kn.explorer.data.SortBy
import com.kn.explorer.data.SortOrder
import com.kn.explorer.data.sortedFor
import com.kn.explorer.ui.browser.SortChips
import com.kn.explorer.ui.theme.KnColors
import com.kn.explorer.util.formatSize
import java.io.File

@StringRes
fun Category.titleRes(): Int = when (this) {
    Category.IMAGES -> R.string.cat_images
    Category.VIDEOS -> R.string.cat_videos
    Category.AUDIO -> R.string.cat_audio
    Category.DOCS -> R.string.cat_docs
    Category.ARCHIVES -> R.string.cat_archives
    Category.APKS -> R.string.cat_apks
}

@Composable
fun CategoryScreen(category: Category, onBack: () -> Unit, onOpenFolder: (File) -> Unit) {
    val context = LocalContext.current
    var items by remember { mutableStateOf<List<FileItem>?>(null) }
    var reloadKey by remember { mutableIntStateOf(0) }
    var grid by rememberSaveable { mutableStateOf(category == Category.IMAGES || category == Category.VIDEOS) }
    var sort by remember { mutableStateOf(SortOrder(SortBy.DATE, ascending = false)) }

    LaunchedEffect(category, reloadKey) { items = MediaQuery.category(context, category) }
    val sorted = remember(items, sort) { items?.sortedFor(sort, foldersFirst = false) }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, null) }
            Column(Modifier.weight(1f)) {
                Text(stringResource(category.titleRes()), style = MaterialTheme.typography.titleLarge)
                sorted?.let { list ->
                    Text(
                        context.resources.getQuantityString(R.plurals.files_count, list.size, list.size) +
                            " · " + context.formatSize(list.sumOf { it.size }),
                        style = MaterialTheme.typography.bodySmall,
                        color = KnColors.Muted,
                    )
                }
            }
            IconButton(onClick = { grid = !grid }) {
                Icon(if (grid) Icons.AutoMirrored.Outlined.ViewList else Icons.Outlined.GridView, stringResource(R.string.view_toggle), tint = KnColors.Muted)
            }
        }
        SortChips(sort) { sort = it }

        val list = sorted
        when {
            list == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = KnColors.Turquoise)
            }
            list.isEmpty() -> Column(
                Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(stringResource(R.string.category_empty), color = KnColors.Muted, style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(48.dp))
            }
            else -> FlatFileList(
                items = list,
                grid = grid,
                showPath = true,
                onOpenFolder = onOpenFolder,
                onChanged = { reloadKey++ },
            )
        }
    }
}
