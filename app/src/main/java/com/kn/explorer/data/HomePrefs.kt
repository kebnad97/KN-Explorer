package com.kn.explorer.data

import com.kn.explorer.data.remote.AppContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** What the Home screen shows and in which order. */
object HomePrefs {
    val sections = listOf("storage", "categories", "web", "network", "tools", "utils", "bookmarks", "recents")
    private fun p() = AppContext.app.getSharedPreferences("home", 0)

    private val _order = MutableStateFlow(readOrder())
    private val _hidden = MutableStateFlow(readSet("hidden"))
    private val _hiddenTiles = MutableStateFlow(readSet("hiddenTiles"))
    val order: StateFlow<List<String>> = _order
    val hidden: StateFlow<Set<String>> = _hidden
    val hiddenTiles: StateFlow<Set<String>> = _hiddenTiles

    private fun readSet(k: String): Set<String> = p().getString(k, "")!!.split(',').filter { it.isNotBlank() }.toSet()
    private fun readOrder(): List<String> {
        val saved = p().getString("order", "")!!.split(',').filter { it in sections }
        return saved + sections.filter { it !in saved }
    }

    fun move(id: String, delta: Int) {
        val l = _order.value.toMutableList()
        val i = l.indexOf(id); val j = i + delta
        if (i < 0 || j < 0 || j >= l.size) return
        l.removeAt(i); l.add(j, id)
        _order.value = l; p().edit().putString("order", l.joinToString(",")).apply()
    }
    fun setVisible(id: String, on: Boolean) {
        _hidden.value = if (on) _hidden.value - id else _hidden.value + id
        p().edit().putString("hidden", _hidden.value.joinToString(",")).apply()
    }
    fun setTileVisible(name: String, on: Boolean) {
        _hiddenTiles.value = if (on) _hiddenTiles.value - name else _hiddenTiles.value + name
        p().edit().putString("hiddenTiles", _hiddenTiles.value.joinToString(",")).apply()
    }
    var tabletSplit: Boolean
        get() = p().getBoolean("tabletSplit", true)
        set(v) { p().edit().putBoolean("tabletSplit", v).apply() }

    fun reset() {
        val ts = tabletSplit
        p().edit().clear().putBoolean("tabletSplit", ts).apply()
        _order.value = sections; _hidden.value = emptySet(); _hiddenTiles.value = emptySet()
    }
}
