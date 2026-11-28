package com.kn.explorer.widget

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.Environment
import android.widget.Toast
import android.appwidget.AppWidgetManager
import androidx.core.content.ContextCompat
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.kn.explorer.MainActivity
import com.kn.explorer.R
import java.io.File

/** Things a widget slot or launcher shortcut can open. */
data class QuickItem(val id: String, val label: Int, val icon: Int, val route: String? = null, val path: String? = null)

object Shortcuts {
    const val ACTION_OPEN = "com.kn.explorer.OPEN"

    val catalog = listOf(
        QuickItem("images", R.string.cat_images, R.drawable.ic_w_image, route = "category/IMAGES"),
        QuickItem("videos", R.string.cat_videos, R.drawable.ic_w_video, route = "category/VIDEOS"),
        QuickItem("audio", R.string.cat_audio, R.drawable.ic_w_audio, route = "category/AUDIO"),
        QuickItem("docs", R.string.cat_docs, R.drawable.ic_w_file, route = "category/DOCS"),
        QuickItem("downloads", R.string.cat_downloads, R.drawable.ic_w_download,
            path = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS).absolutePath),
        QuickItem("search", R.string.search, R.drawable.ic_w_search, route = "search"),
        QuickItem("web", R.string.web_access, R.drawable.ic_w_cloud, route = "webaccess"),
        QuickItem("network", R.string.smb_title, R.drawable.ic_w_folder, route = "network"),
    )

    fun find(id: String) = catalog.firstOrNull { it.id == id }

    fun openIntent(c: Context, path: String? = null, route: String? = null): Intent =
        Intent(c, MainActivity::class.java).setAction(ACTION_OPEN)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .apply { path?.let { putExtra("path", it) }; route?.let { putExtra("route", it) } }

    private fun folderIcon(c: Context): IconCompat {
        val bmp = Bitmap.createBitmap(216, 216, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp); cv.drawColor(Color.parseColor("#182325"))
        ContextCompat.getDrawable(c, R.drawable.ic_w_folder)?.mutate()?.let {
            it.setTint(Color.parseColor("#40E0D0")); it.setBounds(54, 54, 162, 162); it.draw(cv)
        }
        return IconCompat.createWithAdaptiveBitmap(bmp)
    }

    /** Ask the launcher to place a shortcut that opens [folder]. */
    fun pinFolder(c: Context, folder: File): Boolean {
        if (!ShortcutManagerCompat.isRequestPinShortcutSupported(c)) return false
        val s = ShortcutInfoCompat.Builder(c, "folder_" + folder.absolutePath.hashCode())
            .setShortLabel(folder.name.ifEmpty { c.getString(R.string.app_name) })
            .setIcon(folderIcon(c)).setIntent(openIntent(c, path = folder.absolutePath)).build()
        return ShortcutManagerCompat.requestPinShortcut(c, s, null)
    }

    /** Long-press menu of the app icon. */
    fun publishDefaults(c: Context) = runCatching {
        val list = listOf("downloads", "search", "web").mapNotNull { find(it) }.map { q ->
            ShortcutInfoCompat.Builder(c, "q_" + q.id).setShortLabel(c.getString(q.label))
                .setIcon(IconCompat.createWithResource(c, q.icon))
                .setIntent(openIntent(c, q.path, q.route)).build()
        }
        ShortcutManagerCompat.setDynamicShortcuts(c, list)
    }

    fun pinWidget(c: Context, cls: Class<*>) {
        val m = AppWidgetManager.getInstance(c)
        val ok = m.isRequestPinAppWidgetSupported && m.requestPinAppWidget(ComponentName(c, cls), null, null)
        if (!ok) Toast.makeText(c, R.string.widget_pin_manual, Toast.LENGTH_LONG).show()
    }
}
