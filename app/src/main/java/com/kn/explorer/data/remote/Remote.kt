package com.kn.explorer.data.remote

import android.content.Context
import com.kn.explorer.data.smb.SmbEntry
import com.kn.explorer.data.smb.SmbServer
import com.kn.explorer.data.smb.SmbStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.Response
import okio.BufferedSink
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.io.PipedInputStream
import java.io.PipedOutputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/** Application context for code that runs outside the UI (workers, services, remote file systems). */
object AppContext {
    lateinit var app: Context
}

/** Random-access read of a remote file (SMB share, WebDAV, cloud drive). */
interface RemoteFile : java.io.Closeable {
    /** Reads up to [len] bytes at [fileOffset] into [buf]; returns the byte count, or <= 0 at the end. */
    fun read(buf: ByteArray, fileOffset: Long, off: Int, len: Int): Int
}

/** A remote storage that is not an SMB share. All calls block: run them on Dispatchers.IO. Paths use "/" and have no leading slash. */
interface RemoteFs {
    fun list(path: String): List<SmbEntry>
    fun mkdir(path: String)
    fun rename(entry: SmbEntry, newName: String)
    fun delete(entry: SmbEntry)
    fun openRead(path: String): RemoteFile
    /** [size] is the number of bytes that will be written. Close the stream to finish (and to surface upload errors). */
    fun openWrite(path: String, size: Long): OutputStream
}

/** Sequential InputStream on top of a [RemoteFile]. */
class RemoteInput(private val file: RemoteFile, start: Long = 0L) : InputStream() {
    private var pos = start
    private val one = ByteArray(1)
    override fun read(): Int = if (read(one, 0, 1) <= 0) -1 else one[0].toInt() and 0xFF
    override fun read(b: ByteArray, off: Int, len: Int): Int {
        val n = file.read(b, pos, off, len)
        if (n <= 0) return -1
        pos += n
        return n
    }
    override fun close() { runCatching { file.close() } }
}

/** Shared OkHttp client + small helpers. */
object Http {
    val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(90, TimeUnit.SECONDS)
            .writeTimeout(90, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    /** Runs the request; HTTP errors become IOException with the server's message. The caller closes the response. */
    fun exec(req: Request, okCodes: Set<Int> = emptySet()): Response {
        val r = client.newCall(req).execute()
        if (r.isSuccessful || r.code in okCodes) return r
        val body = runCatching { r.body?.string() }.getOrNull().orEmpty().take(300)
        r.close()
        throw IOException("HTTP ${r.code} ${r.message} $body".trim())
    }

    fun json(req: Request): org.json.JSONObject = exec(req).use { org.json.JSONObject(it.body?.string().orEmpty().ifEmpty { "{}" }) }
}

/** Seekable reader on top of HTTP range requests: keeps one connection open for sequential reads. */
class HttpRangeFile(private val open: (offset: Long) -> Response) : RemoteFile {
    private var resp: Response? = null
    private var input: InputStream? = null
    private var pos = -1L

    override fun read(buf: ByteArray, fileOffset: Long, off: Int, len: Int): Int {
        if (input == null || pos != fileOffset) {
            drop()
            val r = open(fileOffset)
            var stream = r.body!!.byteStream()
            if (fileOffset > 0 && r.code == 200) { // the server ignored the Range header
                var left = fileOffset
                while (left > 0) { val k = stream.skip(left); if (k <= 0) break; left -= k }
            }
            resp = r; input = stream; pos = fileOffset
        }
        val n = input!!.read(buf, off, len)
        if (n > 0) pos += n
        return n
    }

    private fun drop() { runCatching { input?.close() }; runCatching { resp?.close() }; input = null; resp = null; pos = -1L }
    override fun close() = drop()
}

/** An OutputStream whose bytes are sent as the body of one HTTP request running in a helper thread. */
class HttpUpload(size: Long, private val send: (RequestBody) -> Unit) : OutputStream() {
    private val pipeOut = PipedOutputStream()
    private val pipeIn = PipedInputStream(pipeOut, 256 * 1024)
    @Volatile private var error: Throwable? = null
    private val worker = thread(name = "http-upload", isDaemon = true) {
        try {
            send(object : RequestBody() {
                override fun contentType() = "application/octet-stream".toMediaTypeOrNull()
                override fun contentLength() = size
                override fun writeTo(sink: BufferedSink) {
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = pipeIn.read(buf)
                        if (n < 0) break
                        sink.write(buf, 0, n)
                    }
                }
            })
        } catch (t: Throwable) {
            error = t
            runCatching { pipeIn.close() }
        }
    }

    override fun write(b: Int) { write(byteArrayOf(b.toByte()), 0, 1) }
    override fun write(b: ByteArray, off: Int, len: Int) {
        error?.let { throw IOException(it) }
        try { pipeOut.write(b, off, len) } catch (e: IOException) { throw IOException(error ?: e) }
    }
    override fun close() {
        runCatching { pipeOut.close() }
        worker.join()
        error?.let { throw IOException(it.message ?: it.javaClass.simpleName, it) }
    }
}

/** Picks the right [RemoteFs] for a server and runs it off the main thread. */
object Remote {
    private val cache = ConcurrentHashMap<String, RemoteFs>()

    fun fs(s: SmbServer): RemoteFs = cache.getOrPut(s.id) {
        when (s.type) {
            "webdav" -> WebDavFs(s.url, s.user, SmbStore.password(s))
            "dropbox" -> DropboxFs(s)
            "onedrive" -> OneDriveFs(s)
            "gdrive" -> GDriveFs(s)
            else -> error("Not a remote drive: ${s.type}")
        }
    }

    fun forget(id: String) { cache.remove(id) }

    suspend fun list(s: SmbServer, path: String): List<SmbEntry> = withContext(Dispatchers.IO) { fs(s).list(path.trim('/')) }
    suspend fun mkdir(s: SmbServer, path: String) = withContext(Dispatchers.IO) { fs(s).mkdir(path.trim('/')) }
    suspend fun rename(s: SmbServer, e: SmbEntry, name: String) = withContext(Dispatchers.IO) { fs(s).rename(e, name) }
    suspend fun delete(s: SmbServer, e: SmbEntry) = withContext(Dispatchers.IO) { fs(s).delete(e) }
    fun openRead(s: SmbServer, path: String): RemoteFile = fs(s).openRead(path.trim('/'))
    fun openWrite(s: SmbServer, path: String, size: Long): OutputStream = fs(s).openWrite(path.trim('/'), size)
}
