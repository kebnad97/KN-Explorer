package com.kn.explorer.ui.browser

import android.content.ClipData
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import com.kn.explorer.data.ArchiveFormat
import android.content.ClipboardManager
import android.content.Context
import android.text.format.DateFormat
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.kn.explorer.R
import com.kn.explorer.data.FileOps
import com.kn.explorer.data.Measure
import com.kn.explorer.ui.theme.KnColors
import com.kn.explorer.util.FileOpener
import com.kn.explorer.util.formatSize
import kotlinx.coroutines.launch
import java.io.File
import java.util.Date

@Composable
fun DeleteDialog(count: Int, onConfirm: (permanent: Boolean) -> Unit, onDismiss: () -> Unit) {
    var permanent by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = KnColors.Sheet,
        title = { Text(stringResource(if (permanent) R.string.delete_title_forever else R.string.delete_title_bin, count)) },
        text = {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable { permanent = !permanent },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(
                    checked = permanent,
                    onCheckedChange = { permanent = it },
                    colors = CheckboxDefaults.colors(checkedColor = KnColors.Danger, checkmarkColor = KnColors.Background),
                )
                Text(stringResource(R.string.delete_permanently), style = MaterialTheme.typography.bodyMedium)
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(permanent) }) {
                Text(stringResource(R.string.action_delete), color = KnColors.Danger)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel), color = KnColors.Muted) } },
    )
}

/** Used for both "Rename" and "New folder". Pre-selects the name without its extension. */
@Composable
fun NameDialog(title: String, initial: String, isDirectory: Boolean, onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    val dot = initial.lastIndexOf('.')
    val selEnd = if (!isDirectory && dot > 0) dot else initial.length
    var value by remember { mutableStateOf(TextFieldValue(initial, TextRange(0, selEnd))) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = KnColors.Sheet,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = value,
                onValueChange = { value = it },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { onConfirm(value.text) }),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = KnColors.Turquoise,
                    cursorColor = KnColors.Turquoise,
                ),
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
        },
        confirmButton = { TextButton(onClick = { onConfirm(value.text) }) { Text(stringResource(R.string.ok), color = KnColors.Turquoise) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel), color = KnColors.Muted) } },
    )
}

@Composable
fun ProgressDialog(label: String, fraction: Float, onCancel: () -> Unit) {
    AlertDialog(
        onDismissRequest = {},
        containerColor = KnColors.Sheet,
        title = { Text(label) },
        text = {
            Column {
                LinearProgressIndicator(
                    progress = { fraction },
                    color = KnColors.Turquoise,
                    trackColor = KnColors.Track,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                Text("${(fraction * 100).toInt()} %", style = MaterialTheme.typography.bodySmall, color = KnColors.Muted)
            }
        },
        confirmButton = { TextButton(onClick = onCancel) { Text(stringResource(R.string.cancel), color = KnColors.Muted) } },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PropertiesSheet(files: List<File>, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var measure by remember { mutableStateOf<Measure?>(null) }
    var md5 by remember { mutableStateOf<String?>(null) }
    var sha by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(files) { measure = FileOps.measure(files) }

    val single = files.singleOrNull()
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = KnColors.Sheet,
    ) {
        Column(Modifier.padding(horizontal = 20.dp).navigationBarsPadding().padding(bottom = 20.dp)) {
            Text(stringResource(R.string.action_properties), style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(12.dp))
            if (single != null) {
                PropRow(stringResource(R.string.prop_name), single.name)
                PropRow(stringResource(R.string.prop_location), single.parent ?: "")
                PropRow(
                    stringResource(R.string.prop_type),
                    if (single.isDirectory) stringResource(R.string.prop_folder) else FileOpener.mimeOf(single),
                )
                PropRow(
                    stringResource(R.string.prop_modified),
                    DateFormat.getMediumDateFormat(context).format(Date(single.lastModified())) + " " +
                        DateFormat.getTimeFormat(context).format(Date(single.lastModified())),
                )
            } else {
                PropRow(stringResource(R.string.prop_selection), stringResource(R.string.prop_n_items, files.size))
            }
            val m = measure
            PropRow(
                stringResource(R.string.prop_size),
                m?.let { "${context.formatSize(it.bytes)} (${"%,d".format(it.bytes)} B)" } ?: "…",
            )
            if (m != null && (m.folders > 0 || files.size > 1)) {
                PropRow(stringResource(R.string.prop_contains), stringResource(R.string.prop_contains_value, m.files, m.folders))
            }
            if (single != null && single.isFile) {
                Spacer(Modifier.height(8.dp))
                HashRow("MD5", md5) {
                    md5 = "…"
                    scope.launch { md5 = runCatching { FileOps.checksum(single, "MD5") }.getOrDefault("—") }
                }
                HashRow("SHA-256", sha) {
                    sha = "…"
                    scope.launch { sha = runCatching { FileOps.checksum(single, "SHA-256") }.getOrDefault("—") }
                }
            }
        }
    }
}

@Composable
private fun PropRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = KnColors.Muted, modifier = Modifier.width(96.dp))
        Text(value, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
    }
}

/** Tap "Calculate", then tap the hash to copy it. */
@Composable
private fun HashRow(label: String, value: String?, onCompute: () -> Unit) {
    val context = LocalContext.current
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
            .clickable {
                if (value == null) onCompute()
                else if (value.length > 8) copyText(context, label, value)
            }
            .padding(vertical = 8.dp),
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = KnColors.Muted, modifier = Modifier.width(96.dp))
        Text(
            value ?: stringResource(R.string.prop_calculate),
            style = MaterialTheme.typography.bodySmall,
            color = if (value == null) KnColors.Turquoise else KnColors.Text,
            modifier = Modifier.weight(1f),
        )
    }
}

private fun copyText(context: Context, label: String, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText(label, text))
    Toast.makeText(context, R.string.copied, Toast.LENGTH_SHORT).show()
}

/** Asks for an archive password. Shows an error line after a wrong attempt. */
@Composable
fun PasswordDialog(wrong: Boolean, onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    var value by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = KnColors.Sheet,
        title = { Text(stringResource(R.string.archive_password_title)) },
        text = {
            Column {
                OutlinedTextField(
                    value = value,
                    onValueChange = { value = it },
                    singleLine = true,
                    isError = wrong,
                    visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { if (value.isNotEmpty()) onConfirm(value) }),
                    trailingIcon = {
                        IconButton(onClick = { visible = !visible }) {
                            Icon(if (visible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility, null, tint = KnColors.Muted)
                        }
                    },
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = KnColors.Turquoise, cursorColor = KnColors.Turquoise),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                )
                if (wrong) {
                    Spacer(Modifier.height(6.dp))
                    Text(stringResource(R.string.archive_password_wrong), color = KnColors.Danger, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { if (value.isNotEmpty()) onConfirm(value) }) { Text(stringResource(R.string.ok), color = KnColors.Turquoise) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel), color = KnColors.Muted) } },
    )
}

/** Name, format (ZIP / 7z / TAR.GZ) and optional password (ZIP only). */
@Composable
fun CreateArchiveDialog(
    defaultName: String,
    onConfirm: (name: String, format: ArchiveFormat, password: String?) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf(TextFieldValue(defaultName, TextRange(0, defaultName.length))) }
    var format by remember { mutableStateOf(ArchiveFormat.ZIP) }
    var usePassword by remember { mutableStateOf(false) }
    var password by remember { mutableStateOf("") }
    val fieldColors = OutlinedTextFieldDefaults.colors(focusedBorderColor = KnColors.Turquoise, cursorColor = KnColors.Turquoise)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = KnColors.Sheet,
        title = { Text(stringResource(R.string.create_archive)) },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    label = { Text(stringResource(R.string.prop_name)) },
                    suffix = { Text(".${format.extension}", color = KnColors.Muted) },
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ArchiveFormat.entries.forEach { f ->
                        val sel = f == format
                        Text(
                            f.extension.uppercase(),
                            style = MaterialTheme.typography.labelMedium,
                            color = if (sel) KnColors.Turquoise else KnColors.Text,
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (sel) KnColors.TurquoiseDim else KnColors.Background)
                                .border(1.dp, if (sel) KnColors.TurquoiseBorder else KnColors.Border, RoundedCornerShape(14.dp))
                                .clickable { format = f; if (f != ArchiveFormat.ZIP) usePassword = false }
                                .padding(horizontal = 14.dp, vertical = 7.dp),
                        )
                    }
                }
                if (format == ArchiveFormat.ZIP) {
                    Spacer(Modifier.height(8.dp))
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable { usePassword = !usePassword },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = usePassword,
                            onCheckedChange = { usePassword = it },
                            colors = CheckboxDefaults.colors(checkedColor = KnColors.Turquoise, checkmarkColor = KnColors.Background),
                        )
                        Text(stringResource(R.string.archive_protect), style = MaterialTheme.typography.bodyMedium)
                    }
                    if (usePassword) {
                        OutlinedTextField(
                            value = password,
                            onValueChange = { password = it },
                            singleLine = true,
                            label = { Text(stringResource(R.string.archive_password_title)) },
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            colors = fieldColors,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onConfirm(name.text, format, if (usePassword && password.isNotEmpty()) password else null)
            }) { Text(stringResource(R.string.action_zip), color = KnColors.Turquoise) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel), color = KnColors.Muted) } },
    )
}
