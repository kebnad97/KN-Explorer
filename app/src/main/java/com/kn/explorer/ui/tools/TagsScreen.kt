package com.kn.explorer.ui.tools

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.kn.explorer.R
import com.kn.explorer.data.FileItem
import com.kn.explorer.data.Tags
import com.kn.explorer.ui.common.Help
import com.kn.explorer.ui.lists.FlatFileList
import com.kn.explorer.ui.theme.KnColors
import java.io.File

/** Files grouped by tag. */
@Composable
fun TagsScreen(onBack: () -> Unit, onOpenFolder: (File) -> Unit) {
    var tag by rememberSaveable { mutableIntStateOf(0) }
    var reload by remember { mutableIntStateOf(0) }
    val ver by Tags.version.collectAsState()
    val items = remember(tag, reload, ver) {
        Tags.files(tag).map { f ->
            FileItem(f.absolutePath, f.name, f.isDirectory, if (f.isFile) f.length() else 0L, f.lastModified(), 0, false)
        }
    }
    Column(Modifier.fillMaxSize()) {
        ToolHeader(stringResource(R.string.tags_title), Help.TAGS, onBack)
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Tags.NAMES.forEachIndexed { i, n ->
                Row(
                    Modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(14.dp)).background(if (tag == i) KnColors.TurquoiseDim else KnColors.Card)
                        .clickable { tag = i }.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(10.dp).clip(CircleShape).background(Color(Tags.COLORS[i])))
                    Text(stringResource(n), modifier = Modifier.padding(start = 8.dp), color = if (tag == i) KnColors.Turquoise else KnColors.Text)
                }
            }
        }
        if (items.isEmpty()) Text(stringResource(R.string.tags_empty), color = KnColors.Muted, modifier = Modifier.padding(16.dp))
        else FlatFileList(items = items, grid = false, showPath = true, onOpenFolder = onOpenFolder, onChanged = { reload++ })
    }
}

/** Tick the tags to put on the selected files. */
@Composable
fun TagDialog(files: List<File>, onDismiss: () -> Unit) {
    var tick by remember { mutableIntStateOf(0) }
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = KnColors.Sheet,
        title = { Text(stringResource(R.string.tag_action)) },
        text = {
            Column {
                Tags.NAMES.forEachIndexed { i, n ->
                    val all = tick >= 0 && files.all { i in Tags.of(it.absolutePath) }
                    Row(Modifier.fillMaxWidth().clickable { Tags.set(files, i, !all); tick++ }, verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = all, onCheckedChange = null, colors = CheckboxDefaults.colors(checkedColor = Color(Tags.COLORS[i]), checkmarkColor = KnColors.Background))
                        Box(Modifier.padding(start = 8.dp).size(10.dp).clip(CircleShape).background(Color(Tags.COLORS[i])))
                        Text(stringResource(n), modifier = Modifier.padding(start = 8.dp, top = 10.dp, bottom = 10.dp))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.help_close), color = KnColors.Turquoise) } },
    )
}
