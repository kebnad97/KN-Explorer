package com.kn.explorer.ui.lists

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.kn.explorer.data.Archives
import com.kn.explorer.data.FileItem
import com.kn.explorer.ui.archive.LocalArchiveOpener
import com.kn.explorer.data.RecycleBin
import com.kn.explorer.ui.browser.FileGridCell
import com.kn.explorer.ui.browser.FileRow
import com.kn.explorer.ui.browser.PropertiesSheet
import com.kn.explorer.util.FileOpener
import kotlinx.coroutines.launch
import java.io.File

/**
 * A flat list of files from anywhere on the phone (categories, search results).
 * Tap opens; long-press shows actions.
 */
@Composable
fun FlatFileList(
    items: List<FileItem>,
    grid: Boolean,
    showPath: Boolean,
    onOpenFolder: (File) -> Unit,
    onChanged: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var actionsFor by remember { mutableStateOf<FileItem?>(null) }
    var propsFor by remember { mutableStateOf<FileItem?>(null) }

    val openArchive = LocalArchiveOpener.current
    val onClick: (FileItem) -> Unit = { item ->
        when {
            item.isDirectory -> onOpenFolder(item.file)
            Archives.isArchive(item.file) -> openArchive(item.file)
            else -> FileOpener.open(context, item.file)
        }
    }

    Box(modifier.fillMaxSize()) {
        if (grid) {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(104.dp),
                contentPadding = PaddingValues(12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                items(items, key = { it.path }) { item ->
                    FileGridCell(item, false, { onClick(item) }, { actionsFor = item }, Modifier.animateItem())
                }
            }
        } else {
            LazyColumn(contentPadding = PaddingValues(start = 8.dp, end = 8.dp, bottom = 24.dp), modifier = Modifier.fillMaxSize()) {
                items(items, key = { it.path }) { item ->
                    FileRow(
                        item, false, { onClick(item) }, { actionsFor = item }, Modifier.animateItem(),
                        secondLine = if (showPath) item.path.substringBeforeLast('/') else null,
                    )
                }
            }
        }
    }

    actionsFor?.let { item ->
        ItemActionsSheet(
            item = item,
            onShowInFolder = { actionsFor = null; item.file.parentFile?.let(onOpenFolder) },
            onShare = { actionsFor = null; FileOpener.share(context, listOf(item.file)) },
            onInfo = { actionsFor = null; propsFor = item },
            onDelete = {
                actionsFor = null
                scope.launch { RecycleBin.moveToBin(listOf(item.file)) {}; onChanged() }
            },
            onDismiss = { actionsFor = null },
        )
    }
    propsFor?.let { item -> PropertiesSheet(listOf(item.file)) { propsFor = null } }
}
