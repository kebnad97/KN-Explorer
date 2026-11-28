package com.kn.explorer.widget

import android.content.Context

/** Settings of one placed widget (edited in the widget editor). */
data class WidgetCfg(
    val kind: String,
    val title: String = "",
    val folder: String = "",
    val columns: Int = 2,
    val sort: String = "name",
    val showDetails: Boolean = true,
    val opacity: Int = 100,
    val accent: Int = 0,
    val items: String = "images,videos,audio,downloads,search",
    val max: Int = 8,
    val radius: Int = 2,
    val theme: String = "dark",
    val textSize: Int = 1,
)

object WidgetStore {
    val ACCENTS = listOf(0xFF40E0D0, 0xFF4FA3E0, 0xFF5CC87A, 0xFFE5A93C, 0xFFA070E6, 0xFFE5534B).map { it.toInt() }
    fun bgColor(w: WidgetCfg) = if (w.theme == "light") 0xFFF4F7F7.toInt() else 0xFF182325.toInt()
    fun textColor(w: WidgetCfg) = if (w.theme == "light") 0xFF162022.toInt() else 0xFFE6EEEE.toInt()
    fun mutedColor(w: WidgetCfg) = if (w.theme == "light") 0xFF5B6B6D.toInt() else 0xFF8A9A9C.toInt()
    /** Text size multiplier: small, normal, large. */
    fun scale(w: WidgetCfg) = when (w.textSize) { 0 -> 0.88f; 2 -> 1.15f; else -> 1f }

    private fun p(c: Context) = c.applicationContext.getSharedPreferences("widgets", 0)

    fun get(c: Context, id: Int, kind: String): WidgetCfg {
        val s = p(c); val k = "$id."
        if (!s.contains(k + "kind")) return WidgetCfg(kind)
        return WidgetCfg(
            kind = kind,
            title = s.getString(k + "title", "") ?: "",
            folder = s.getString(k + "folder", "") ?: "",
            columns = s.getInt(k + "columns", 2),
            sort = s.getString(k + "sort", "name") ?: "name",
            showDetails = s.getBoolean(k + "details", true),
            opacity = s.getInt(k + "opacity", 100),
            accent = s.getInt(k + "accent", 0),
            items = s.getString(k + "items", "") ?: "",
            max = s.getInt(k + "max", 8),
            radius = s.getInt(k + "radius", 2),
            theme = s.getString(k + "theme", "dark") ?: "dark",
            textSize = s.getInt(k + "textSize", 1),
        )
    }

    fun save(c: Context, id: Int, w: WidgetCfg) {
        val k = "$id."
        p(c).edit().putString(k + "kind", w.kind).putString(k + "title", w.title).putString(k + "folder", w.folder)
            .putInt(k + "columns", w.columns).putString(k + "sort", w.sort).putBoolean(k + "details", w.showDetails)
            .putInt(k + "opacity", w.opacity).putInt(k + "accent", w.accent).putString(k + "items", w.items)
            .putInt(k + "max", w.max).putInt(k + "radius", w.radius).putString(k + "theme", w.theme)
            .putInt(k + "textSize", w.textSize).apply()
    }

    fun remove(c: Context, id: Int) {
        val e = p(c).edit()
        p(c).all.keys.filter { it.startsWith("$id.") }.forEach { e.remove(it) }
        e.apply()
    }
}
