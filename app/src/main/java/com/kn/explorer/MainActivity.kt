package com.kn.explorer

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.kn.explorer.ui.KnApp
import com.kn.explorer.ui.permission.PermissionScreen
import com.kn.explorer.ui.theme.KnExplorerTheme
import com.kn.explorer.util.StoragePermission

class MainActivity : AppCompatActivity() {
    private fun handleOpen(i: android.content.Intent?) {
        if (i?.action != com.kn.explorer.widget.Shortcuts.ACTION_OPEN) return
        i.getStringExtra("path")?.let { com.kn.explorer.data.UiRequests.openPath.value = it }
        i.getStringExtra("route")?.let { com.kn.explorer.data.UiRequests.openRoute.value = it }
    }

    override fun onStop() {
        super.onStop()
        com.kn.explorer.widget.WidgetRenderer.refreshAll(this)
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        handleOpen(intent)
        com.kn.explorer.data.smb.SmbLink.handle(intent.data)
        com.kn.explorer.data.remote.CloudAuth.handleRedirect(intent.data)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleOpen(intent)
        com.kn.explorer.data.smb.SmbLink.handle(intent?.data)
        com.kn.explorer.data.remote.CloudAuth.handleRedirect(intent?.data)
        enableEdgeToEdge()
        setContent {
            KnExplorerTheme {
                val context = LocalContext.current
                var granted by remember { mutableStateOf(StoragePermission.hasAllFilesAccess(context)) }

                // Re-check when the user comes back from the system settings screen
                LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
                    granted = StoragePermission.hasAllFilesAccess(context)
                }

                if (granted) {
                    KnApp()
                } else {
                    PermissionScreen(onLegacyResult = {
                        granted = StoragePermission.hasAllFilesAccess(context)
                    })
                }
            }
        }
    }
}
