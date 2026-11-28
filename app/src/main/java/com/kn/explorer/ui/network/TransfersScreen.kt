package com.kn.explorer.ui.network

import com.kn.explorer.ui.common.Help
import com.kn.explorer.ui.common.HelpButton
import android.os.Environment
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kn.explorer.R
import com.kn.explorer.data.smb.Smb
import com.kn.explorer.data.smb.SmbStore
import com.kn.explorer.data.transfer.JobState
import com.kn.explorer.data.transfer.OfflineStore
import com.kn.explorer.data.transfer.SyncDir
import com.kn.explorer.data.transfer.SyncEngine
import com.kn.explorer.data.transfer.SyncScheduler
import com.kn.explorer.data.transfer.SyncStore
import com.kn.explorer.data.transfer.SyncTask
import com.kn.explorer.data.transfer.TransferJob
import com.kn.explorer.data.transfer.TransferQueue
import com.kn.explorer.ui.theme.KnColors
import com.kn.explorer.ui.theme.knCard
import java.text.DateFormat
import java.util.Date

private fun size(b: Long): String {
    if (b < 1024) return "$b B"
    val u = arrayOf("KB", "MB", "GB", "TB")
    var v = b.toDouble()
    var i = -1
    do { v /= 1024; i++ } while (v >= 1024 && i < 3)
    return "%.1f %s".format(v, u[i])
}

/** Copy queue, folder sync and offline files in one place. */
@Composable
fun TransfersScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        SmbStore.load(context)
        TransferQueue.restore()
        SyncStore.load()
        OfflineStore.load()
    }
    var tab by rememberSaveable { mutableIntStateOf(com.kn.explorer.data.UiRequests.transfersTab) }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().background(KnColors.TopBar).statusBarsPadding().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, null) }
            Text(stringResource(R.string.transfers_title), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            HelpButton(when (tab) { 0 -> Help.TR_QUEUE; 1 -> Help.TR_SYNC; else -> Help.TR_OFFLINE })
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(R.string.tab_queue, R.string.tab_sync, R.string.tab_offline).forEachIndexed { i, label ->
                Box(
                    Modifier.clip(RoundedCornerShape(10.dp)).background(if (tab == i) KnColors.Turquoise else KnColors.CardHigh)
                        .clickable { tab = i }.padding(horizontal = 14.dp, vertical = 8.dp),
                ) { Text(stringResource(label), style = MaterialTheme.typography.labelLarge, color = if (tab == i) KnColors.Background else KnColors.Text) }
            }
        }
        when (tab) {
            0 -> QueueTab()
            1 -> SyncTab()
            else -> OfflineTab()
        }
    }
}

@Composable
private fun QueueTab() {
    val jobs by TransferQueue.jobs.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.queue_hint), style = MaterialTheme.typography.bodySmall, color = KnColors.Muted, modifier = Modifier.weight(1f))
            TextButton(onClick = { TransferQueue.clearFinished() }, enabled = jobs.any { it.finished }) {
                Text(stringResource(R.string.queue_clear), color = KnColors.Turquoise)
            }
        }
        if (jobs.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.queue_empty), color = KnColors.Muted, modifier = Modifier.padding(32.dp))
            }
        } else {
            LazyColumn(contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(jobs.reversed(), key = { it.id }) { JobCard(it) }
            }
        }
    }
}

@Composable
private fun JobCard(j: TransferJob) {
    Column(Modifier.fillMaxWidth().knCard(radius = 14.dp).padding(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(j.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val status = when (j.state) {
                    JobState.QUEUED -> stringResource(R.string.st_queued)
                    JobState.RUNNING -> "${(j.fraction * 100).toInt()} %  ·  ${size(j.doneBytes)} / ${size(j.totalBytes)}"
                    JobState.PAUSED -> stringResource(R.string.st_paused)
                    JobState.DONE -> stringResource(R.string.st_done, j.okFiles) + if (j.failedFiles > 0) "  ·  ✗ ${j.failedFiles}" else ""
                    JobState.FAILED -> stringResource(R.string.st_failed)
                    JobState.CANCELLED -> stringResource(R.string.st_cancelled)
                }
                Text(status, style = MaterialTheme.typography.bodySmall, color = if (j.state == JobState.FAILED) KnColors.Danger else KnColors.Muted)
            }
            when (j.state) {
                JobState.RUNNING -> IconButton(onClick = { TransferQueue.pause(j.id) }) { Icon(Icons.Outlined.Pause, null, tint = KnColors.Turquoise) }
                JobState.QUEUED -> IconButton(onClick = { TransferQueue.pause(j.id) }) { Icon(Icons.Outlined.Pause, null, tint = KnColors.Muted) }
                JobState.PAUSED -> IconButton(onClick = { TransferQueue.resume(j.id) }) { Icon(Icons.Outlined.PlayArrow, null, tint = KnColors.Turquoise) }
                else -> IconButton(onClick = { TransferQueue.retry(j.id) }) { Icon(Icons.Outlined.Refresh, null, tint = KnColors.Turquoise) }
            }
            IconButton(onClick = { if (j.finished) TransferQueue.remove(j.id) else TransferQueue.cancel(j.id) }) {
                Icon(Icons.Outlined.Close, null, tint = KnColors.Muted)
            }
        }
        if (!j.finished) {
            Spacer(Modifier.height(6.dp))
            if (j.totalBytes > 0) LinearProgressIndicator(progress = { j.fraction }, color = KnColors.Turquoise, trackColor = KnColors.Track, modifier = Modifier.fillMaxWidth())
            else LinearProgressIndicator(color = KnColors.Turquoise, trackColor = KnColors.Track, modifier = Modifier.fillMaxWidth())
            if (j.current.isNotEmpty()) Text(j.current, style = MaterialTheme.typography.labelSmall, color = KnColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
        }
        j.error?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = KnColors.Danger, maxLines = 3, modifier = Modifier.padding(top = 4.dp)) }
    }
}

// ------------------------------------------------------------------ Sync

@Composable
private fun SyncTab() {
    val tasks by SyncStore.tasks.collectAsStateWithLifecycle()
    val servers by SmbStore.servers.collectAsStateWithLifecycle()
    val progress by SyncEngine.progress.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<SyncTask?>(null) }
    var showDialog by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Text(stringResource(R.string.sync_hint), style = MaterialTheme.typography.bodySmall, color = KnColors.Muted)
        Spacer(Modifier.height(10.dp))
        tasks.forEach { t ->
            val srv = servers.firstOrNull { it.id == t.serverId }
            Column(Modifier.fillMaxWidth().padding(bottom = 8.dp).knCard(radius = 14.dp).padding(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(t.name, style = MaterialTheme.typography.bodyLarge)
                        val arrow = when (t.dir) { SyncDir.UP -> "→"; SyncDir.DOWN -> "←"; SyncDir.BOTH -> "↔" }
                        Text(
                            "${t.localDir.removePrefix(Environment.getExternalStorageDirectory().absolutePath)} $arrow ${srv?.title ?: "?"}/${t.remoteDir}",
                            style = MaterialTheme.typography.bodySmall, color = KnColors.Muted, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(onClick = { SyncScheduler.runNow(t) }, enabled = progress[t.id] == null) { Icon(Icons.Outlined.Sync, null, tint = KnColors.Turquoise) }
                    IconButton(onClick = { editing = t; showDialog = true }) { Icon(Icons.Outlined.Edit, null, tint = KnColors.Muted) }
                    IconButton(onClick = { SyncStore.remove(t.id) }) { Icon(Icons.Outlined.Delete, null, tint = KnColors.Muted) }
                }
                val every = if (t.everyHours > 0) stringResource(R.string.sync_every_n, t.everyHours) else stringResource(R.string.sync_manual)
                val last = if (t.lastRun > 0) DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(t.lastRun)) + "  " + t.lastResult else stringResource(R.string.sync_never)
                Text(progress[t.id]?.let { stringResource(R.string.sync_running) + " " + it } ?: last, style = MaterialTheme.typography.labelMedium, color = KnColors.Turquoise)
                Text(
                    every + (if (t.wifiOnly) " · Wi-Fi" else "") + (if (t.chargingOnly) " · ⚡" else ""),
                    style = MaterialTheme.typography.labelSmall, color = KnColors.Muted,
                )
            }
        }
        Button(
            onClick = { editing = null; showDialog = true }, enabled = servers.isNotEmpty(),
            colors = ButtonDefaults.buttonColors(containerColor = KnColors.Turquoise, contentColor = KnColors.Background),
        ) { Icon(Icons.Outlined.Add, null); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.sync_add)) }
        if (servers.isEmpty()) Text(stringResource(R.string.sync_need_server), style = MaterialTheme.typography.bodySmall, color = KnColors.Muted, modifier = Modifier.padding(top = 6.dp))
    }
    if (showDialog) SyncDialog(editing, servers, onDismiss = { showDialog = false }) { t -> showDialog = false; SyncStore.upsert(t) }
}

@Composable
private fun Chip(text: String, on: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.padding(end = 6.dp, bottom = 6.dp).clip(RoundedCornerShape(10.dp)).background(if (on) KnColors.Turquoise else KnColors.CardHigh)
            .clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 7.dp),
    ) { Text(text, style = MaterialTheme.typography.labelMedium, color = if (on) KnColors.Background else KnColors.Text) }
}

@Composable
private fun SyncDialog(initial: SyncTask?, servers: List<com.kn.explorer.data.smb.SmbServer>, onDismiss: () -> Unit, onSave: (SyncTask) -> Unit) {
    val root = Environment.getExternalStorageDirectory().absolutePath
    val presets = listOf("DCIM", "Pictures", "Download", "Documents", "Music", "Movies")
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var local by remember { mutableStateOf(initial?.localDir?.removePrefix("$root/") ?: "DCIM/Camera") }
    var serverId by remember { mutableStateOf(initial?.serverId ?: servers.firstOrNull()?.id ?: "") }
    var share by remember { mutableStateOf(initial?.share ?: "") }
    var remote by remember { mutableStateOf(initial?.remoteDir ?: "") }
    var dir by remember { mutableStateOf(initial?.dir ?: SyncDir.UP) }
    var wifi by remember { mutableStateOf(initial?.wifiOnly ?: true) }
    var charging by remember { mutableStateOf(initial?.chargingOnly ?: false) }
    var every by remember { mutableIntStateOf(initial?.everyHours ?: 0) }
    val srv = servers.firstOrNull { it.id == serverId }
    val effShare = if (srv != null && srv.type != "smb") Smb.ROOT_SHARE else share
    val colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = KnColors.Turquoise, cursorColor = KnColors.Turquoise, focusedLabelColor = KnColors.Turquoise)
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = KnColors.Sheet,
        title = { Text(stringResource(R.string.sync_add)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(name, { name = it }, label = { Text(stringResource(R.string.smb_label)) }, singleLine = true, colors = colors, modifier = Modifier.fillMaxWidth())
                Text(stringResource(R.string.sync_phone_folder), style = MaterialTheme.typography.labelMedium, color = KnColors.Muted, modifier = Modifier.padding(top = 8.dp))
                Row(Modifier.horizontalScroll(rememberScrollState())) { presets.forEach { p -> Chip(p, local == p) { local = p } } }
                OutlinedTextField(local, { local = it.trim('/') }, singleLine = true, colors = colors, modifier = Modifier.fillMaxWidth())
                Text(stringResource(R.string.sync_server), style = MaterialTheme.typography.labelMedium, color = KnColors.Muted, modifier = Modifier.padding(top = 8.dp))
                Row(Modifier.horizontalScroll(rememberScrollState())) { servers.forEach { s -> Chip(s.title, serverId == s.id) { serverId = s.id } } }
                if (srv?.type == "smb") OutlinedTextField(share, { share = it.trim('/', '\\') }, label = { Text(stringResource(R.string.sync_share)) }, singleLine = true, colors = colors, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(remote, { remote = it.trim('/') }, label = { Text(stringResource(R.string.sync_remote_folder)) }, singleLine = true, colors = colors, modifier = Modifier.fillMaxWidth())
                Text(stringResource(R.string.sync_direction), style = MaterialTheme.typography.labelMedium, color = KnColors.Muted, modifier = Modifier.padding(top = 8.dp))
                Row {
                    Chip(stringResource(R.string.sync_up), dir == SyncDir.UP) { dir = SyncDir.UP }
                    Chip(stringResource(R.string.sync_down), dir == SyncDir.DOWN) { dir = SyncDir.DOWN }
                    Chip(stringResource(R.string.sync_both), dir == SyncDir.BOTH) { dir = SyncDir.BOTH }
                }
                Text(stringResource(R.string.sync_when), style = MaterialTheme.typography.labelMedium, color = KnColors.Muted)
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    Chip(stringResource(R.string.sync_manual), every == 0) { every = 0 }
                    listOf(1, 6, 12, 24).forEach { h -> Chip(stringResource(R.string.sync_every_n, h), every == h) { every = h } }
                }
                Row(Modifier.fillMaxWidth().clickable { wifi = !wifi }, verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(wifi, { wifi = it }, colors = CheckboxDefaults.colors(checkedColor = KnColors.Turquoise, checkmarkColor = KnColors.Background))
                    Text(stringResource(R.string.sync_wifi_only))
                }
                Row(Modifier.fillMaxWidth().clickable { charging = !charging }, verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(charging, { charging = it }, colors = CheckboxDefaults.colors(checkedColor = KnColors.Turquoise, checkmarkColor = KnColors.Background))
                    Text(stringResource(R.string.sync_charging_only))
                }
                Text(stringResource(R.string.sync_safe), style = MaterialTheme.typography.bodySmall, color = KnColors.Muted)
            }
        },
        confirmButton = {
            Button(
                enabled = serverId.isNotEmpty() && local.isNotBlank() && effShare.isNotBlank(),
                onClick = {
                    onSave(
                        (initial ?: SyncTask(name = "", localDir = "", serverId = "", share = "", remoteDir = "")).copy(
                            name = name.ifBlank { local.substringAfterLast('/') }, localDir = "$root/$local", serverId = serverId, share = effShare,
                            remoteDir = remote, dir = dir, wifiOnly = wifi, chargingOnly = charging, everyHours = every,
                        )
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = KnColors.Turquoise, contentColor = KnColors.Background),
            ) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel), color = KnColors.Muted) } },
    )
}

// ------------------------------------------------------------------ Offline

@Composable
private fun OfflineTab() {
    val items by OfflineStore.items.collectAsStateWithLifecycle()
    val servers by SmbStore.servers.collectAsStateWithLifecycle()
    val jobs by TransferQueue.jobs.collectAsStateWithLifecycle()
    val busy = jobs.any { !it.finished }
    val title = stringResource(R.string.offline_update_title)
    val used = remember(items, busy) { OfflineStore.sizeOnPhone() }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Text(stringResource(R.string.offline_hint), style = MaterialTheme.typography.bodySmall, color = KnColors.Muted)
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.offline_used, size(used)), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            TextButton(onClick = { OfflineStore.refreshAll(title) }, enabled = items.isNotEmpty() && !busy) {
                Icon(Icons.Outlined.Refresh, null, tint = KnColors.Turquoise); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.offline_update), color = KnColors.Turquoise)
            }
        }
        if (items.isEmpty()) Text(stringResource(R.string.offline_empty), color = KnColors.Muted, modifier = Modifier.padding(top = 16.dp))
        items.forEach { it ->
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp).knCard(radius = 14.dp).padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(it.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${servers.firstOrNull { s -> s.id == it.serverId }?.title ?: "?"} › ${it.share}/${it.path}", style = MaterialTheme.typography.bodySmall, color = KnColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                IconButton(onClick = { OfflineStore.unpin(it) }) { Icon(Icons.Outlined.Delete, null, tint = KnColors.Muted) }
            }
        }
    }
}
