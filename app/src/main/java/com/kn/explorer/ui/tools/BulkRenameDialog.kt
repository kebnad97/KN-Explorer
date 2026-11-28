package com.kn.explorer.ui.tools

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kn.explorer.R
import com.kn.explorer.data.FileOps
import com.kn.explorer.ui.theme.KnColors
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Rename many files at once: pattern with {name} {n} {date}, plus find and replace. */
@Composable
fun BulkRenameDialog(files: List<File>, onConfirm: (List<Pair<File, String>>) -> Unit, onDismiss: () -> Unit) {
    var pattern by remember { mutableStateOf("{name}") }
    var find by remember { mutableStateOf("") }
    var repl by remember { mutableStateOf("") }
    var start by remember { mutableStateOf("1") }
    val fmt = remember { SimpleDateFormat("yyyyMMdd", Locale.US) }

    val plan = files.mapIndexed { i, f ->
        val base = if (f.isDirectory) f.name else f.nameWithoutExtension
        val ext = if (f.isDirectory || f.extension.isEmpty()) "" else "." + f.extension
        val n = (start.toIntOrNull() ?: 1) + i
        var s = pattern.replace("{name}", base).replace("{n}", n.toString().padStart(3, '0')).replace("{date}", fmt.format(Date(f.lastModified())))
        if (find.isNotEmpty()) s = s.replace(find, repl)
        f to (s + ext)
    }
    val names = plan.map { it.second }
    val bad = plan.any { (_, n) -> FileOps.validateName(n) != null } || names.toSet().size != names.size
    val changed = plan.filter { it.first.name != it.second }

    AlertDialog(
        onDismissRequest = onDismiss, containerColor = KnColors.Sheet,
        title = { Text(stringResource(R.string.bulk_title, files.size)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(pattern, { pattern = it }, singleLine = true, label = { Text(stringResource(R.string.bulk_pattern)) }, modifier = Modifier.fillMaxWidth())
                Text(stringResource(R.string.bulk_tokens), color = KnColors.Muted, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp))
                Row(Modifier.padding(top = 8.dp)) {
                    OutlinedTextField(find, { find = it }, singleLine = true, label = { Text(stringResource(R.string.bulk_find)) }, modifier = Modifier.weight(1f))
                    OutlinedTextField(repl, { repl = it }, singleLine = true, label = { Text(stringResource(R.string.bulk_replace)) }, modifier = Modifier.weight(1f).padding(start = 8.dp))
                }
                OutlinedTextField(start, { start = it.filter(Char::isDigit).take(5) }, singleLine = true, label = { Text(stringResource(R.string.bulk_start)) }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
                Text(stringResource(R.string.bulk_preview), color = KnColors.Muted, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 12.dp, bottom = 4.dp))
                plan.take(5).forEach { (f, n) ->
                    Text(f.name + "  →  " + n, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                }
                if (bad) Text(stringResource(R.string.bulk_conflict), color = KnColors.Danger, modifier = Modifier.padding(top = 8.dp))
            }
        },
        confirmButton = {
            TextButton(enabled = !bad && changed.isNotEmpty(), onClick = { onConfirm(changed) }) { Text(stringResource(R.string.bulk_apply), color = KnColors.Turquoise) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel), color = KnColors.Muted) } },
    )
}
