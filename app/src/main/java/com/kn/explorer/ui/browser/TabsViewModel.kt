package com.kn.explorer.ui.browser

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStoreOwner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Open tabs and split-screen state. Each tab / pane has its own BrowserViewModel. */
class TabsViewModel : ViewModel() {
    private var nextId = 1

    /** Split screen is switched on once by itself on wide screens. */
    var autoSplitDone = false

    private val _tabs = MutableStateFlow(listOf(0))
    val tabs: StateFlow<List<Int>> = _tabs

    private val _active = MutableStateFlow(0)
    val active: StateFlow<Int> = _active

    private val _split = MutableStateFlow(com.kn.explorer.data.HomePrefs.dualChosen && com.kn.explorer.data.HomePrefs.dualOn)
    val split: StateFlow<Boolean> = _split

    /** 0 = main pane (the active tab), 1 = second pane in split screen. */
    private val _activePane = MutableStateFlow(0)
    val activePane: StateFlow<Int> = _activePane

    fun newTab(): Int {
        val id = nextId++
        _tabs.value = _tabs.value + id
        _active.value = id
        _activePane.value = 0
        return id
    }

    fun select(id: Int) {
        _active.value = id
        _activePane.value = 0
    }

    fun close(id: Int) {
        val list = _tabs.value
        if (list.size <= 1) return
        val index = list.indexOf(id)
        _tabs.value = list - id
        if (_active.value == id) _active.value = _tabs.value[(index - 1).coerceAtLeast(0)]
    }

    private val _orient = MutableStateFlow(com.kn.explorer.data.HomePrefs.dualOrient)
    /** 0 = automatic, 1 = side by side, 2 = stacked. */
    val orient: StateFlow<Int> = _orient

    fun cycleOrient() {
        _orient.value = (_orient.value + 1) % 3
        com.kn.explorer.data.HomePrefs.dualOrient = _orient.value
    }

    /** The user's own choice: remembered for next time. */
    fun toggleSplit() {
        _split.value = !_split.value
        _activePane.value = 0
        com.kn.explorer.data.HomePrefs.dualChosen = true
        com.kn.explorer.data.HomePrefs.dualOn = _split.value
    }

    /** Automatic switch-on for wide screens; not remembered as a choice. */
    fun autoSplit() {
        _split.value = true
        _activePane.value = 0
    }

    fun setActivePane(pane: Int) {
        if (_activePane.value != pane) _activePane.value = pane
    }

    companion object {
        const val SECOND_PANE_KEY = "pane2"
        fun tabKey(id: Int) = "tab_$id"

        /** Same instance as long as the activity lives. */
        fun browserVm(owner: ViewModelStoreOwner, key: String): BrowserViewModel =
            ViewModelProvider(owner)[key, BrowserViewModel::class.java]
    }
}
