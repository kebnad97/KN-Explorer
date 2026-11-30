package com.kn.explorer.ui.home

import androidx.compose.foundation.background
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
    onClose: () -> Unit,
    onFiles: () -> Unit,
    onApps: () -> Unit,
    onNetwork: () -> Unit,
    onWebAccess: () -> Unit,
    onBin: () -> Unit,
    onRoute: (String) -> Unit,
) {
    val go: (() -> Unit) -> () -> Unit = { action -> { onClose(); action() } }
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
            SideItem(Icons.Outlined.Home, stringResource(R.string.nav_home), selected = true, onClick = onClose)
            SideItem(Icons.Outlined.Folder, stringResource(R.string.nav_files), onClick = go(onFiles))
            SideItem(Icons.Outlined.Apps, stringResource(R.string.nav_apps), onClick = go(onApps))
            SideItem(Icons.Outlined.Dns, stringResource(R.string.smb_title), onClick = go(onNetwork))
            SideItem(Icons.Outlined.Wifi, stringResource(R.string.web_access), onClick = go(onWebAccess))
            SideItem(Icons.Outlined.Delete, stringResource(R.string.cat_bin), onClick = go(onBin))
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
