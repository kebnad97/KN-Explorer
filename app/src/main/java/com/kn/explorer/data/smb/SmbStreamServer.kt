package com.kn.explorer.data.smb

import fi.iki.elonen.NanoHTTPD
import java.io.InputStream
import java.net.URLEncoder
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Lets video/music players open a network file directly, without downloading it first:
 * the player reads http://127.0.0.1:port/s/<token>/name and we forward the bytes from the share (seeking works).
 * Only reachable from the phone itself.
 */
object SmbStreamServer {

    private data class Item(val server: SmbServer, val share: String, val entry: SmbEntry, val mime: String)

    private val items = ConcurrentHashMap<String, Item>()
    @Volatile private var http: NanoHTTPD? = null

    @Synchronized
    private fun port(): Int {
        http?.let { return it.listeningPort }
        val s = object : NanoHTTPD("127.0.0.1", 0) {
            override fun serve(session: IHTTPSession): Response = handle(session)
        }
        s.start(NanoHTTPD.SOCKET_READ_TIMEOUT, true)
        http = s
        return s.listeningPort
    }

    /** Returns a URL a player app can open. */
    fun urlFor(server: SmbServer, share: String, entry: SmbEntry, mime: String): String {
        val token = UUID.randomUUID().toString().replace("-", "")
        items[token] = Item(server, share, entry, mime)
        val name = URLEncoder.encode(entry.name, "UTF-8").replace("+", "%20")
        return "http://127.0.0.1:${port()}/s/$token/$name"
    }

    private fun handle(s: NanoHTTPD.IHTTPSession): NanoHTTPD.Response {
        val token = s.uri.removePrefix("/s/").substringBefore('/')
        val item = items[token]
            ?: return NanoHTTPD.newFixedLengthResponse(NanoHTTPD.Response.Status.NOT_FOUND, "text/plain", "gone")
        val total = item.entry.size
        var start = 0L
        var end = total - 1
        val range = s.headers["range"]
        val partial = range != null && range.startsWith("bytes=")
        if (partial) {
            val parts = range!!.removePrefix("bytes=").split("-", limit = 2)
            start = parts[0].toLongOrNull() ?: 0L
            end = (parts.getOrNull(1)?.toLongOrNull() ?: (total - 1)).coerceAtMost(total - 1)
        }
        if (start >= total && total > 0) {
            return NanoHTTPD.newFixedLengthResponse(NanoHTTPD.Response.Status.RANGE_NOT_SATISFIABLE, "text/plain", "")
        }
        val file = Smb.openRead(item.server, item.share, item.entry.path)
        val input = object : InputStream() {
            var pos = start
            val one = ByteArray(1)
            override fun read(): Int = if (read(one, 0, 1) <= 0) -1 else one[0].toInt() and 0xFF
            override fun read(b: ByteArray, off: Int, len: Int): Int {
                if (pos > end) return -1
                val want = minOf(len.toLong(), end - pos + 1).toInt()
                val n = file.read(b, pos, off, want)
                if (n <= 0) return -1
                pos += n
                return n
            }
            override fun close() { runCatching { file.close() } }
        }
        val len = end - start + 1
        val r = NanoHTTPD.newFixedLengthResponse(
            if (partial) NanoHTTPD.Response.Status.PARTIAL_CONTENT else NanoHTTPD.Response.Status.OK, item.mime, input, len,
        )
        r.addHeader("Accept-Ranges", "bytes")
        if (partial) r.addHeader("Content-Range", "bytes $start-$end/$total")
        return r
    }
}
