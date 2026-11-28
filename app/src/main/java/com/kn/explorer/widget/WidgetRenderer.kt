package com.kn.explorer.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.text.format.Formatter
import android.widget.RemoteViews
import com.kn.explorer.R
import com.kn.explorer.util.StorageInfo
import java.io.File

object WidgetRenderer {
    val providers = listOf(FolderWidget::class.java, RecentWidget::class.java, StorageWidget::class.java, ShortcutsWidget::class.java)

    fun kindOf(c: Context, id: Int): String {
        val cls = AppWidgetManager.getInstance(c).getAppWidgetInfo(id)?.provider?.className.orEmpty()
        return when {
            cls.endsWith("RecentWidget") -> "recent"
            cls.endsWith("StorageWidget") -> "storage"
            cls.endsWith("ShortcutsWidget") -> "shortcuts"
            else -> "folder"
        }
    }

    fun config(c: Context, id: Int) = WidgetStore.get(c, id, kindOf(c, id))

    private fun pi(c: Context, code: Int, i: Intent, mutable: Boolean = false): PendingIntent {
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or
            if (mutable && Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else PendingIntent.FLAG_IMMUTABLE
        return PendingIntent.getActivity(c, code, i, flags)
    }

    fun update(c: Context, mgr: AppWidgetManager, id: Int) {
        val w = config(c, id)
        val accent = WidgetStore.ACCENTS[w.accent.coerceIn(0, WidgetStore.ACCENTS.lastIndex)]
        val alpha = (w.opacity.coerceIn(20, 100) * 255 / 100)
        val rv = when (w.kind) {
            "storage" -> storage(c, w, id)
            "shortcuts" -> shortcuts(c, w, id, accent)
            else -> files(c, w, id, accent)
        }
        rv.setInt(R.id.bg, "setImageAlpha", alpha)
        mgr.updateAppWidget(id, rv)
        if (w.kind == "folder" || w.kind == "recent") mgr.notifyAppWidgetViewDataChanged(id, R.id.grid)
    }

    private fun files(c: Context, w: WidgetCfg, id: Int, accent: Int): RemoteViews {
        val rv = RemoteViews(c.packageName, if (w.columns == 1) R.layout.widget_files_c1 else R.layout.widget_files_c2)
        val title = w.title.ifBlank {
            if (w.kind == "recent") c.getString(R.string.widget_recent_title)
            else File(w.folder).name.ifBlank { c.getString(R.string.storage_internal) }
        }
        rv.setTextViewText(R.id.title, title)
        rv.setInt(R.id.hicon, "setColorFilter", accent)
        rv.setImageViewResource(R.id.hicon, if (w.kind == "recent") R.drawable.ic_w_file else R.drawable.ic_w_folder)
        val svc = Intent(c, WidgetService::class.java).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
        svc.data = Uri.parse(svc.toUri(Intent.URI_INTENT_SCHEME))
        rv.setRemoteAdapter(R.id.grid, svc)
        rv.setEmptyView(R.id.grid, R.id.empty)
        val head = if (w.kind == "recent") Shortcuts.openIntent(c) else Shortcuts.openIntent(c, path = w.folder.ifEmpty { android.os.Environment.getExternalStorageDirectory().absolutePath })
        rv.setOnClickPendingIntent(R.id.header, pi(c, id * 10, head))
        rv.setPendingIntentTemplate(R.id.grid, pi(c, id * 10 + 1, Shortcuts.openIntent(c), mutable = true))
        return rv
    }

    private fun storage(c: Context, w: WidgetCfg, id: Int): RemoteViews {
        val rv = RemoteViews(c.packageName, R.layout.widget_storage)
        val s = StorageInfo.internal()
        val used = s.totalBytes - s.freeBytes
        rv.setTextViewText(R.id.title, w.title.ifBlank { c.getString(R.string.storage_internal) })
        rv.setTextViewText(R.id.used, c.getString(R.string.storage_used, Formatter.formatShortFileSize(c, used), Formatter.formatShortFileSize(c, s.totalBytes)))
        rv.setTextViewText(R.id.free, Formatter.formatShortFileSize(c, s.freeBytes))
        rv.setProgressBar(R.id.bar, 100, (used * 100 / s.totalBytes.coerceAtLeast(1)).toInt(), false)
        rv.setOnClickPendingIntent(R.id.root, pi(c, id * 10, Shortcuts.openIntent(c, path = android.os.Environment.getExternalStorageDirectory().absolutePath)))
        return rv
    }

    private fun shortcuts(c: Context, w: WidgetCfg, id: Int, accent: Int): RemoteViews {
        val rv = RemoteViews(c.packageName, R.layout.widget_shortcuts)
        val items = w.items.split(',').mapNotNull { Shortcuts.find(it) }.take(5)
        val slots = intArrayOf(R.id.s0, R.id.s1, R.id.s2, R.id.s3, R.id.s4)
        val icons = intArrayOf(R.id.s0i, R.id.s1i, R.id.s2i, R.id.s3i, R.id.s4i)
        val texts = intArrayOf(R.id.s0t, R.id.s1t, R.id.s2t, R.id.s3t, R.id.s4t)
        for (n in 0 until 5) {
            val q = items.getOrNull(n)
            if (q == null) { rv.setViewVisibility(slots[n], android.view.View.GONE); continue }
            rv.setViewVisibility(slots[n], android.view.View.VISIBLE)
            rv.setImageViewResource(icons[n], q.icon)
            rv.setInt(icons[n], "setColorFilter", accent)
            rv.setTextViewText(texts[n], c.getString(q.label))
            rv.setOnClickPendingIntent(slots[n], pi(c, id * 10 + n, Shortcuts.openIntent(c, q.path, q.route)))
        }
        return rv
    }

    fun refreshAll(c: Context) {
        val m = AppWidgetManager.getInstance(c)
        providers.forEach { cls ->
            m.getAppWidgetIds(ComponentName(c, cls)).forEach { runCatching { update(c, m, it) } }
        }
    }
}
