package com.kn.explorer.data.transfer

import android.content.Context
import com.kn.explorer.data.remote.AppContext
import com.kn.explorer.data.smb.SmbEntry
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** A network file or folder kept on the phone so it opens without a connection. */
data class OfflineItem(val serverId: String, val share: String, val path: String, val isDir: Boolean, val name: String, val size: Long, val mtime: Long, val savedAt: Long)

object OfflineStore {
    private val _items = MutableStateFlow<List<OfflineItem>>(emptyList())
    val items: StateFlow<List<OfflineItem>> = _items
    @Volatile private var loaded = false

    private fun prefs() = AppContext.app.getSharedPreferences("offline", 0)
    private fun root() = File(AppContext.app.filesDir, "offline")

    @Synchronized
    fun load() {
        if (loaded) return
        loaded = true
        _items.value = runCatching {
            val a = JSONArray(prefs().getString("items", "[]"))
            (0 until a.length()).map {
                val o = a.getJSONObject(it)
                OfflineItem(o.getString("sid"), o.optString("share"), o.optString("path"), o.optBoolean("dir"), o.optString("name"), o.optLong("size"), o.optLong("mtime"), o.optLong("at"))
            }
        }.getOrDefault(emptyList())
    }

    private fun save() {
        val a = JSONArray()
        _items.value.forEach {
            a.put(JSONObject().put("sid", it.serverId).put("share", it.share).put("path", it.path).put("dir", it.isDir).put("name", it.name)
                .put("size", it.size).put("mtime", it.mtime).put("at", it.savedAt))
        }
        prefs().edit().putString("items", a.toString()).apply()
    }

    private fun safe(s: String) = s.replace(Regex("[\\\\/:*?\"<>|]"), "_").ifEmpty { "_" }

    fun localFile(serverId: String, share: String, path: String): File =
        File(File(root(), "$serverId/${safe(share)}"), path)

    private fun parentOf(p: String) = p.substringBeforeLast('/', "")

    fun isPinned(serverId: String, share: String, path: String): Boolean {
        load()
        return _items.value.any { it.serverId == serverId && it.share == share && (it.path == path || path.startsWith(it.path + "/")) }
    }

    /** Local copy of a network file, if its file or one of its parent folders is available offline and downloaded. */
    fun localCopy(serverId: String, share: String, path: String): File? {
        if (!isPinned(serverId, share, path)) return null
        return localFile(serverId, share, path).takeIf { it.isFile }
    }

    /** What the phone has for [path] when the server can't be reached. Null if nothing is kept for that folder. */
    fun listLocal(serverId: String, share: String, path: String): List<SmbEntry>? {
        load()
        val mine = _items.value.filter { it.serverId == serverId && it.share == share }
        val inside = mine.any { it.isDir && (it.path == path || path.startsWith(it.path + "/")) }
        if (inside) {
            val dir = localFile(serverId, share, path)
            if (!dir.isDirectory) return null
            return dir.listFiles().orEmpty().map { SmbEntry(it.name, if (path.isEmpty()) it.name else "$path/${it.name}", it.isDirectory, if (it.isDirectory) 0L else it.length(), it.lastModified()) }
        }
        val stand = mine.filter { parentOf(it.path) == path }
        if (stand.isEmpty()) return null
        return stand.map { SmbEntry(it.name, it.path, it.isDir, it.size, it.mtime) }
    }

    fun pin(serverId: String, share: String, entries: List<SmbEntry>, title: String) {
        load()
        val now = System.currentTimeMillis()
        val add = entries.map { OfflineItem(serverId, share, it.path, it.isDirectory, it.name, it.size, it.mtime, now) }
        _items.value = _items.value.filterNot { o -> add.any { it.serverId == o.serverId && it.share == o.share && it.path == o.path } } + add
        save()
        for (e in entries) {
            val dstDir = localFile(serverId, share, parentOf(e.path))
            TransferQueue.enqueue(
                TransferJob(
                    title = title, srcServer = serverId, srcShare = share, items = listOf(e),
                    dstServer = null, dstShare = "", dstDir = dstDir.path, overwrite = true, skipSame = true,
                )
            )
        }
    }

    fun unpin(item: OfflineItem) {
        load()
        _items.value = _items.value.filterNot { it.serverId == item.serverId && it.share == item.share && it.path == item.path }
        save()
        localFile(item.serverId, item.share, item.path).deleteRecursively()
    }

    /** Downloads again whatever changed on the server. */
    fun refreshAll(title: String) {
        load()
        val list = _items.value
        for (it in list) {
            TransferQueue.enqueue(
                TransferJob(
                    title = title, srcServer = it.serverId, srcShare = it.share,
                    items = listOf(SmbEntry(it.name, it.path, it.isDir, it.size, it.mtime)),
                    dstServer = null, dstShare = "", dstDir = localFile(it.serverId, it.share, parentOf(it.path)).path,
                    overwrite = true, skipSame = true,
                )
            )
        }
    }

    fun sizeOnPhone(): Long = root().walkTopDown().filter { it.isFile }.sumOf { it.length() }
}
