package com.kn.explorer.ui.common

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.kn.explorer.R
import com.kn.explorer.ui.theme.KnColors

/** A feature explained in plain words, with a real-life example. */
enum class Help(val title: Int, val what: Int, val example: Int) {
    WEB_ACCESS(R.string.help_web_access_t, R.string.help_web_access_w, R.string.help_web_access_e),
    WEB_AUTO(R.string.help_web_auto_t, R.string.help_web_auto_w, R.string.help_web_auto_e),
    WEB_IDLE(R.string.help_web_idle_t, R.string.help_web_idle_w, R.string.help_web_idle_e),
    WEB_DEVICES(R.string.help_web_devices_t, R.string.help_web_devices_w, R.string.help_web_devices_e),
    WEB_PLAYER(R.string.help_web_player_t, R.string.help_web_player_w, R.string.help_web_player_e),
    CLEANER(R.string.help_cleaner_t, R.string.help_cleaner_w, R.string.help_cleaner_e),
    ANALYZER(R.string.help_analyzer_t, R.string.help_analyzer_w, R.string.help_analyzer_e),
    VAULT(R.string.help_vault_t, R.string.help_vault_w, R.string.help_vault_e),
    COMPARE(R.string.help_compare_t, R.string.help_compare_w, R.string.help_compare_e),
    TAGS(R.string.help_tags_t, R.string.help_tags_w, R.string.help_tags_e),
    SEARCHF(R.string.help_searchf_t, R.string.help_searchf_w, R.string.help_searchf_e),
    WIDGETS(R.string.help_widgets_t, R.string.help_widgets_w, R.string.help_widgets_e),
    HOME(R.string.help_home_t, R.string.help_home_w, R.string.help_home_e),
    NET_SERVERS(R.string.help_net_servers_t, R.string.help_net_servers_w, R.string.help_net_servers_e),
    NET_SCAN(R.string.help_net_scan_t, R.string.help_net_scan_w, R.string.help_net_scan_e),
    NET_TRANSFERS(R.string.help_net_transfers_t, R.string.help_net_transfers_w, R.string.help_net_transfers_e),
    NET_CLOUD(R.string.help_net_cloud_t, R.string.help_net_cloud_w, R.string.help_net_cloud_e),
    NET_WEBDAV(R.string.help_net_webdav_t, R.string.help_net_webdav_w, R.string.help_net_webdav_e),
    NET_WOL(R.string.help_net_wol_t, R.string.help_net_wol_w, R.string.help_net_wol_e),
    NET_PASSWORD(R.string.help_net_password_t, R.string.help_net_password_w, R.string.help_net_password_e),
    TR_QUEUE(R.string.help_tr_queue_t, R.string.help_tr_queue_w, R.string.help_tr_queue_e),
    TR_SYNC(R.string.help_tr_sync_t, R.string.help_tr_sync_w, R.string.help_tr_sync_e),
    TR_OFFLINE(R.string.help_tr_offline_t, R.string.help_tr_offline_w, R.string.help_tr_offline_e),
    BROWSER(R.string.help_browser_t, R.string.help_browser_w, R.string.help_browser_e),
    BIN(R.string.help_bin_t, R.string.help_bin_w, R.string.help_bin_e),
    SET_LANGUAGE(R.string.help_set_language_t, R.string.help_set_language_w, R.string.help_set_language_e),
    ORGANIZE(R.string.help_org_t, R.string.help_org_w, R.string.help_org_e),
    THEMES(R.string.help_themes_t, R.string.help_themes_w, R.string.help_themes_e),
    SET_ICON(R.string.help_set_icon_t, R.string.help_set_icon_w, R.string.help_set_icon_e),
    VIEWERS(R.string.help_viewers_t, R.string.help_viewers_w, R.string.help_viewers_e),
    EDITOR(R.string.help_editor_t, R.string.help_editor_w, R.string.help_editor_e);
}

/** The small (?) button: tap it to read what a feature does and an example. */
@Composable
fun HelpButton(topic: Help, modifier: Modifier = Modifier, dp: Int = 40) {
    var open by remember { mutableStateOf(false) }
    IconButton(onClick = { open = true }, modifier = modifier.size(dp.dp)) {
        Icon(Icons.AutoMirrored.Outlined.HelpOutline, stringResource(R.string.help_label), tint = KnColors.Turquoise)
    }
    if (open) HelpDialog(topic) { open = false }
}

@Composable
fun HelpDialog(topic: Help, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = KnColors.Sheet,
        title = { Text(stringResource(topic.title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.help_what), style = MaterialTheme.typography.labelMedium, color = KnColors.Turquoise)
                Text(stringResource(topic.what), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 2.dp))
                Spacer(Modifier.height(14.dp))
                Text(stringResource(R.string.help_example), style = MaterialTheme.typography.labelMedium, color = KnColors.Turquoise)
                Text(stringResource(topic.example), style = MaterialTheme.typography.bodyMedium, color = KnColors.Muted, modifier = Modifier.padding(top = 2.dp))
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.help_close), color = KnColors.Turquoise) } },
    )
}
