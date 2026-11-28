package com.kn.explorer.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

internal val Context.userDataStore by preferencesDataStore("user_store")

/** Bookmarked folders and recently opened files. */
object UserStore {

    private const val MAX_RECENT = 20
    private val BOOKMARKS = stringPreferencesKey("bookmarks")
    private val RECENTS = stringPreferencesKey("recents")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private fun decode(s: String?): List<String> = s?.split('\n')?.filter { it.isNotBlank() } ?: emptyList()
    private fun encode(list: List<String>) = list.joinToString("\n")

    fun bookmarks(context: Context): Flow<List<String>> =
        context.applicationContext.userDataStore.data.map { decode(it[BOOKMARKS]) }

    fun recents(context: Context): Flow<List<String>> =
        context.applicationContext.userDataStore.data.map { decode(it[RECENTS]) }

    fun toggleBookmark(context: Context, path: String) {
        scope.launch {
            context.applicationContext.userDataStore.edit { p ->
                val list = decode(p[BOOKMARKS])
                p[BOOKMARKS] = encode(if (path in list) list - path else list + path)
            }
        }
    }

    fun addRecent(context: Context, path: String) {
        scope.launch {
            context.applicationContext.userDataStore.edit { p ->
                val list = listOf(path) + decode(p[RECENTS]).filter { it != path }
                p[RECENTS] = encode(list.take(MAX_RECENT))
            }
            com.kn.explorer.widget.WidgetRenderer.refreshAll(context.applicationContext)
        }
    }

    fun clearRecents(context: Context) {
        scope.launch { context.applicationContext.userDataStore.edit { it.remove(RECENTS) } }
    }
}
