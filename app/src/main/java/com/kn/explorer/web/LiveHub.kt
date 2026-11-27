package com.kn.explorer.web

import android.os.Environment
import android.os.FileObserver
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/**
 * Live events for open browsers (Server-Sent Events): folder changes, "Send to PC", clipboard.
 * Each browser keeps one /api/events connection open; this hub pushes small JSON messages into it.
 */
object LiveHub {

    private val clients = CopyOnWriteArrayList<Client>()
    private val root: File get() = Environment.getExternalStorageDirectory().canonicalFile

    /** Text last sent from the phone, so a browser that opens later still gets it. */
    @Volatile var lastPhoneClip: String? = null
        private set

    val clientCount: Int get() = clients.size

    fun relPath(f: File): String = "/" + f.canonicalPath.removePrefix(root.path).trimStart('/')

    fun broadcast(o: JSONObject) {
        val msg = "data: $o\n\n"
        clients.forEach { it.queue.offer(msg) }
    }

    fun sendToPc(files: List<File>) {
        val arr = JSONArray()
        files.forEach { arr.put(JSONObject().put("path", relPath(it)).put("dir", it.isDirectory)) }
        broadcast(JSONObject().put("type", "send").put("items", arr))
    }

    fun sendClipboard(text: String) {
        lastPhoneClip = text
        broadcast(JSONObject().put("type", "clip").put("text", text))
    }

    fun closeAll() {
        clients.forEach { it.close() }
        clients.clear()
    }

    /** A stream that never ends by itself: it delivers events and a ping every 20 s. */
    fun open(watch: File?): InputStream = Client(watch).also { clients.add(it) }

    private class Client(watch: File?) : InputStream() {
        val queue = LinkedBlockingQueue<String>()
        private var buf: ByteArray = "retry: 3000\n\n".toByteArray()
        private var pos = 0
        @Volatile private var closed = false

        @Suppress("DEPRECATION")
        private val observer: FileObserver? = watch?.takeIf { it.isDirectory }?.let { dir ->
            val mask = FileObserver.CREATE or FileObserver.DELETE or FileObserver.MOVED_FROM or
                FileObserver.MOVED_TO or FileObserver.CLOSE_WRITE
            object : FileObserver(dir.path, mask) {
                override fun onEvent(event: Int, path: String?) {
                    if (path == null || path.startsWith(".")) return
                    queue.offer("data: {\"type\":\"dir\"}\n\n")
                }
            }.apply { startWatching() }
        }

        private fun fill(): Boolean {
            while (true) {
                if (closed) return false
                val next = queue.poll(20, TimeUnit.SECONDS) ?: ": ping\n\n"
                if (closed) return false
                if (next.isEmpty()) continue
                buf = next.toByteArray()
                pos = 0
                return true
            }
        }

        override fun read(): Int {
            if (pos >= buf.size && !fill()) return -1
            return buf[pos++].toInt() and 0xFF
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (pos >= buf.size && !fill()) return -1
            val n = minOf(len, buf.size - pos)
            System.arraycopy(buf, pos, b, off, n)
            pos += n
            return n
        }

        override fun available(): Int = buf.size - pos

        override fun close() {
            if (closed) return
            closed = true
            observer?.stopWatching()
            clients.remove(this)
            queue.offer("") // wake a blocked reader
        }
    }
}
