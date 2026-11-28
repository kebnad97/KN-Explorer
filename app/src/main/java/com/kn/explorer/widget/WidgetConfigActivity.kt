package com.kn.explorer.widget

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.ui.graphics.Brush
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.horizontalScroll
import com.kn.explorer.R
import com.kn.explorer.ui.common.Help
import com.kn.explorer.ui.common.HelpButton
import com.kn.explorer.ui.theme.KnColors
import com.kn.explorer.ui.theme.KnExplorerTheme
import java.io.File

/** Widget editor: shown when a widget is added and when it is reconfigured. */
class WidgetConfigActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent?.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            ?: AppWidgetManager.INVALID_APPWIDGET_ID
        setResult(Activity.RESULT_CANCELED, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
        if (id == AppWidgetManager.INVALID_APPWIDGET_ID) { finish(); return }
        val kind = WidgetRenderer.kindOf(this, id)
        val initial = WidgetStore.get(this, id, kind).let {
            if (it.folder.isEmpty() && kind == "folder")
                it.copy(folder = android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS).absolutePath)
            else it
        }
        setContent {
            KnExplorerTheme {
                Editor(kind, initial) { cfg ->
                    WidgetStore.save(this, id, cfg)
                    WidgetRenderer.update(this, AppWidgetManager.getInstance(this), id)
                    setResult(Activity.RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
                    finish()
                }
            }
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Text(title, style = MaterialTheme.typography.titleSmall, color = KnColors.Turquoise, modifier = Modifier.padding(top = 20.dp, bottom = 8.dp))
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(KnColors.Card).padding(14.dp)) { content() }
}

@Composable
private fun Label(t: String, first: Boolean = false) =
    Text(t, style = MaterialTheme.typography.labelLarge, color = KnColors.Muted, modifier = Modifier.padding(top = if (first) 0.dp else 16.dp, bottom = 6.dp))

@Composable
private fun Choice(text: String, on: Boolean, onClick: () -> Unit) {
    Text(
        text, style = MaterialTheme.typography.labelLarge,
        color = if (on) KnColors.Background else KnColors.Text,
        modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(if (on) KnColors.Turquoise else KnColors.CardHigh)
            .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 8.dp),
    )
}

@Composable
private fun Preview(kind: String, w: WidgetCfg, title: String, accent: Color) {
    val light = w.theme == "light"
    val bg = Color(WidgetStore.bgColor(w)).copy(alpha = w.opacity.coerceIn(20, 100) / 100f)
    val tx = Color(WidgetStore.textColor(w)); val mu = Color(WidgetStore.mutedColor(w))
    val k = WidgetStore.scale(w)
    val r = when (w.radius) { 0 -> 10.dp; 1 -> 16.dp; else -> 22.dp }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val files = remember(w.folder, w.sort, w.max, w.kind) { if (kind == "folder" || kind == "recent") runCatching { WidgetFiles.load(ctx, w) }.getOrDefault(emptyList()) else emptyList() }
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Brush.linearGradient(listOf(Color(0xFF2B5F6B), Color(0xFF6B3B5E)))).padding(14.dp)) {
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(r)).background(bg).border(0.5.dp, Color.White.copy(alpha = 0.15f), RoundedCornerShape(r)).padding(12.dp)) {
            Column {
                Text(title, color = accent, fontSize = (15 * k).sp, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(8.dp))
                when (kind) {
                    "storage" -> {
                        Text("96 GB / 128 GB", color = mu, fontSize = (12 * k).sp)
                        Spacer(Modifier.height(6.dp))
                        Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(mu.copy(alpha = 0.3f))) { Box(Modifier.fillMaxWidth(0.75f).height(8.dp).background(accent)) }
                    }
                    "shortcuts" -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        w.items.split(',').mapNotNull { Shortcuts.find(it) }.take(5).forEach { q ->
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Box(Modifier.size(26.dp).clip(CircleShape).background(accent.copy(alpha = 0.35f)))
                                Text(stringResource(q.label), color = tx, fontSize = (10 * k).sp, maxLines = 1)
                            }
                        }
                    }
                    else -> {
                        val rows = files.take(4).chunked(w.columns)
                        rows.forEach { row ->
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(bottom = 6.dp)) {
                                row.forEach { f ->
                                    Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                                        Box(Modifier.size(28.dp).clip(RoundedCornerShape(8.dp)).background(accent.copy(alpha = 0.3f)))
                                        Column(Modifier.padding(start = 8.dp)) {
                                            Text(f.name, color = tx, fontSize = (13 * k).sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            if (w.showDetails) Text(if (f.isDirectory) "folder" else android.text.format.Formatter.formatShortFileSize(ctx, f.length()), color = mu, fontSize = (11 * k).sp, maxLines = 1)
                                        }
                                    }
                                }
                                if (row.size < w.columns) Box(Modifier.weight((w.columns - row.size).toFloat()))
                            }
                        }
                        if (files.isEmpty()) Text(stringResource(R.string.widget_empty), color = mu, fontSize = (13 * k).sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun Editor(kind: String, initial: WidgetCfg, onSave: (WidgetCfg) -> Unit) {
    var w by remember { mutableStateOf(initial) }
    var picking by remember { mutableStateOf(false) }
    val accent = Color(WidgetStore.ACCENTS[w.accent.coerceIn(0, WidgetStore.ACCENTS.lastIndex)])
    val title = w.title.ifBlank {
        when (kind) {
            "recent" -> stringResource(R.string.widget_recent_title)
            "folder" -> File(w.folder).name
            else -> stringResource(R.string.storage_internal)
        }
    }
    Column(Modifier.fillMaxSize().background(KnColors.Background).statusBarsPadding().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.widget_editor), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            HelpButton(Help.WIDGETS, dp = 36)
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            Preview(kind, w, title, accent)

            Section(stringResource(R.string.widget_sec_content)) {
                Label(stringResource(R.string.widget_title_label), first = true)
                OutlinedTextField(value = w.title, onValueChange = { w = w.copy(title = it) }, singleLine = true, placeholder = { Text(title) }, modifier = Modifier.fillMaxWidth())
                if (kind == "folder") {
                    Label(stringResource(R.string.widget_folder_label))
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(KnColors.CardHigh).clickable { picking = true }.padding(14.dp)) {
                        Text(w.folder, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        Text(stringResource(R.string.widget_choose), color = KnColors.Turquoise)
                    }
                    Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val ext = android.os.Environment.getExternalStorageDirectory()
                        listOf("Download", "DCIM", "Pictures", "Documents", "Music", "Movies").forEach { n ->
                            val d = File(ext, n)
                            if (d.isDirectory) Choice(n, w.folder == d.absolutePath) { w = w.copy(folder = d.absolutePath, title = "") }
                        }
                    }
                    Label(stringResource(R.string.widget_sort))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Choice(stringResource(R.string.widget_sort_name), w.sort == "name") { w = w.copy(sort = "name") }
                        Choice(stringResource(R.string.widget_sort_date), w.sort == "date") { w = w.copy(sort = "date") }
                        Choice(stringResource(R.string.widget_sort_size), w.sort == "size") { w = w.copy(sort = "size") }
                    }
                }
                if (kind == "folder" || kind == "recent") {
                    Label(stringResource(R.string.widget_columns))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Choice("1", w.columns == 1) { w = w.copy(columns = 1) }
                        Choice("2", w.columns == 2) { w = w.copy(columns = 2) }
                    }
                    Label(stringResource(R.string.widget_count))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(4, 6, 8, 12, 20).forEach { n -> Choice("$n", w.max == n) { w = w.copy(max = n) } }
                    }
                    Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.widget_details), modifier = Modifier.weight(1f))
                        Switch(checked = w.showDetails, onCheckedChange = { w = w.copy(showDetails = it) },
                            colors = SwitchDefaults.colors(checkedTrackColor = KnColors.Turquoise, checkedThumbColor = KnColors.Background))
                    }
                }
                if (kind == "shortcuts") {
                    Label(stringResource(R.string.widget_pick_shortcuts), first = true)
                    val chosen = w.items.split(',').filter { it.isNotBlank() }
                    Shortcuts.catalog.forEach { q ->
                        val on = q.id in chosen
                        Row(Modifier.fillMaxWidth().clickable {
                            val next = if (on) chosen - q.id else if (chosen.size < 5) chosen + q.id else chosen
                            w = w.copy(items = next.joinToString(","))
                        }, verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = on, onCheckedChange = null, colors = CheckboxDefaults.colors(checkedColor = KnColors.Turquoise, checkmarkColor = KnColors.Background))
                            Text(stringResource(q.label), modifier = Modifier.padding(start = 12.dp, top = 10.dp, bottom = 10.dp))
                        }
                    }
                }
            }

            Section(stringResource(R.string.widget_sec_look)) {
                Label(stringResource(R.string.widget_theme), first = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Choice(stringResource(R.string.widget_theme_dark), w.theme == "dark") { w = w.copy(theme = "dark") }
                    Choice(stringResource(R.string.widget_theme_light), w.theme == "light") { w = w.copy(theme = "light") }
                }
                Label(stringResource(R.string.widget_radius))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Choice(stringResource(R.string.widget_size_s), w.radius == 0) { w = w.copy(radius = 0) }
                    Choice(stringResource(R.string.widget_size_m), w.radius == 1) { w = w.copy(radius = 1) }
                    Choice(stringResource(R.string.widget_size_l), w.radius == 2) { w = w.copy(radius = 2) }
                }
                Label(stringResource(R.string.widget_text_size))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Choice(stringResource(R.string.widget_size_s), w.textSize == 0) { w = w.copy(textSize = 0) }
                    Choice(stringResource(R.string.widget_size_m), w.textSize == 1) { w = w.copy(textSize = 1) }
                    Choice(stringResource(R.string.widget_size_l), w.textSize == 2) { w = w.copy(textSize = 2) }
                }
                Label(stringResource(R.string.widget_opacity, w.opacity))
                Slider(value = w.opacity.toFloat(), onValueChange = { w = w.copy(opacity = it.toInt()) }, valueRange = 20f..100f,
                    colors = SliderDefaults.colors(thumbColor = KnColors.Turquoise, activeTrackColor = KnColors.Turquoise))
                Label(stringResource(R.string.widget_accent))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    WidgetStore.ACCENTS.forEachIndexed { i, c ->
                        Box(Modifier.size(34.dp).clip(CircleShape).background(Color(c))
                            .border(if (i == w.accent) 3.dp else 0.dp, Color.White, CircleShape).clickable { w = w.copy(accent = i) })
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
        Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onClick = { w = WidgetCfg(kind, folder = if (kind == "folder") initial.folder else "") }, modifier = Modifier.height(52.dp)) {
                Text(stringResource(R.string.widget_reset), color = KnColors.Muted)
            }
            Button(
                onClick = { onSave(w) },
                colors = ButtonDefaults.buttonColors(containerColor = KnColors.Turquoise, contentColor = KnColors.Background),
                modifier = Modifier.weight(1f).height(52.dp),
            ) { Text(stringResource(R.string.widget_save)) }
        }
    }
    if (picking) FolderPickerDialog(w.folder, onPick = { w = w.copy(folder = it.absolutePath, title = ""); picking = false }, onDismiss = { picking = false })
}
