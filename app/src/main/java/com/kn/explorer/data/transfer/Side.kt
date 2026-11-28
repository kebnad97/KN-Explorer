package com.kn.explorer.data.transfer

import com.kn.explorer.data.remote.AppContext
import com.kn.explorer.data.remote.RemoteInput
import com.kn.explorer.data.smb.Smb
import com.kn.explorer.data.smb.SmbEntry
import com.kn.explorer.data.smb.SmbServer
import com.kn.explorer.data.smb.SmbStore
import java.io.File
import java.io.InputStream
import java.io.OutputStream

/** One end of a copy: the phone's storage (serverId == null, absolute paths) or a saved server/share (paths relative to the share). */
class Side(val serverId: String?, val share: String) {
    init { SmbStore.load(AppContext.app) }

    val server: SmbServer? = serverId?.let { SmbStore.server(it) ?: error("Server no longer exists") }
    val isLocal: Boolean get() = serverId == null

    fun join(dir: String, name: String): String =
        if (isLocal) File(dir, name).path else if (dir.isEmpty()) name else "$dir/$name"

    suspend fun list(path: String): List<SmbEntry> =
        if (isLocal) File(path).listFiles().orEmpty().map { SmbEntry(it.name, it.path, it.isDirectory, if (it.isDirectory) 0L else it.length(), it.lastModified()) }
        else Smb.list(server!!, share, path)

    fun openIn(path: String): InputStream =
        if (isLocal) File(path).inputStream() else RemoteInput(Smb.openRead(server!!, share, path))

    fun openOut(path: String, size: Long): OutputStream =
        if (isLocal) File(path).also { it.parentFile?.mkdirs() }.outputStream() else Smb.openWrite(server!!, share, path, size)

    suspend fun mkdir(path: String) {
        if (isLocal) File(path).mkdirs() else runCatching { Smb.mkdir(server!!, share, path) }
    }

    suspend fun delete(e: SmbEntry) {
        if (isLocal) File(e.path).deleteRecursively() else Smb.delete(server!!, share, listOf(e))
    }

    /** Size of an existing local file, or null (also for remote sides, which are not probed per file). */
    fun localSize(path: String): Long? = if (isLocal) File(path).takeIf { it.isFile }?.length() else null

    fun setMtime(path: String, t: Long) { if (isLocal && t > 0) File(path).setLastModified(t) }

    suspend fun sizeOf(e: SmbEntry): Long = if (!e.isDirectory) e.size else list(e.path).sumOf { sizeOf(it) }

    /** "name (1).ext" style name that does not clash with [taken] (lower-case names). */
    fun freeName(name: String, isDir: Boolean, taken: MutableSet<String>): String {
        if (name.lowercase() !in taken) return name.also { taken.add(it.lowercase()) }
        val dot = name.lastIndexOf('.')
        val hasExt = !isDir && dot > 0
        val base = if (hasExt) name.substring(0, dot) else name
        val ext = if (hasExt) name.substring(dot) else ""
        var i = 1
        while ("$base ($i)$ext".lowercase() in taken) i++
        return "$base ($i)$ext".also { taken.add(it.lowercase()) }
    }
}

/** Lets the copy loop stop for pause / cancel. */
interface Ctl { suspend fun checkpoint() }

private const val BUF = 256 * 1024

/** Copies one file, reporting bytes as they go. */
suspend fun copyFile(src: Side, e: SmbEntry, dst: Side, dstPath: String, ctl: Ctl, onBytes: (Long) -> Unit) {
    src.openIn(e.path).use { input ->
        dst.openOut(dstPath, e.size).use { out ->
            val buf = ByteArray(BUF)
            while (true) {
                ctl.checkpoint()
                val n = input.read(buf)
                if (n < 0) break
                out.write(buf, 0, n)
                onBytes(n.toLong())
            }
        }
    }
    dst.setMtime(dstPath, e.mtime)
}

/** Copies a file or a whole folder tree. Failing files are retried 3 times; [onFail] is told about the ones that never worked. */
suspend fun copyTree(
    src: Side, e: SmbEntry, dst: Side, dstPath: String, ctl: Ctl, skipSame: Boolean,
    onBytes: (Long) -> Unit, onFile: (name: String) -> Unit, onDone: () -> Unit, onFail: (SmbEntry, Throwable) -> Unit,
) {
    ctl.checkpoint()
    if (e.isDirectory) {
        dst.mkdir(dstPath)
        for (c in src.list(e.path)) copyTree(src, c, dst, dst.join(dstPath, c.name), ctl, skipSame, onBytes, onFile, onDone, onFail)
        return
    }
    if (skipSame && dst.localSize(dstPath) == e.size) { onBytes(e.size); onDone(); return }
    onFile(e.name)
    var last: Throwable? = null
    for (attempt in 1..3) {
        var partial = 0L
        try {
            copyFile(src, e, dst, dstPath, ctl) { partial += it; onBytes(it) }
            onDone()
            return
        } catch (c: kotlinx.coroutines.CancellationException) {
            throw c
        } catch (t: Throwable) {
            last = t
            onBytes(-partial) // this try's progress is thrown away
            kotlinx.coroutines.delay(1500L * attempt)
        }
    }
    onFail(e, last ?: RuntimeException("failed"))
}
