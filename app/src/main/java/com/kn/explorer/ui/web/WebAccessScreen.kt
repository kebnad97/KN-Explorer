package com.kn.explorer.ui.web

import com.kn.explorer.ui.common.Help
import com.kn.explorer.ui.common.HelpButton
import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.text.format.DateFormat
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Computer
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ContentPaste
import com.kn.explorer.web.LiveHub
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.kn.explorer.R
import com.kn.explorer.ui.theme.KnColors
import com.kn.explorer.ui.theme.knCard
import com.kn.explorer.ui.theme.tint
import com.kn.explorer.web.AutoStart
import com.kn.explorer.web.WebAccess
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import java.util.Date

/** Black-on-white QR code for [text]. */
fun qrBitmap(text: String, size: Int = 600): ImageBitmap {
    val m = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, size, size, mapOf(EncodeHintType.MARGIN to 1))
    val px = IntArray(size * size) { i -> if (m[i % size, i / size]) 0xFF0F1719.toInt() else 0xFFFFFFFF.toInt() }
    return Bitmap.createBitmap(px, size, size, Bitmap.Config.ARGB_8888).asImageBitmap()
}

/**
 * Starts Web Access, asking for the notification permission first on Android 13+
 * (the server runs either way; the permission only lets the Stop notification show).
 */
@Composable
fun rememberWebAccessStarter(): () -> Unit {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { WebAccess.start(context) }
    return {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        else WebAccess.start(context)
    }
}

private fun copy(context: Context, text: String) {
    (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("url", text))
    Toast.makeText(context, R.string.copied, Toast.LENGTH_SHORT).show()
}

@Composable
fun WebAccessScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val status by WebAccess.status.collectAsStateWithLifecycle()
    val devices by WebAccess.devices.collectAsStateWithLifecycle()
    val start = rememberWebAccessStarter()
    var idle by remember { mutableIntStateOf(WebAccess.idleMinutes(context)) }
    LaunchedEffect(Unit) { WebAccess.loadDevices(context) }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().background(KnColors.TopBar).statusBarsPadding().padding(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, null) }
            Text(stringResource(R.string.web_access), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            HelpButton(Help.WEB_PLAYER)
            HelpButton(Help.WEB_ACCESS)
        }

        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
            val url = status.url
            if (status.running && url != null) {
                // ---- Running: QR + address + PIN ----
                Column(
                    Modifier.fillMaxWidth().knCard(selected = true).padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    val qr = remember(url) { qrBitmap(url) }
                    Box(Modifier.size(210.dp).clip(RoundedCornerShape(16.dp)).background(KnColors.Text).padding(10.dp)) {
                        Image(qr, null, Modifier.fillMaxSize())
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(stringResource(R.string.web_scan_hint), style = MaterialTheme.typography.bodySmall, color = KnColors.Muted, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(14.dp))
                    val local = status.localUrl
                    if (local != null) {
                        Text(stringResource(R.string.web_bookmark_this), style = MaterialTheme.typography.labelMedium, color = KnColors.Muted)
                        AddressLine(local, big = true) { copy(context, local) }
                        Text(stringResource(R.string.web_or_ip), style = MaterialTheme.typography.labelSmall, color = KnColors.Muted)
                        AddressLine(url, big = false) { copy(context, url) }
                    } else {
                        AddressLine(url, big = true) { copy(context, url) }
                    }
                    Spacer(Modifier.height(14.dp))
                    Text(stringResource(R.string.web_pin), style = MaterialTheme.typography.labelMedium, color = KnColors.Muted)
                    Text(
                        status.pin.chunked(3).joinToString("  "),
                        fontSize = 38.sp,
                        fontWeight = FontWeight.Medium,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 4.sp,
                    )
                    Spacer(Modifier.height(16.dp))
                    OutlinedButton(
                        onClick = {
                            // The app is on screen here, so Android lets us read the clipboard
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            val text = cm.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString()
                            if (text.isNullOrEmpty()) {
                                Toast.makeText(context, R.string.web_clip_empty, Toast.LENGTH_SHORT).show()
                            } else {
                                LiveHub.sendClipboard(text)
                                Toast.makeText(context, R.string.web_clip_sent, Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Icon(Icons.Outlined.ContentPaste, null, tint = KnColors.Turquoise)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.web_clip_send), color = KnColors.Text)
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = { WebAccess.stop(context) },
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = RoundedCornerShape(14.dp),
                    ) { Text(stringResource(R.string.web_stop), color = KnColors.Danger) }
                }
            } else {
                // ---- Stopped ----
                Column(Modifier.fillMaxWidth().knCard().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        Modifier.size(72.dp).clip(RoundedCornerShape(20.dp)).background(KnColors.Turquoise.tint()),
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Outlined.Wifi, null, tint = KnColors.Turquoise, modifier = Modifier.size(38.dp)) }
                    Spacer(Modifier.height(12.dp))
                    Text(stringResource(R.string.web_intro), style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
                    status.error?.let {
                        Spacer(Modifier.height(10.dp))
                        Text(it, color = KnColors.Danger, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
                    }
                    Spacer(Modifier.height(16.dp))
                    Button(
                        onClick = start,
                        modifier = Modifier.fillMaxWidth().height(50.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = KnColors.Turquoise, contentColor = KnColors.Background),
                    ) { Text(stringResource(R.string.web_start), style = MaterialTheme.typography.titleMedium) }
                }
            }

            // ---- Automatic start ----
            Spacer(Modifier.height(16.dp))
            AutoStartCard()

            // ---- How it works ----
            Spacer(Modifier.height(16.dp))
            Column(Modifier.fillMaxWidth().knCard().padding(16.dp)) {
                InfoLine(Icons.Outlined.Wifi, stringResource(R.string.web_info_wifi))
                InfoLine(Icons.Outlined.Computer, stringResource(R.string.web_info_pc))
                InfoLine(Icons.Outlined.Lock, stringResource(R.string.web_info_pin))
            }

            // ---- Auto-stop ----
            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 8.dp)) {
                Icon(Icons.Outlined.Timer, null, tint = KnColors.Turquoise, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.web_idle), style = MaterialTheme.typography.titleMedium)
                HelpButton(Help.WEB_IDLE, dp = 36)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(15, 30, 60, 0).forEach { m ->
                    val sel = m == idle
                    Text(
                        if (m == 0) stringResource(R.string.web_idle_never) else stringResource(R.string.web_idle_min, m),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (sel) KnColors.Turquoise else KnColors.Text,
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (sel) KnColors.TurquoiseDim else KnColors.Background)
                            .border(1.dp, if (sel) KnColors.TurquoiseBorder else KnColors.Border, RoundedCornerShape(16.dp))
                            .clickable { idle = m; WebAccess.setIdleMinutes(context, m) }
                            .padding(horizontal = 14.dp, vertical = 7.dp),
                    )
                }
            }

            // ---- Remembered PCs ----
            Spacer(Modifier.height(20.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Computer, null, tint = KnColors.Turquoise, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.web_devices), style = MaterialTheme.typography.titleMedium)
                HelpButton(Help.WEB_DEVICES, dp = 36)
                Spacer(Modifier.weight(1f))
                if (devices.isNotEmpty()) {
                    TextButton(onClick = { WebAccess.forgetAll(context) }) { Text(stringResource(R.string.web_forget_all), color = KnColors.Danger) }
                }
            }
            if (devices.isEmpty()) {
                Text(stringResource(R.string.web_devices_empty), style = MaterialTheme.typography.bodySmall, color = KnColors.Muted, modifier = Modifier.padding(vertical = 8.dp))
            } else {
                Column(Modifier.fillMaxWidth().knCard()) {
                    devices.forEach { d ->
                        Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(d.label, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    stringResource(R.string.web_device_added, DateFormat.getMediumDateFormat(context).format(Date(d.added))),
                                    style = MaterialTheme.typography.bodySmall, color = KnColors.Muted,
                                )
                            }
                            IconButton(onClick = { WebAccess.forget(context, d.tokenHash) }) {
                                Icon(Icons.Outlined.Delete, stringResource(R.string.web_forget), tint = KnColors.Danger)
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun AddressLine(text: String, big: Boolean, onCopy: () -> Unit) {
    Row(
        Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = onCopy).padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text,
            style = if (big) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodySmall,
            color = if (big) KnColors.Turquoise else KnColors.Muted,
        )
        Spacer(Modifier.width(8.dp))
        Icon(Icons.Outlined.ContentCopy, stringResource(R.string.copied), tint = KnColors.Muted, modifier = Modifier.size(if (big) 18.dp else 14.dp))
    }
}

/** "Start automatically on Wi-Fi" + the allowed networks. */
@Composable
private fun AutoStartCard() {
    val context = LocalContext.current
    val settings by AutoStart.settings.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { AutoStart.load(context) }

    // Adding the current network needs the location permission (Android rule to read Wi-Fi names)
    val locationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val ssid = if (granted) AutoStart.currentSsid(context) else null
        if (ssid != null) AutoStart.addNetwork(context, ssid)
        else Toast.makeText(context, R.string.web_auto_no_ssid, Toast.LENGTH_LONG).show()
    }
    val addCurrent = {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == android.content.pm.PackageManager.PERMISSION_GRANTED) {
            val ssid = AutoStart.currentSsid(context)
            if (ssid != null) AutoStart.addNetwork(context, ssid)
            else Toast.makeText(context, R.string.web_auto_no_ssid, Toast.LENGTH_LONG).show()
        } else locationLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
    }

    Column(Modifier.fillMaxWidth().knCard().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Wifi, null, tint = KnColors.Turquoise, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.web_auto_title), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.web_auto_sub), style = MaterialTheme.typography.bodySmall, color = KnColors.Muted)
            }
            HelpButton(Help.WEB_AUTO, dp = 36)
            Switch(
                checked = settings.enabled,
                onCheckedChange = { on ->
                    AutoStart.setEnabled(context, on)
                    if (on && !AutoStart.isBatteryExempt(context)) {
                        // Android only lets an app start a background service by itself when it isn't battery-optimized
                        runCatching {
                            context.startActivity(
                                Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${context.packageName}"))
                            )
                        }
                    }
                },
                colors = SwitchDefaults.colors(
                    checkedTrackColor = KnColors.Turquoise,
                    checkedThumbColor = KnColors.Background,
                    uncheckedTrackColor = KnColors.Track,
                    uncheckedThumbColor = KnColors.Muted,
                    uncheckedBorderColor = KnColors.Border,
                ),
            )
        }
        if (settings.enabled) {
            Spacer(Modifier.height(12.dp))
            Text(stringResource(R.string.web_auto_networks), style = MaterialTheme.typography.labelMedium, color = KnColors.Muted)
            if (settings.networks.isEmpty()) {
                Text(stringResource(R.string.web_auto_any), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 6.dp))
            } else {
                settings.networks.forEach { ssid ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(ssid, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        IconButton(onClick = { AutoStart.removeNetwork(context, ssid) }) {
                            Icon(Icons.Outlined.Delete, stringResource(R.string.web_forget), tint = KnColors.Danger)
                        }
                    }
                }
            }
            TextButton(onClick = addCurrent) {
                Text(stringResource(R.string.web_auto_add_current), color = KnColors.Turquoise)
            }
            if (!AutoStart.isBatteryExempt(context)) {
                Text(stringResource(R.string.web_auto_battery), style = MaterialTheme.typography.bodySmall, color = KnColors.Danger)
            }
            Text(stringResource(R.string.web_auto_hint), style = MaterialTheme.typography.bodySmall, color = KnColors.Muted)
        }
    }
}

@Composable
private fun InfoLine(icon: ImageVector, text: String) {
    Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.Top) {
        Icon(icon, null, tint = KnColors.Turquoise, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Text(text, style = MaterialTheme.typography.bodySmall, color = KnColors.Muted)
    }
}
