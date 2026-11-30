package com.kn.explorer.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.VerticalSplit
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.CompareArrows
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PieChart
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.kn.explorer.R
import com.kn.explorer.ui.theme.KnColors

/** Sidebar opened from the ☰ button on Home: places on the left, tools below. */
@Composable
fun HomeSidebar(
    owner: androidx.lifecycle.ViewModelStoreOwner,
    tabsVm: com.kn.explorer.ui.browser.TabsViewModel,
    current: String?,
    onSelectTab: (Int) -> Unit,
    onNewTab: () -> Unit,
    onToggleSplit: () -> Unit,
    onSettings: () -> Unit,
    onClose: () -> Unit,
    onHome: () -> Unit,
    onFiles: () -> Unit,
    onApps: () -> Unit,
    onNetwork: () -> Unit,
    onWebAccess: () -> Unit,
    onBin: () -> Unit,
    onRoute: (String) -> Unit,
) {
    val go: (() -> Unit) -> () -> Unit = { action -> { onClose(); action() } }
    val tabs by tabsVm.tabs.collectAsStateWithLifecycle()
    val paneTabs by tabsVm.paneTabs.collectAsStateWithLifecycle()
    val activeTab by tabsVm.active.collectAsStateWithLifecycle()
    val split by tabsVm.split.collectAsStateWithLifecycle()
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.5f))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClose)
        )
        Column(
            Modifier.width(290.dp).fillMaxHeight().background(KnColors.Sheet).statusBarsPadding()
                .verticalScroll(rememberScrollState())
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { }
                .padding(bottom = 16.dp),
        ) {
            Text(
                buildAnnotatedString {
                    append("KN ")
                    withStyle(SpanStyle(color = KnColors.Turquoise)) { append("Explorer") }
                },
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(start = 20.dp, top = 16.dp, bottom = 12.dp),
            )
            SideItem(Icons.Outlined.Home, stringResource(R.string.nav_home), selected = current == "home", onClick = go(onHome))
            SideItem(Icons.Outlined.Folder, stringResource(R.string.nav_files), selected = current == "files", onClick = go(onFiles))
            SideItem(Icons.Outlined.Apps, stringResource(R.string.nav_apps), onClick = go(onApps))
            SideItem(Icons.Outlined.Dns, stringResource(R.string.smb_title), onClick = go(onNetwork))
            SideItem(Icons.Outlined.Wifi, stringResource(R.string.web_access), onClick = go(onWebAccess))
            SideItem(Icons.Outlined.Delete, stringResource(R.string.cat_bin), onClick = go(onBin))
            Spacer(Modifier.height(8.dp))
            Box(Modifier.padding(horizontal = 20.dp).fillMaxWidth().height(1.dp).background(KnColors.Border))
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.tabs_open_title), style = MaterialTheme.typography.labelMedium, color = KnColors.Muted,
                    modifier = Modifier.weight(1f),
                )
                Box(
                    Modifier.size(28.dp).clip(CircleShape).background(KnColors.Turquoise).clickable { onClose(); onNewTab() },
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Outlined.Add, stringResource(R.string.new_tab), tint = KnColors.Background, modifier = Modifier.size(18.dp)) }
            }
            tabs.forEach { id ->
                val panel = if (split) paneTabs.indexOf(id).takeIf { it >= 0 }?.plus(1) else null
                com.kn.explorer.ui.browser.DrawerTab(
                    owner, id, id == activeTab, panel, canClose = tabs.size > 1,
                    onClick = { onClose(); onSelectTab(id) }, onClose = { tabsVm.close(id) },
                )
            }
            Row(
                Modifier.fillMaxWidth().clickable { onClose(); onToggleSplit() }.padding(horizontal = 20.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.VerticalSplit, null, tint = KnColors.Muted)
                Text(stringResource(R.string.split_screen), modifier = Modifier.weight(1f).padding(start = 16.dp), style = MaterialTheme.typography.bodyMedium)
                Switch(
                    checked = split, onCheckedChange = null,
                    colors = SwitchDefaults.colors(checkedTrackColor = KnColors.Turquoise, checkedThumbColor = KnColors.Background),
                )
            }
            if (split) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .border(1.dp, KnColors.Danger, RoundedCornerShape(20.dp))
                        .clickable { onClose(); onToggleSplit() }
                        .padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Outlined.Close, null, tint = KnColors.Danger, modifier = Modifier.size(18.dp))
                    Text(stringResource(R.string.split_exit), color = KnColors.Danger, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(start = 8.dp))
                }
            }
            Spacer(Modifier.height(8.dp))
            Box(Modifier.padding(horizontal = 20.dp).fillMaxWidth().height(1.dp).background(KnColors.Border))
            Text(
                stringResource(R.string.home_utils), style = MaterialTheme.typography.labelMedium, color = KnColors.Muted,
                modifier = Modifier.padding(start = 20.dp, top = 12.dp, bottom = 4.dp),
            )
            SideItem(Icons.Outlined.CleaningServices, stringResource(R.string.cleaner_title), onClick = go { onRoute("cleaner") })
            SideItem(Icons.Outlined.PieChart, stringResource(R.string.analyzer_short), onClick = go { onRoute("analyzer") })
            SideItem(Icons.Outlined.Lock, stringResource(R.string.vault_title), onClick = go { onRoute("vault") })
            SideItem(Icons.Outlined.CompareArrows, stringResource(R.string.compare_title), onClick = go { onRoute("compare") })
            SideItem(Icons.Outlined.Bookmark, stringResource(R.string.tags_title), onClick = go { onRoute("tags") })
            SideItem(Icons.Outlined.AutoFixHigh, stringResource(R.string.org_short), onClick = go { onRoute("organize") })
            SideItem(Icons.Outlined.Settings, stringResource(R.string.nav_settings), selected = current == "settings", onClick = go(onSettings))
        }
    }
}

@Composable
private fun SideItem(icon: ImageVector, label: String, selected: Boolean = false, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(end = 12.dp)
            .clip(RoundedCornerShape(topEnd = 24.dp, bottomEnd = 24.dp))
            .background(if (selected) KnColors.TurquoiseDim else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = if (selected) KnColors.Turquoise else KnColors.Muted)
        Text(
            label, style = MaterialTheme.typography.bodyMedium,
            color = if (selected) KnColors.Turquoise else KnColors.Text,
            modifier = Modifier.padding(start = 16.dp),
        )
    }
}
