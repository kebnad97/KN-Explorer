package com.kn.explorer.data.remote

import android.net.Uri
import android.util.Xml
import com.kn.explorer.data.smb.SmbEntry
import okhttp3.Credentials
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.xmlpull.v1.XmlPullParser
import java.io.IOException
import java.io.OutputStream
import java.net.URI
import java.net.URLDecoder
import java.text.SimpleDateFormat
import java.util.Locale

/** WebDAV (Nextcloud, ownCloud, Synology, router NAS…) over HTTP(S) with Basic login. */
class WebDavFs(base: String, user: String, pass: String) : RemoteFs {
    private val base = base.trim().trimEnd('/')
    private val auth = if (user.isNotEmpty()) Credentials.basic(user, pass) else null

    private fun urlOf(path: String): String {
        val p = path.trim('/').split('/').filter { it.isNotEmpty() }.joinToString("/") { Uri.encode(it) }
        return if (p.isEmpty()) "$base/" else "$base/$p"
    }

    private fun req(url: String, method: String, body: okhttp3.RequestBody? = null, vararg headers: Pair<String, String>): Request {
        val b = Request.Builder().url(url).method(method, body)
        auth?.let { b.header("Authorization", it) }
        headers.forEach { (k, v) -> b.header(k, v) }
        return b.build()
    }

    private val propfind = """<?xml version="1.0"?><d:propfind xmlns:d="DAV:"><d:prop><d:getcontentlength/><d:getlastmodified/><d:resourcetype/></d:prop></d:propfind>"""

    override fun list(path: String): List<SmbEntry> {
        val dir = path.trim('/')
        val xml = Http.exec(
            req(urlOf(dir), "PROPFIND", propfind.toRequestBody("application/xml".toMediaTypeOrNull()), "Depth" to "1")
        ).use { it.body?.string().orEmpty() }
        val parser = Xml.newPullParser().apply {
            setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true)
            setInput(xml.reader())
        }
        val out = ArrayList<SmbEntry>()
        val dateFmt = SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss zzz", Locale.US)
        var href = ""; var isDir = false; var size = 0L; var mtime = 0L; var inResp = false
        val selfPath = decodedPath(urlOf(dir)).trim('/')
        var ev = parser.eventType
        while (ev != XmlPullParser.END_DOCUMENT) {
            when (ev) {
                XmlPullParser.START_TAG -> when (parser.name) {
                    "response" -> { inResp = true; href = ""; isDir = false; size = 0; mtime = 0 }
                    "href" -> if (inResp && href.isEmpty()) href = parser.nextText().trim()
                    "collection" -> isDir = true
                    "getcontentlength" -> size = parser.nextText().trim().toLongOrNull() ?: 0L
                    "getlastmodified" -> mtime = runCatching { dateFmt.parse(parser.nextText().trim())!!.time }.getOrDefault(0L)
                }
                XmlPullParser.END_TAG -> if (parser.name == "response" && inResp) {
                    inResp = false
                    val p = decodedPath(href).trim('/')
                    if (p != selfPath && p.isNotEmpty()) {
                        val name = p.substringAfterLast('/')
                        out.add(SmbEntry(name, if (dir.isEmpty()) name else "$dir/$name", isDir, if (isDir) 0L else size, mtime))
                    }
                }
            }
            ev = parser.next()
        }
        return out
    }

    private fun decodedPath(href: String): String {
        val raw = runCatching { URI(href).rawPath }.getOrDefault(href)
        val p = URLDecoder.decode(raw.replace("+", "%2B"), "UTF-8")
        // The server's href includes the base path (e.g. /remote.php/dav/files/me/): strip it so paths compare relative to the base
        val basePath = runCatching { URI(base).path.trim('/') }.getOrDefault("")
        val t = p.trim('/')
        return if (basePath.isNotEmpty() && (t == basePath || t.startsWith("$basePath/"))) t.removePrefix(basePath) else t
    }

    override fun mkdir(path: String) { Http.exec(req(urlOf(path), "MKCOL")).close() }

    override fun rename(entry: SmbEntry, newName: String) {
        val parent = entry.path.substringBeforeLast('/', "")
        val target = if (parent.isEmpty()) newName else "$parent/$newName"
        Http.exec(req(urlOf(entry.path), "MOVE", null, "Destination" to urlOf(target), "Overwrite" to "F")).close()
    }

    override fun delete(entry: SmbEntry) { Http.exec(req(urlOf(entry.path), "DELETE")).close() }

    override fun openRead(path: String): RemoteFile = HttpRangeFile { off ->
        Http.exec(req(urlOf(path), "GET", null, *(if (off > 0) arrayOf("Range" to "bytes=$off-") else emptyArray<Pair<String, String>>())))
    }

    override fun openWrite(path: String, size: Long): OutputStream = HttpUpload(size) { body ->
        Http.exec(req(urlOf(path), "PUT", body)).close()
    }
}
