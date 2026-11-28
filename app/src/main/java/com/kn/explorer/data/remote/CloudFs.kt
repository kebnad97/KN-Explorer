package com.kn.explorer.data.remote

import android.net.Uri
import com.kn.explorer.data.smb.SmbEntry
import com.kn.explorer.data.smb.SmbServer
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.io.OutputStream
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap

private val JSON = "application/json; charset=utf-8".toMediaTypeOrNull()
private fun jsonBody(o: JSONObject): RequestBody = o.toString().toRequestBody(JSON)
private fun isoMillis(s: String?): Long = runCatching { Instant.parse(s).toEpochMilli() }.getOrDefault(0L)
private fun child(dir: String, name: String) = if (dir.isEmpty()) name else "$dir/$name"
private fun parentOf(path: String) = path.substringBeforeLast('/', "")

// ------------------------------------------------------------------ Dropbox
class DropboxFs(private val s: SmbServer) : RemoteFs {
    private fun auth() = "Bearer " + CloudAuth.token(s)
    private fun p(path: String) = if (path.isEmpty()) "" else "/$path"
    private fun api(ep: String, body: JSONObject): JSONObject = Http.json(
        Request.Builder().url("https://api.dropboxapi.com/2/$ep").header("Authorization", auth()).post(jsonBody(body)).build()
    )

    /** Dropbox wants non-ASCII characters in this header written as \uXXXX. */
    private fun argHeader(o: JSONObject): String = buildString {
        o.toString().forEach { c -> if (c.code > 126) append("\\u%04x".format(c.code)) else append(c) }
    }

    override fun list(path: String): List<SmbEntry> {
        val out = ArrayList<SmbEntry>()
        var j = api("files/list_folder", JSONObject().put("path", p(path)).put("limit", 2000))
        while (true) {
            val a = j.getJSONArray("entries")
            for (i in 0 until a.length()) {
                val e = a.getJSONObject(i)
                val dir = e.getString(".tag") == "folder"
                out.add(SmbEntry(e.getString("name"), child(path, e.getString("name")), dir, if (dir) 0L else e.optLong("size"), isoMillis(e.optString("server_modified"))))
            }
            if (!j.optBoolean("has_more")) break
            j = api("files/list_folder/continue", JSONObject().put("cursor", j.getString("cursor")))
        }
        return out
    }

    override fun mkdir(path: String) { api("files/create_folder_v2", JSONObject().put("path", p(path))) }
    override fun delete(entry: SmbEntry) { api("files/delete_v2", JSONObject().put("path", p(entry.path))) }
    override fun rename(entry: SmbEntry, newName: String) {
        api("files/move_v2", JSONObject().put("from_path", p(entry.path)).put("to_path", p(child(parentOf(entry.path), newName))))
    }

    override fun openRead(path: String): RemoteFile = HttpRangeFile { off ->
        val b = Request.Builder().url("https://content.dropboxapi.com/2/files/download").header("Authorization", auth())
            .header("Dropbox-API-Arg", argHeader(JSONObject().put("path", p(path))))
            .post(ByteArray(0).toRequestBody(null))
        if (off > 0) b.header("Range", "bytes=$off-")
        Http.exec(b.build())
    }

    override fun openWrite(path: String, size: Long): OutputStream {
        if (size > 150L * 1024 * 1024) throw IOException("Dropbox: files over 150 MB can't be uploaded yet")
        return HttpUpload(size) { body ->
            Http.exec(
                Request.Builder().url("https://content.dropboxapi.com/2/files/upload").header("Authorization", auth())
                    .header("Dropbox-API-Arg", argHeader(JSONObject().put("path", p(path)).put("mode", "overwrite").put("mute", true)))
                    .post(body).build()
            ).close()
        }
    }
}

// ------------------------------------------------------------------ OneDrive (Microsoft Graph)
class OneDriveFs(private val s: SmbServer) : RemoteFs {
    private val root = "https://graph.microsoft.com/v1.0/me/drive"
    private fun auth() = "Bearer " + CloudAuth.token(s)
    private fun item(path: String): String =
        if (path.isEmpty()) "$root/root" else "$root/root:/" + path.split('/').joinToString("/") { Uri.encode(it) } + ":"
    private fun get(url: String) = Http.json(Request.Builder().url(url).header("Authorization", auth()).build())

    override fun list(path: String): List<SmbEntry> {
        val out = ArrayList<SmbEntry>()
        var url: String? = item(path) + "/children?\$top=1000"
        while (url != null) {
            val j = get(url)
            val a: JSONArray = j.optJSONArray("value") ?: JSONArray()
            for (i in 0 until a.length()) {
                val e = a.getJSONObject(i)
                val dir = e.has("folder")
                out.add(SmbEntry(e.getString("name"), child(path, e.getString("name")), dir, if (dir) 0L else e.optLong("size"), isoMillis(e.optString("lastModifiedDateTime"))))
            }
            url = j.optString("@odata.nextLink").ifEmpty { null }
        }
        return out
    }

    override fun mkdir(path: String) {
        val body = JSONObject().put("name", path.substringAfterLast('/')).put("folder", JSONObject()).put("@microsoft.graph.conflictBehavior", "fail")
        Http.exec(Request.Builder().url(item(parentOf(path)) + "/children").header("Authorization", auth()).post(jsonBody(body)).build()).close()
    }

    override fun delete(entry: SmbEntry) { Http.exec(Request.Builder().url(item(entry.path)).header("Authorization", auth()).delete().build()).close() }

    override fun rename(entry: SmbEntry, newName: String) {
        Http.exec(Request.Builder().url(item(entry.path)).header("Authorization", auth()).patch(jsonBody(JSONObject().put("name", newName))).build()).close()
    }

    override fun openRead(path: String): RemoteFile = HttpRangeFile { off ->
        val dl = get(item(path)).optString("@microsoft.graph.downloadUrl")
        if (dl.isEmpty()) throw IOException("Not a file")
        val b = Request.Builder().url(dl)
        if (off > 0) b.header("Range", "bytes=$off-")
        Http.exec(b.build())
    }

    override fun openWrite(path: String, size: Long): OutputStream {
        if (size > 250L * 1024 * 1024) throw IOException("OneDrive: files over 250 MB can't be uploaded yet")
        return HttpUpload(size) { body ->
            Http.exec(Request.Builder().url(item(path) + "/content").header("Authorization", auth()).put(body).build()).close()
        }
    }
}

// ------------------------------------------------------------------ Google Drive (ids behind a path cache)
class GDriveFs(private val s: SmbServer) : RemoteFs {
    private val api = "https://www.googleapis.com/drive/v3"
    private val folderType = "application/vnd.google-apps.folder"
    private val ids = ConcurrentHashMap<String, String>().apply { put("", "root") }
    private fun auth() = "Bearer " + CloudAuth.token(s)
    private fun get(url: String) = Http.json(Request.Builder().url(url).header("Authorization", auth()).build())
    private fun q(v: String) = v.replace("\\", "\\\\").replace("'", "\\'")

    private fun idOf(path: String): String {
        ids[path]?.let { return it }
        val parent = idOf(parentOf(path))
        val name = path.substringAfterLast('/')
        val url = Uri.parse("$api/files").buildUpon()
            .appendQueryParameter("q", "'$parent' in parents and name='${q(name)}' and trashed=false")
            .appendQueryParameter("fields", "files(id)").appendQueryParameter("pageSize", "1").build().toString()
        val a = get(url).optJSONArray("files")
        if (a == null || a.length() == 0) throw IOException("Not found: $path")
        return a.getJSONObject(0).getString("id").also { ids[path] = it }
    }

    override fun list(path: String): List<SmbEntry> {
        val id = idOf(path)
        val out = ArrayList<SmbEntry>()
        var token: String? = null
        do {
            val b = Uri.parse("$api/files").buildUpon()
                .appendQueryParameter("q", "'$id' in parents and trashed=false")
                .appendQueryParameter("fields", "nextPageToken,files(id,name,mimeType,size,modifiedTime)")
                .appendQueryParameter("pageSize", "1000")
            token?.let { b.appendQueryParameter("pageToken", it) }
            val j = get(b.build().toString())
            val a = j.optJSONArray("files") ?: JSONArray()
            for (i in 0 until a.length()) {
                val e = a.getJSONObject(i)
                val mime = e.optString("mimeType")
                val dir = mime == folderType
                if (!dir && mime.startsWith("application/vnd.google-apps.")) continue // Docs/Sheets have no file bytes
                val name = e.getString("name")
                ids[child(path, name)] = e.getString("id")
                out.add(SmbEntry(name, child(path, name), dir, if (dir) 0L else e.optString("size").toLongOrNull() ?: 0L, isoMillis(e.optString("modifiedTime"))))
            }
            token = j.optString("nextPageToken").ifEmpty { null }
        } while (token != null)
        return out
    }

    override fun mkdir(path: String) {
        val body = JSONObject().put("name", path.substringAfterLast('/')).put("mimeType", folderType).put("parents", JSONArray().put(idOf(parentOf(path))))
        val j = Http.json(Request.Builder().url("$api/files?fields=id").header("Authorization", auth()).post(jsonBody(body)).build())
        ids[path] = j.getString("id")
    }

    override fun delete(entry: SmbEntry) {
        Http.exec(Request.Builder().url("$api/files/${idOf(entry.path)}").header("Authorization", auth()).delete().build()).close()
        ids.keys.filter { it == entry.path || it.startsWith(entry.path + "/") }.forEach { ids.remove(it) }
    }

    override fun rename(entry: SmbEntry, newName: String) {
        Http.exec(Request.Builder().url("$api/files/${idOf(entry.path)}").header("Authorization", auth()).patch(jsonBody(JSONObject().put("name", newName))).build()).close()
        ids.keys.filter { it == entry.path || it.startsWith(entry.path + "/") }.forEach { ids.remove(it) }
    }

    override fun openRead(path: String): RemoteFile {
        val id = idOf(path)
        return HttpRangeFile { off ->
            val b = Request.Builder().url("$api/files/$id?alt=media").header("Authorization", auth())
            if (off > 0) b.header("Range", "bytes=$off-")
            Http.exec(b.build())
        }
    }

    override fun openWrite(path: String, size: Long): OutputStream {
        val existing = runCatching { idOf(path) }.getOrNull()
        val meta = JSONObject().put("name", path.substringAfterLast('/'))
        if (existing == null) meta.put("parents", JSONArray().put(idOf(parentOf(path))))
        val init = if (existing == null) Request.Builder().url("https://www.googleapis.com/upload/drive/v3/files?uploadType=resumable&fields=id").post(jsonBody(meta))
        else Request.Builder().url("https://www.googleapis.com/upload/drive/v3/files/$existing?uploadType=resumable&fields=id").patch(jsonBody(meta))
        val session = Http.exec(
            init.header("Authorization", auth()).header("X-Upload-Content-Length", size.toString()).build()
        ).use { it.header("Location") ?: throw IOException("Google Drive gave no upload address") }
        return HttpUpload(size) { body ->
            Http.exec(Request.Builder().url(session).put(body).build()).use { r ->
                runCatching { JSONObject(r.body?.string().orEmpty()).optString("id") }.getOrNull()?.takeIf { it.isNotEmpty() }?.let { ids[path] = it }
            }
        }
    }
}
