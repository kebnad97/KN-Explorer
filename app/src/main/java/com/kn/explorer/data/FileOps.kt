package com.kn.explorer.data

import android.content.Context
import android.media.MediaScannerConnection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest

data class OpResult(val ok: Int, val failed: Int)

data class Measure(val bytes: Long, val files: Int, val folders: Int)

/** Reports progress as a 0..1 fraction, at most ~100 times per operation. */
class Progress(private val total: Long, private val onFraction: (Float) -> Unit) {
    private var done = 0L
    private var lastReported = -1f
    fun add(bytes: Long) {
        done += bytes
        val f = if (total <= 0) 1f else (done.toFloat() / total).coerceIn(0f, 1f)
        if (f - lastReported >= 0.01f || f >= 1f) {
            lastReported = f
            onFraction(f)
        }
    }
}

object FileOps {

    private const val BUFFER = 64 * 1024

    fun sizeOf(f: File): Long =
        if (f.isDirectory) f.listFiles()?.sumOf { sizeOf(it) } ?: 0L else f.length()

    suspend fun measure(files: List<File>): Measure = withContext(Dispatchers.IO) {
        var bytes = 0L
        var nFiles = 0
        var nFolders = 0
        fun walk(f: File) {
            if (f.isDirectory) {
                nFolders++
                f.listFiles()?.forEach { walk(it) }
            } else {
                nFiles++
                bytes += f.length()
            }
        }
        files.forEach { walk(it) }
        Measure(bytes, nFiles, nFolders)
    }

    /** "photo.jpg" → "photo (1).jpg" if the name is taken. */
    fun uniqueTarget(dir: File, name: String, isDirectory: Boolean): File {
        var target = File(dir, name)
        if (!target.exists()) return target
        val dot = name.lastIndexOf('.')
        val hasExt = !isDirectory && dot > 0
        val base = if (hasExt) name.substring(0, dot) else name
        val ext = if (hasExt) name.substring(dot) else ""
        var i = 1
        while (target.exists()) {
            target = File(dir, "$base ($i)$ext")
            i++
        }
        return target
    }

    private fun isInside(child: File, parent: File): Boolean {
        val c = child.canonicalPath
        val p = parent.canonicalPath
        return c == p || c.startsWith("$p/")
    }

    suspend fun copy(sources: List<File>, destDir: File, onFraction: (Float) -> Unit): OpResult =
        withContext(Dispatchers.IO) {
            val progress = Progress(sources.sumOf { sizeOf(it) }, onFraction)
            var ok = 0
            var failed = 0
            for (src in sources) {
                currentCoroutineContext().ensureActive()
                if (src.isDirectory && isInside(destDir, src)) { failed++; continue }
                val target = uniqueTarget(destDir, src.name, src.isDirectory)
                if (runCatching { copyEntry(src, target, progress) }.isSuccess) ok++ else failed++
            }
            OpResult(ok, failed)
        }

    suspend fun move(sources: List<File>, destDir: File, onFraction: (Float) -> Unit): OpResult =
        moveLogged(sources, destDir, null, onFraction)

    /** Same as [move], and records each (original, new location) pair in [log] so the move can be undone. */
    suspend fun moveLogged(sources: List<File>, destDir: File, log: MutableList<Pair<File, File>>?, onFraction: (Float) -> Unit): OpResult =
        withContext(Dispatchers.IO) {
            val progress = Progress(sources.sumOf { sizeOf(it) }, onFraction)
            var ok = 0
            var failed = 0
            for (src in sources) {
                currentCoroutineContext().ensureActive()
                if (src.parentFile?.canonicalPath == destDir.canonicalPath) { ok++; continue }
                if (src.isDirectory && isInside(destDir, src)) { failed++; continue }
                val target = uniqueTarget(destDir, src.name, src.isDirectory)
                val size = sizeOf(src)
                if (src.renameTo(target)) {
                    progress.add(size)
                    ok++
                    log?.add(src to target)
                } else {
                    // Different volume: copy, then delete the original
                    val copied = runCatching { copyEntry(src, target, progress) }.isSuccess
                    if (copied && src.deleteRecursively()) { ok++; log?.add(src to target) } else failed++
                }
            }
            OpResult(ok, failed)
        }

    private suspend fun copyEntry(src: File, target: File, progress: Progress) {
        currentCoroutineContext().ensureActive()
        if (src.isDirectory) {
            if (!target.exists() && !target.mkdirs()) error("mkdir failed")
            src.listFiles()?.forEach { copyEntry(it, File(target, it.name), progress) }
        } else {
            src.inputStream().use { input ->
                target.outputStream().use { output ->
                    val buf = ByteArray(BUFFER)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        output.write(buf, 0, n)
                        progress.add(n.toLong())
                    }
                }
            }
            target.setLastModified(src.lastModified())
        }
    }

    suspend fun deletePermanently(files: List<File>, onFraction: (Float) -> Unit): OpResult =
        withContext(Dispatchers.IO) {
            var ok = 0
            var failed = 0
            files.forEachIndexed { i, f ->
                if (f.deleteRecursively()) ok++ else failed++
                onFraction((i + 1f) / files.size)
            }
            OpResult(ok, failed)
        }

    /** Returns null on success, or a string resource id describing the problem. */
    fun validateName(name: String): Int? = when {
        name.isBlank() -> com.kn.explorer.R.string.err_name_empty
        name.contains('/') || name == "." || name == ".." -> com.kn.explorer.R.string.err_name_invalid
        else -> null
    }

    suspend fun rename(file: File, newName: String): Boolean = withContext(Dispatchers.IO) {
        val target = File(file.parentFile, newName.trim())
        !target.exists() && file.renameTo(target)
    }

    suspend fun createFolder(parent: File, name: String): Boolean = withContext(Dispatchers.IO) {
        val f = File(parent, name.trim())
        !f.exists() && f.mkdir()
    }

    suspend fun checksum(file: File, algorithm: String): String = withContext(Dispatchers.IO) {
        val md = MessageDigest.getInstance(algorithm)
        file.inputStream().use { input ->
            val buf = ByteArray(BUFFER)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                md.update(buf, 0, n)
            }
        }
        md.digest().joinToString("") { "%02x".format(it) }
    }

    /** Lets the gallery and music apps see the change. */
    fun scan(context: Context, paths: List<String>) {
        if (paths.isNotEmpty()) MediaScannerConnection.scanFile(context, paths.toTypedArray(), null, null)
    }
}
