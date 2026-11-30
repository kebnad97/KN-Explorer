package com.kn.explorer.ui.settings

import com.kn.explorer.data.ThemePrefs
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import com.kn.explorer.data.ViewerPrefs
import com.kn.explorer.ui.common.Help
import com.kn.explorer.ui.common.HelpButton
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material.icons.outlined.Palette
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.painterResource
import com.kn.explorer.ui.browser.CheckBadge
import com.kn.explorer.ui.theme.knCard
import com.kn.explorer.util.AppIconManager
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.os.LocaleListCompat
import com.kn.explorer.R
import com.kn.explorer.ui.theme.KnColors

@Composable
fun SettingsScreen(onBack: () -> Unit = {}) {
    val context = LocalContext.current
    val currentTag = remember { AppCompatDelegate.getApplicationLocales().toLanguageTags() }
    val version = remember {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: ""
    }
    val options = listOf(
        "" to stringResource(R.string.settings_language_system),
        "en" to stringResource(R.string.lang_en),
        "fr" to stringResource(R.string.lang_fr),
    )

    Column(
        Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.material3.IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, null) }
            Text(stringResource(R.string.nav_settings), style = MaterialTheme.typography.titleLarge)
        }
        Spacer(Modifier.height(16.dp))

        SectionTitle(Icons.Outlined.Translate, stringResource(R.string.settings_language), Help.SET_LANGUAGE)
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(KnColors.Card)) {
            options.forEach { (tag, label) ->
                val selected = currentTag.startsWith(tag) && (tag.isNotEmpty() || currentTag.isEmpty())
                Row(
                    Modifier.fillMaxWidth()
                        .clickable {
                            AppCompatDelegate.setApplicationLocales(
                                if (tag.isEmpty()) LocaleListCompat.getEmptyLocaleList()
                                else LocaleListCompat.forLanguageTags(tag)
                            )
                        }
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(
                        selected = selected,
                        onClick = null,
                        colors = RadioButtonDefaults.colors(selectedColor = KnColors.Turquoise),
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 12.dp))
                }
            }
        }

        Spacer(Modifier.height(20.dp))
        SectionTitle(Icons.Outlined.Palette, stringResource(R.string.settings_appearance), Help.THEMES)
        AppearancePicker()

        Spacer(Modifier.height(20.dp))
        SectionTitle(Icons.Outlined.Palette, stringResource(R.string.settings_app_icon), Help.SET_ICON)
        AppIconPicker()

        Spacer(Modifier.height(20.dp))
        SectionTitle(Icons.Outlined.Description, stringResource(R.string.settings_viewers), Help.VIEWERS)
        ViewerSettings()

        Spacer(Modifier.height(20.dp))
        SectionTitle(Icons.Outlined.Widgets, stringResource(R.string.settings_widgets), Help.WIDGETS)
        com.kn.explorer.widget.WidgetsSection()

        Spacer(Modifier.height(12.dp))
        com.kn.explorer.ui.tools.TabletSplitSetting()

        Spacer(Modifier.height(12.dp))
        TabsStyleSetting()

        Spacer(Modifier.height(20.dp))
        SectionTitle(Icons.Outlined.Info, stringResource(R.string.backup_title))
        BackupSetting()

        Spacer(Modifier.height(20.dp))
        SectionTitle(Icons.Outlined.Info, stringResource(R.string.settings_about))
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(KnColors.Card).padding(16.dp)) {
            Text(stringResource(R.string.app_name), style = MaterialTheme.typography.bodyMedium)
            Text(stringResource(R.string.settings_version, version), style = MaterialTheme.typography.bodySmall, color = KnColors.Muted)
        }
    }
}

@Composable
private fun SectionTitle(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String, help: Help? = null) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 4.dp, bottom = 8.dp)) {
        Icon(icon, null, tint = KnColors.Turquoise, modifier = Modifier.padding(end = 8.dp))
        Text(text, style = MaterialTheme.typography.labelMedium, color = KnColors.Muted)
        if (help != null) HelpButton(help, dp = 32)
    }
}

@Composable
private fun AppearancePicker() {
    val mode = ThemePrefs.modeState.intValue
    val accent = ThemePrefs.accentState.intValue
    val light = ThemePrefs.isLight
    val modes = listOf(
        ThemePrefs.GLASS to R.string.theme_glass, 0 to R.string.theme_dark, 1 to R.string.theme_amoled,
        ThemePrefs.GRADIENT to R.string.theme_gradient, 2 to R.string.theme_light, 3 to R.string.theme_system,
    )
    Column(Modifier.fillMaxWidth().knCard().padding(12.dp)) {
        modes.chunked(3).forEachIndexed { r, rowModes ->
            if (r > 0) Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                rowModes.forEach { (id, label) ->
                    val sel = id == mode
                    Box(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (sel) KnColors.TurquoiseDim else KnColors.Card)
                            .border(if (sel) 1.5.dp else 0.75.dp, if (sel) KnColors.Turquoise else KnColors.Border, RoundedCornerShape(12.dp))
                            .clickable { ThemePrefs.setMode(id) }
                            .padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            stringResource(label),
                            style = MaterialTheme.typography.labelLarge,
                            color = if (sel) KnColors.Turquoise else KnColors.Text,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Text(stringResource(R.string.theme_accent), style = MaterialTheme.typography.labelMedium, color = KnColors.Muted)
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            ThemePrefs.ACCENTS.forEachIndexed { i, a ->
                val sel = i == accent
                Box(
                    Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(if (light) a.light else a.dark)
                        .border(if (sel) 3.dp else 0.dp, KnColors.Text, CircleShape)
                        .clickable { ThemePrefs.setAccent(i) },
                    contentAlignment = Alignment.Center,
                ) {
                    if (sel) Icon(Icons.Outlined.Check, null, tint = KnColors.Background, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
private fun AppIconPicker() {
    val context = LocalContext.current
    var current by remember { mutableIntStateOf(AppIconManager.current(context)) }
    Column(Modifier.fillMaxWidth().knCard().padding(12.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            AppIconManager.ids.forEach { id ->
                val selected = id == current
                Column(
                    Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(18.dp))
                            .border(
                                if (selected) 2.dp else 1.dp,
                                if (selected) KnColors.Turquoise else KnColors.Border,
                                RoundedCornerShape(18.dp),
                            )
                            .clickable {
                                if (!selected) {
                                    AppIconManager.set(context, id)
                                    current = id
                                    Toast.makeText(context, R.string.app_icon_changed, Toast.LENGTH_LONG).show()
                                }
                            }
                            .padding(6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Image(
                            painterResource(AppIconManager.previewRes(id)),
                            contentDescription = stringResource(AppIconManager.labelRes(id)),
                            modifier = Modifier.fillMaxSize(),
                        )
                        if (selected) {
                            CheckBadge(Modifier.align(Alignment.BottomEnd).size(20.dp))
                        }
                    }
                    Text(
                        stringResource(AppIconManager.labelRes(id)),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selected) KnColors.Turquoise else KnColors.Muted,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                    )
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            stringResource(R.string.app_icon_hint),
            style = MaterialTheme.typography.bodySmall,
            color = KnColors.Muted,
        )
    }
}

@Composable
private fun ViewerSettings() {
    val context = LocalContext.current
    var builtIn by remember { mutableStateOf(ViewerPrefs.builtIn(context)) }
    var wrap by remember { mutableStateOf(ViewerPrefs.wrap(context)) }
    var lines by remember { mutableStateOf(ViewerPrefs.lineNumbers(context)) }
    var font by remember { mutableStateOf(ViewerPrefs.fontSp(context).toFloat()) }
    @Composable
    fun Toggle(title: String, sub: String?, on: Boolean, set: (Boolean) -> Unit) {
        Row(Modifier.fillMaxWidth().clickable { set(!on) }.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyMedium)
                if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall, color = KnColors.Muted)
            }
            Switch(
                checked = on, onCheckedChange = set,
                colors = SwitchDefaults.colors(checkedThumbColor = KnColors.Background, checkedTrackColor = KnColors.Turquoise),
            )
        }
    }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(KnColors.Card)) {
        Toggle(stringResource(R.string.viewer_builtin), stringResource(R.string.viewer_builtin_sub), builtIn) { builtIn = it; ViewerPrefs.setBuiltIn(context, it) }
        Toggle(stringResource(R.string.viewer_wrap), null, wrap) { wrap = it; ViewerPrefs.setWrap(context, it) }
        Toggle(stringResource(R.string.viewer_lines), null, lines) { lines = it; ViewerPrefs.setLineNumbers(context, it) }
        Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
            Text(stringResource(R.string.viewer_font, font.toInt()), style = MaterialTheme.typography.bodyMedium)
            Slider(
                value = font, onValueChange = { font = it }, valueRange = 10f..24f, steps = 13,
                onValueChangeFinished = { ViewerPrefs.setFontSp(context, font.toInt()) },
                colors = SliderDefaults.colors(thumbColor = KnColors.Turquoise, activeTrackColor = KnColors.Turquoise),
            )
        }
    }
}
