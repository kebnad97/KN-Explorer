package com.kn.explorer.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import net.lingala.zip4j.ZipFile
import net.lingala.zip4j.exception.ZipException
import net.lingala.zip4j.model.ZipParameters
import net.lingala.zip4j.model.enums.AesKeyStrength
import net.lingala.zip4j.model.enums.CompressionMethod
import net.lingala.zip4j.model.enums.EncryptionMethod
import org.apache.commons.compress.PasswordRequiredException
import org.apache.commons.compress.archivers.ArchiveEntry
import org.apache.commons.compress.archivers.sevenz.SevenZFile
import org.apache.commons.compress.archivers.sevenz.SevenZOutputFile
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorInputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorOutputStream
import org.apache.commons.compress.compressors.xz.XZCompressorInputStream
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream

/** One file or folder inside an archive. [path] uses "/" and has no leading slash. */
data class ArchiveEntryInfo(val path: String, val size: Long, val isDirectory: Boolean, val time: Long)

/** Formats KN Explorer can create. */
enum class ArchiveFormat(val extension: String) { ZIP("zip"), SEVEN_Z("7z"), TAR_GZ("tar.gz") }

class PasswordRequired : Exception()
class WrongPassword : Exception()
class UnsupportedArchive(message: String) : Exception(message)

object Archives {

    private enum class Kind { ZIP, SEVEN_Z, RAR, TAR, TAR_GZ, TAR_BZ2, TAR_XZ, GZ, BZ2, XZ }

    private const val BUFFER = 64 * 1024

    private fun kindOf(file: File): Kind? {
        val n = file.name.lowercase()
        return when {
            n.endsWith(".tar.gz") || n.endsWith(".tgz") -> Kind.TAR_GZ
            n.endsWith(".tar.bz2") || n.endsWith(".tbz2") -> Kind.TAR_BZ2
            n.endsWith(".tar.xz") || n.endsWith(".txz") -> Kind.TAR_XZ
            n.endsWith(".tar") -> Kind.TAR
            n.endsWith(".zip") -> Kind.ZIP
            n.endsWith(".7z") -> Kind.SEVEN_Z
            n.endsWith(".rar") -> Kind.RAR
            n.endsWith(".gz") -> Kind.GZ
            n.endsWith(".bz2") -> Kind.BZ2
            n.endsWith(".xz") -> Kind.XZ
            else -> null
        }
    }

    fun isArchive(file: File): Boolean = kindOf(file) != null

    /** "photos.tar.gz" → "photos" */
    fun baseName(file: File): String {
        val n = file.name
        val lower = n.lowercase()
        listOf(".tar.gz", ".tar.bz2", ".tar.xz").forEach { if (lower.endsWith(it)) return n.dropLast(it.length) }
        return n.substringBeforeLast('.', n)
    }

    /** Blocks "../" tricks: an entry may only land inside [dest]. */
    private fun safeTarget(dest: File, entryPath: String): File? {
        val target = File(dest, entryPath)
        val destPath = dest.canonicalPath
        val t = target.canonicalPath
        return if (t == destPath || t.startsWith(destPath + File.separator)) target else null
    }

    private fun clean(path: String) = path.replace('\\', '/').trimStart('/')

    // ------------------------------------------------------------------ list

    suspend fun list(file: File, password: String?): List<ArchiveEntryInfo> = withContext(Dispatchers.IO) {
        when (kindOf(file)) {
            Kind.ZIP -> listZip(file, password)
            Kind.SEVEN_Z -> listSevenZ(file, password)
            Kind.RAR -> listRar(file, password)
            Kind.TAR, Kind.TAR_GZ, Kind.TAR_BZ2, Kind.TAR_XZ -> listTar(file)
            Kind.GZ, Kind.BZ2, Kind.XZ -> listOf(ArchiveEntryInfo(baseName(file), -1L, false, file.lastModified()))
            null -> throw UnsupportedArchive(file.name)
        }
    }

    private fun listZip(file: File, password: String?): List<ArchiveEntryInfo> {
        ZipFile(file, password?.toCharArray()).use { zip ->
            if (!zip.isValidZipFile) throw UnsupportedArchive(file.name)
            if (zip.isEncrypted && password == null) throw PasswordRequired()
            return zip.fileHeaders.map {
                ArchiveEntryInfo(clean(it.fileName), it.uncompressedSize, it.isDirectory, it.lastModifiedTimeEpoch)
            }
        }
    }

    private fun openSevenZ(file: File, password: String?): SevenZFile =
        try {
            @Suppress("DEPRECATION")
            if (password != null) SevenZFile(file, password.toCharArray()) else SevenZFile(file)
        } catch (e: PasswordRequiredException) {
            throw PasswordRequired()
        } catch (e: java.io.IOException) {
            // Encrypted headers + wrong password look like a damaged file
            if (password != null) throw WrongPassword() else throw e
        }

    private fun listSevenZ(file: File, password: String?): List<ArchiveEntryInfo> =
        openSevenZ(file, password).use { sz ->
            sz.entries.map {
                ArchiveEntryInfo(
                    clean(it.name), it.size, it.isDirectory,
                    if (it.hasLastModifiedDate) it.lastModifiedDate.time else 0L,
                )
            }
        }

    private fun listRar(file: File, password: String?): List<ArchiveEntryInfo> {
        val archive = openRar(file, password)
        try {
            val headers = archive.fileHeaders
            if (password == null && headers.any { it.isEncrypted }) throw PasswordRequired()
            return headers.map {
                ArchiveEntryInfo(clean(it.fileName), it.fullUnpackSize, it.isDirectory, it.mTime?.time ?: 0L)
            }
        } finally {
            archive.close()
        }
    }

    private fun openRar(file: File, password: String?): com.github.junrar.Archive =
        try {
            if (password != null) com.github.junrar.Archive(file, password) else com.github.junrar.Archive(file)
        } catch (e: com.github.junrar.exception.UnsupportedRarV5Exception) {
            throw UnsupportedArchive("RAR5")
        }

    private fun tarStream(file: File): TarArchiveInputStream {
        val raw: InputStream = BufferedInputStream(file.inputStream(), BUFFER)
        val decompressed: InputStream = when (kindOf(file)) {
            Kind.TAR_GZ -> GzipCompressorInputStream(raw)
            Kind.TAR_BZ2 -> BZip2CompressorInputStream(raw)
            Kind.TAR_XZ -> XZCompressorInputStream(raw)
            else -> raw
        }
        return TarArchiveInputStream(decompressed)
    }

    private fun listTar(file: File): List<ArchiveEntryInfo> {
        val out = ArrayList<ArchiveEntryInfo>()
        tarStream(file).use { tar ->
            var e: ArchiveEntry? = tar.nextEntry
            while (e != null) {
                out.add(ArchiveEntryInfo(clean(e.name), e.size, e.isDirectory, e.lastModifiedDate?.time ?: 0L))
                e = tar.nextEntry
            }
        }
        return out
    }

    // --------------------------------------------------------------- extract

    /** Extracts everything into [dest] (created if needed). */
    suspend fun extract(file: File, dest: File, password: String?, onFraction: (Float) -> Unit): OpResult =
        withContext(Dispatchers.IO) {
            dest.mkdirs()
            val entries = list(file, password)
            val progress = Progress(entries.filter { !it.isDirectory }.sumOf { it.size.coerceAtLeast(0L) }, onFraction)
            when (kindOf(file)) {
                Kind.ZIP -> extractZip(file, dest, password, progress)
                Kind.SEVEN_Z -> extractSevenZ(file, dest, password, progress)
                Kind.RAR -> extractRar(file, dest, password, progress)
                Kind.TAR, Kind.TAR_GZ, Kind.TAR_BZ2, Kind.TAR_XZ -> extractTar(file, dest, progress)
                Kind.GZ, Kind.BZ2, Kind.XZ -> extractSingle(file, dest, progress)
                null -> throw UnsupportedArchive(file.name)
            }
        }

    private suspend fun copyStream(input: InputStream, target: File, progress: Progress) {
        target.parentFile?.mkdirs()
        target.outputStream().use { out ->
            val buf = ByteArray(BUFFER)
            while (true) {
                currentCoroutineContext().ensureActive()
                val n = input.read(buf)
                if (n < 0) break
                out.write(buf, 0, n)
                progress.add(n.toLong())
            }
        }
    }

    private suspend fun extractZip(file: File, dest: File, password: String?, progress: Progress): OpResult {
        var ok = 0
        var failed = 0
        ZipFile(file, password?.toCharArray()).use { zip ->
            for (h in zip.fileHeaders) {
                currentCoroutineContext().ensureActive()
                val name = clean(h.fileName)
                if (safeTarget(dest, name) == null) { failed++; continue }
                try {
                    zip.extractFile(h, dest.absolutePath)
                    if (!h.isDirectory) { progress.add(h.uncompressedSize); ok++ }
                } catch (e: ZipException) {
                    if (e.type == ZipException.Type.WRONG_PASSWORD) throw WrongPassword()
                    failed++
                }
            }
        }
        return OpResult(ok, failed)
    }

    private suspend fun extractSevenZ(file: File, dest: File, password: String?, progress: Progress): OpResult {
        var ok = 0
        var failed = 0
        try {
            openSevenZ(file, password).use { sz ->
                var e = sz.nextEntry
                while (e != null) {
                    currentCoroutineContext().ensureActive()
                    val target = safeTarget(dest, clean(e.name))
                    when {
                        target == null -> failed++
                        e.isDirectory -> target.mkdirs()
                        else -> {
                            target.parentFile?.mkdirs()
                            target.outputStream().use { out ->
                                val buf = ByteArray(BUFFER)
                                while (true) {
                                    val n = sz.read(buf)
                                    if (n < 0) break
                                    out.write(buf, 0, n)
                                    progress.add(n.toLong())
                                }
                            }
                            if (e.hasLastModifiedDate) target.setLastModified(e.lastModifiedDate.time)
                            ok++
                        }
                    }
                    e = sz.nextEntry
                }
            }
        } catch (e: java.io.IOException) {
            // A wrong 7z password shows up as a corrupt-data error
            if (password != null && ok == 0) throw WrongPassword()
            throw e
        }
        return OpResult(ok, failed)
    }

    private suspend fun extractRar(file: File, dest: File, password: String?, progress: Progress): OpResult {
        var ok = 0
        var failed = 0
        val archive = openRar(file, password)
        try {
            for (h in archive.fileHeaders) {
                currentCoroutineContext().ensureActive()
                val target = safeTarget(dest, clean(h.fileName))
                if (target == null) { failed++; continue }
                if (h.isDirectory) { target.mkdirs(); continue }
                target.parentFile?.mkdirs()
                try {
                    target.outputStream().use { archive.extractFile(h, it) }
                    progress.add(h.fullUnpackSize)
                    ok++
                } catch (e: Exception) {
                    target.delete()
                    if (h.isEncrypted) throw WrongPassword()
                    failed++
                }
            }
        } finally {
            archive.close()
        }
        return OpResult(ok, failed)
    }

    private suspend fun extractTar(file: File, dest: File, progress: Progress): OpResult {
        var ok = 0
        var failed = 0
        tarStream(file).use { tar ->
            var e: ArchiveEntry? = tar.nextEntry
            while (e != null) {
                currentCoroutineContext().ensureActive()
                val target = safeTarget(dest, clean(e.name))
                when {
                    target == null -> failed++
                    e.isDirectory -> target.mkdirs()
                    else -> {
                        copyStream(tar, target, progress)
                        e.lastModifiedDate?.let { target.setLastModified(it.time) }
                        ok++
                    }
                }
                e = tar.nextEntry
            }
        }
        return OpResult(ok, failed)
    }

    private suspend fun extractSingle(file: File, dest: File, progress: Progress): OpResult {
        val raw = BufferedInputStream(file.inputStream(), BUFFER)
        val input: InputStream = when (kindOf(file)) {
            Kind.GZ -> GzipCompressorInputStream(raw)
            Kind.BZ2 -> BZip2CompressorInputStream(raw)
            else -> XZCompressorInputStream(raw)
        }
        input.use { copyStream(it, FileOps.uniqueTarget(dest, baseName(file), false), progress) }
        return OpResult(1, 0)
    }

    // ---------------------------------------------------------------- create

    /** All files under [sources], paired with their path inside the archive. */
    private fun walk(sources: List<File>): List<Pair<File, String>> {
        val out = ArrayList<Pair<File, String>>()
        fun add(f: File, name: String) {
            out.add(f to name)
            if (f.isDirectory) f.listFiles()?.forEach { add(it, "$name/${it.name}") }
        }
        sources.forEach { add(it, it.name) }
        return out
    }

    suspend fun create(
        sources: List<File>,
        target: File,
        format: ArchiveFormat,
        password: String?,
        onFraction: (Float) -> Unit,
    ): OpResult = withContext(Dispatchers.IO) {
        val items = walk(sources)
        val progress = Progress(items.filter { it.first.isFile }.sumOf { it.first.length() }, onFraction)
        try {
            when (format) {
                ArchiveFormat.ZIP -> createZip(sources, target, password, progress)
                ArchiveFormat.SEVEN_Z -> createSevenZ(items, target, progress)
                ArchiveFormat.TAR_GZ -> createTarGz(items, target, progress)
            }
            OpResult(1, 0)
        } catch (e: Exception) {
            target.delete() // don't leave a half-written archive behind
            if (e is kotlinx.coroutines.CancellationException) throw e
            OpResult(0, 1)
        }
    }

    private suspend fun createZip(sources: List<File>, target: File, password: String?, progress: Progress) {
        val params = ZipParameters().apply {
            compressionMethod = CompressionMethod.DEFLATE
            if (!password.isNullOrEmpty()) {
                isEncryptFiles = true
                encryptionMethod = EncryptionMethod.AES
                aesKeyStrength = AesKeyStrength.KEY_STRENGTH_256
            }
        }
        ZipFile(target, password?.takeIf { it.isNotEmpty() }?.toCharArray()).use { zip ->
            for (src in sources) {
                currentCoroutineContext().ensureActive()
                if (src.isDirectory) zip.addFolder(src, params) else zip.addFile(src, params)
                progress.add(FileOps.sizeOf(src))
            }
        }
    }

    private suspend fun createSevenZ(items: List<Pair<File, String>>, target: File, progress: Progress) {
        SevenZOutputFile(target).use { out ->
            for ((f, name) in items) {
                currentCoroutineContext().ensureActive()
                val entry = out.createArchiveEntry(f, name)
                out.putArchiveEntry(entry)
                if (f.isFile) {
                    f.inputStream().use { input ->
                        val buf = ByteArray(BUFFER)
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                            progress.add(n.toLong())
                        }
                    }
                }
                out.closeArchiveEntry()
            }
            out.finish()
        }
    }

    private suspend fun createTarGz(items: List<Pair<File, String>>, target: File, progress: Progress) {
        val os: OutputStream = GzipCompressorOutputStream(BufferedOutputStream(target.outputStream(), BUFFER))
        TarArchiveOutputStream(os).use { tar ->
            tar.setLongFileMode(TarArchiveOutputStream.LONGFILE_POSIX)
            tar.setBigNumberMode(TarArchiveOutputStream.BIGNUMBER_POSIX)
            for ((f, name) in items) {
                currentCoroutineContext().ensureActive()
                tar.putArchiveEntry(TarArchiveEntry(f, name))
                if (f.isFile) {
                    f.inputStream().use { input ->
                        val buf = ByteArray(BUFFER)
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            tar.write(buf, 0, n)
                            progress.add(n.toLong())
                        }
                    }
                }
                tar.closeArchiveEntry()
            }
            tar.finish()
        }
    }
}
