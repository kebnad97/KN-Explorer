package com.kn.explorer.ui.browser

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.VerticalSplit
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kn.explorer.R
import com.kn.explorer.ui.theme.KnColors

/** FX-style "Open tabs" panel that slides over the files, with a round "+" on its edge. */
@Composable
fun TabsDrawer(
    owner: ViewModelStoreOwner,
    tabs: List<Int>,
    paneTabs: List<Int>,
    split: Boolean,
    activeTab: Int,
    onSelect: (Int) -> Unit,
    onClose: (Int) -> Unit,
    onNew: () -> Unit,
    onToggleSplit: () -> Unit,
    onCloseOthers: () -> Unit,
    onFold: () -> Unit,
    onSettings: () -> Unit,
    onDismiss: () -> Unit,
) {
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.5f))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss)
        )
        Column(
            Modifier.width(300.dp).fillMaxHeight().background(KnColors.Sheet).statusBarsPadding()
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { }
        ) {
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.tabs_open_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                IconButton(onClick = onFold) { Icon(Icons.Outlined.Menu, stringResource(R.string.tabs_fold), tint = KnColors.Muted) }
            }
            LazyColumn(Modifier.weight(1f)) {
                items(tabs, key = { it }) { id ->
                    val panel = if (split) paneTabs.indexOf(id).takeIf { it >= 0 }?.plus(1) else null
                    DrawerTab(owner, id, id == activeTab, panel, canClose = tabs.size > 1, onClick = { onSelect(id) }, onClose = { onClose(id) })
                }
            }
            Row(
                Modifier.fillMaxWidth().clickable(onClick = onToggleSplit).padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.VerticalSplit, null, tint = KnColors.Muted)
                Text(stringResource(R.string.split_screen), modifier = Modifier.weight(1f).padding(start = 16.dp), style = MaterialTheme.typography.bodyMedium)
                Switch(
                    checked = split, onCheckedChange = null,
                    colors = SwitchDefaults.colors(checkedTrackColor = KnColors.Turquoise, checkedThumbColor = KnColors.Background),
                )
            }
            DrawerAction(Icons.Outlined.Close, stringResource(R.string.tabs_close_others), enabled = tabs.size > 1, onClick = onCloseOthers)
            DrawerAction(Icons.Outlined.Settings, stringResource(R.string.nav_settings), enabled = true, onClick = onSettings)
            Spacer(Modifier.height(12.dp))
        }
        // Round "+" sitting on the drawer's edge
        Box(
            Modifier.statusBarsPadding().padding(start = 276.dp, top = 56.dp).size(48.dp)
                .clip(CircleShape).background(KnColors.Turquoise).clickable(onClick = onNew),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Outlined.Add, stringResource(R.string.new_tab), tint = KnColors.Background) }
    }
}

@Composable
private fun DrawerAction(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, enabled: Boolean, onClick: () -> Unit) {
    val tint = if (enabled) KnColors.Text else KnColors.Muted.copy(alpha = 0.5f)
    Row(
        Modifier.fillMaxWidth().clickable(enabled = enabled, onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = tint)
        Text(label, color = tint, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(start = 16.dp))
    }
}

@Composable
internal fun DrawerTab(
    owner: ViewModelStoreOwner,
    id: Int,
    active: Boolean,
    panel: Int?,
    canClose: Boolean,
    onClick: () -> Unit,
    onClose: () -> Unit,
) {
    val vm = remember(id) { TabsViewModel.browserVm(owner, TabsViewModel.tabKey(id)) }
    val dir by vm.dir.collectAsStateWithLifecycle()
    val atRoot = dir.absolutePath == vm.root.absolutePath
    val title = if (atRoot) stringResource(R.string.storage_root) else dir.name
    val path = dir.absolutePath.removePrefix(vm.root.absolutePath).ifEmpty { "/" }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 3.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (active) KnColors.TurquoiseDim else KnColors.Card)
            .border(1.dp, if (active) KnColors.TurquoiseBorder else KnColors.Border, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(start = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.Folder, null, tint = if (active) KnColors.Turquoise else KnColors.Muted)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, color = if (active) KnColors.Turquoise else KnColors.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(path, style = MaterialTheme.typography.bodySmall, color = KnColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (panel != null) {
            Text(
                "$panel", style = MaterialTheme.typography.labelMedium, color = KnColors.Background,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(KnColors.Turquoise).padding(horizontal = 8.dp, vertical = 2.dp),
            )
        }
        if (canClose) {
            IconButton(onClick = onClose) { Icon(Icons.Outlined.Close, stringResource(R.string.close_tab), tint = KnColors.Muted) }
        } else Spacer(Modifier.width(12.dp))
    }
}

/** The folded form of the tabs: a slim strip with one icon per tab. */
@Composable
fun TabRail(
    owner: ViewModelStoreOwner,
    tabs: List<Int>,
    paneTabs: List<Int>,
    split: Boolean,
    activeTab: Int,
    onSelect: (Int) -> Unit,
    onNew: () -> Unit,
    onExpand: () -> Unit,
) {
    Column(
        Modifier.width(56.dp).fillMaxHeight().background(KnColors.Sheet).statusBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        IconButton(onClick = onExpand) { Icon(Icons.Outlined.Menu, stringResource(R.string.tabs_expand), tint = KnColors.Text) }
        Text("${tabs.size}", style = MaterialTheme.typography.labelSmall, color = KnColors.Muted)
        Spacer(Modifier.height(6.dp))
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            items(tabs, key = { it }) { id ->
                val active = id == activeTab
                val panel = if (split) paneTabs.indexOf(id).takeIf { it >= 0 }?.plus(1) else null
                Box(Modifier.fillMaxWidth().height(48.dp).clickable { onSelect(id) }) {
                    if (active) {
                        Box(Modifier.align(Alignment.CenterStart).width(3.dp).height(26.dp).clip(RoundedCornerShape(2.dp)).background(KnColors.Turquoise))
                    }
                    Box(
                        Modifier.align(Alignment.Center).size(40.dp).clip(RoundedCornerShape(12.dp))
                            .background(if (active) KnColors.TurquoiseDim else KnColors.Card),
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Outlined.Folder, null, tint = if (active) KnColors.Turquoise else KnColors.Muted) }
                    if (panel != null) {
                        Text(
                            "$panel", style = MaterialTheme.typography.labelSmall, color = KnColors.Background,
                            modifier = Modifier.align(Alignment.TopEnd).padding(top = 2.dp, end = 4.dp)
                                .clip(RoundedCornerShape(6.dp)).background(KnColors.Turquoise).padding(horizontal = 5.dp),
                        )
                    }
                }
            }
        }
        IconButton(onClick = onNew) { Icon(Icons.Outlined.Add, stringResource(R.string.new_tab), tint = KnColors.Turquoise) }
        Spacer(Modifier.height(8.dp))
    }
}

/** Browser-style tab counter button for the top bar when no rail is shown. */
@Composable
fun TabsButton(count: Int, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(40.dp)) {
        Box(
            Modifier.size(24.dp).border(1.5.dp, KnColors.Text, RoundedCornerShape(7.dp)),
            contentAlignment = Alignment.Center,
        ) { Text("$count", style = MaterialTheme.typography.labelSmall, color = KnColors.Text) }
    }
}

/** Round red button: the split-view icon with a small x. Leaves split screen in one tap. */
@Composable
fun SplitExitButton(onClick: () -> Unit) {
    val desc = stringResource(R.string.split_exit)
    Box(
        Modifier.size(40.dp).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(32.dp).clip(CircleShape).background(KnColors.Danger.copy(alpha = 0.18f))
                .border(1.dp, KnColors.Danger, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Outlined.VerticalSplit, desc, tint = KnColors.Danger, modifier = Modifier.size(18.dp))
        }
        Box(
            Modifier.align(Alignment.TopEnd).padding(top = 2.dp, end = 2.dp).size(15.dp).clip(CircleShape).background(KnColors.Danger),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Outlined.Close, null, tint = Color.White, modifier = Modifier.size(11.dp)) }
    }
}
