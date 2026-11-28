package com.kn.explorer.ui.tools

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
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
import androidx.compose.ui.unit.dp
import com.kn.explorer.ui.common.Help
import com.kn.explorer.ui.common.HelpButton
import com.kn.explorer.ui.theme.KnColors

@Composable
fun ToolHeader(title: String, help: Help?, onBack: () -> Unit, actions: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().background(KnColors.TopBar).statusBarsPadding().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, null) }
        Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
        actions()
        if (help != null) HelpButton(help)
    }
}

@Composable
fun Pill(text: String, on: Boolean, onClick: () -> Unit) {
    Text(
        text, style = MaterialTheme.typography.labelLarge,
        color = if (on) KnColors.Background else KnColors.Text,
        modifier = Modifier.clip(RoundedCornerShape(14.dp)).background(if (on) KnColors.Turquoise else KnColors.CardHigh)
            .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 8.dp),
    )
}

@Composable
fun TabletSplitSetting() {
    var on by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(com.kn.explorer.data.HomePrefs.tabletSplit) }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(KnColors.Card).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        androidx.compose.foundation.layout.Column(Modifier.weight(1f)) {
            Text(androidx.compose.ui.res.stringResource(com.kn.explorer.R.string.tablet_split), style = MaterialTheme.typography.bodyMedium)
            Text(androidx.compose.ui.res.stringResource(com.kn.explorer.R.string.tablet_split_desc), style = MaterialTheme.typography.bodySmall, color = KnColors.Muted)
        }
        androidx.compose.material3.Switch(
            checked = on, onCheckedChange = { on = it; com.kn.explorer.data.HomePrefs.tabletSplit = it },
            colors = androidx.compose.material3.SwitchDefaults.colors(checkedTrackColor = KnColors.Turquoise, checkedThumbColor = KnColors.Background),
        )
    }
}
