package com.kn.explorer.data

import com.kn.explorer.R
import com.kn.explorer.data.remote.AppContext
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.File

/** Six colored tags that can be put on any file or folder. */
object Tags {
    val COLORS = listOf(0xFFE5534B, 0xFFE5A93C, 0xFF5CC87A, 0xFF4FA3E0, 0xFFA070E6, 0xFF40E0D0).map { it.toInt() }
    val NAMES = listOf(R.string.tag_important, R.string.tag_work, R.string.tag_personal, R.string.tag_toread, R.string.tag_later, R.string.tag_archive)

    /** Bumped on every change so screens can refresh. */
    val version = MutableStateFlow(0)
    private fun p() = AppContext.app.getSharedPreferences("tags", 0)

    fun of(path: String): Set<Int> =
        p().getString(path, "")!!.split(',').mapNotNull { it.toIntOrNull() }.toSet()

    fun set(files: List<File>, tag: Int, on: Boolean) {
        val e = p().edit()
        files.forEach { f ->
            val cur = of(f.absolutePath)
            val next = if (on) cur + tag else cur - tag
            if (next.isEmpty()) e.remove(f.absolutePath) else e.putString(f.absolutePath, next.sorted().joinToString(","))
        }
        e.apply()
        version.value++
    }

    fun files(tag: Int): List<File> =
        p().all.filter { (_, v) -> (v as? String).orEmpty().split(',').contains(tag.toString()) }
            .keys.map { File(it) }.filter { it.exists() }

    fun count(tag: Int) = files(tag).size
}
