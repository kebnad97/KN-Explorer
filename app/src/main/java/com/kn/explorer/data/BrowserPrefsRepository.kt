package com.kn.explorer.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

internal val Context.browserDataStore by preferencesDataStore("browser_prefs")

class BrowserPrefsRepository(private val context: Context) {

    private object Keys {
        val defaultSort = stringPreferencesKey("default_sort")
        val folderSorts = stringSetPreferencesKey("folder_sorts")
        val foldersFirst = booleanPreferencesKey("folders_first")
        val viewMode = stringPreferencesKey("view_mode")
        val showHidden = booleanPreferencesKey("show_hidden")
    }

    val prefs: Flow<BrowserPrefs> = context.browserDataStore.data.map { p ->
        BrowserPrefs(
            defaultSort = SortOrder.decode(p[Keys.defaultSort]) ?: SortOrder(),
            folderSorts = (p[Keys.folderSorts] ?: emptySet()).mapNotNull { entry ->
                val idx = entry.lastIndexOf(SEP)
                if (idx < 0) null
                else SortOrder.decode(entry.substring(idx + 1))?.let { entry.substring(0, idx) to it }
            }.toMap(),
            foldersFirst = p[Keys.foldersFirst] ?: true,
            viewMode = runCatching { ViewMode.valueOf(p[Keys.viewMode] ?: "LIST") }.getOrDefault(ViewMode.LIST),
            showHidden = p[Keys.showHidden] ?: false,
        )
    }

    /** Remembers the sort for one folder only. */
    suspend fun setFolderSort(path: String, order: SortOrder) {
        context.browserDataStore.edit { p ->
            val set = (p[Keys.folderSorts] ?: emptySet()).filterNot { it.startsWith(path + SEP) }.toMutableSet()
            set.add(path + SEP + order.encode())
            p[Keys.folderSorts] = set
        }
    }

    /** Makes this sort the default everywhere and forgets per-folder sorts. */
    suspend fun applySortToAll(order: SortOrder) {
        context.browserDataStore.edit { p ->
            p[Keys.defaultSort] = order.encode()
            p.remove(Keys.folderSorts)
        }
    }

    suspend fun setFoldersFirst(value: Boolean) {
        context.browserDataStore.edit { it[Keys.foldersFirst] = value }
    }

    suspend fun setViewMode(mode: ViewMode) {
        context.browserDataStore.edit { it[Keys.viewMode] = mode.name }
    }

    suspend fun setShowHidden(value: Boolean) {
        context.browserDataStore.edit { it[Keys.showHidden] = value }
    }

    private companion object {
        const val SEP = '\u0001'
    }
}
