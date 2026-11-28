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
private fun Label(t: String) =
    Text(t, style = MaterialTheme.typography.labelLarge, color = KnColors.Muted, modifier = Modifier.padding(top = 18.dp, bottom = 6.dp))

@Composable
private fun Choice(text: String, on: Boolean, onClick: () -> Unit) {
    Text(
        text, style = MaterialTheme.typography.labelLarge,
        color = if (on) KnColors.Background else KnColors.Text,
        modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(if (on) KnColors.Turquoise else KnColors.CardHigh)
            .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 8.dp),
    )
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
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
    Column(Modifier.fillMaxSize().background(KnColors.Background).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.widget_editor), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            HelpButton(Help.WIDGETS, dp = 36)
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            // Preview
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(KnColors.Card.copy(alpha = w.opacity.coerceIn(20, 100) / 100f)).border(0.5.dp, KnColors.Border, RoundedCornerShape(22.dp)).padding(14.dp)) {
                Column {
                    Text(title, color = accent, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(8.dp))
                    if (kind == "folder" || kind == "recent") {
                        repeat(2) { r ->
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(bottom = 6.dp)) {
                                repeat(w.columns) { Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                                    Box(Modifier.size(28.dp).clip(RoundedCornerShape(8.dp)).background(accent.copy(alpha = 0.3f)))
                                    Column(Modifier.padding(start = 8.dp)) {
                                        Text("file ${r + 1}.pdf", style = MaterialTheme.typography.bodySmall, maxLines = 1)
                                        if (w.showDetails) Text("2 MB", style = MaterialTheme.typography.labelSmall, color = KnColors.Muted)
                                    }
                                } }
                            }
                        }
                    } else if (kind == "storage") {
                        Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(KnColors.Track)) { Box(Modifier.fillMaxWidth(0.6f).height(8.dp).background(accent)) }
                    } else {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                            repeat(minOf(5, w.items.split(',').count { it.isNotBlank() })) { Box(Modifier.size(26.dp).clip(CircleShape).background(accent.copy(alpha = 0.35f))) }
                        }
                    }
                }
            }

            Label(stringResource(R.string.widget_title_label))
            OutlinedTextField(value = w.title, onValueChange = { w = w.copy(title = it) }, singleLine = true, placeholder = { Text(title) }, modifier = Modifier.fillMaxWidth())

            if (kind == "folder") {
                Label(stringResource(R.string.widget_folder_label))
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(KnColors.CardHigh).clickable { picking = true }.padding(14.dp)) {
                    Text(w.folder, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    Text(stringResource(R.string.widget_choose), color = KnColors.Turquoise)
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
                Row(Modifier.padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.widget_details), modifier = Modifier.weight(1f))
                    Switch(checked = w.showDetails, onCheckedChange = { w = w.copy(showDetails = it) },
                        colors = SwitchDefaults.colors(checkedTrackColor = KnColors.Turquoise, checkedThumbColor = KnColors.Background))
                }
            }
            if (kind == "shortcuts") {
                Label(stringResource(R.string.widget_pick_shortcuts))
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
            Spacer(Modifier.height(24.dp))
        }
        Button(
            onClick = { onSave(w) },
            colors = ButtonDefaults.buttonColors(containerColor = KnColors.Turquoise, contentColor = KnColors.Background),
            modifier = Modifier.fillMaxWidth().padding(16.dp).height(52.dp),
        ) { Text(stringResource(R.string.widget_save)) }
    }
    if (picking) FolderPickerDialog(w.folder, onPick = { w = w.copy(folder = it.absolutePath); picking = false }, onDismiss = { picking = false })
}
