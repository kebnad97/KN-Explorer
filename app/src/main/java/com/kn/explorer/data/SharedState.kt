package com.kn.explorer.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Files waiting to be pasted. */
data class Clipboard(val paths: List<String>, val cut: Boolean)

/** State shared by every pane and tab. */
object SharedState {
    /** Copy/cut clipboard, so you can copy in one tab and paste in another. */
    val clipboard = MutableStateFlow<Clipboard?>(null)

    private val _changes = MutableStateFlow(0)
    /** Bumped after any file change; every pane refreshes when it moves. */
    val changes: StateFlow<Int> = _changes

    fun notifyChanged() { _changes.value = _changes.value + 1 }
}
