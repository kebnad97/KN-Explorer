package com.kn.explorer.ui.tools

import android.os.Environment
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kn.explorer.R
import com.kn.explorer.data.OrgAction
import com.kn.explorer.data.OrgRule
import com.kn.explorer.data.Organizer
import com.kn.explorer.data.Tags
import com.kn.explorer.ui.common.Help
import com.kn.explorer.ui.theme.KnColors
import com.kn.explorer.ui.theme.knCard
import com.kn.explorer.util.FileKind
import com.kn.explorer.widget.FolderPickerDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.DateFormat
import java.util.Date

private fun kindLabel(k: FileKind): Int = when (k) {
    FileKind.IMAGE -> R.string.org_k_image
    FileKind.VIDEO -> R.string.org_k_video
    FileKind.AUDIO -> R.string.org_k_audio
    FileKind.PDF -> R.string.org_k_pdf
    FileKind.DOC -> R.string.org_k_doc
    FileKind.SHEET -> R.string.org_k_sheet
    FileKind.ARCHIVE -> R.string.org_k_archive
    else -> R.string.org_k_apk
}

private fun actionLabel(a: OrgAction): Int = when (a) {
    OrgAction.MOVE -> R.string.org_a_move
    OrgAction.COPY -> R.string.org_a_copy
    OrgAction.TRASH -> R.string.org_a_trash
    OrgAction.TAG -> R.string.org_a_tag
}

private fun root(): File = Environment.getExternalStorageDirectory()

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OrganizeScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var rules by remember { mutableStateOf(Organizer.rules()) }
    var log by remember { mutableStateOf(Organizer.log()) }
    var schedule by remember { mutableIntStateOf(Organizer.schedule) }
    var editing by remember { mutableStateOf<OrgRule?>(null) }
    var preview by remember { mutableStateOf<Pair<OrgRule, List<File>>?>(null) }
    var busy by remember { mutableStateOf(false) }

    fun refresh() { rules = Organizer.rules(); log = Organizer.log() }
    fun toast(ok: Int, failed: Int) = Toast.makeText(context, context.getString(R.string.org_done, ok, failed), Toast.LENGTH_SHORT).show()

    Column(Modifier.fillMaxSize()) {
        ToolHeader(stringResource(R.string.org_title), Help.ORGANIZE, onBack)
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Text(stringResource(R.string.org_intro), style = MaterialTheme.typography.bodySmall, color = KnColors.Muted)
            }
            item {
                Column(Modifier.fillMaxWidth().knCard().padding(14.dp)) {
                    Text(stringResource(R.string.org_schedule), style = MaterialTheme.typography.labelMedium, color = KnColors.Muted)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(R.string.org_sched_manual, R.string.org_sched_daily, R.string.org_sched_weekly).forEachIndexed { i, label ->
                            Pill(stringResource(label), schedule == i) { schedule = i; Organizer.schedule = i }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = {
                            scope.launch {
                                busy = true
                                val res = withContext(Dispatchers.IO) { Organizer.runAll(auto = false) }
                                busy = false; toast(res.ok, res.failed); refresh()
                            }
                        },
                        enabled = !busy && rules.any { it.enabled },
                        colors = ButtonDefaults.buttonColors(containerColor = KnColors.Turquoise, contentColor = KnColors.Background),
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(stringResource(R.string.org_run_all)) }
                }
            }
            if (rules.isEmpty()) {
                item { Text(stringResource(R.string.org_empty), color = KnColors.Muted, modifier = Modifier.padding(vertical = 8.dp)) }
            }
            items(rules, key = { it.id }) { r ->
                RuleCard(
                    r,
                    onToggle = { Organizer.upsert(r.copy(enabled = it)); refresh() },
                    onPreview = {
                        scope.launch {
                            val files = withContext(Dispatchers.IO) { Organizer.matching(r) }
                            preview = r to files
                        }
                    },
                    onEdit = { editing = r },
                    onDelete = { Organizer.remove(r.id); refresh() },
                )
            }
            item {
                Button(
                    onClick = { editing = OrgRule(source = File(root(), "Download").absolutePath) },
                    colors = ButtonDefaults.buttonColors(containerColor = KnColors.CardHigh, contentColor = KnColors.Text),
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(stringResource(R.string.org_add)) }
            }
            item {
                Text(stringResource(R.string.org_templates), style = MaterialTheme.typography.labelMedium, color = KnColors.Muted, modifier = Modifier.padding(top = 6.dp))
                Spacer(Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val shots = listOf("Pictures/Screenshots", "DCIM/Screenshots").map { File(root(), it) }.firstOrNull { it.isDirectory } ?: File(root(), "Pictures/Screenshots")
                    Pill(stringResource(R.string.org_tpl_screens), false) {
                        editing = OrgRule(name = context.getString(R.string.org_tpl_screens), source = shots.absolutePath, kinds = setOf(FileKind.IMAGE.name), olderDays = 30, action = OrgAction.TRASH)
                    }
                    Pill(stringResource(R.string.org_tpl_pdf), false) {
                        editing = OrgRule(name = context.getString(R.string.org_tpl_pdf), source = File(root(), "Download").absolutePath, kinds = setOf(FileKind.PDF.name), action = OrgAction.MOVE, dest = File(root(), "Documents/PDF").absolutePath)
                    }
                    Pill(stringResource(R.string.org_tpl_apk), false) {
                        editing = OrgRule(name = context.getString(R.string.org_tpl_apk), source = File(root(), "Download").absolutePath, kinds = setOf(FileKind.APK.name), olderDays = 30, action = OrgAction.TRASH)
                    }
                }
            }
            if (log.isNotEmpty()) {
                item {
                    Text(stringResource(R.string.org_log), style = MaterialTheme.typography.labelMedium, color = KnColors.Muted, modifier = Modifier.padding(top = 10.dp))
                }
                items(log.take(10)) { run ->
                    val whenText = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(run.at))
                    Column(Modifier.fillMaxWidth().knCard(radius = 12.dp).padding(horizontal = 12.dp, vertical = 8.dp)) {
                        Text(run.rule, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            stringResource(R.string.org_log_row, run.ok, run.failed, whenText, stringResource(if (run.auto) R.string.org_auto else R.string.org_manual)),
                            style = MaterialTheme.typography.bodySmall, color = KnColors.Muted,
                        )
                    }
                }
            }
        }
    }

    editing?.let { rule ->
        RuleEditor(
            rule,
            onSave = { Organizer.upsert(it); editing = null; refresh() },
            onDismiss = { editing = null },
        )
    }

    preview?.let { (rule, files) ->
        AlertDialog(
            onDismissRequest = { preview = null },
            containerColor = KnColors.Sheet,
            title = { Text(if (files.isEmpty()) stringResource(R.string.org_preview_none) else stringResource(R.string.org_preview_title, files.size)) },
            text = {
                Column(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
                    files.take(40).forEach { f ->
                        Text(f.name, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(vertical = 2.dp))
                    }
                    if (files.size > 40) Text(stringResource(R.string.org_more, files.size - 40), color = KnColors.Muted, style = MaterialTheme.typography.bodySmall)
                    if (rule.action == OrgAction.TRASH && files.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Text(stringResource(R.string.org_trash_note), color = KnColors.Muted, style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                if (files.isNotEmpty()) {
                    TextButton(onClick = {
                        preview = null
                        scope.launch {
                            busy = true
                            val res = withContext(Dispatchers.IO) { Organizer.apply(rule, auto = false) }
                            com.kn.explorer.data.SharedState.notifyChanged()
                            busy = false; toast(res.ok, res.failed); refresh()
                        }
                    }) { Text(stringResource(R.string.org_run), color = KnColors.Turquoise) }
                }
            },
            dismissButton = { TextButton(onClick = { preview = null }) { Text(stringResource(R.string.org_close), color = KnColors.Muted) } },
        )
    }
}

@Composable
private fun RuleCard(r: OrgRule, onToggle: (Boolean) -> Unit, onPreview: () -> Unit, onEdit: () -> Unit, onDelete: () -> Unit) {
    val context = LocalContext.current
    val conditions = buildList {
        if (r.kinds.isNotEmpty()) add(Organizer.KIND_CHOICES.filter { it.name in r.kinds }.joinToString(", ") { context.getString(kindLabel(it)) })
        if (r.nameContains.isNotBlank()) add("“${r.nameContains}”")
        if (r.olderDays > 0) add(context.getString(R.string.org_older_n, r.olderDays))
        if (r.minSizeMb > 0) add(context.getString(R.string.org_larger_n, r.minSizeMb))
    }.ifEmpty { listOf(context.getString(R.string.org_all)) }.joinToString(" · ")
    val target = when (r.action) {
        OrgAction.MOVE, OrgAction.COPY -> "${context.getString(actionLabel(r.action))} → ${File(r.dest).name}"
        else -> context.getString(actionLabel(r.action))
    }
    Column(Modifier.fillMaxWidth().knCard().padding(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(r.name.ifBlank { File(r.source).name }, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${File(r.source).name} · $conditions", style = MaterialTheme.typography.bodySmall, color = KnColors.Muted, maxLines = 2)
                Text(target, style = MaterialTheme.typography.bodySmall, color = KnColors.Turquoise, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Switch(
                checked = r.enabled, onCheckedChange = onToggle,
                colors = SwitchDefaults.colors(checkedTrackColor = KnColors.Turquoise, checkedThumbColor = KnColors.Background),
            )
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onPreview) {
                Icon(Icons.Outlined.PlayArrow, null, tint = KnColors.Turquoise)
                Text(stringResource(R.string.org_preview), color = KnColors.Turquoise, modifier = Modifier.padding(start = 4.dp))
            }
            IconButton(onClick = onEdit) { Icon(Icons.Outlined.Edit, stringResource(R.string.org_edit_title), tint = KnColors.Muted) }
            IconButton(onClick = onDelete) { Icon(Icons.Outlined.Delete, null, tint = KnColors.Danger) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RuleEditor(rule: OrgRule, onSave: (OrgRule) -> Unit, onDismiss: () -> Unit) {
    var r by remember(rule) { mutableStateOf(rule) }
    var pick by remember { mutableIntStateOf(0) } // 1 = source folder, 2 = destination folder
    val needsDest = r.action == OrgAction.MOVE || r.action == OrgAction.COPY
    val valid = Organizer.isValid(r)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = KnColors.Sheet,
        title = { Text(stringResource(R.string.org_edit_title)) },
        text = {
            Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                    r.name, { r = r.copy(name = it) }, singleLine = true,
                    label = { Text(stringResource(R.string.org_name)) }, modifier = Modifier.fillMaxWidth(),
                )
                FolderField(stringResource(R.string.org_look_in), r.source) { pick = 1 }

                Label(stringResource(R.string.org_types))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Organizer.KIND_CHOICES.forEach { k ->
                        Pill(stringResource(kindLabel(k)), k.name in r.kinds) {
                            r = r.copy(kinds = if (k.name in r.kinds) r.kinds - k.name else r.kinds + k.name)
                        }
                    }
                }

                OutlinedTextField(
                    r.nameContains, { r = r.copy(nameContains = it) }, singleLine = true,
                    label = { Text(stringResource(R.string.org_contains)) }, modifier = Modifier.fillMaxWidth(),
                )

                Label(stringResource(R.string.org_older))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Organizer.AGE_CHOICES.forEach { d ->
                        Pill(if (d == 0) stringResource(R.string.org_any) else stringResource(R.string.org_days, d), r.olderDays == d) { r = r.copy(olderDays = d) }
                    }
                }
                Label(stringResource(R.string.org_larger))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Organizer.SIZE_CHOICES.forEach { m ->
                        Pill(if (m == 0) stringResource(R.string.org_any) else stringResource(R.string.org_mb, m), r.minSizeMb == m) { r = r.copy(minSizeMb = m) }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.org_sub), Modifier.weight(1f))
                    Switch(
                        checked = r.subfolders, onCheckedChange = { r = r.copy(subfolders = it) },
                        colors = SwitchDefaults.colors(checkedTrackColor = KnColors.Turquoise, checkedThumbColor = KnColors.Background),
                    )
                }

                Label(stringResource(R.string.org_action))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OrgAction.entries.forEach { a -> Pill(stringResource(actionLabel(a)), r.action == a) { r = r.copy(action = a) } }
                }
                if (needsDest) FolderField(stringResource(R.string.org_dest), r.dest) { pick = 2 }
                if (r.action == OrgAction.TAG) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 4.dp)) {
                        Tags.COLORS.forEachIndexed { i, c ->
                            Box(
                                Modifier.size(32.dp).clip(CircleShape).background(Color(c))
                                    .border(if (r.tag == i) 3.dp else 0.dp, KnColors.Text, CircleShape)
                                    .clickable { r = r.copy(tag = i) },
                                contentAlignment = Alignment.Center,
                            ) { if (r.tag == i) Icon(Icons.Outlined.Check, null, tint = Color.White, modifier = Modifier.size(16.dp)) }
                        }
                    }
                }
                if (r.action == OrgAction.TRASH) {
                    Text(stringResource(R.string.org_trash_note), style = MaterialTheme.typography.bodySmall, color = KnColors.Muted)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(r.copy(name = r.name.trim())) }, enabled = valid) {
                Text(stringResource(R.string.org_save), color = if (valid) KnColors.Turquoise else KnColors.Muted)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel), color = KnColors.Muted) } },
    )

    if (pick != 0) {
        FolderPickerDialog(
            start = (if (pick == 1) r.source else r.dest).ifBlank { root().absolutePath },
            onPick = { f -> r = if (pick == 1) r.copy(source = f.absolutePath) else r.copy(dest = f.absolutePath); pick = 0 },
            onDismiss = { pick = 0 },
        )
    }
}

@Composable
private fun Label(text: String) {
    Text(text, style = MaterialTheme.typography.labelMedium, color = KnColors.Muted, modifier = Modifier.padding(top = 6.dp))
}

@Composable
private fun FolderField(label: String, path: String, onClick: () -> Unit) {
    Label(label)
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(KnColors.CardHigh).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            if (path.isBlank()) stringResource(R.string.org_choose) else path.removePrefix(root().absolutePath).ifEmpty { "/" },
            Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
            color = if (path.isBlank()) KnColors.Muted else KnColors.Text,
        )
        Text(stringResource(R.string.org_choose), color = KnColors.Turquoise, style = MaterialTheme.typography.labelLarge)
    }
}
