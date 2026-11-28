package com.kn.explorer.data

import kotlinx.coroutines.flow.MutableStateFlow

/** One-shot hints passed between screens (which tab to open, which kind of server to add). */
object UiRequests {
    @Volatile var transfersTab: Int = 0
    @Volatile var addType: String? = null
    /** Set by widgets and shortcuts: open this folder/file, or go to this screen. */
    val openPath = MutableStateFlow<String?>(null)
    val openRoute = MutableStateFlow<String?>(null)
}
