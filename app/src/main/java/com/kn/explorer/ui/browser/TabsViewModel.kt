package com.kn.explorer.ui.browser

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStoreOwner
import com.kn.explorer.data.HomePrefs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Open tabs and split-screen state. ONE tab list is shared by both panels: each panel
 * shows one tab of that list ([paneTabs]); tapping a tab assigns it to the active panel.
 */
class TabsViewModel : ViewModel() {
    private var nextId = 1

    /** Split screen is switched on once by itself on wide screens. */
    var autoSplitDone = false

    /** Saved tabs are restored once per process. */
    var restored = false

    private val _tabs = MutableStateFlow(listOf(0))
    val tabs: StateFlow<List<Int>> = _tabs

    /** The tab shown in panel 1 and in panel 2 (panel 2 only matters in split screen). */
    private val _paneTabs = MutableStateFlow(listOf(0, 0))
    val paneTabs: StateFlow<List<Int>> = _paneTabs

    /** The tab of the active panel. */
    private val _active = MutableStateFlow(0)
    val active: StateFlow<Int> = _active

    private val _split = MutableStateFlow(HomePrefs.dualChosen && HomePrefs.dualOn)
    val split: StateFlow<Boolean> = _split

    /** 0 = first panel, 1 = second panel in split screen. */
    private val _activePane = MutableStateFlow(0)
    val activePane: StateFlow<Int> = _activePane

    private val _orient = MutableStateFlow(HomePrefs.dualOrient)
    /** 0 = automatic, 1 = side by side, 2 = stacked. */
    val orient: StateFlow<Int> = _orient

    private fun idx() = if (_split.value) _activePane.value else 0

    private fun sync() { _active.value = _paneTabs.value[idx()] }

    /** The second panel must not show the same tab as the first one while another tab exists. */
    private fun fixSecond() {
        val p = _paneTabs.value
        if (p[0] == p[1]) {
            val other = _tabs.value.firstOrNull { it != p[0] }
            if (other != null) _paneTabs.value = listOf(p[0], other)
        }
    }

    private fun setPane(i: Int, id: Int) {
        val p = _paneTabs.value.toMutableList()
        if (_split.value && p[1 - i] == id) p[1 - i] = p[i]   // swap, so the panels never show one tab
        p[i] = id
        _paneTabs.value = p
        fixSecond()
        sync()
    }

    /** Adds a tab and shows it in the active panel. */
    fun newTab(): Int {
        val id = nextId++
        _tabs.value = _tabs.value + id
        setPane(idx(), id)
        return id
    }

    fun select(id: Int) {
        if (id !in _tabs.value) return
        setPane(idx(), id)
    }

    fun close(id: Int) {
        val list = _tabs.value
        if (list.size <= 1) return
        val index = list.indexOf(id)
        val rest = list - id
        _tabs.value = rest
        val fallback = rest[(index - 1).coerceAtLeast(0)]
        _paneTabs.value = _paneTabs.value.map { if (it == id) fallback else it }
        if (rest.size == 1) {
            _paneTabs.value = listOf(rest[0], rest[0])
            if (_split.value) { _split.value = false; _activePane.value = 0 }
        } else fixSecond()
        sync()
    }

    /** Keeps only the tab of the active panel. */
    fun closeOthers() {
        val keep = _active.value
        _tabs.value = listOf(keep)
        _paneTabs.value = listOf(keep, keep)
        _split.value = false
        _activePane.value = 0
        sync()
    }

    fun cycleOrient() {
        _orient.value = (_orient.value + 1) % 3
        HomePrefs.dualOrient = _orient.value
    }

    /** Needs two tabs: returns the id of a tab created for the second panel, or -1. */
    private fun splitOn(): Int {
        var created = -1
        if (_tabs.value.size < 2) {
            created = nextId++
            _tabs.value = _tabs.value + created
            _paneTabs.value = listOf(_paneTabs.value[0], created)
        } else fixSecond()
        _split.value = true
        _activePane.value = 0
        sync()
        return created
    }

    private fun splitOff() {
        if (_activePane.value == 1) _paneTabs.value = listOf(_paneTabs.value[1], _paneTabs.value[0])
        _split.value = false
        _activePane.value = 0
        sync()
    }

    /** The user's own choice: remembered for next time. Returns a newly created tab id or -1. */
    fun toggleSplit(): Int {
        val created = if (_split.value) { splitOff(); -1 } else splitOn()
        HomePrefs.dualChosen = true
        HomePrefs.dualOn = _split.value
        return created
    }

    /** Automatic switch-on for wide screens; not remembered as a choice. */
    fun autoSplit(): Int = splitOn()

    fun setActivePane(pane: Int) {
        if (_activePane.value != pane) { _activePane.value = pane; sync() }
    }

    // ---------- Saved state ----------

    /** Folder of every tab, paired with its id. */
    fun toJson(dirs: Map<Int, String>): String {
        val arr = JSONArray()
        _tabs.value.forEach { id -> arr.put(JSONObject().put("id", id).put("dir", dirs[id] ?: "")) }
        return JSONObject()
            .put("tabs", arr)
            .put("panes", JSONArray(_paneTabs.value))
            .put("activePane", _activePane.value)
            .put("split", _split.value)
            .toString()
    }

    /** Applies saved tabs; returns the folder to open in each tab. */
    fun restore(json: String): Map<Int, String> {
        val out = linkedMapOf<Int, String>()
        runCatching {
            val o = JSONObject(json)
            val arr = o.getJSONArray("tabs")
            val ids = mutableListOf<Int>()
            for (i in 0 until arr.length()) {
                val t = arr.getJSONObject(i)
                val id = t.getInt("id")
                if (id !in ids) { ids += id; out[id] = t.optString("dir") }
            }
            if (ids.isEmpty()) return emptyMap()
            nextId = (ids.max()) + 1
            _tabs.value = ids
            val p = o.optJSONArray("panes")
            val a = p?.optInt(0, ids[0]) ?: ids[0]
            val b = p?.optInt(1, ids[0]) ?: ids[0]
            _paneTabs.value = listOf(if (a in ids) a else ids[0], if (b in ids) b else ids[0])
            val wantSplit = o.optBoolean("split", false) && ids.size > 1
            _split.value = wantSplit
            _activePane.value = if (wantSplit) o.optInt("activePane", 0).coerceIn(0, 1) else 0
            fixSecond()
            sync()
        }
        return out
    }

    companion object {
        fun tabKey(id: Int) = "tab_$id"

        /** Same instance as long as the activity lives. */
        fun browserVm(owner: ViewModelStoreOwner, key: String): BrowserViewModel =
            ViewModelProvider(owner)[key, BrowserViewModel::class.java]

        private fun prefs(c: Context) = c.getSharedPreferences("tabs", 0)

        fun save(c: Context, owner: ViewModelStoreOwner, vm: TabsViewModel) {
            val dirs = vm.tabs.value.associateWith { browserVm(owner, tabKey(it)).dir.value.absolutePath }
            prefs(c).edit().putString("state", vm.toJson(dirs)).apply()
        }

        /** Restores the saved tabs into [vm] and re-opens each tab's folder. */
        fun load(c: Context, owner: ViewModelStoreOwner, vm: TabsViewModel) {
            if (vm.restored) return
            vm.restored = true
            val json = prefs(c).getString("state", null) ?: return
            vm.restore(json).forEach { (id, path) ->
                val f = File(path)
                if (path.isNotEmpty() && f.isDirectory) browserVm(owner, tabKey(id)).open(f)
            }
        }
    }
}
