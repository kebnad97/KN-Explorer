package com.kn.explorer.ui.settings

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kn.explorer.R
import com.kn.explorer.data.Backup
import com.kn.explorer.data.HomePrefs
import com.kn.explorer.ui.theme.KnColors
import com.kn.explorer.ui.tools.Pill
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Settings card: how open tabs are shown (Auto / Drawer / Side rail). */
@Composable
fun TabsStyleSetting() {
    val style by HomePrefs.tabsStyle.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(KnColors.Card).padding(16.dp)) {
        Text(stringResource(R.string.tabs_style), style = MaterialTheme.typography.bodyMedium)
        Text(stringResource(R.string.tabs_style_desc), style = MaterialTheme.typography.bodySmall, color = KnColors.Muted)
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill(stringResource(R.string.tabs_style_auto), style == 0) { HomePrefs.setTabsStyle(0) }
            Pill(stringResource(R.string.tabs_style_drawer), style == 1) { HomePrefs.setTabsStyle(1) }
            Pill(stringResource(R.string.tabs_style_rail), style == 2) { HomePrefs.setTabsStyle(2) }
        }
    }
}

/** Settings card: export and restore the settings as a JSON file. */
@Composable
fun BackupSetting() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var restartAsk by remember { mutableStateOf(false) }

    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            val ok = Backup.export(context, uri)
            Toast.makeText(context, if (ok) R.string.backup_done else R.string.backup_failed, Toast.LENGTH_SHORT).show()
        }
    }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            if (Backup.import(context, uri)) restartAsk = true
            else Toast.makeText(context, R.string.backup_invalid, Toast.LENGTH_LONG).show()
        }
    }

    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(KnColors.Card)) {
        BackupRow(Icons.Outlined.FileUpload, stringResource(R.string.backup_export), stringResource(R.string.backup_export_desc)) {
            val stamp = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
            exporter.launch("kn-explorer-backup-$stamp.json")
        }
        BackupRow(Icons.Outlined.FileDownload, stringResource(R.string.backup_import), stringResource(R.string.backup_import_desc)) {
            importer.launch(arrayOf("application/json", "text/plain", "*/*"))
        }
        Text(
            stringResource(R.string.backup_note), style = MaterialTheme.typography.bodySmall, color = KnColors.Muted,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
        )
    }

    if (restartAsk) {
        AlertDialog(
            onDismissRequest = { restartAsk = false },
            containerColor = KnColors.Sheet,
            title = { Text(stringResource(R.string.restore_title)) },
            text = { Text(stringResource(R.string.restore_text)) },
            confirmButton = {
                TextButton(onClick = {
                    val intent = context.packageManager.getLaunchIntentForPackage(context.packageName)
                    if (intent != null) {
                        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                        context.startActivity(intent)
                    }
                    Runtime.getRuntime().exit(0)
                }) { Text(stringResource(R.string.restore_restart), color = KnColors.Turquoise) }
            },
            dismissButton = {
                TextButton(onClick = { restartAsk = false }) { Text(stringResource(R.string.restore_later), color = KnColors.Muted) }
            },
        )
    }
}

@Composable
private fun BackupRow(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, desc: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = KnColors.Turquoise, modifier = Modifier.size(24.dp))
        Column(Modifier.weight(1f).padding(start = 16.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            Text(desc, style = MaterialTheme.typography.bodySmall, color = KnColors.Muted)
        }
    }
}
