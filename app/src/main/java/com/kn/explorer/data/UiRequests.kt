package com.kn.explorer.data

/** One-shot hints passed between screens (which tab to open, which kind of server to add). */
object UiRequests {
    @Volatile var transfersTab: Int = 0
    @Volatile var addType: String? = null
}
