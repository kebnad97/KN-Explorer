package com.kn.explorer.widget

import android.content.Context
import com.kn.explorer.data.UserStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import java.io.File

object WidgetFiles {
    fun load(c: Context, w: WidgetCfg): List<File> {
        val max = w.max.coerceIn(2, 30)
        if (w.kind == "recent") {
            val r = runBlocking { UserStore.recents(c).first() }
            return r.map { File(it) }.filter { it.exists() }.take(max)
        }
        val dir = File(w.folder.ifEmpty { android.os.Environment.getExternalStorageDirectory().absolutePath })
        val all = dir.listFiles()?.filter { !it.name.startsWith(".") }.orEmpty()
        val cmp: Comparator<File> = when (w.sort) {
            "date" -> compareByDescending<File> { it.isDirectory }.thenByDescending { it.lastModified() }
            "size" -> compareByDescending<File> { it.isDirectory }.thenByDescending { if (it.isFile) it.length() else 0L }
            else -> compareByDescending<File> { it.isDirectory }.thenBy { it.name.lowercase() }
        }
        return all.sortedWith(cmp).take(max)
    }
}
