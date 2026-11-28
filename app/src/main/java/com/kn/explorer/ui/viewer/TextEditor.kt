package com.kn.explorer.ui.viewer

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.automirrored.outlined.Redo
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kn.explorer.R
import com.kn.explorer.data.ViewerPrefs
import com.kn.explorer.ui.common.Help
import com.kn.explorer.ui.common.HelpButton
import com.kn.explorer.ui.theme.KnColors
import com.kn.explorer.util.FileOpener
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private const val MAX_BYTES = 1_000_000L

/** Text and code editor: syntax colours, find and replace, undo, line numbers, safe save. */
@Composable
fun TextEditor(file: File, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var loading by remember { mutableStateOf(true) }
    var tooBig by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var value by remember { mutableStateOf(TextFieldValue("")) }
    var original by remember { mutableStateOf("") }
    var crlf by remember { mutableStateOf(false) }
    val undo = remember { ArrayDeque<TextFieldValue>() }
    val redo = remember { ArrayDeque<TextFieldValue>() }
    var lastPush by remember { mutableStateOf(0L) }
    var wrap by remember { mutableStateOf(ViewerPrefs.wrap(context)) }
    var lines by remember { mutableStateOf(ViewerPrefs.lineNumbers(context)) }
    var font by remember { mutableIntStateOf(ViewerPrefs.fontSp(context)) }
    var menu by remember { mutableStateOf(false) }
    var find by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var replace by remember { mutableStateOf("") }
    var askLeave by remember { mutableStateOf(false) }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val vScroll = rememberScrollState()
    val readOnly = !file.canWrite()
    val dirty = value.text != original

    LaunchedEffect(file) {
        withContext(Dispatchers.IO) {
            try {
                if (file.length() > MAX_BYTES) { tooBig = true } else {
                    val raw = file.readText(Charsets.UTF_8)
                    crlf = raw.contains("\r\n")
                    val t = raw.replace("\r\n", "\n")
                    original = t; value = TextFieldValue(t)
                }
            } catch (e: Throwable) { error = e.message ?: e.javaClass.simpleName }
        }
        loading = false
    }

    fun change(v: TextFieldValue) {
        if (v.text != value.text) {
            val now = System.currentTimeMillis()
            if (now - lastPush > 700 || undo.isEmpty()) { undo.addLast(value); if (undo.size > 100) undo.removeFirst() }
            lastPush = now; redo.clear()
        }
        value = v
    }

    fun save(after: (() -> Unit)? = null) {
        scope.launch {
            val text = value.text
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val out = if (crlf) text.replace("\n", "\r\n") else text
                    val tmp = File(file.parentFile, file.name + ".kn-tmp")
                    tmp.writeText(out, Charsets.UTF_8)
                    if (!tmp.renameTo(file)) { file.writeText(out, Charsets.UTF_8); tmp.delete() }
                }.isSuccess
            }
            if (ok) { original = text; Toast.makeText(context, R.string.ed_saved, Toast.LENGTH_SHORT).show(); after?.invoke() }
            else Toast.makeText(context, R.string.ed_save_failed, Toast.LENGTH_LONG).show()
        }
    }

    fun jumpTo(start: Int, end: Int) {
        value = value.copy(selection = TextRange(start, end))
        val l = layout ?: return
        val line = l.getLineForOffset(start.coerceIn(0, value.text.length))
        scope.launch { vScroll.animateScrollTo((l.getLineTop(line) - 160).toInt().coerceAtLeast(0)) }
    }
    fun findNext(forward: Boolean) {
        if (query.isEmpty()) return
        val t = value.text
        val from = if (forward) value.selection.max else value.selection.min - 1
        var i = if (forward) t.indexOf(query, from.coerceAtLeast(0), true) else if (from >= 0) t.lastIndexOf(query, from, true) else -1
        if (i < 0) i = if (forward) t.indexOf(query, 0, true) else t.lastIndexOf(query, ignoreCase = true)
        if (i < 0) Toast.makeText(context, R.string.ed_no_match, Toast.LENGTH_SHORT).show() else jumpTo(i, i + query.length)
    }
    fun replaceOne() {
        val sel = value.selection
        if (query.isNotEmpty() && sel.length == query.length && value.text.substring(sel.min, sel.max).equals(query, true)) {
            val nt = value.text.replaceRange(sel.min, sel.max, replace)
            change(TextFieldValue(nt, TextRange(sel.min + replace.length)))
        }
        findNext(true)
    }
    fun replaceAll() {
        if (query.isEmpty()) return
        val n = Regex(Regex.escape(query), RegexOption.IGNORE_CASE).findAll(value.text).count()
        change(TextFieldValue(value.text.replace(Regex(Regex.escape(query), RegexOption.IGNORE_CASE), Regex.escapeReplacement(replace))))
        Toast.makeText(context, context.getString(R.string.ed_replaced, n), Toast.LENGTH_SHORT).show()
    }

    val close = { if (dirty) askLeave = true else onClose() }
    BackHandler(true) { if (find) find = false else close() }

    Column(Modifier.fillMaxSize().background(KnColors.Background).imePadding()) {
        ViewerBar(
            title = file.name + if (dirty) " •" else "",
            subtitle = if (readOnly) stringResource(R.string.ed_readonly) else null,
            onBack = close,
        ) {
            if (!tooBig && error == null) {
                IconButton(onClick = { undo.removeLastOrNull()?.let { redo.addLast(value); value = it } }, enabled = undo.isNotEmpty() && !readOnly) {
                    Icon(Icons.AutoMirrored.Outlined.Undo, stringResource(R.string.ed_undo))
                }
                IconButton(onClick = { redo.removeLastOrNull()?.let { undo.addLast(value); value = it } }, enabled = redo.isNotEmpty() && !readOnly) {
                    Icon(Icons.AutoMirrored.Outlined.Redo, stringResource(R.string.ed_redo))
                }
                IconButton(onClick = { find = !find }) { Icon(Icons.Outlined.Search, stringResource(R.string.ed_find), tint = if (find) KnColors.Turquoise else KnColors.Text) }
                IconButton(onClick = { save() }, enabled = dirty && !readOnly) { Icon(Icons.Outlined.Save, stringResource(R.string.save), tint = if (dirty && !readOnly) KnColors.Turquoise else KnColors.Muted) }
            }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, null) }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, containerColor = KnColors.CardHigh) {
                    DropdownMenuItem(text = { Text((if (wrap) "✓ " else "") + stringResource(R.string.ed_wrap)) }, onClick = { wrap = !wrap; ViewerPrefs.setWrap(context, wrap) })
                    DropdownMenuItem(text = { Text((if (lines) "✓ " else "") + stringResource(R.string.ed_line_numbers)) }, onClick = { lines = !lines; ViewerPrefs.setLineNumbers(context, lines) })
                    DropdownMenuItem(text = { Text(stringResource(R.string.ed_font_up, font)) }, onClick = { font = (font + 1).coerceAtMost(24); ViewerPrefs.setFontSp(context, font) })
                    DropdownMenuItem(text = { Text(stringResource(R.string.ed_font_down, font)) }, onClick = { font = (font - 1).coerceAtLeast(10); ViewerPrefs.setFontSp(context, font) })
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.open_with)) },
                        leadingIcon = { Icon(Icons.AutoMirrored.Outlined.OpenInNew, null) },
                        onClick = { menu = false; FileOpener.openExternal(context, file) },
                    )
                }
            }
            HelpButton(Help.EDITOR)
        }

        if (find) {
            Column(Modifier.fillMaxWidth().background(KnColors.TopBar).padding(horizontal = 10.dp, vertical = 6.dp)) {
                val colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = KnColors.Turquoise, cursorColor = KnColors.Turquoise)
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    OutlinedTextField(query, { query = it }, placeholder = { Text(stringResource(R.string.ed_find_hint)) }, singleLine = true, colors = colors, modifier = Modifier.weight(1f))
                    TextButton(onClick = { findNext(false) }) { Text("◀", color = KnColors.Turquoise) }
                    TextButton(onClick = { findNext(true) }) { Text("▶", color = KnColors.Turquoise) }
                }
                if (!readOnly) Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    OutlinedTextField(replace, { replace = it }, placeholder = { Text(stringResource(R.string.ed_replace_hint)) }, singleLine = true, colors = colors, modifier = Modifier.weight(1f))
                    TextButton(onClick = { replaceOne() }) { Text(stringResource(R.string.ed_replace), color = KnColors.Turquoise) }
                    TextButton(onClick = { replaceAll() }) { Text(stringResource(R.string.ed_replace_all), color = KnColors.Turquoise) }
                }
            }
        }

        when {
            loading -> Box(Modifier.fillMaxSize()) { androidx.compose.material3.CircularProgressIndicator(color = KnColors.Turquoise, modifier = Modifier.padding(24.dp)) }
            tooBig || error != null -> Column(Modifier.fillMaxSize().padding(24.dp)) {
                Text(if (tooBig) stringResource(R.string.ed_too_big) else error ?: "", color = KnColors.Muted)
                Spacer(Modifier.height(12.dp))
                TextButton(onClick = { FileOpener.openExternal(context, file) }) { Text(stringResource(R.string.open_with), color = KnColors.Turquoise) }
            }
            else -> {
                val ext = file.extension.lowercase()
                val transform = remember(ext) { SyntaxTransformation(ext) }
                val style = TextStyle(fontFamily = FontFamily.Monospace, fontSize = font.sp, lineHeight = (font * 1.45f).sp, color = KnColors.Text)
                val lineCount = remember(value.text) { value.text.count { it == '\n' } + 1 }
                Row(Modifier.fillMaxSize().verticalScroll(vScroll).navigationBarsPadding()) {
                    if (lines && !wrap) {
                        Text(
                            (1..lineCount).joinToString("\n"),
                            style = style.copy(color = KnColors.Muted, textAlign = androidx.compose.ui.text.style.TextAlign.End),
                            modifier = Modifier.background(KnColors.TopBar).padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 120.dp),
                        )
                    }
                    val field: @Composable (Modifier) -> Unit = { m ->
                        BasicTextField(
                            value = value, onValueChange = { change(it) }, readOnly = readOnly,
                            textStyle = style, cursorBrush = SolidColor(KnColors.Turquoise), visualTransformation = transform,
                            softWrap = wrap, onTextLayout = { layout = it },
                            modifier = m.padding(start = 10.dp, end = 14.dp, top = 8.dp, bottom = 120.dp),
                        )
                    }
                    if (wrap) field(Modifier.weight(1f)) else Box(Modifier.weight(1f).horizontalScroll(rememberScrollState())) { field(Modifier) }
                }
            }
        }
    }

    if (askLeave) {
        AlertDialog(
            onDismissRequest = { askLeave = false }, containerColor = KnColors.Card,
            title = { Text(stringResource(R.string.ed_unsaved_title)) },
            text = { Text(stringResource(R.string.ed_unsaved_msg, file.name)) },
            confirmButton = { TextButton(onClick = { askLeave = false; save { onClose() } }) { Text(stringResource(R.string.save), color = KnColors.Turquoise) } },
            dismissButton = {
                Row {
                    TextButton(onClick = { askLeave = false }) { Text(stringResource(R.string.cancel), color = KnColors.Muted) }
                    TextButton(onClick = { askLeave = false; onClose() }) { Text(stringResource(R.string.ed_discard), color = KnColors.Danger) }
                }
            },
        )
    }
}
