package com.kn.explorer.ui.apps

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.text.format.DateFormat
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.outlined.Android
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.kn.explorer.R
import com.kn.explorer.data.AppInfo
import com.kn.explorer.data.AppRepository
import com.kn.explorer.ui.browser.CheckBadge
import com.kn.explorer.ui.browser.ProgressDialog
import com.kn.explorer.ui.theme.KnColors
import com.kn.explorer.ui.theme.knCard
import com.kn.explorer.ui.theme.tint
import com.kn.explorer.util.FileOpener
import com.kn.explorer.util.formatSize
import java.util.Date

@Composable
fun AppsScreen(onOpenFolder: (java.io.File) -> Unit) {
    val context = LocalContext.current
    val vm: AppsViewModel = viewModel()
    val all by vm.apps.collectAsStateWithLifecycle()
    val visible by vm.visible.collectAsStateWithLifecycle()
    val filter by vm.filter.collectAsStateWithLifecycle()
    val query by vm.query.collectAsStateWithLifecycle()
    val sort by vm.sort.collectAsStateWithLifecycle()
    val selected by vm.selected.collectAsStateWithLifecycle()
    val progress by vm.progress.collectAsStateWithLifecycle()
    val selecting = selected.isNotEmpty()

    var searching by remember { mutableStateOf(false) }
    var sortMenu by remember { mutableStateOf(false) }
    var details by remember { mutableStateOf<AppInfo?>(null) }

    LaunchedEffect(vm) { vm.events.collect { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() } }
    // Picks up installs / uninstalls made while we were away
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.reload() }
    BackHandler(enabled = searching && !selecting) { searching = false; vm.query.value = "" }
    BackHandler(enabled = selecting) { vm.clearSelection() }

    val share: (List<AppInfo>) -> Unit = { apps -> vm.extract(apps, forShare = true) { files -> FileOpener.share(context, files) } }

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxWidth().background(KnColors.TopBar).statusBarsPadding()) {
            if (selecting) {
                Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { vm.clearSelection() }) { Icon(Icons.Outlined.Close, stringResource(R.string.cancel)) }
                    Text(
                        stringResource(R.string.n_selected, selected.size),
                        style = MaterialTheme.typography.titleLarge,
                        color = KnColors.Turquoise,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = { vm.selectAllVisible() }) {
                        Icon(Icons.Outlined.SelectAll, stringResource(R.string.select_all), tint = KnColors.Turquoise)
                    }
                }
            } else if (searching) {
                SearchBar(query, onChange = { vm.query.value = it }, onClose = { searching = false; vm.query.value = "" })
            } else {
                Row(
                    Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.nav_apps), style = MaterialTheme.typography.titleLarge)
                        visible?.let { list ->
                            Text(
                                context.resources.getQuantityString(R.plurals.apps_count, list.size, list.size) +
                                    " · " + context.formatSize(list.sumOf { it.size }),
                                style = MaterialTheme.typography.bodySmall,
                                color = KnColors.Muted,
                            )
                        }
                    }
                    IconButton(onClick = { searching = true }) { Icon(Icons.Outlined.Search, stringResource(R.string.search)) }
                    Box {
                        IconButton(onClick = { sortMenu = true }) { Icon(Icons.AutoMirrored.Outlined.Sort, stringResource(R.string.sort_by)) }
                        DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }, containerColor = KnColors.SheetHigh) {
                            AppSort.entries.forEach { s ->
                                DropdownMenuItem(
                                    text = { Text(stringResource(s.labelRes())) },
                                    leadingIcon = {
                                        RadioButton(
                                            selected = s == sort,
                                            onClick = null,
                                            colors = RadioButtonDefaults.colors(selectedColor = KnColors.Turquoise),
                                        )
                                    },
                                    onClick = { vm.sort.value = s; sortMenu = false },
                                )
                            }
                        }
                    }
                }
            }
            // User / System / All
            val counts = remember(all) {
                val list = all ?: emptyList()
                mapOf(
                    AppFilter.USER to list.count { !it.isSystem },
                    AppFilter.SYSTEM to list.count { it.isSystem },
                    AppFilter.ALL to list.size,
                )
            }
            LazyRow(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(AppFilter.entries) { f ->
                    FilterChip(
                        label = stringResource(f.labelRes()) + " (${counts[f] ?: 0})",
                        selected = f == filter,
                        onClick = { vm.filter.value = f },
                    )
                }
            }
        }

        Box(Modifier.fillMaxSize()) {
            val list = visible
            if (list == null) {
                CircularProgressIndicator(color = KnColors.Turquoise, modifier = Modifier.align(Alignment.Center))
            } else {
                LazyColumn(contentPadding = PaddingValues(start = 6.dp, end = 6.dp, top = 6.dp, bottom = 96.dp), modifier = Modifier.fillMaxSize()) {
                    items(list, key = { it.packageName }) { app ->
                        AppRow(
                            app = app,
                            selected = app.packageName in selected,
                            onClick = { if (selecting) vm.toggle(app.packageName) else details = app },
                            onLongClick = { vm.toggle(app.packageName) },
                            onMore = { details = app },
                            modifier = Modifier.animateItem(),
                        )
                    }
                }
            }

            if (selecting) {
                Row(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(12.dp)
                        .knCard(radius = 22.dp, color = KnColors.Overlay).padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    BarButton(Icons.Outlined.Download, stringResource(R.string.extract_apk)) { vm.extract(vm.selectedApps()) }
                    BarButton(Icons.Outlined.Share, stringResource(R.string.action_share)) { share(vm.selectedApps()) }
                }
            }
        }
    }

    details?.let { app ->
        AppDetailsSheet(
            app = app,
            onExtract = { details = null; vm.extract(listOf(app)) },
            onShare = { details = null; share(listOf(app)) },
            onOpen = {
                details = null
                AppRepository.launchIntent(context, app.packageName)?.let { context.startActivity(it) }
                    ?: Toast.makeText(context, R.string.app_no_launch, Toast.LENGTH_SHORT).show()
            },
            onInfo = {
                details = null
                context.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", app.packageName, null))
                )
            },
            onUninstall = {
                details = null
                context.startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:${app.packageName}")))
            },
            onShowFolder = { details = null; onOpenFolder(AppRepository.outputDir.apply { mkdirs() }) },
            onDismiss = { details = null },
        )
    }
    progress?.let { ProgressDialog(stringResource(R.string.op_extracting_apk), it) { vm.cancel() } }
}

private fun AppFilter.labelRes() = when (this) {
    AppFilter.USER -> R.string.apps_user
    AppFilter.SYSTEM -> R.string.apps_system
    AppFilter.ALL -> R.string.apps_all
}

private fun AppSort.labelRes() = when (this) {
    AppSort.NAME -> R.string.sort_name
    AppSort.SIZE -> R.string.sort_size
    AppSort.INSTALLED -> R.string.apps_sort_installed
    AppSort.UPDATED -> R.string.apps_sort_updated
}

@Composable
private fun SearchBar(query: String, onChange: (String) -> Unit, onClose: () -> Unit) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onClose) { Icon(Icons.Outlined.Close, stringResource(R.string.cancel)) }
        TextField(
            value = query,
            onValueChange = onChange,
            singleLine = true,
            placeholder = { Text(stringResource(R.string.apps_search_hint), color = KnColors.Muted) },
            colors = TextFieldDefaults.colors(
                focusedContainerColor = KnColors.Card,
                unfocusedContainerColor = KnColors.Card,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
                cursorColor = KnColors.Turquoise,
            ),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.weight(1f).padding(end = 8.dp).focusRequester(focus),
        )
    }
}

@Composable
private fun FilterChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        label,
        style = MaterialTheme.typography.labelMedium,
        color = if (selected) KnColors.Turquoise else KnColors.Text,
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .background(if (selected) KnColors.TurquoiseDim else KnColors.Background)
            .border(1.dp, if (selected) KnColors.TurquoiseBorder else KnColors.Border, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 7.dp),
    )
}

@Composable
fun AppIcon(packageName: String, size: Dp) {
    val context = LocalContext.current
    val bitmap by produceState<ImageBitmap?>(null, packageName) { value = AppRepository.icon(context, packageName) }
    Box(
        Modifier.size(size).clip(RoundedCornerShape(size / 4)).background(KnColors.Lime.tint()),
        contentAlignment = Alignment.Center,
    ) {
        val b = bitmap
        if (b != null) Image(b, null, Modifier.size(size))
        else Icon(Icons.Outlined.Android, null, tint = KnColors.Lime, modifier = Modifier.size(size * 0.55f))
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AppRow(
    app: AppInfo,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onMore: () -> Unit,
    modifier: Modifier,
) {
    val context = LocalContext.current
    Row(
        modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
            .then(if (selected) Modifier.knCard(selected = true, radius = 14.dp) else Modifier.clip(RoundedCornerShape(14.dp)))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(start = 10.dp, end = 2.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box {
            AppIcon(app.packageName, 44.dp)
            if (selected) CheckBadge(Modifier.align(Alignment.BottomEnd).offset(4.dp, 4.dp).size(18.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(app.label, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                listOfNotNull(
                    app.versionName.takeIf { it.isNotEmpty() }?.let { "v$it" },
                    context.formatSize(app.size),
                    if (app.isSplit) "APKS" else null,
                ).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = KnColors.Muted,
                maxLines = 1,
            )
            Text(app.packageName, style = MaterialTheme.typography.labelSmall, color = KnColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        IconButton(onClick = onMore) { Icon(Icons.Outlined.MoreVert, null, tint = KnColors.Muted) }
    }
}

@Composable
private fun BarButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    Column(
        Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(horizontal = 18.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, tint = KnColors.Turquoise, modifier = Modifier.size(22.dp))
        Text(label, style = MaterialTheme.typography.labelSmall)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppDetailsSheet(
    app: AppInfo,
    onExtract: () -> Unit,
    onShare: () -> Unit,
    onOpen: () -> Unit,
    onInfo: () -> Unit,
    onUninstall: () -> Unit,
    onShowFolder: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val date = { t: Long -> DateFormat.getMediumDateFormat(context).format(Date(t)) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = KnColors.Sheet,
    ) {
        Column(Modifier.padding(horizontal = 20.dp).navigationBarsPadding().padding(bottom = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppIcon(app.packageName, 56.dp)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(app.label, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(app.packageName, style = MaterialTheme.typography.bodySmall, color = KnColors.Muted)
                }
            }
            Spacer(Modifier.height(14.dp))
            Detail(stringResource(R.string.app_version), "${app.versionName} (${app.versionCode})")
            Detail(stringResource(R.string.prop_size), context.formatSize(app.size) + if (app.isSplit) " · " + stringResource(R.string.app_split, app.splitPaths.size + 1) else "")
            Detail(stringResource(R.string.app_installed), date(app.installed))
            Detail(stringResource(R.string.app_updated), date(app.updated))
            Detail(stringResource(R.string.app_sdk), "min ${app.minSdk} · target ${app.targetSdk}")
            Detail(stringResource(R.string.app_type), stringResource(if (app.isSystem) R.string.apps_system else R.string.apps_user))
            Spacer(Modifier.height(12.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BigAction(Icons.Outlined.Download, stringResource(R.string.extract_apk), primary = true, modifier = Modifier.weight(1f), onClick = onExtract)
                BigAction(Icons.Outlined.Share, stringResource(R.string.action_share), modifier = Modifier.weight(1f), onClick = onShare)
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BigAction(Icons.AutoMirrored.Outlined.OpenInNew, stringResource(R.string.app_open), modifier = Modifier.weight(1f), onClick = onOpen)
                BigAction(Icons.Outlined.Info, stringResource(R.string.app_info), modifier = Modifier.weight(1f), onClick = onInfo)
                if (!app.isSystem) {
                    BigAction(Icons.Outlined.Delete, stringResource(R.string.app_uninstall), danger = true, modifier = Modifier.weight(1f), onClick = onUninstall)
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(
                stringResource(R.string.apk_folder_hint),
                style = MaterialTheme.typography.bodySmall,
                color = KnColors.Turquoise,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onShowFolder).padding(vertical = 6.dp),
            )
        }
    }
}

@Composable
private fun Detail(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = KnColors.Muted, modifier = Modifier.width(96.dp))
        Text(value, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun BigAction(
    icon: ImageVector,
    label: String,
    modifier: Modifier,
    primary: Boolean = false,
    danger: Boolean = false,
    onClick: () -> Unit,
) {
    val color = when {
        danger -> KnColors.Danger
        primary -> KnColors.Background
        else -> KnColors.Turquoise
    }
    Column(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .background(if (primary) KnColors.Turquoise else KnColors.CardHigh)
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, tint = color)
        Spacer(Modifier.height(4.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = if (primary) KnColors.Background else KnColors.Text, maxLines = 1)
    }
}
