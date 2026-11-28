package com.kn.explorer.data

import com.kn.explorer.data.remote.AppContext
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.File

/** One thing that can be undone: shown as a bar with an Undo button for a few seconds. */
class UndoItem(val id: Long, val message: String, val undo: suspend () -> Boolean)

object UndoManager {
    /** How long the Undo bar stays on screen. */
    const val SHOW_MS = 8000L

    val current = MutableStateFlow<UndoItem?>(null)
    private var counter = 0L

    fun offer(message: String, undo: suspend () -> Boolean) {
        current.value = UndoItem(++counter, message, undo)
    }

    fun dismiss(id: Long? = null) {
        if (id == null || current.value?.id == id) current.value = null
    }

    /** Puts moved files back where they came from (pairs are original → where it ended up). */
    suspend fun moveBack(pairs: List<Pair<File, File>>): Boolean {
        var ok = true
        val touched = mutableListOf<String>()
        pairs.asReversed().forEach { (original, now) ->
            if (!now.exists() || original.exists()) { ok = false; return@forEach }
            original.parentFile?.mkdirs()
            val back = if (now.renameTo(original)) true
            else original.parentFile?.let { FileOps.move(listOf(now), it) {}.failed == 0 } ?: false
            if (back) { touched += original.absolutePath; touched += now.absolutePath } else ok = false
        }
        if (touched.isNotEmpty()) FileOps.scan(AppContext.app, touched)
        SharedState.notifyChanged()
        return ok
    }
}
