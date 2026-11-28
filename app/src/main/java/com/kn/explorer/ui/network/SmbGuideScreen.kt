package com.kn.explorer.ui.network

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.kn.explorer.R
import com.kn.explorer.ui.theme.KnColors
import com.kn.explorer.ui.theme.knCard
import com.kn.explorer.util.FileOpener
import java.io.File

private class GuideStep(@StringRes val title: Int, @StringRes val body: Int, val cmds: List<String> = emptyList())

private val manualSteps = listOf(
    GuideStep(
        R.string.guide_s1_t, R.string.guide_s1_b,
        listOf(
            "netsh advfirewall firewall add rule name=\"KN Explorer SMB\" dir=in action=allow protocol=TCP localport=445 profile=any",
            "net start lanmanserver",
        ),
    ),
    GuideStep(R.string.guide_s2_t, R.string.guide_s2_b, listOf("net user knshare Kn2026share /add")),
    GuideStep(
        R.string.guide_s3_t, R.string.guide_s3_b,
        listOf(
            "icacls \"D:\\Partage\" /grant knshare:(OI)(CI)F",
            "net share Partage=\"D:\\Partage\" /grant:knshare,full",
        ),
    ),
    GuideStep(R.string.guide_s4_t, R.string.guide_s4_b, listOf("net localgroup Administrators knshare /add")),
    GuideStep(
        R.string.guide_s5_t, R.string.guide_s5_b,
        listOf("reg add HKLM\\SOFTWARE\\Microsoft\\Windows\\CurrentVersion\\Policies\\System /v LocalAccountTokenFilterPolicy /t REG_DWORD /d 1 /f"),
    ),
    GuideStep(
        R.string.guide_s6_t, R.string.guide_s6_b,
        listOf("net share C=C:\\ /grant:knshare,full", "net share D=D:\\ /grant:knshare,full"),
    ),
    GuideStep(R.string.guide_s7_t, R.string.guide_s7_b, listOf("net user knshare YourNewStrongPassword")),
)

private val undoCmds = listOf("net share C /delete", "net share D /delete", "net user knshare /delete")

@Composable
fun SmbGuideScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().background(KnColors.TopBar).statusBarsPadding().padding(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, null) }
            Text(stringResource(R.string.guide_title), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
            Body(R.string.guide_intro)

            // ---- Easy way ----
            Heading(R.string.guide_easy_t)
            Body(R.string.guide_easy_b)
            Spacer(Modifier.height(10.dp))
            Button(
                onClick = { sendTool(context) },
                colors = ButtonDefaults.buttonColors(containerColor = KnColors.Turquoise, contentColor = androidx.compose.ui.graphics.Color.Black),
            ) {
                Icon(Icons.Outlined.Share, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.guide_send_tool))
            }

            // ---- Manual way ----
            Heading(R.string.guide_manual_t)
            Body(R.string.guide_manual_b)
            manualSteps.forEachIndexed { i, s ->
                Spacer(Modifier.height(14.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(26.dp).clip(CircleShape).background(KnColors.TurquoiseDim),
                        contentAlignment = Alignment.Center,
                    ) { Text("${i + 1}", color = KnColors.Turquoise, style = MaterialTheme.typography.labelLarge) }
                    Spacer(Modifier.width(10.dp))
                    Text(stringResource(s.title), style = MaterialTheme.typography.titleSmall)
                }
                Spacer(Modifier.height(6.dp))
                Body(s.body)
                s.cmds.forEach { Command(it) }
            }

            // ---- Undo ----
            Heading(R.string.guide_undo_t)
            Body(R.string.guide_undo_b)
            undoCmds.forEach { Command(it) }

            // ---- Troubleshooting ----
            Heading(R.string.guide_trouble_t)
            Body(R.string.guide_trouble_b)

            // ---- In the app ----
            Heading(R.string.guide_app_t)
            Body(R.string.guide_app_b)

            // ---- Last crash report (to send me if the app closes by itself) ----
            var report by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(com.kn.explorer.util.CrashLog.read(context)) }
            report?.let { text ->
                Heading(R.string.guide_crash_t)
                Body(R.string.guide_crash_b)
                Spacer(Modifier.height(8.dp))
                Text(text.take(700), fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelSmall, color = KnColors.Muted)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    androidx.compose.material3.TextButton(onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("crash", text))
                        Toast.makeText(context, R.string.guide_copied, Toast.LENGTH_SHORT).show()
                    }) { Text(stringResource(R.string.guide_copy), color = KnColors.Turquoise) }
                    androidx.compose.material3.TextButton(onClick = { com.kn.explorer.util.CrashLog.clear(context); report = null }) {
                        Text(stringResource(R.string.guide_crash_clear), color = KnColors.Muted)
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun Heading(@StringRes id: Int) {
    Spacer(Modifier.height(22.dp))
    Text(stringResource(id), style = MaterialTheme.typography.titleMedium, color = KnColors.Turquoise)
    Spacer(Modifier.height(6.dp))
}

@Composable
private fun Body(@StringRes id: Int) {
    Text(stringResource(id), style = MaterialTheme.typography.bodyMedium, color = KnColors.Muted)
}

@Composable
private fun Command(cmd: String) {
    val context = LocalContext.current
    Spacer(Modifier.height(6.dp))
    Row(
        Modifier.fillMaxWidth().knCard(radius = 10.dp).padding(start = 12.dp, top = 4.dp, bottom = 4.dp, end = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(cmd, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
        IconButton(onClick = {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("command", cmd))
            Toast.makeText(context, R.string.guide_copied, Toast.LENGTH_SHORT).show()
        }) { Icon(Icons.Outlined.ContentCopy, stringResource(R.string.guide_copy), Modifier.size(18.dp), tint = KnColors.Turquoise) }
    }
}

/** Copies the bundled Windows helper to the cache and opens the system share sheet. */
private fun sendTool(context: Context) {
    runCatching {
        val dir = File(context.cacheDir, "tools").apply { mkdirs() }
        val out = File(dir, "KN-Share-Setup.zip")
        context.assets.open("tools/KN-Share-Setup.zip").use { i -> out.outputStream().use { o -> i.copyTo(o) } }
        FileOpener.share(context, listOf(out))
    }.onFailure { Toast.makeText(context, it.message ?: "Error", Toast.LENGTH_LONG).show() }
}
