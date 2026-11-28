package com.kn.explorer.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.text.format.DateFormat
import android.text.format.Formatter
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import com.kn.explorer.R
import java.io.File
import java.util.Date

class WidgetService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory =
        Factory(applicationContext, intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 0))

    private class Factory(val c: Context, val id: Int) : RemoteViewsFactory {
        var files: List<File> = emptyList()
        var cfg = WidgetCfg("folder")

        override fun onCreate() {}
        override fun onDataSetChanged() {
            cfg = WidgetRenderer.config(c, id)
            files = runCatching { WidgetFiles.load(c, cfg) }.getOrDefault(emptyList())
        }
        override fun onDestroy() {}
        override fun getCount() = files.size
        override fun getViewAt(i: Int): RemoteViews {
            val f = files.getOrNull(i) ?: return RemoteViews(c.packageName, R.layout.widget_item)
            val rv = RemoteViews(c.packageName, R.layout.widget_item)
            rv.setTextViewText(R.id.name, f.name)
            val k = WidgetStore.scale(cfg)
            rv.setTextColor(R.id.name, WidgetStore.textColor(cfg)); rv.setTextColor(R.id.meta, WidgetStore.mutedColor(cfg))
            rv.setTextViewTextSize(R.id.name, android.util.TypedValue.COMPLEX_UNIT_SP, 13f * k)
            rv.setTextViewTextSize(R.id.meta, android.util.TypedValue.COMPLEX_UNIT_SP, 11f * k)
            val meta = if (!cfg.showDetails) "" else {
                val d = DateFormat.getMediumDateFormat(c).format(Date(f.lastModified()))
                if (f.isDirectory) d else Formatter.formatShortFileSize(c, f.length()) + " · " + d
            }
            rv.setTextViewText(R.id.meta, meta)
            rv.setViewVisibility(R.id.meta, if (meta.isEmpty()) android.view.View.GONE else android.view.View.VISIBLE)
            val (res, color) = kindOf(f)
            rv.setImageViewResource(R.id.icon, res)
            rv.setInt(R.id.icon, "setColorFilter", color)
            val thumb = if (i < 12) thumbOf(f) else null
            if (thumb != null) {
                rv.setImageViewBitmap(R.id.thumb, thumb); rv.setViewVisibility(R.id.thumb, android.view.View.VISIBLE)
            } else rv.setViewVisibility(R.id.thumb, android.view.View.GONE)
            rv.setOnClickFillInIntent(R.id.item, Intent().putExtra("path", f.absolutePath))
            return rv
        }
        override fun getLoadingView(): RemoteViews? = null
        override fun getViewTypeCount() = 1
        override fun getItemId(i: Int) = files.getOrNull(i)?.absolutePath.hashCode().toLong()
        override fun hasStableIds() = true

        private fun kindOf(f: File): Pair<Int, Int> {
            if (f.isDirectory) return R.drawable.ic_w_folder to 0xFF40E0D0.toInt()
            return when (f.extension.lowercase()) {
                "jpg", "jpeg", "png", "gif", "webp", "bmp", "heic" -> R.drawable.ic_w_image to 0xFF4FA3E0.toInt()
                "mp4", "mkv", "avi", "mov", "webm", "3gp" -> R.drawable.ic_w_video to 0xFFA070E6.toInt()
                "mp3", "wav", "m4a", "aac", "flac", "ogg", "opus" -> R.drawable.ic_w_audio to 0xFF7D88EA.toInt()
                "zip", "rar", "7z", "tar", "gz" -> R.drawable.ic_w_file to 0xFFE5A93C.toInt()
                "apk" -> R.drawable.ic_w_file to 0xFF8CC456.toInt()
                else -> R.drawable.ic_w_file to 0xFF5CC87A.toInt()
            }
        }

        private fun thumbOf(f: File): android.graphics.Bitmap? {
            if (!f.isFile || f.extension.lowercase() !in setOf("jpg", "jpeg", "png", "webp", "bmp")) return null
            return runCatching {
                val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(f.path, o)
                var s = 1
                while (o.outWidth / (s * 2) >= 96 && o.outHeight / (s * 2) >= 96) s *= 2
                BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = s })
            }.getOrNull()
        }
    }
}
