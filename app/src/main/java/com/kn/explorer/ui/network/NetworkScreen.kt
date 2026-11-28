package com.kn.explorer.ui.network

import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.Computer
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kn.explorer.R
import com.kn.explorer.data.smb.FoundHost
import com.kn.explorer.data.smb.NetScanner
import com.kn.explorer.data.smb.Smb
import com.kn.explorer.data.smb.SmbBookmark
import com.kn.explorer.data.smb.SmbServer
import com.kn.explorer.data.smb.SmbStore
import com.kn.explorer.ui.theme.KnColors
import com.kn.explorer.ui.theme.knCard
import com.kn.explorer.ui.theme.tint
import com.kn.explorer.web.WebAccess
import kotlinx.coroutines.launch

@Composable
fun NetworkScreen(onBack: () -> Unit, onGuide: () -> Unit, onOpen: (serverId: String, share: String?, path: String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { SmbStore.load(context) }
    val servers by SmbStore.servers.collectAsStateWithLifecycle()
    val bookmarks by SmbStore.bookmarks.collectAsStateWithLifecycle()

    var editing by remember { mutableStateOf<SmbServer?>(null) }
    var showEditor by remember { mutableStateOf(false) }
    var prefillPassword by remember { mutableStateOf("") }
    val link by com.kn.explorer.data.smb.SmbLink.pending.collectAsStateWithLifecycle()
    LaunchedEffect(link) {
        link?.let {
            editing = SmbServer(label = it.name, host = it.host, user = it.user, domain = it.domain)
            prefillPassword = it.pass
            showEditor = true
            com.kn.explorer.data.smb.SmbLink.consume()
        }
    }
    var scanning by remember { mutableStateOf(false) }
    val found = remember { mutableStateListOf<FoundHost>() }
    var scanned by remember { mutableStateOf(false) }

    fun scan() {
        val ip = WebAccess.localIp() ?: return
        scanning = true
        scanned = true
        found.clear()
        scope.launch {
            NetScanner.scan(ip) { h -> scope.launch { if (found.none { it.ip == h.ip }) found.add(h) } }
            scanning = false
        }
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().background(KnColors.TopBar).statusBarsPadding().padding(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, null) }
            Text(stringResource(R.string.smb_title), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            IconButton(onClick = { editing = null; showEditor = true }) { Icon(Icons.Outlined.Add, stringResource(R.string.smb_add)) }
        }

        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
            // ---- Guide ----
            Row(
                Modifier.fillMaxWidth().knCard(radius = 14.dp).clickable(onClick = onGuide).padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.AutoMirrored.Outlined.HelpOutline, null, tint = KnColors.Turquoise)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.guide_open), style = MaterialTheme.typography.titleSmall)
                    Text(stringResource(R.string.guide_open_sub), style = MaterialTheme.typography.bodySmall, color = KnColors.Muted)
                }
            }
            Spacer(Modifier.height(16.dp))
            // ---- Saved servers ----
            Text(stringResource(R.string.smb_servers), style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            if (servers.isEmpty()) {
                Text(stringResource(R.string.smb_no_servers), style = MaterialTheme.typography.bodySmall, color = KnColors.Muted)
            }
            servers.forEach { s ->
                ServerRow(
                    s,
                    onOpen = { onOpen(s.id, null, "") },
                    onEdit = { editing = s; showEditor = true },
                    onDelete = { SmbStore.remove(context, s.id) },
                )
                Spacer(Modifier.height(8.dp))
            }

            // ---- Pinned folders ----
            if (bookmarks.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                Text(stringResource(R.string.smb_pinned), style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                bookmarks.forEach { b -> PinnedRow(b, servers) { onOpen(b.serverId, b.share, b.path) } }
            }

            // ---- Scan ----
            Spacer(Modifier.height(20.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.smb_found), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                TextButton(onClick = { scan() }, enabled = !scanning) {
                    Icon(Icons.Outlined.Search, null, tint = KnColors.Turquoise)
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.smb_scan), color = KnColors.Turquoise)
                }
            }
            if (scanning) LinearProgressIndicator(color = KnColors.Turquoise, trackColor = KnColors.Track, modifier = Modifier.fillMaxWidth())
            if (!scanned) {
                Text(stringResource(R.string.smb_scan_hint), style = MaterialTheme.typography.bodySmall, color = KnColors.Muted)
            } else if (!scanning && found.isEmpty()) {
                Text(stringResource(R.string.smb_scan_none), style = MaterialTheme.typography.bodySmall, color = KnColors.Muted)
            }
            found.forEach { h ->
                val known = servers.any { it.host == h.ip || (h.name != null && it.host.equals(h.name, true)) }
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 4.dp).knCard(radius = 14.dp)
                        .clickable { editing = SmbServer(label = h.name ?: "", host = h.ip); showEditor = true }
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Outlined.Computer, null, tint = KnColors.Blue)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(h.name ?: h.ip, style = MaterialTheme.typography.bodyMedium)
                        Text(h.ip, style = MaterialTheme.typography.bodySmall, color = KnColors.Muted)
                    }
                    Text(
                        stringResource(if (known) R.string.smb_saved else R.string.smb_add),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (known) KnColors.Muted else KnColors.Turquoise,
                    )
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (showEditor) {
        ServerDialog(
            initial = editing,
            initialPassword = prefillPassword,
            onDismiss = { showEditor = false; prefillPassword = "" },
            onSaved = { saved -> showEditor = false; prefillPassword = ""; onOpen(saved.id, null, "") },
        )
    }
}

@Composable
private fun ServerRow(s: SmbServer, onOpen: () -> Unit, onEdit: () -> Unit, onDelete: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().knCard(radius = 14.dp).clickable(onClick = onOpen).padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(42.dp).clip(RoundedCornerShape(11.dp)).background(KnColors.Blue.tint()), contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.Computer, null, tint = KnColors.Blue)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(s.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                s.host + " · " + when {
                    s.guest -> stringResource(R.string.smb_guest)
                    s.user.isBlank() -> stringResource(R.string.smb_anonymous)
                    else -> s.user
                },
                style = MaterialTheme.typography.bodySmall, color = KnColors.Muted, maxLines = 1,
            )
        }
        Box {
            IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, null, tint = KnColors.Muted) }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, containerColor = KnColors.CardHigh) {
                DropdownMenuItem(text = { Text(stringResource(R.string.smb_edit)) }, leadingIcon = { Icon(Icons.Outlined.Edit, null) }, onClick = { menu = false; onEdit() })
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.action_delete), color = KnColors.Danger) },
                    leadingIcon = { Icon(Icons.Outlined.Delete, null, tint = KnColors.Danger) },
                    onClick = { menu = false; onDelete() },
                )
            }
        }
    }
}

@Composable
private fun PinnedRow(b: SmbBookmark, servers: List<SmbServer>, onClick: () -> Unit) {
    val server = servers.firstOrNull { it.id == b.serverId }
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp).knCard(radius = 14.dp).clickable(onClick = onClick).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.Bookmark, null, tint = KnColors.Turquoise)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(b.label, style = MaterialTheme.typography.bodyMedium)
            Text("${server?.title ?: "?"} › ${b.share}${if (b.path.isEmpty()) "" else "/" + b.path}", style = MaterialTheme.typography.bodySmall, color = KnColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Add or edit a server, with a "Test" button. */
@Composable
fun ServerDialog(initial: SmbServer?, onDismiss: () -> Unit, onSaved: (SmbServer) -> Unit, initialPassword: String = "") {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isEdit = initial != null && SmbStore.server(initial.id) != null
    var label by remember { mutableStateOf(initial?.label ?: "") }
    var host by remember { mutableStateOf(initial?.host ?: "") }
    var user by remember { mutableStateOf(initial?.user ?: "") }
    var password by remember { mutableStateOf(initialPassword) }
    var domain by remember { mutableStateOf(initial?.domain ?: "") }
    var guest by remember { mutableStateOf(initial?.guest ?: false) }
    var showPw by remember { mutableStateOf(false) }
    var testing by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    val colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = KnColors.Turquoise, cursorColor = KnColors.Turquoise, focusedLabelColor = KnColors.Turquoise)

    fun build() = (initial ?: SmbServer(label = "", host = "")).copy(
        label = label.trim(), host = host.trim().removePrefix("\\\\").removePrefix("smb://").trimEnd('/'),
        user = if (guest) "" else user.trim(), domain = domain.trim(), guest = guest,
    )
    // Blank password while editing = keep the saved one
    fun pwArg(): String? = if (guest) "" else if (isEdit && password.isEmpty()) null else password

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = KnColors.Card,
        title = { Text(stringResource(if (isEdit) R.string.smb_edit else R.string.smb_add_server)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(host, { host = it; result = null }, label = { Text(stringResource(R.string.smb_host)) }, placeholder = { Text("192.168.1.10") }, singleLine = true, colors = colors, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(label, { label = it }, label = { Text(stringResource(R.string.smb_label)) }, singleLine = true, colors = colors, modifier = Modifier.fillMaxWidth())
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable { guest = !guest; result = null }, verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(guest, { guest = it; result = null }, colors = CheckboxDefaults.colors(checkedColor = KnColors.Turquoise, checkmarkColor = KnColors.Background))
                    Text(stringResource(R.string.smb_guest_login), style = MaterialTheme.typography.bodyMedium)
                }
                if (!guest) {
                    OutlinedTextField(user, { user = it; result = null }, label = { Text(stringResource(R.string.smb_user)) }, singleLine = true, colors = colors, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(
                        password, { password = it; result = null },
                        label = { Text(stringResource(R.string.archive_password_title)) },
                        placeholder = { if (isEdit) Text(stringResource(R.string.smb_keep_password)) },
                        singleLine = true,
                        visualTransformation = if (showPw) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        trailingIcon = {
                            IconButton(onClick = { showPw = !showPw }) {
                                Icon(if (showPw) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility, null, tint = KnColors.Muted)
                            }
                        },
                        colors = colors, modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(domain, { domain = it }, label = { Text(stringResource(R.string.smb_domain)) }, singleLine = true, colors = colors, modifier = Modifier.fillMaxWidth())
                    Text(stringResource(R.string.smb_account_hint), style = MaterialTheme.typography.bodySmall, color = KnColors.Muted, modifier = Modifier.padding(top = 6.dp))
                }
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TextButton(
                        enabled = host.isNotBlank() && !testing,
                        onClick = {
                            testing = true
                            result = null
                            val s = build()
                            scope.launch {
                                // Test with the typed password without saving it
                                val tmp = s.copy(id = "test-" + s.id, encPassword = pwArg()?.let { com.kn.explorer.data.smb.Keyring.encrypt(it) } ?: s.encPassword)
                                val r = Smb.test(tmp)
                                Smb.forget(s.id) // next browse starts with a fresh login
                                result = r.isSuccess to (r.exceptionOrNull()?.let { e ->
                                    when (Smb.problem(e)) {
                                        Smb.Problem.BAD_LOGIN -> context.getString(R.string.smb_err_login)
                                        Smb.Problem.UNREACHABLE -> context.getString(R.string.smb_err_unreachable)
                                        Smb.Problem.ACCESS_DENIED -> context.getString(R.string.smb_err_denied)
                                        Smb.Problem.NO_SHARE -> context.getString(R.string.smb_err_noshare)
                                        Smb.Problem.ACCOUNT_LOCKED -> context.getString(R.string.smb_err_locked)
                                        Smb.Problem.OTHER -> e.message ?: e.javaClass.simpleName
                                    }
                                } ?: "")
                                testing = false
                            }
                        },
                    ) { Text(stringResource(R.string.smb_test), color = KnColors.Turquoise) }
                    if (testing) CircularProgressIndicator(color = KnColors.Turquoise, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    result?.let { (ok, msg) ->
                        Text(
                            if (ok) stringResource(R.string.smb_test_ok) else stringResource(R.string.smb_test_fail, msg),
                            color = if (ok) KnColors.Green else KnColors.Danger,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 6,
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = host.isNotBlank(),
                onClick = {
                    val s = build()
                    SmbStore.upsert(context, s, pwArg())
                    onSaved(SmbStore.server(s.id) ?: s)
                },
                colors = ButtonDefaults.buttonColors(containerColor = KnColors.Turquoise, contentColor = KnColors.Background),
            ) { Text(stringResource(R.string.smb_save_connect)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel), color = KnColors.Muted) } },
    )
}
