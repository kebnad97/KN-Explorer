package com.kn.explorer.data

import android.os.Environment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

data class BinEntry(
    val id: String,
    val name: String,
    val originalPath: String,
    val deletedAt: Long,
    val isDirectory: Boolean,
    val size: Long,
)

/** Deleted files go to /storage/emulated/0/.KNExplorer/Trash and are kept for the number of days chosen (default 30, 0 = never purge). */
object RecycleBin {

    private fun prefs() = com.kn.explorer.data.remote.AppContext.app.getSharedPreferences("bin", 0)
    val DAY_CHOICES = listOf(7, 30, 90, 0)
    var keepDays: Int
        get() = prefs().getInt("days", 30)
        set(v) { prefs().edit().putInt("days", v).apply() }
    /** Epoch millis after which an item is purged, or Long.MAX_VALUE when purging is off. */
    private fun cutoffAge(): Long = if (keepDays <= 0) Long.MAX_VALUE else TimeUnit.DAYS.toMillis(keepDays.toLong())
    private val dir: File get() = File(Environment.getExternalStorageDirectory(), ".KNExplorer/Trash")
    private val index: File get() = File(dir, "index.json")
    private val lock = Any()

    private fun read(): MutableList<BinEntry> = synchronized(lock) {
        if (!index.exists()) return@synchronized mutableListOf()
        runCatching {
            val arr = JSONArray(index.readText())
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                BinEntry(
                    id = o.getString("id"),
                    name = o.getString("name"),
                    originalPath = o.getString("path"),
                    deletedAt = o.getLong("at"),
                    isDirectory = o.optBoolean("dir"),
                    size = o.optLong("size"),
                )
            }.toMutableList()
        }.getOrDefault(mutableListOf())
    }

    private fun write(list: List<BinEntry>) = synchronized(lock) {
        val arr = JSONArray()
        list.forEach { e ->
            arr.put(
                JSONObject()
                    .put("id", e.id).put("name", e.name).put("path", e.originalPath)
                    .put("at", e.deletedAt).put("dir", e.isDirectory).put("size", e.size)
            )
        }
        index.writeText(arr.toString())
    }

    fun fileOf(entry: BinEntry) = File(dir, entry.id)

    suspend fun moveToBin(files: List<File>, onFraction: (Float) -> Unit): OpResult = withContext(Dispatchers.IO) {
        dir.mkdirs()
        File(dir, ".nomedia").let { if (!it.exists()) it.createNewFile() }
        val list = read()
        var ok = 0
        var failed = 0
        files.forEachIndexed { i, f ->
            val id = "${System.currentTimeMillis()}_${i}"
            val size = FileOps.sizeOf(f)
            val isDir = f.isDirectory
            if (f.renameTo(File(dir, id))) {
                list.add(BinEntry(id, f.name, f.absolutePath, System.currentTimeMillis(), isDir, size))
                ok++
            } else failed++
            onFraction((i + 1f) / files.size)
        }
        write(list)
        OpResult(ok, failed)
    }

    /** Also removes entries older than the retention period. */
    suspend fun list(): List<BinEntry> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val all = read()
        val maxAge = cutoffAge()
        val (expired, keep) = all.partition { now - it.deletedAt > maxAge || !fileOf(it).exists() }
        if (expired.isNotEmpty()) {
            expired.forEach { fileOf(it).deleteRecursively() }
            write(keep)
        }
        keep.sortedByDescending { it.deletedAt }
    }

    suspend fun restore(ids: Set<String>): OpResult = withContext(Dispatchers.IO) {
        val list = read()
        var ok = 0
        var failed = 0
        val remaining = list.filter { e ->
            if (e.id !in ids) return@filter true
            val original = File(e.originalPath)
            val parent = original.parentFile ?: return@filter true.also { failed++ }
            parent.mkdirs()
            val target = FileOps.uniqueTarget(parent, e.name, e.isDirectory)
            if (fileOf(e).renameTo(target)) { ok++; false } else { failed++; true }
        }
        write(remaining)
        OpResult(ok, failed)
    }

    /** Restores what was deleted from [paths] at or after [since] (used by Undo). */
    suspend fun restoreByPaths(paths: Set<String>, since: Long): OpResult {
        val ids = withContext(Dispatchers.IO) { read().filter { it.originalPath in paths && it.deletedAt >= since }.map { it.id }.toSet() }
        return if (ids.isEmpty()) OpResult(0, 0) else restore(ids)
    }

    suspend fun deleteForever(ids: Set<String>): OpResult = withContext(Dispatchers.IO) {
        val list = read()
        var ok = 0
        val remaining = list.filter { e ->
            if (e.id in ids) { fileOf(e).deleteRecursively(); ok++; false } else true
        }
        write(remaining)
        OpResult(ok, 0)
    }

    /** Deletes what is older than the retention period; returns how many items went. Safe to call any time. */
    suspend fun purgeExpired(): Int {
        val before = read().size
        list()
        return before - read().size
    }

    suspend fun empty(): OpResult = deleteForever(read().map { it.id }.toSet())
}
