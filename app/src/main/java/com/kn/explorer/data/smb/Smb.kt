package com.kn.explorer.data.smb

import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import com.hierynomus.msdtyp.AccessMask
import com.hierynomus.msfscc.FileAttributes
import com.hierynomus.mssmb2.SMB2CreateDisposition
import com.hierynomus.mssmb2.SMB2ShareAccess
import com.hierynomus.protocol.commons.EnumWithValue
import com.hierynomus.smbj.SMBClient
import com.hierynomus.smbj.SmbConfig
import com.hierynomus.smbj.auth.AuthenticationContext
import com.hierynomus.smbj.session.Session
import com.hierynomus.smbj.share.DiskShare
import com.kn.explorer.data.FileOps
import com.kn.explorer.data.OpResult
import com.kn.explorer.data.Progress
import com.kn.explorer.data.remote.Remote
import com.kn.explorer.data.remote.RemoteFile
import com.kn.explorer.data.remote.RemoteInput
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream
import java.util.EnumSet
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/** Something to upload: a local file/folder or a file picked with the system picker. */
sealed class UploadSource {
    data class Local(val file: File) : UploadSource()
    data class Picked(val uri: Uri) : UploadSource()
}

/** SMB2/3 access (smbj). Sessions are reused per server and re-opened automatically if they drop. */
object Smb {

    private fun newClient() = SMBClient(
        SmbConfig.builder()
            .withTimeout(30, TimeUnit.SECONDS)
            .withSoTimeout(45, TimeUnit.SECONDS)
            .withMultiProtocolNegotiate(true)
            .build()
    )
    private val client by lazy { newClient() }
    private val sessions = ConcurrentHashMap<String, Session>()
    private val shares = ConcurrentHashMap<String, DiskShare>()
    private const val BUFFER = 256 * 1024
    /** Drives without shares (WebDAV, cloud) show one pseudo-share. */
    const val ROOT_SHARE = "Files"

    private fun smbPath(path: String) = path.trim('/').replace('/', '\\')

    private fun auth(s: SmbServer): AuthenticationContext = when {
        s.guest -> AuthenticationContext.guest()
        s.user.isBlank() -> AuthenticationContext.anonymous()
        else -> AuthenticationContext(s.user, SmbStore.password(s).toCharArray(), s.domain.ifBlank { null })
    }

    @Synchronized
    private fun session(s: SmbServer): Session {
        sessions[s.id]?.takeIf { it.connection.isConnected }?.let { return it }
        val conn = client.connect(s.host, s.port)
        val ses = try {
            conn.authenticate(auth(s))
        } catch (e: Exception) {
            // A failed login leaves the pooled connection without credits: drop it so the next try starts clean.
            runCatching { conn.close(true) }
            throw e
        }
        sessions[s.id] = ses
        return ses
    }

    @Synchronized
    fun share(s: SmbServer, name: String): DiskShare {
        val key = s.id + "|" + name
        shares[key]?.takeIf { it.isConnected }?.let { return it }
        val sh = session(s).connectShare(name) as? DiskShare ?: error("Not a disk share")
        shares[key] = sh
        return sh
    }

    /** Drops cached connections (after editing or deleting a server). */
    fun forget(serverId: String) {
        Remote.forget(serverId)
        shares.keys.filter { it.startsWith("$serverId|") }.forEach { k -> shares.remove(k)?.let { runCatching { it.close() } } }
        sessions.remove(serverId)?.let { ses ->
            runCatching { ses.close() }
            if (sessions.values.none { it.connection === ses.connection }) runCatching { ses.connection.close(true) }
        }
    }

    /** Runs [block], and once more on a fresh connection if the old one had died. */
    private suspend fun <T> io(s: SmbServer, block: () -> T): T = withContext(Dispatchers.IO) {
        try {
            block()
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            forget(s.id)
            block()
        }
    }

    /** Tries to log in on a private, throw-away client so a failure never poisons the shared connection pool. */
    suspend fun test(s: SmbServer): Result<Unit> = withContext(Dispatchers.IO) {
        if (s.type != "smb") return@withContext runCatching { Remote.fs(s).list(""); Unit }
        val c = newClient()
        try {
            runCatching {
                c.connect(s.host, s.port).use { conn -> conn.authenticate(auth(s)).close() }
                Unit
            }
        } finally {
            runCatching { c.close() }
        }
    }

    enum class Problem { UNREACHABLE, BAD_LOGIN, ACCESS_DENIED, NO_SHARE, ACCOUNT_LOCKED, OTHER }

    /** Turns smbj / socket errors into something a person can act on. */
    fun problem(t: Throwable): Problem {
        val all = generateSequence(t) { it.cause }.joinToString(" ") { (it.message ?: "") + " " + it.javaClass.simpleName }
        return when {
            "LOGON_FAILURE" in all || "WRONG_PASSWORD" in all || "NO_SUCH_USER" in all -> Problem.BAD_LOGIN
            "ACCOUNT_LOCKED" in all || "ACCOUNT_DISABLED" in all || "PASSWORD_EXPIRED" in all || "ACCOUNT_RESTRICTION" in all -> Problem.ACCOUNT_LOCKED
            "ACCESS_DENIED" in all -> Problem.ACCESS_DENIED
            "BAD_NETWORK_NAME" in all -> Problem.NO_SHARE
            "failed to connect" in all || "ConnectException" in all || "SocketTimeout" in all ||
                "NoRouteToHost" in all || "UnknownHost" in all || "timed out" in all -> Problem.UNREACHABLE
            else -> Problem.OTHER
        }
    }

    /** Disk shares of the server (hidden admin shares like C$ are left out). Null if the server won't say. */
    suspend fun listShares(s: SmbServer): List<String>? = withContext(Dispatchers.IO) {
        if (s.type != "smb") return@withContext listOf(ROOT_SHARE)
        try {
            val transport = com.rapid7.client.dcerpc.transport.SMBTransportFactories.SRVSVC.getTransport(session(s))
            com.rapid7.client.dcerpc.mssrvs.ServerService(transport).shares0
                .map { it.netName }
                .filter { !it.endsWith("$") }
                .sortedBy { it.lowercase() }
        } catch (t: Throwable) {
            null
        }
    }

    suspend fun list(s: SmbServer, share: String, path: String): List<SmbEntry> = if (s.type != "smb") Remote.list(s, path) else io(s) {
        val base = path.trim('/')
        share(s, share).list(smbPath(base))
            .filter { it.fileName != "." && it.fileName != ".." }
            .mapNotNull {
                runCatching {
                    val dir = EnumWithValue.EnumUtils.isSet(it.fileAttributes, FileAttributes.FILE_ATTRIBUTE_DIRECTORY)
                    SmbEntry(
                        name = it.fileName,
                        path = if (base.isEmpty()) it.fileName else "$base/${it.fileName}",
                        isDirectory = dir,
                        size = if (dir) 0L else it.endOfFile,
                        mtime = runCatching { it.lastWriteTime.toEpochMillis() }.getOrDefault(0L).coerceAtLeast(0L),
                    )
                }.getOrNull()
            }
    }

    suspend fun mkdir(s: SmbServer, share: String, path: String) {
        if (s.type != "smb") return Remote.mkdir(s, path)
        io(s) { share(s, share).mkdir(smbPath(path)) }
    }

    suspend fun rename(s: SmbServer, share: String, entry: SmbEntry, newName: String) {
        if (s.type != "smb") return Remote.rename(s, entry, newName)
        renameSmb(s, share, entry, newName)
    }

    private suspend fun renameSmb(s: SmbServer, share: String, entry: SmbEntry, newName: String) = io(s) {
        val sh = share(s, share)
        val parent = entry.path.substringBeforeLast('/', "")
        val target = smbPath(if (parent.isEmpty()) newName else "$parent/$newName")
        if (entry.isDirectory) {
            sh.openDirectory(
                smbPath(entry.path), EnumSet.of(AccessMask.DELETE, AccessMask.GENERIC_READ), null,
                SMB2ShareAccess.ALL, SMB2CreateDisposition.FILE_OPEN, null,
            ).use { it.rename(target) }
        } else {
            sh.openFile(
                smbPath(entry.path), EnumSet.of(AccessMask.DELETE, AccessMask.GENERIC_READ), null,
                SMB2ShareAccess.ALL, SMB2CreateDisposition.FILE_OPEN, null,
            ).use { it.rename(target) }
        }
    }

    suspend fun delete(s: SmbServer, share: String, entries: List<SmbEntry>): OpResult = if (s.type != "smb") {
        var ok = 0
        var failed = 0
        entries.forEach { e -> runCatching { Remote.delete(s, e) }.onSuccess { ok++ }.onFailure { failed++ } }
        OpResult(ok, failed)
    } else io(s) {
        val sh = share(s, share)
        var ok = 0
        var failed = 0
        entries.forEach { e ->
            runCatching { if (e.isDirectory) sh.rmdir(smbPath(e.path), true) else sh.rm(smbPath(e.path)) }
                .onSuccess { ok++ }.onFailure { failed++ }
        }
        OpResult(ok, failed)
    }

    /** Opens a file for reading; the caller closes it. */
    fun openRead(s: SmbServer, share: String, path: String): RemoteFile {
        if (s.type != "smb") return Remote.openRead(s, path)
        val f = share(s, share).openFile(
            smbPath(path), EnumSet.of(AccessMask.GENERIC_READ), null,
            SMB2ShareAccess.ALL, SMB2CreateDisposition.FILE_OPEN, null,
        )
        return object : RemoteFile {
            override fun read(buf: ByteArray, fileOffset: Long, off: Int, len: Int): Int = f.read(buf, fileOffset, off, len)
            override fun close() { runCatching { f.close() } }
        }
    }

    /** Opens a file for writing (overwrites). Closing the stream finishes the upload. */
    fun openWrite(s: SmbServer, share: String, path: String, size: Long): java.io.OutputStream {
        if (s.type != "smb") return Remote.openWrite(s, path, size)
        val f = share(s, share).openFile(
            smbPath(path), EnumSet.of(AccessMask.GENERIC_WRITE), null,
            SMB2ShareAccess.ALL, SMB2CreateDisposition.FILE_OVERWRITE_IF, null,
        )
        val out = f.outputStream
        return object : java.io.FilterOutputStream(out) {
            override fun write(b: ByteArray, off: Int, len: Int) { out.write(b, off, len) }
            override fun close() { try { out.close() } finally { runCatching { f.close() } } }
        }
    }

    private suspend fun sizeOf(s: SmbServer, share: String, e: SmbEntry): Long =
        if (!e.isDirectory) e.size else list(s, share, e.path).sumOf { sizeOf(s, share, it) }

    /** Copies network items into a local folder. */
    suspend fun download(
        s: SmbServer, share: String, entries: List<SmbEntry>, dest: File, onFraction: (Float) -> Unit,
    ): Pair<OpResult, List<File>> = withContext(Dispatchers.IO) {
        val progress = Progress(entries.sumOf { sizeOf(s, share, it) }, onFraction)
        var ok = 0
        var failed = 0
        val made = ArrayList<File>()
        suspend fun get(e: SmbEntry, target: File) {
            currentCoroutineContext().ensureActive()
            if (e.isDirectory) {
                target.mkdirs()
                list(s, share, e.path).forEach { get(it, File(target, it.name)) }
            } else {
                RemoteInput(openRead(s, share, e.path)).use { input -> copy(input, target, progress) }
                target.setLastModified(e.mtime)
            }
        }
        for (e in entries) {
            val target = FileOps.uniqueTarget(dest, e.name, e.isDirectory)
            try {
                get(e, target); ok++; made.add(target)
            } catch (x: kotlinx.coroutines.CancellationException) {
                throw x
            } catch (x: Exception) {
                failed++
            }
        }
        OpResult(ok, failed) to made
    }

    private suspend fun copy(input: InputStream, target: File, progress: Progress) {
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

    /** Copies local files/folders or picked files into a network folder. */
    suspend fun upload(
        s: SmbServer, share: String, dirPath: String, sources: List<UploadSource>, resolver: ContentResolver,
        onFraction: (Float) -> Unit,
    ): OpResult = withContext(Dispatchers.IO) {
        val smb = s.type == "smb"
        val sh = if (smb) share(s, share) else null
        fun uriInfo(u: Uri): Pair<String, Long> {
            var name = u.lastPathSegment ?: "file"
            var size = 0L
            resolver.query(u, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    c.getString(0)?.let { name = it }
                    if (!c.isNull(1)) size = c.getLong(1)
                }
            }
            return name to size
        }
        val total = sources.sumOf {
            when (it) {
                is UploadSource.Local -> FileOps.sizeOf(it.file)
                is UploadSource.Picked -> uriInfo(it.uri).second
            }
        }
        val progress = Progress(total, onFraction)
        val existing = list(s, share, dirPath).map { it.name.lowercase() }.toMutableSet()
        fun freeName(name: String, isDir: Boolean): String {
            if (name.lowercase() !in existing) return name.also { existing.add(it.lowercase()) }
            val dot = name.lastIndexOf('.')
            val hasExt = !isDir && dot > 0
            val base = if (hasExt) name.substring(0, dot) else name
            val ext = if (hasExt) name.substring(dot) else ""
            var i = 1
            while ("$base ($i)$ext".lowercase() in existing) i++
            return "$base ($i)$ext".also { existing.add(it.lowercase()) }
        }
        suspend fun put(input: InputStream, remote: String, size: Long) {
            openWrite(s, share, remote, size).use { out ->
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
        suspend fun putLocal(f: File, remote: String) {
            if (f.isDirectory) {
                if (sh != null) { if (!sh.folderExists(smbPath(remote))) sh.mkdir(smbPath(remote)) }
                else runCatching { Remote.mkdir(s, remote) }
                f.listFiles()?.forEach { putLocal(it, "$remote/${it.name}") }
            } else f.inputStream().use { put(it, remote, f.length()) }
        }
        val base = dirPath.trim('/')
        fun join(name: String) = if (base.isEmpty()) name else "$base/$name"
        var ok = 0
        var failed = 0
        for (src in sources) {
            try {
                when (src) {
                    is UploadSource.Local -> putLocal(src.file, join(freeName(src.file.name, src.file.isDirectory)))
                    is UploadSource.Picked -> {
                        val info = uriInfo(src.uri)
                        val name = freeName(info.first, false)
                        resolver.openInputStream(src.uri)?.use { put(it, join(name), info.second) } ?: error("unreadable")
                    }
                }
                ok++
            } catch (x: kotlinx.coroutines.CancellationException) {
                throw x
            } catch (x: Exception) {
                failed++
            }
        }
        OpResult(ok, failed)
    }
}
