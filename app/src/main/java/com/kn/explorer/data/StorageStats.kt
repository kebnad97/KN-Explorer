package com.kn.explorer.data

import android.content.Context
import android.content.pm.PackageManager
import android.os.Environment
import android.provider.MediaStore
import android.provider.MediaStore.Files.FileColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.io.File

/** Everything the Home screen shows about storage. */
data class StorageStats(
    val total: Long,
    val free: Long,
    val apps: Long,
    val media: Long,
    val docs: Long,
    val other: Long,
    val images: Long,
    val videos: Long,
    val audio: Long,
    val archives: Long,
    val downloads: Long,
    val bin: Long,
)

object StorageStatsLoader {

    private val docExt = setOf("pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "odt", "ods", "odp", "rtf", "csv", "md", "epub")
    private val archiveExt = setOf("zip", "rar", "7z", "tar", "gz", "tgz", "bz2", "xz")

    suspend fun load(context: Context): StorageStats = withContext(Dispatchers.IO) {
        coroutineScope {
            val info = com.kn.explorer.util.StorageInfo.internal()
            val sums = async { mediaSums(context) }
            val apps = async { appsSize(context) }
            val downloads = async {
                FileOps.measure(listOf(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS))).bytes
            }
            val bin = async { RecycleBin.list().sumOf { it.size } }

            val s = sums.await()
            val a = apps.await()
            val media = s.images + s.videos + s.audio
            val used = info.usedBytes
            StorageStats(
                total = info.totalBytes,
                free = info.freeBytes,
                apps = a,
                media = media,
                docs = s.docs,
                other = (used - a - media - s.docs).coerceAtLeast(0L),
                images = s.images,
                videos = s.videos,
                audio = s.audio,
                archives = s.archives,
                downloads = downloads.await(),
                bin = bin.await(),
            )
        }
    }

    private class Sums { var images = 0L; var videos = 0L; var audio = 0L; var docs = 0L; var archives = 0L }

    /** One pass over Android's media index. */
    private fun mediaSums(context: Context): Sums {
        val out = Sums()
        val projection = arrayOf(FileColumns.DATA, FileColumns.SIZE, FileColumns.MEDIA_TYPE)
        runCatching {
            context.contentResolver.query(MediaStore.Files.getContentUri("external"), projection, null, null, null)?.use { c ->
                val iData = c.getColumnIndexOrThrow(FileColumns.DATA)
                val iSize = c.getColumnIndexOrThrow(FileColumns.SIZE)
                val iType = c.getColumnIndexOrThrow(FileColumns.MEDIA_TYPE)
                while (c.moveToNext()) {
                    val size = c.getLong(iSize)
                    when (c.getInt(iType)) {
                        FileColumns.MEDIA_TYPE_IMAGE -> out.images += size
                        FileColumns.MEDIA_TYPE_VIDEO -> out.videos += size
                        FileColumns.MEDIA_TYPE_AUDIO -> out.audio += size
                        else -> {
                            val path = c.getString(iData) ?: continue
                            if (path.contains("/.")) continue
                            val ext = path.substringAfterLast('.', "").lowercase()
                            if (ext in docExt) out.docs += size
                            else if (ext in archiveExt) out.archives += size
                        }
                    }
                }
            }
        }
        return out
    }

    /** Size of installed app packages (APK files). */
    fun appsSize(context: Context): Long = runCatching {
        context.packageManager.getInstalledApplications(PackageManager.GET_META_DATA).sumOf { app ->
            val base = File(app.sourceDir ?: return@sumOf 0L).length()
            base + (app.splitSourceDirs?.sumOf { File(it).length() } ?: 0L)
        }
    }.getOrDefault(0L)
}
