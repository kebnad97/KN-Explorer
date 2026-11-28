package com.kn.explorer.web

import android.content.Context
import android.os.Environment
import com.kn.explorer.data.ArchiveFormat
import com.kn.explorer.data.Archives
import com.kn.explorer.data.Category
import com.kn.explorer.data.PasswordRequired
import com.kn.explorer.data.UnsupportedArchive
import com.kn.explorer.data.WrongPassword
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import java.io.BufferedOutputStream
import java.util.zip.Deflater
import com.kn.explorer.data.FileOps
import com.kn.explorer.data.UserStore
import kotlinx.coroutines.flow.first
import com.kn.explorer.data.MediaQuery
import com.kn.explorer.data.RecycleBin
import com.kn.explorer.data.SharedState
import com.kn.explorer.util.FileOpener
import com.kn.explorer.util.StorageInfo
import fi.iki.elonen.NanoHTTPD
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.io.PipedInputStream
import java.io.PipedOutputStream
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * The Web Access server. Every /api call needs a valid session cookie, which the browser gets by sending
 * the PIN to /api/login. "Remember this PC" stores the token (hashed) so that browser skips the PIN next time.
 */
class KnWebServer(private val context: Context, port: Int, private val pin: String) : NanoHTTPD(port) {

    @Volatile var lastActivity: Long = System.currentTimeMillis()
        private set

    private val root: File = Environment.getExternalStorageDirectory().canonicalFile
    private val thumbs = Thumbnails(context)
    private val precompressed = setOf(
        "jpg", "jpeg", "png", "gif", "webp", "heic", "heif", "mp4", "mkv", "webm", "mov", "avi", "3gp", "m4v",
        "mp3", "m4a", "aac", "ogg", "opus", "flac", "zip", "rar", "7z", "gz", "xz", "bz2", "apk", "apks", "pdf", "docx", "xlsx", "pptx",
    )
    private val sessions: MutableSet<String> = ConcurrentHashMap.newKeySet()
    /** ip → (wrong attempts, blocked until) */
    private val failures = ConcurrentHashMap<String, Pair<Int, Long>>()

    private class HttpError(val status: Response.Status, message: String) : Exception(message)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    init {
        // Anything changed inside KN Explorer (copy, delete, extract…) → tell the browsers
        scope.launch {
            SharedState.changes.drop(1).collect {
                LiveHub.broadcast(JSONObject().put("type", "changed"))
            }
        }
    }

    /** Never gzip the live event stream (it would hold events back). */
    override fun useGzipWhenAccepted(r: Response): Boolean =
        r.mimeType?.startsWith("text/event-stream") != true && super.useGzipWhenAccepted(r)

    override fun stop() {
        scope.cancel()
        LiveHub.closeAll()
        super.stop()
    }

    override fun serve(session: IHTTPSession): Response {
        lastActivity = System.currentTimeMillis()
        return try {
            route(session)
        } catch (e: HttpError) {
            json(e.status, JSONObject().put("error", e.message))
        } catch (e: Exception) {
            json(Response.Status.INTERNAL_ERROR, JSONObject().put("error", e.message ?: "error"))
        }
    }

    private fun route(s: IHTTPSession): Response {
        val uri = s.uri
        return when {
            uri == "/" || uri == "/index.html" -> asset("web/index.html", "text/html; charset=utf-8")
            uri == "/api/login" -> login(s)
            uri == "/api/status" -> json(Response.Status.OK, JSONObject().put("auth", isAuthed(s)).put("device", android.os.Build.MODEL))
            uri.startsWith("/api/") -> {
                if (!isAuthed(s)) throw HttpError(Response.Status.UNAUTHORIZED, "login")
                when (uri) {
                    "/api/logout" -> logout(s)
                    "/api/list" -> list(s)
                    "/api/download" -> download(s)
                    "/api/zip" -> zip(s)
                    "/api/upload" -> upload(s)
                    "/api/mkdir" -> mkdir(s)
                    "/api/rename" -> rename(s)
                    "/api/delete" -> delete(s)
                    "/api/search" -> search(s)
                    "/api/storage" -> storage()
                    "/api/thumb" -> thumb(s)
                    "/api/meta" -> meta(s)
                    "/api/copy" -> transfer(s, move = false)
                    "/api/move" -> transfer(s, move = true)
                    "/api/save" -> save(s)
                    "/api/category" -> category(s)
                    "/api/places" -> places()
                    "/api/size" -> size(s)
                    "/api/chunk" -> chunk(s)
                    "/api/chunks" -> chunkStatus(s)
                    "/api/chunk-done" -> chunkDone(s)
                    "/api/events" -> events(s)
                    "/api/clipboard" -> clipboard(s)
                    "/api/bin" -> binList()
                    "/api/bin-restore" -> binRestore(s)
                    "/api/bin-delete" -> binDelete(s)
                    "/api/extract" -> extract(s)
                    "/api/compress" -> compress(s)
                    else -> throw HttpError(Response.Status.NOT_FOUND, "not found")
                }
            }
            else -> throw HttpError(Response.Status.NOT_FOUND, "not found")
        }
    }

    // ------------------------------------------------------------ auth

    private fun token(s: IHTTPSession): String? = s.cookies.read("kn_token")

    private fun isAuthed(s: IHTTPSession): Boolean {
        val t = token(s) ?: return false
        return t in sessions || WebAccess.isRemembered(context, t).also { if (it) sessions.add(t) }
    }

    private fun body(s: IHTTPSession, max: Int = 64 * 1024): String {
        val len = s.headers["content-length"]?.toIntOrNull() ?: 0
        if (len <= 0) return ""
        if (len > max) throw HttpError(Response.Status.BAD_REQUEST, "too large")
        val buf = ByteArray(len)
        var read = 0
        while (read < len) {
            val n = s.inputStream.read(buf, read, len - read)
            if (n < 0) break
            read += n
        }
        return String(buf, 0, read, Charsets.UTF_8)
    }

    private fun login(s: IHTTPSession): Response {
        val ip = s.remoteIpAddress ?: "?"
        val now = System.currentTimeMillis()
        failures[ip]?.let { (_, until) -> if (until > now) throw HttpError(Response.Status.FORBIDDEN, "blocked") }

        val req = runCatching { JSONObject(body(s)) }.getOrDefault(JSONObject())
        if (req.optString("pin") != pin) {
            val count = (failures[ip]?.first ?: 0) + 1
            failures[ip] = if (count >= 5) 0 to now + 60_000 else count to 0L
            throw HttpError(Response.Status.UNAUTHORIZED, if (count >= 5) "blocked" else "pin")
        }
        failures.remove(ip)
        val t = WebAccess.newToken()
        sessions.add(t)
        val remember = req.optBoolean("remember")
        if (remember) WebAccess.remember(context, t, WebAccess.labelFromUserAgent(s.headers["user-agent"]))
        val r = json(Response.Status.OK, JSONObject().put("ok", true))
        val maxAge = if (remember) "; Max-Age=31536000" else ""
        r.addHeader("Set-Cookie", "kn_token=$t; Path=/; HttpOnly; SameSite=Strict$maxAge")
        return r
    }

    private fun logout(s: IHTTPSession): Response {
        token(s)?.let { sessions.remove(it) }
        val r = json(Response.Status.OK, JSONObject().put("ok", true))
        r.addHeader("Set-Cookie", "kn_token=; Path=/; Max-Age=0")
        return r
    }

    // ----------------------------------------------------------- helpers

    private fun param(s: IHTTPSession, name: String): String? = s.parameters[name]?.firstOrNull()

    /** Maps "/Download/a.pdf" to a real file and refuses anything outside the storage root. */
    private fun resolve(rel: String?): File {
        val f = File(root, (rel ?: "/").trimStart('/')).canonicalFile
        if (f.path != root.path && !f.path.startsWith(root.path + File.separator)) {
            throw HttpError(Response.Status.FORBIDDEN, "outside storage")
        }
        return f
    }

    private fun relPath(f: File): String = "/" + f.canonicalPath.removePrefix(root.path).trimStart('/')

    private fun json(status: Response.Status, o: Any): Response =
        newFixedLengthResponse(status, "application/json; charset=utf-8", o.toString()).apply {
            addHeader("Cache-Control", "no-store")
        }

    private fun asset(path: String, mime: String): Response {
        val bytes = context.assets.open(path).use { it.readBytes() }
        return newFixedLengthResponse(Response.Status.OK, mime, bytes.inputStream(), bytes.size.toLong())
    }

    private fun fileJson(f: File): JSONObject {
        val dir = f.isDirectory
        return JSONObject()
            .put("name", f.name)
            .put("path", relPath(f))
            .put("dir", dir)
            .put("size", if (dir) 0 else f.length())
            .put("mtime", f.lastModified())
            .put("count", if (dir) f.list()?.count { !it.startsWith(".") } ?: 0 else 0)
    }

    private fun changed(vararg paths: String) {
        FileOps.scan(context, paths.toList())
        SharedState.notifyChanged()
    }

    // ------------------------------------------------------------- api

    private fun list(s: IHTTPSession): Response {
        val dir = resolve(param(s, "path"))
        if (!dir.isDirectory) throw HttpError(Response.Status.NOT_FOUND, "not a folder")
        val hidden = param(s, "hidden") == "1"
        val arr = JSONArray()
        dir.listFiles()?.filter { hidden || !it.name.startsWith(".") }?.forEach { arr.put(fileJson(it)) }
        return json(
            Response.Status.OK,
            JSONObject().put("path", relPath(dir)).put("name", if (dir == root) "" else dir.name).put("items", arr),
        )
    }

    private fun contentDisposition(f: File, inline: Boolean): String {
        val enc = URLEncoder.encode(f.name, "UTF-8").replace("+", "%20")
        return "${if (inline) "inline" else "attachment"}; filename*=UTF-8''$enc"
    }

    /** Supports Range requests so videos and music can seek. */
    private fun download(s: IHTTPSession): Response {
        val f = resolve(param(s, "path"))
        if (!f.isFile) throw HttpError(Response.Status.NOT_FOUND, "not a file")
        val mime = FileOpener.mimeOf(f).let { if (it == "*/*") "application/octet-stream" else it }
        val inline = param(s, "inline") == "1"
        val total = f.length()
        val range = s.headers["range"]
        val r: Response
        if (range != null && range.startsWith("bytes=")) {
            val (a, b) = range.removePrefix("bytes=").split("-", limit = 2).let { it[0] to it.getOrElse(1) { "" } }
            val start = a.toLongOrNull() ?: 0L
            val end = (b.toLongOrNull() ?: (total - 1)).coerceAtMost(total - 1)
            if (start >= total || start > end) {
                return newFixedLengthResponse(Response.Status.RANGE_NOT_SATISFIABLE, "text/plain", "").apply {
                    addHeader("Content-Range", "bytes */$total")
                }
            }
            val len = end - start + 1
            val input = FileInputStream(f).apply { skipFully(this, start) }
            r = newFixedLengthResponse(Response.Status.PARTIAL_CONTENT, mime, input, len)
            r.addHeader("Content-Range", "bytes $start-$end/$total")
        } else {
            r = newFixedLengthResponse(Response.Status.OK, mime, FileInputStream(f), total)
        }
        r.addHeader("Accept-Ranges", "bytes")
        r.addHeader("Content-Disposition", contentDisposition(f, inline))
        return r
    }

    private fun skipFully(input: InputStream, n: Long) {
        var left = n
        while (left > 0) {
            val k = input.skip(left)
            if (k <= 0) break
            left -= k
        }
    }

    /** Streams a zip of one or more files/folders, built on the fly. */
    private fun zip(s: IHTTPSession): Response {
        val files = (s.parameters["path"] ?: emptyList()).map { resolve(it) }.filter { it.exists() }
        if (files.isEmpty()) throw HttpError(Response.Status.BAD_REQUEST, "nothing to zip")
        val name = if (files.size == 1) "${files[0].name.ifEmpty { "Storage" }}.zip" else "KN-Explorer.zip"
        val input = PipedInputStream(256 * 1024)
        val output = PipedOutputStream(input)
        Thread {
            runCatching {
                ZipOutputStream(BufferedOutputStream(output, 256 * 1024)).use { zos ->
                    fun add(f: File, entry: String) {
                        if (f.isDirectory) {
                            zos.putNextEntry(ZipEntry("$entry/")); zos.closeEntry()
                            f.listFiles()?.forEach { add(it, "$entry/${it.name}") }
                        } else {
                            // Photos, videos and archives are already compressed: just store them (much faster)
                            zos.setLevel(if (f.extension.lowercase() in precompressed) Deflater.NO_COMPRESSION else Deflater.BEST_SPEED)
                            zos.putNextEntry(ZipEntry(entry).apply { time = f.lastModified() })
                            f.inputStream().use { it.copyTo(zos, 64 * 1024) }
                            zos.closeEntry()
                        }
                        lastActivity = System.currentTimeMillis()
                    }
                    files.forEach { add(it, it.name) }
                }
            }
            runCatching { output.close() }
        }.start()
        val r = newChunkedResponse(Response.Status.OK, "application/zip", input)
        val enc = URLEncoder.encode(name, "UTF-8").replace("+", "%20")
        r.addHeader("Content-Disposition", "attachment; filename*=UTF-8''$enc")
        return r
    }

    /** Raw-body upload: POST /api/upload?dir=/Download&name=folder/sub/file.jpg */
    private fun upload(s: IHTTPSession): Response {
        if (s.method != Method.POST) throw HttpError(Response.Status.BAD_REQUEST, "POST only")
        val dir = resolve(param(s, "dir"))
        val relName = (param(s, "name") ?: throw HttpError(Response.Status.BAD_REQUEST, "name"))
            .replace('\\', '/').trimStart('/')
        val wanted = resolve(relPath(dir) + "/" + relName)
        wanted.parentFile?.mkdirs()
        val target = FileOps.uniqueTarget(wanted.parentFile ?: dir, wanted.name, false)
        val len = s.headers["content-length"]?.toLongOrNull() ?: throw HttpError(Response.Status.BAD_REQUEST, "length")
        try {
            target.outputStream().use { out ->
                val buf = ByteArray(64 * 1024)
                var left = len
                while (left > 0) {
                    val n = s.inputStream.read(buf, 0, minOf(buf.size.toLong(), left).toInt())
                    if (n < 0) break
                    out.write(buf, 0, n)
                    left -= n
                    lastActivity = System.currentTimeMillis()
                }
                if (left > 0) throw HttpError(Response.Status.BAD_REQUEST, "incomplete")
            }
        } catch (e: Exception) {
            target.delete()
            throw e
        }
        changed(target.absolutePath)
        return json(Response.Status.OK, fileJson(target))
    }

    private fun mkdir(s: IHTTPSession): Response {
        val dir = resolve(param(s, "dir"))
        val name = param(s, "name")?.trim().orEmpty()
        FileOps.validateName(name)?.let { throw HttpError(Response.Status.BAD_REQUEST, "name") }
        val f = File(dir, name)
        if (f.exists() || !f.mkdir()) throw HttpError(Response.Status.BAD_REQUEST, "exists")
        changed(f.absolutePath)
        return json(Response.Status.OK, fileJson(f))
    }

    private fun rename(s: IHTTPSession): Response {
        val f = resolve(param(s, "path"))
        if (f == root) throw HttpError(Response.Status.FORBIDDEN, "root")
        val name = param(s, "name")?.trim().orEmpty()
        FileOps.validateName(name)?.let { throw HttpError(Response.Status.BAD_REQUEST, "name") }
        val target = File(f.parentFile, name)
        if (target.exists() || !f.renameTo(target)) throw HttpError(Response.Status.BAD_REQUEST, "exists")
        changed(f.absolutePath, target.absolutePath)
        return json(Response.Status.OK, fileJson(target))
    }

    /** Sends items to the KN Explorer Bin, so a mistake from the PC can be undone on the phone. */
    private fun delete(s: IHTTPSession): Response {
        val files = (s.parameters["path"] ?: emptyList()).map { resolve(it) }.filter { it != root && it.exists() }
        val r = runBlocking { RecycleBin.moveToBin(files) {} }
        changed(*files.map { it.absolutePath }.toTypedArray())
        return json(Response.Status.OK, JSONObject().put("ok", r.ok).put("failed", r.failed))
    }

    private fun search(s: IHTTPSession): Response {
        val q = param(s, "q").orEmpty()
        val under = param(s, "path")?.let { resolve(it) }?.takeIf { it != root }?.absolutePath
        val items = runBlocking { MediaQuery.search(context, q, under) }
        val arr = JSONArray()
        items.forEach { arr.put(fileJson(File(it.path))) }
        return json(Response.Status.OK, JSONObject().put("items", arr))
    }

    /** Song tags + duration for the web music player. */
    private fun meta(s: IHTTPSession): Response {
        val f = resolve(param(s, "path"))
        if (!f.isFile) throw HttpError(Response.Status.NOT_FOUND, "not a file")
        val o = JSONObject()
        val r = android.media.MediaMetadataRetriever()
        try {
            r.setDataSource(f.absolutePath)
            fun put(k: String, c: Int) { r.extractMetadata(c)?.takeIf { it.isNotBlank() }?.let { o.put(k, it) } }
            put("title", android.media.MediaMetadataRetriever.METADATA_KEY_TITLE)
            put("artist", android.media.MediaMetadataRetriever.METADATA_KEY_ARTIST)
            put("album", android.media.MediaMetadataRetriever.METADATA_KEY_ALBUM)
            put("year", android.media.MediaMetadataRetriever.METADATA_KEY_YEAR)
            put("genre", android.media.MediaMetadataRetriever.METADATA_KEY_GENRE)
            put("duration", android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)
            put("bitrate", android.media.MediaMetadataRetriever.METADATA_KEY_BITRATE)
        } catch (_: Throwable) {
        } finally {
            try { r.release() } catch (_: Throwable) {}
        }
        return json(Response.Status.OK, o)
    }

    private fun thumb(s: IHTTPSession): Response {
        val f = resolve(param(s, "path"))
        val size = (param(s, "size")?.toIntOrNull() ?: 256).coerceIn(64, 640)
        if (!f.isFile || !thumbs.canThumb(f)) throw HttpError(Response.Status.NOT_FOUND, "no thumb")
        val (bytes, mime) = thumbs.get(f, size) ?: throw HttpError(Response.Status.NOT_FOUND, "no thumb")
        return newFixedLengthResponse(Response.Status.OK, mime, bytes.inputStream(), bytes.size.toLong()).apply {
            addHeader("Cache-Control", "private, max-age=604800")
        }
    }

    /** Copy or move items into another folder, done on the phone (no download/upload). */
    private fun transfer(s: IHTTPSession, move: Boolean): Response {
        val files = (s.parameters["path"] ?: emptyList()).map { resolve(it) }.filter { it != root && it.exists() }
        val dest = resolve(param(s, "dest"))
        if (!dest.isDirectory) throw HttpError(Response.Status.BAD_REQUEST, "dest")
        val r = runBlocking { if (move) FileOps.move(files, dest) {} else FileOps.copy(files, dest) {} }
        changed(dest.absolutePath, *files.map { it.absolutePath }.toTypedArray())
        return json(Response.Status.OK, JSONObject().put("ok", r.ok).put("failed", r.failed))
    }

    /** Text editor save (up to 5 MB). */
    private fun save(s: IHTTPSession): Response {
        if (s.method != Method.POST) throw HttpError(Response.Status.BAD_REQUEST, "POST only")
        val f = resolve(param(s, "path"))
        if (f.isDirectory) throw HttpError(Response.Status.BAD_REQUEST, "folder")
        f.writeText(body(s, 5 * 1024 * 1024))
        changed(f.absolutePath)
        return json(Response.Status.OK, fileJson(f))
    }

    private fun category(s: IHTTPSession): Response {
        val cat = runCatching { Category.valueOf(param(s, "kind").orEmpty().uppercase()) }.getOrNull()
            ?: throw HttpError(Response.Status.BAD_REQUEST, "kind")
        val items = runBlocking { MediaQuery.category(context, cat) }
        val arr = JSONArray()
        items.forEach { arr.put(fileJson(File(it.path))) }
        return json(Response.Status.OK, JSONObject().put("items", arr))
    }

    /** Sidebar: common folders that exist + the phone's bookmarks. */
    private fun places(): Response {
        val arr = JSONArray()
        listOf(
            "download" to Environment.DIRECTORY_DOWNLOADS,
            "camera" to Environment.DIRECTORY_DCIM,
            "pictures" to Environment.DIRECTORY_PICTURES,
            "documents" to Environment.DIRECTORY_DOCUMENTS,
            "music" to Environment.DIRECTORY_MUSIC,
            "movies" to Environment.DIRECTORY_MOVIES,
        ).forEach { (key, dir) ->
            val f = File(root, dir)
            if (f.isDirectory) arr.put(JSONObject().put("key", key).put("name", f.name).put("path", relPath(f)))
        }
        listOf("DCIM/Screenshots", "Pictures/Screenshots").map { File(root, it) }.firstOrNull { it.isDirectory }?.let {
            arr.put(JSONObject().put("key", "screenshots").put("name", it.name).put("path", relPath(it)))
        }
        val bookmarks = JSONArray()
        runBlocking { UserStore.bookmarks(context).first() }.map { File(it) }
            .filter { it.isDirectory && it.canonicalPath.startsWith(root.path) }
            .forEach { bookmarks.put(JSONObject().put("name", it.name).put("path", relPath(it))) }
        return json(
            Response.Status.OK,
            JSONObject().put("places", arr).put("bookmarks", bookmarks).put("device", android.os.Build.MODEL),
        )
    }

    private fun size(s: IHTTPSession): Response {
        val f = resolve(param(s, "path"))
        val m = runBlocking { FileOps.measure(listOf(f)) }
        return json(Response.Status.OK, JSONObject().put("bytes", m.bytes).put("files", m.files).put("folders", (m.folders - 1).coerceAtLeast(0)))
    }

    // ---------------------------------------------------- resumable uploads
    // Big files arrive in fixed-size chunks (several at once). A hidden ".id.knpart" file collects them and
    // ".id.knidx" lists the chunks received, so an interrupted upload continues where it stopped.

    private fun uploadId(s: IHTTPSession): String =
        (param(s, "id") ?: throw HttpError(Response.Status.BAD_REQUEST, "id")).filter { it.isLetterOrDigit() || it == '-' || it == '_' }.take(80)

    private fun uploadTarget(s: IHTTPSession): File {
        val dir = resolve(param(s, "dir"))
        val relName = (param(s, "name") ?: throw HttpError(Response.Status.BAD_REQUEST, "name")).replace('\\', '/').trimStart('/')
        return resolve(relPath(dir) + "/" + relName)
    }

    private fun partFiles(target: File, id: String): Pair<File, File> {
        val parent = target.parentFile ?: root
        return File(parent, ".$id.knpart") to File(parent, ".$id.knidx")
    }

    private val chunkLocks = ConcurrentHashMap<String, Any>()

    private fun chunk(s: IHTTPSession): Response {
        if (s.method != Method.POST) throw HttpError(Response.Status.BAD_REQUEST, "POST only")
        val id = uploadId(s)
        val target = uploadTarget(s)
        val index = param(s, "index")?.toLongOrNull() ?: throw HttpError(Response.Status.BAD_REQUEST, "index")
        val chunkSize = param(s, "chunk")?.toLongOrNull() ?: throw HttpError(Response.Status.BAD_REQUEST, "chunk")
        val len = s.headers["content-length"]?.toLongOrNull() ?: throw HttpError(Response.Status.BAD_REQUEST, "length")
        target.parentFile?.mkdirs()
        val (part, idx) = partFiles(target, id)
        java.io.RandomAccessFile(part, "rw").use { raf ->
            raf.seek(index * chunkSize)
            val buf = ByteArray(64 * 1024)
            var left = len
            while (left > 0) {
                val n = s.inputStream.read(buf, 0, minOf(buf.size.toLong(), left).toInt())
                if (n < 0) throw HttpError(Response.Status.BAD_REQUEST, "incomplete")
                raf.write(buf, 0, n)
                left -= n
                lastActivity = System.currentTimeMillis()
            }
        }
        synchronized(chunkLocks.getOrPut(id) { Any() }) { idx.appendText("$index\n") }
        return json(Response.Status.OK, JSONObject().put("ok", true))
    }

    private fun receivedChunks(idx: File): Set<Long> =
        if (idx.isFile) idx.readLines().mapNotNull { it.trim().toLongOrNull() }.toSet() else emptySet()

    private fun chunkStatus(s: IHTTPSession): Response {
        val (_, idx) = partFiles(uploadTarget(s), uploadId(s))
        val arr = JSONArray()
        receivedChunks(idx).sorted().forEach { arr.put(it) }
        return json(Response.Status.OK, JSONObject().put("done", arr))
    }

    private fun chunkDone(s: IHTTPSession): Response {
        val id = uploadId(s)
        val target = uploadTarget(s)
        val size = param(s, "size")?.toLongOrNull() ?: throw HttpError(Response.Status.BAD_REQUEST, "size")
        val chunkSize = param(s, "chunk")?.toLongOrNull() ?: throw HttpError(Response.Status.BAD_REQUEST, "chunk")
        val (part, idx) = partFiles(target, id)
        val expected = (size + chunkSize - 1) / chunkSize
        if (!part.isFile || receivedChunks(idx).size.toLong() < expected) throw HttpError(Response.Status.BAD_REQUEST, "missing chunks")
        java.io.RandomAccessFile(part, "rw").use { it.setLength(size) }
        val final = FileOps.uniqueTarget(target.parentFile ?: root, target.name, false)
        if (!part.renameTo(final)) throw HttpError(Response.Status.INTERNAL_ERROR, "rename")
        idx.delete()
        chunkLocks.remove(id)
        changed(final.absolutePath)
        return json(Response.Status.OK, fileJson(final))
    }

    // ---------------------------------------------------------- live events

    private fun events(s: IHTTPSession): Response {
        val watch = param(s, "path")?.let { runCatching { resolve(it) }.getOrNull() }
        val r = newChunkedResponse(Response.Status.OK, "text/event-stream", LiveHub.open(watch))
        r.addHeader("Cache-Control", "no-cache")
        r.addHeader("X-Accel-Buffering", "no")
        return r
    }

    /** GET: last text sent from the phone. POST: put text on the phone's clipboard. */
    private fun clipboard(s: IHTTPSession): Response {
        if (s.method == Method.POST) {
            val text = body(s, 1024 * 1024)
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                cm.setPrimaryClip(android.content.ClipData.newPlainText("KN Explorer", text))
                android.widget.Toast.makeText(context, com.kn.explorer.R.string.web_clip_received, android.widget.Toast.LENGTH_SHORT).show()
            }
            return json(Response.Status.OK, JSONObject().put("ok", true))
        }
        return json(Response.Status.OK, JSONObject().put("text", LiveHub.lastPhoneClip ?: JSONObject.NULL))
    }

    // ------------------------------------------------------------------- bin

    private fun binList(): Response {
        val arr = JSONArray()
        runBlocking { RecycleBin.list() }.forEach { e ->
            arr.put(
                JSONObject().put("name", e.name).put("path", "bin:" + e.id).put("id", e.id).put("dir", e.isDirectory)
                    .put("size", e.size).put("mtime", e.deletedAt).put("count", 0)
                    .put("original", "/" + e.originalPath.removePrefix(root.path).trimStart('/')),
            )
        }
        return json(Response.Status.OK, JSONObject().put("items", arr))
    }

    private fun binIds(s: IHTTPSession): Set<String> = (s.parameters["id"] ?: emptyList()).toSet()

    private fun binRestore(s: IHTTPSession): Response {
        val r = runBlocking { RecycleBin.restore(binIds(s)) }
        SharedState.notifyChanged()
        return json(Response.Status.OK, JSONObject().put("ok", r.ok).put("failed", r.failed))
    }

    private fun binDelete(s: IHTTPSession): Response {
        val r = runBlocking { RecycleBin.deleteForever(binIds(s)) }
        return json(Response.Status.OK, JSONObject().put("ok", r.ok))
    }

    // -------------------------------------------------------------- archives

    /** mode=here | folder. Answers 400 "password" when one is needed or wrong. */
    private fun extract(s: IHTTPSession): Response {
        val f = resolve(param(s, "path"))
        if (!f.isFile || !Archives.isArchive(f)) throw HttpError(Response.Status.BAD_REQUEST, "not an archive")
        val parent = f.parentFile ?: root
        val dest = if (param(s, "mode") == "here") parent else FileOps.uniqueTarget(parent, Archives.baseName(f), true)
        val password = param(s, "password")?.takeIf { it.isNotEmpty() }
        val r = try {
            runBlocking { Archives.extract(f, dest, password) { lastActivity = System.currentTimeMillis() } }
        } catch (e: PasswordRequired) {
            throw HttpError(Response.Status.BAD_REQUEST, "password")
        } catch (e: WrongPassword) {
            throw HttpError(Response.Status.BAD_REQUEST, "password")
        } catch (e: UnsupportedArchive) {
            throw HttpError(Response.Status.BAD_REQUEST, "unsupported")
        }
        changed(dest.absolutePath)
        return json(Response.Status.OK, JSONObject().put("ok", r.ok).put("failed", r.failed).put("dest", relPath(dest)))
    }

    private fun compress(s: IHTTPSession): Response {
        val files = (s.parameters["path"] ?: emptyList()).map { resolve(it) }.filter { it != root && it.exists() }
        if (files.isEmpty()) throw HttpError(Response.Status.BAD_REQUEST, "nothing")
        val parent = files[0].parentFile ?: root
        val base = if (files.size == 1) files[0].nameWithoutExtension.ifEmpty { files[0].name } else parent.name.ifEmpty { "Archive" }
        val target = FileOps.uniqueTarget(parent, "$base.zip", false)
        val r = runBlocking { Archives.create(files, target, ArchiveFormat.ZIP, null) { lastActivity = System.currentTimeMillis() } }
        changed(target.absolutePath)
        if (r.failed > 0) throw HttpError(Response.Status.INTERNAL_ERROR, "zip")
        return json(Response.Status.OK, fileJson(target))
    }

    private fun storage(): Response {
        val info = StorageInfo.internal()
        return json(Response.Status.OK, JSONObject().put("total", info.totalBytes).put("free", info.freeBytes))
    }
}
