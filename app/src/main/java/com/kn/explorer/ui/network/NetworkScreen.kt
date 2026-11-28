package com.kn.explorer.ui.network

import com.kn.explorer.ui.common.Help
import com.kn.explorer.ui.common.HelpButton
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
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.PowerSettingsNew
import androidx.compose.material.icons.outlined.SwapVert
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
fun NetworkScreen(onBack: () -> Unit, onGuide: () -> Unit, onTransfers: () -> Unit, onOpen: (serverId: String, share: String?, path: String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { SmbStore.load(context) }
    val servers by SmbStore.servers.collectAsStateWithLifecycle()
    val bookmarks by SmbStore.bookmarks.collectAsStateWithLifecycle()

    var editing by remember { mutableStateOf<SmbServer?>(null) }
    var showEditor by remember { mutableStateOf(false) }
    var presetType by remember { mutableStateOf<String?>(null) }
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
            HelpButton(Help.NET_SERVERS)
            IconButton(onClick = { editing = null; presetType = null; showEditor = true }) { Icon(Icons.Outlined.Add, stringResource(R.string.smb_add)) }
        }

        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
            // ---- Add a server / cloud drive ----
            Text(stringResource(R.string.net_add_title), style = MaterialTheme.typography.labelLarge, color = KnColors.Muted, modifier = Modifier.padding(bottom = 8.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(bottom = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("smb" to stringResource(R.string.type_smb), "webdav" to "WebDAV", "dropbox" to "Dropbox", "onedrive" to "OneDrive", "gdrive" to "Google Drive").forEach { (t, l) ->
                    Text(
                        l, style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.knCard(radius = 14.dp).clickable { editing = null; presetType = t; showEditor = true }.padding(horizontal = 16.dp, vertical = 12.dp),
                    )
                }
            }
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
            Spacer(Modifier.height(10.dp))
            // ---- Transfers, sync, offline ----
            val jobs by com.kn.explorer.data.transfer.TransferQueue.jobs.collectAsStateWithLifecycle()
            val active = jobs.count { !it.finished }
            Row(
                Modifier.fillMaxWidth().knCard(radius = 14.dp).clickable(onClick = onTransfers).padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.SwapVert, null, tint = KnColors.Turquoise)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.transfers_title), style = MaterialTheme.typography.titleSmall)
                    Text(stringResource(R.string.transfers_sub), style = MaterialTheme.typography.bodySmall, color = KnColors.Muted)
                }
                if (active > 0) Text(active.toString(), style = MaterialTheme.typography.titleMedium, color = KnColors.Turquoise)
                HelpButton(Help.NET_TRANSFERS, dp = 36)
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
                    onWake = if (s.mac.isNotBlank()) ({
                        scope.launch {
                            val ok = com.kn.explorer.data.smb.Wol.wake(s.mac, s.host, WebAccess.localIp())
                            android.widget.Toast.makeText(context, context.getString(if (ok) R.string.wol_sent else R.string.wol_failed), android.widget.Toast.LENGTH_LONG).show()
                        }
                    }) else null,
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
                Text(stringResource(R.string.smb_found), style = MaterialTheme.typography.titleMedium)
                HelpButton(Help.NET_SCAN, dp = 36)
                Spacer(Modifier.weight(1f))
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
            initialType = presetType,
            initialPassword = prefillPassword,
            onDismiss = { showEditor = false; prefillPassword = "" },
            onSaved = { saved -> showEditor = false; prefillPassword = ""; onOpen(saved.id, null, "") },
        )
    }
}

@Composable
private fun ServerRow(s: SmbServer, onOpen: () -> Unit, onEdit: () -> Unit, onDelete: () -> Unit, onWake: (() -> Unit)?) {
    var menu by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().knCard(radius = 14.dp).clickable(onClick = onOpen).padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(42.dp).clip(RoundedCornerShape(11.dp)).background(KnColors.Blue.tint()), contentAlignment = Alignment.Center) {
            Icon(if (s.type == "smb") Icons.Outlined.Computer else Icons.Outlined.Cloud, null, tint = KnColors.Blue)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(s.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                (if (s.type == "smb") s.host else s.type) + " · " + when {
                    s.isCloud -> stringResource(if (com.kn.explorer.data.remote.CloudAuth.isSignedIn(s.id)) R.string.cloud_signed_in else R.string.cloud_not_signed)
                    s.guest -> stringResource(R.string.smb_guest)
                    s.user.isBlank() -> stringResource(R.string.smb_anonymous)
                    else -> s.user
                },
                style = MaterialTheme.typography.bodySmall, color = KnColors.Muted, maxLines = 1,
            )
        }
        Box {
            IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, null, tint = KnColors.Muted) }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, containerColor = KnColors.SheetHigh) {
                if (onWake != null) DropdownMenuItem(text = { Text(stringResource(R.string.wol_wake)) }, leadingIcon = { Icon(Icons.Outlined.PowerSettingsNew, null) }, onClick = { menu = false; onWake() })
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

/** Add or edit a server (Windows/NAS, WebDAV or a cloud drive), with a "Test" button. */
@Composable
fun ServerDialog(initial: SmbServer?, onDismiss: () -> Unit, onSaved: (SmbServer) -> Unit, initialPassword: String = "", initialType: String? = null) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isEdit = initial != null && SmbStore.server(initial.id) != null
    var type by remember { mutableStateOf(initial?.type ?: initialType ?: "smb") }
    var label by remember { mutableStateOf(initial?.label ?: "") }
    var host by remember { mutableStateOf(initial?.host ?: "") }
    var url by remember { mutableStateOf(initial?.url ?: "") }
    var mac by remember { mutableStateOf(initial?.mac ?: "") }
    var user by remember { mutableStateOf(initial?.user ?: "") }
    var password by remember { mutableStateOf(initialPassword) }
    var domain by remember { mutableStateOf(initial?.domain ?: "") }
    var guest by remember { mutableStateOf(initial?.guest ?: false) }
    var showPw by remember { mutableStateOf(false) }
    var testing by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    val colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = KnColors.Turquoise, cursorColor = KnColors.Turquoise, focusedLabelColor = KnColors.Turquoise)
    val cloud = type == "dropbox" || type == "onedrive" || type == "gdrive"
    val signedVersion by com.kn.explorer.data.remote.CloudAuth.version.collectAsStateWithLifecycle()
    val authMsg by com.kn.explorer.data.remote.CloudAuth.message.collectAsStateWithLifecycle()
    val id = remember { initial?.id ?: java.util.UUID.randomUUID().toString() }
    val signedIn = remember(signedVersion) { com.kn.explorer.data.remote.CloudAuth.isSignedIn(id) }

    fun build(): SmbServer {
        val base = initial ?: SmbServer(id = id, label = "", host = "")
        return when {
            cloud -> base.copy(id = id, type = type, label = label.trim(), host = type, user = user.trim(), domain = "", guest = false, url = "", mac = "")
            type == "webdav" -> base.copy(id = id, type = type, label = label.trim(), url = url.trim(), host = runCatching { java.net.URI(url.trim()).host ?: url.trim() }.getOrDefault(url.trim()), user = user.trim(), domain = "", guest = false, mac = "")
            else -> base.copy(
                id = id, type = "smb", label = label.trim(), host = host.trim().removePrefix("\\\\").removePrefix("smb://").trimEnd('/'),
                user = if (guest) "" else user.trim(), domain = domain.trim(), guest = guest, url = "",
                mac = com.kn.explorer.data.smb.Wol.normalize(mac) ?: "",
            )
        }
    }
    // Blank password while editing = keep the saved one
    fun pwArg(): String? = if (guest && type == "smb") "" else if (isEdit && password.isEmpty()) null else password
    val canSave = when {
        cloud -> user.isNotBlank()
        type == "webdav" -> url.isNotBlank()
        else -> host.isNotBlank()
    }

    @Composable
    fun TypeChip(key: String, text: String) {
        val on = type == key
        Box(
            Modifier.padding(end = 6.dp).clip(RoundedCornerShape(10.dp))
                .background(if (on) KnColors.Turquoise else KnColors.CardHigh)
                .clickable { type = key; result = null }.padding(horizontal = 12.dp, vertical = 7.dp),
        ) { Text(text, style = MaterialTheme.typography.labelMedium, color = if (on) KnColors.Background else KnColors.Text) }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = KnColors.Sheet,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(if (isEdit) R.string.smb_edit else R.string.smb_add_server), modifier = Modifier.weight(1f))
                if (!cloud) HelpButton(Help.NET_PASSWORD, dp = 36)
            }
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (!isEdit) {
                    Row(Modifier.horizontalScroll(rememberScrollState()).padding(bottom = 8.dp)) {
                        TypeChip("smb", stringResource(R.string.type_smb))
                        TypeChip("webdav", "WebDAV")
                        TypeChip("dropbox", "Dropbox")
                        TypeChip("onedrive", "OneDrive")
                        TypeChip("gdrive", "Google Drive")
                    }
                }
                when {
                    cloud -> {
                        OutlinedTextField(label, { label = it }, label = { Text(stringResource(R.string.smb_label)) }, singleLine = true, colors = colors, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(user, { user = it; result = null }, label = { Text(stringResource(R.string.cloud_client_id)) }, singleLine = true, colors = colors, modifier = Modifier.fillMaxWidth())
                        if (type == "gdrive") {
                            OutlinedTextField(
                                password, { password = it }, label = { Text(stringResource(R.string.cloud_client_secret)) },
                                placeholder = { if (isEdit) Text(stringResource(R.string.smb_keep_password)) }, singleLine = true,
                                visualTransformation = PasswordVisualTransformation(), colors = colors, modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                stringResource(when (type) { "dropbox" -> R.string.cloud_help_dropbox; "onedrive" -> R.string.cloud_help_onedrive; else -> R.string.cloud_help_gdrive }),
                                style = MaterialTheme.typography.bodySmall, color = KnColors.Muted, modifier = Modifier.weight(1f),
                            )
                            HelpButton(Help.NET_CLOUD, dp = 32)
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                enabled = canSave,
                                onClick = {
                                    val s = build()
                                    SmbStore.upsert(context, s, pwArg())
                                    com.kn.explorer.data.remote.CloudAuth.begin(context, SmbStore.server(s.id) ?: s)
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = KnColors.SheetHigh, contentColor = KnColors.Turquoise),
                            ) { Text(stringResource(R.string.cloud_sign_in)) }
                            if (signedIn) Text(stringResource(R.string.cloud_signed_in), color = KnColors.Green, style = MaterialTheme.typography.bodySmall)
                        }
                        authMsg?.takeIf { it != "OK" }?.let { Text(it, color = KnColors.Danger, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp)) }
                    }
                    type == "webdav" -> {
                        OutlinedTextField(url, { url = it; result = null }, label = { Text("URL") }, placeholder = { Text("https://cloud.example.com/remote.php/dav/files/me") }, singleLine = true, colors = colors, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(label, { label = it }, label = { Text(stringResource(R.string.smb_label)) }, singleLine = true, colors = colors, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(user, { user = it; result = null }, label = { Text(stringResource(R.string.smb_user)) }, singleLine = true, colors = colors, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(
                            password, { password = it; result = null }, label = { Text(stringResource(R.string.archive_password_title)) },
                            placeholder = { if (isEdit) Text(stringResource(R.string.smb_keep_password)) }, singleLine = true,
                            visualTransformation = if (showPw) VisualTransformation.None else PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            trailingIcon = { IconButton(onClick = { showPw = !showPw }) { Icon(if (showPw) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility, null, tint = KnColors.Muted) } },
                            colors = colors, modifier = Modifier.fillMaxWidth(),
                        )
                        Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(R.string.webdav_hint), style = MaterialTheme.typography.bodySmall, color = KnColors.Muted, modifier = Modifier.weight(1f))
                            HelpButton(Help.NET_WEBDAV, dp = 32)
                        }
                    }
                    else -> {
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
                        OutlinedTextField(mac, { mac = it }, label = { Text(stringResource(R.string.wol_mac)) }, placeholder = { Text("AA:BB:CC:DD:EE:FF") }, singleLine = true, colors = colors, modifier = Modifier.fillMaxWidth())
                        Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(R.string.wol_hint), style = MaterialTheme.typography.bodySmall, color = KnColors.Muted, modifier = Modifier.weight(1f))
                            HelpButton(Help.NET_WOL, dp = 32)
                        }
                    }
                }
                if (!cloud) {
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        TextButton(
                            enabled = canSave && !testing,
                            onClick = {
                                testing = true
                                result = null
                                val s = build()
                                scope.launch {
                                    // Test with the typed password without saving it
                                    val tmp = s.copy(id = "test-" + s.id, encPassword = pwArg()?.let { com.kn.explorer.data.smb.Keyring.encrypt(it) } ?: s.encPassword)
                                    val r = Smb.test(tmp)
                                    Smb.forget(tmp.id)
                                    Smb.forget(s.id) // next browse starts with a fresh login
                                    result = r.isSuccess to (r.exceptionOrNull()?.let { e ->
                                        if (s.type != "smb") (e.message ?: e.javaClass.simpleName) else when (Smb.problem(e)) {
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
            }
        },
        confirmButton = {
            Button(
                enabled = canSave,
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
