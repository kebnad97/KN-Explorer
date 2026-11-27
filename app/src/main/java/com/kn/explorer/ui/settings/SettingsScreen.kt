package com.kn.explorer.ui.settings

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
import androidx.compose.material.icons.outlined.Info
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
import androidx.compose.ui.unit.dp
import androidx.core.os.LocaleListCompat
import com.kn.explorer.R
import com.kn.explorer.ui.theme.KnColors

@Composable
fun SettingsScreen() {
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
        Text(stringResource(R.string.nav_settings), style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(16.dp))

        SectionTitle(Icons.Outlined.Translate, stringResource(R.string.settings_language))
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
        SectionTitle(Icons.Outlined.Info, stringResource(R.string.settings_about))
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(KnColors.Card).padding(16.dp)) {
            Text(stringResource(R.string.app_name), style = MaterialTheme.typography.bodyMedium)
            Text(stringResource(R.string.settings_version, version), style = MaterialTheme.typography.bodySmall, color = KnColors.Muted)
        }
    }
}

@Composable
private fun SectionTitle(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 4.dp, bottom = 8.dp)) {
        Icon(icon, null, tint = KnColors.Turquoise, modifier = Modifier.padding(end = 8.dp))
        Text(text, style = MaterialTheme.typography.labelMedium, color = KnColors.Muted)
    }
}
