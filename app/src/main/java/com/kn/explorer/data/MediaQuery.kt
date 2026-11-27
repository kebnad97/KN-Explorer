package com.kn.explorer.data

import android.content.Context
import android.provider.MediaStore
import android.provider.MediaStore.Files.FileColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

enum class Category { IMAGES, VIDEOS, AUDIO, DOCS, ARCHIVES, APKS }

/** Fast lookups through Android's media index instead of walking every folder. */
object MediaQuery {

    private val uri = MediaStore.Files.getContentUri("external")
    private val projection = arrayOf(FileColumns.DATA, FileColumns.SIZE, FileColumns.DATE_MODIFIED, FileColumns.MIME_TYPE)

    private val docExt = listOf("pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "odt", "ods", "odp", "rtf", "csv", "md", "epub")
    private val archiveExt = listOf("zip", "rar", "7z", "tar", "gz", "tgz", "bz2", "xz")

    private fun byExtension(exts: List<String>): Pair<String, Array<String>> =
        exts.joinToString(" OR ") { "${FileColumns.DATA} LIKE ?" } to exts.map { "%.$it" }.toTypedArray()

    suspend fun category(context: Context, cat: Category): List<FileItem> = withContext(Dispatchers.IO) {
        val (sel, args) = when (cat) {
            Category.IMAGES -> "${FileColumns.MEDIA_TYPE}=?" to arrayOf(FileColumns.MEDIA_TYPE_IMAGE.toString())
            Category.VIDEOS -> "${FileColumns.MEDIA_TYPE}=?" to arrayOf(FileColumns.MEDIA_TYPE_VIDEO.toString())
            Category.AUDIO -> "${FileColumns.MEDIA_TYPE}=?" to arrayOf(FileColumns.MEDIA_TYPE_AUDIO.toString())
            Category.DOCS -> byExtension(docExt)
            Category.ARCHIVES -> byExtension(archiveExt)
            Category.APKS -> byExtension(listOf("apk", "apks", "xapk"))
        }
        query(context, sel, args, limit = 5000) { true }
    }

    /** Matches names containing [text]. [under] limits the search to one folder and its sub-folders. */
    suspend fun search(context: Context, text: String, under: String?): List<FileItem> = withContext(Dispatchers.IO) {
        val q = text.trim()
        if (q.isEmpty()) return@withContext emptyList()
        val escaped = q.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")
        val sel = StringBuilder("${FileColumns.DATA} LIKE ? ESCAPE '\\'")
        val args = mutableListOf("%$escaped%")
        if (under != null) {
            sel.append(" AND ${FileColumns.DATA} LIKE ?")
            args.add("${under.trimEnd('/')}/%")
        }
        query(context, sel.toString(), args.toTypedArray(), limit = 300) { name -> name.contains(q, ignoreCase = true) }
    }

    private fun query(
        context: Context,
        selection: String,
        args: Array<String>,
        limit: Int,
        nameFilter: (String) -> Boolean,
    ): List<FileItem> {
        val out = ArrayList<FileItem>()
        context.contentResolver.query(uri, projection, selection, args, "${FileColumns.DATE_MODIFIED} DESC")?.use { c ->
            val iData = c.getColumnIndexOrThrow(FileColumns.DATA)
            val iSize = c.getColumnIndexOrThrow(FileColumns.SIZE)
            val iDate = c.getColumnIndexOrThrow(FileColumns.DATE_MODIFIED)
            while (c.moveToNext() && out.size < limit) {
                val path = c.getString(iData) ?: continue
                if (path.contains("/.")) continue // hidden folders, our Bin
                val name = path.substringAfterLast('/')
                if (!nameFilter(name)) continue
                val f = File(path)
                if (!f.exists()) continue
                val isDir = f.isDirectory
                out.add(
                    FileItem(
                        path = path,
                        name = name,
                        isDirectory = isDir,
                        size = if (isDir) 0L else c.getLong(iSize),
                        lastModified = c.getLong(iDate) * 1000L,
                        childCount = if (isDir) f.list()?.size ?: 0 else 0,
                        isHidden = false,
                    )
                )
            }
        }
        return out
    }
}
