package com.kn.explorer.ui

import com.kn.explorer.data.UiRequests
import androidx.annotation.StringRes
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.systemBars
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Android
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.kn.explorer.R
import androidx.lifecycle.viewmodel.compose.viewModel
import android.net.Uri
import androidx.navigation.NavType
import androidx.navigation.navArgument
import com.kn.explorer.data.Category
import androidx.compose.runtime.CompositionLocalProvider
import com.kn.explorer.ui.apps.AppsScreen
import com.kn.explorer.ui.archive.ArchiveScreen
import com.kn.explorer.ui.archive.LocalArchiveOpener
import com.kn.explorer.ui.bin.BinScreen
import com.kn.explorer.ui.web.WebAccessScreen
import com.kn.explorer.ui.network.NetworkScreen
import com.kn.explorer.ui.network.SmbBrowserScreen
import com.kn.explorer.ui.network.SmbGuideScreen
import com.kn.explorer.ui.lists.CategoryScreen
import com.kn.explorer.ui.lists.SearchScreen
import java.io.File
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import com.kn.explorer.ui.browser.FilesScreen
import com.kn.explorer.ui.browser.TabsViewModel
import com.kn.explorer.ui.common.ComingSoonScreen
import com.kn.explorer.ui.home.HomeScreen
import com.kn.explorer.ui.settings.SettingsScreen
import com.kn.explorer.ui.theme.KnColors

private enum class Tab(val route: String, @StringRes val label: Int, val icon: ImageVector) {
    Home("home", R.string.nav_home, Icons.Outlined.Home),
    Files("files", R.string.nav_files, Icons.Outlined.Folder),
    Apps("apps", R.string.nav_apps, Icons.Outlined.Apps),
    Settings("settings", R.string.nav_settings, Icons.Outlined.Settings),
}

@Composable
fun KnApp() {
    val nav = rememberNavController()
    val backStack by nav.currentBackStackEntryAsState()
    val current = backStack?.destination?.route
    // The activity owns every browser tab, so tabs survive switching screens
    val owner = checkNotNull(LocalViewModelStoreOwner.current)
    val tabsVm: TabsViewModel = viewModel()

    val smbLink by com.kn.explorer.data.smb.SmbLink.pending.collectAsStateWithLifecycle()
    androidx.compose.runtime.LaunchedEffect(smbLink) {
        if (smbLink != null) nav.navigate("network") { launchSingleTop = true }
    }

    fun goTo(route: String) {
        nav.navigate(route) {
            popUpTo(nav.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }
    val openFolder: (File) -> Unit = { folder ->
        tabsVm.setActivePane(0)
        TabsViewModel.browserVm(owner, TabsViewModel.tabKey(tabsVm.active.value)).open(folder)
        goTo(Tab.Files.route)
    }

    var sidebar by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    // Open tabs come back after the app was closed, and are saved whenever it goes to the background
    androidx.compose.runtime.LaunchedEffect(Unit) { TabsViewModel.load(ctx, owner, tabsVm) }
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_STOP) {
        if (tabsVm.restored) TabsViewModel.save(ctx, owner, tabsVm)
    }
    val reqPath by com.kn.explorer.data.UiRequests.openPath.collectAsStateWithLifecycle()
    androidx.compose.runtime.LaunchedEffect(reqPath) {
        reqPath?.let { p ->
            val f = java.io.File(p)
            if (f.isDirectory) openFolder(f) else if (f.isFile) com.kn.explorer.util.FileOpener.open(ctx, f)
            com.kn.explorer.data.UiRequests.openPath.value = null
        }
    }
    val reqRoute by com.kn.explorer.data.UiRequests.openRoute.collectAsStateWithLifecycle()
    androidx.compose.runtime.LaunchedEffect(reqRoute) {
        reqRoute?.let { r -> nav.navigate(r) { launchSingleTop = true }; com.kn.explorer.data.UiRequests.openRoute.value = null }
    }

    Scaffold(
        containerColor = KnColors.Background,
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets.systemBars.only(
            androidx.compose.foundation.layout.WindowInsetsSides.Bottom + androidx.compose.foundation.layout.WindowInsetsSides.Horizontal
        ),
    ) { padding ->
      CompositionLocalProvider(
          LocalArchiveOpener provides { file -> nav.navigate("archive?path=${Uri.encode(file.absolutePath)}") }
      ) {
        Box(Modifier.fillMaxSize().padding(padding)) {
        NavHost(
            navController = nav,
            startDestination = Tab.Home.route,
            modifier = Modifier.fillMaxSize(),
            enterTransition = { fadeIn(tween(220)) },
            exitTransition = { fadeOut(tween(180)) },
        ) {
            composable(Tab.Home.route) {
                HomeScreen(
                    onOpenFolder = openFolder,
                    onOpenBin = { nav.navigate("bin") },
                    onOpenCategory = { nav.navigate("category/${it.name}") },
                    onSearch = { nav.navigate("search") },
                    onOpenApps = { goTo(Tab.Apps.route) },
                    onOpenWebAccess = { nav.navigate("webaccess") },
                    onOpenNetwork = { nav.navigate("network") },
                    onOpenSmb = { id, share, path -> nav.navigate(smbRoute(id, share, path)) },
                    onOpenTransfers = { UiRequests.transfersTab = it; nav.navigate("transfers") },
                    onOpenRoute = { nav.navigate(it) },
                    onMenu = { sidebar = true },
                    onOpenSettings = { nav.navigate(Tab.Settings.route) { launchSingleTop = true } },
                )
            }


            composable(Tab.Files.route) {
                FilesScreen(owner, tabsVm, onSearch = { folder -> nav.navigate("search?dir=${Uri.encode(folder.absolutePath)}") }, onSettings = { nav.navigate(Tab.Settings.route) { launchSingleTop = true } }, onHome = { goTo(Tab.Home.route) }, onMenu = { sidebar = true })
            }
            composable(Tab.Apps.route) { AppsScreen(onOpenFolder = openFolder) }
            composable(Tab.Settings.route) { SettingsScreen(onBack = { nav.popBackStack() }) }
            composable("cleaner") { com.kn.explorer.ui.tools.CleanerScreen(onBack = { nav.popBackStack() }) }
            composable("analyzer") { com.kn.explorer.ui.tools.AnalyzerScreen(onBack = { nav.popBackStack() }, onOpenFolder = { f -> nav.popBackStack(); openFolder(f) }) }
            composable("vault") { com.kn.explorer.ui.tools.VaultScreen(onBack = { nav.popBackStack() }) }
            composable("compare") { com.kn.explorer.ui.tools.CompareScreen(onBack = { nav.popBackStack() }) }
            composable("organize") { com.kn.explorer.ui.tools.OrganizeScreen(onBack = { nav.popBackStack() }) }
            composable("tags") { com.kn.explorer.ui.tools.TagsScreen(onBack = { nav.popBackStack() }, onOpenFolder = { f -> nav.popBackStack(); openFolder(f) }) }
            composable("bin") { BinScreen(onBack = { nav.popBackStack() }) }
            composable("webaccess") { WebAccessScreen(onBack = { nav.popBackStack() }) }
            composable("transfers") { com.kn.explorer.ui.network.TransfersScreen(onBack = { nav.popBackStack() }) }
            composable("smbguide") { SmbGuideScreen(onBack = { nav.popBackStack() }) }
            composable("network") {
                NetworkScreen(
                    onBack = { nav.popBackStack() },
                    onGuide = { nav.navigate("smbguide") },
                    onTransfers = { UiRequests.transfersTab = 0; nav.navigate("transfers") },
                    onOpen = { id, share, path -> nav.navigate(smbRoute(id, share, path)) },
                )
            }
            composable(
                "smb/{server}?share={share}&path={path}",
                arguments = listOf(
                    navArgument("server") { type = NavType.StringType },
                    navArgument("share") { type = NavType.StringType; nullable = true; defaultValue = null },
                    navArgument("path") { type = NavType.StringType; defaultValue = "" },
                ),
            ) { entry ->
                SmbBrowserScreen(
                    serverId = entry.arguments?.getString("server") ?: "",
                    startShare = entry.arguments?.getString("share"),
                    startPath = entry.arguments?.getString("path") ?: "",
                    filesDir = { TabsViewModel.browserVm(owner, TabsViewModel.tabKey(tabsVm.active.value)).dir.value },
                    onBack = { nav.popBackStack() },
                    onOpenFolder = openFolder,
                    onView = { route -> nav.navigate(route) },
                )
            }
            composable("smbimage") { com.kn.explorer.ui.network.SmbImageViewer(onBack = { nav.popBackStack() }) }
            composable("smbplayer") { com.kn.explorer.ui.network.SmbPlayerScreen(onBack = { nav.popBackStack() }) }
            composable("smbpdf") { com.kn.explorer.ui.network.SmbPdfViewer(onBack = { nav.popBackStack() }) }
            composable(
                "archive?path={path}",
                arguments = listOf(navArgument("path") { type = NavType.StringType; nullable = true; defaultValue = null }),
            ) { entry ->
                val path = entry.arguments?.getString("path")
                if (path != null) {
                    ArchiveScreen(
                        path = path,
                        onBack = { nav.popBackStack() },
                        onOpenFolder = { folder -> nav.popBackStack(); openFolder(folder) },
                    )
                }
            }
            composable("category/{kind}") { entry ->
                val kind = runCatching { Category.valueOf(entry.arguments?.getString("kind") ?: "") }.getOrNull()
                if (kind != null) {
                    CategoryScreen(kind, onBack = { nav.popBackStack() }, onOpenFolder = openFolder)
                }
            }
            composable(
                "search?dir={dir}",
                arguments = listOf(navArgument("dir") { type = NavType.StringType; nullable = true; defaultValue = null }),
            ) { entry ->
                SearchScreen(
                    folder = entry.arguments?.getString("dir"),
                    onBack = { nav.popBackStack() },
                    onOpenFolder = openFolder,
                )
            }
        }
        if (sidebar) {
            androidx.activity.compose.BackHandler { sidebar = false }
            com.kn.explorer.ui.home.HomeSidebar(
                owner = owner,
                tabsVm = tabsVm,
                current = current,
                onSelectTab = { id -> tabsVm.select(id); goTo(Tab.Files.route) },
                onNewTab = {
                    val here = TabsViewModel.browserVm(owner, TabsViewModel.tabKey(tabsVm.active.value)).dir.value
                    val id = tabsVm.newTab()
                    TabsViewModel.browserVm(owner, TabsViewModel.tabKey(id)).open(here)
                    goTo(Tab.Files.route)
                },
                onToggleSplit = {
                    val here = TabsViewModel.browserVm(owner, TabsViewModel.tabKey(tabsVm.paneTabs.value[0])).dir.value
                    val wasOn = tabsVm.split.value
                    val id = tabsVm.toggleSplit()
                    if (id >= 0) TabsViewModel.browserVm(owner, TabsViewModel.tabKey(id)).open(here)
                    if (!wasOn) goTo(Tab.Files.route)
                },
                onSettings = { nav.navigate(Tab.Settings.route) { launchSingleTop = true } },
                onHome = { goTo(Tab.Home.route) },
                onClose = { sidebar = false },
                onFiles = { goTo(Tab.Files.route) },
                onApps = { goTo(Tab.Apps.route) },
                onNetwork = { nav.navigate("network") },
                onWebAccess = { nav.navigate("webaccess") },
                onBin = { nav.navigate("bin") },
                onRoute = { nav.navigate(it) },
            )
        }
        }
      }
    }
}

/** Route to a server (share list) or to a folder inside a share. */
private fun smbRoute(serverId: String, share: String?, path: String): String =
    "smb/${Uri.encode(serverId)}" + (if (share != null) "?share=${Uri.encode(share)}&path=${Uri.encode(path)}" else "")
