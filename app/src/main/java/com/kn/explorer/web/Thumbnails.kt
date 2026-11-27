package com.kn.explorer.web

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.media.ThumbnailUtils
import android.os.Build
import android.util.LruCache
import android.util.Size
import androidx.core.graphics.drawable.toBitmap
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.Semaphore

/**
 * Small JPEG/PNG previews for the browser: photos, videos, album art and APK icons.
 * Cached in memory, and at most 3 are made at once so the phone stays responsive.
 */
class Thumbnails(private val context: Context) {

    private val cache = object : LruCache<String, ByteArray>(12 * 1024 * 1024) {
        override fun sizeOf(key: String, value: ByteArray) = value.size
    }
    private val busy = Semaphore(3)

    /** Thumbnails also live on disk, so they survive restarts (trimmed to ~150 MB). */
    private val diskDir = File(context.cacheDir, "thumbs").apply { mkdirs() }
    private fun diskFile(key: String): File {
        val h = java.security.MessageDigest.getInstance("SHA-1").digest(key.toByteArray()).joinToString("") { "%02x".format(it) }
        return File(diskDir, h)
    }

    @Volatile private var lastTrim = 0L
    private fun trimDisk() {
        val now = System.currentTimeMillis()
        if (now - lastTrim < 10 * 60_000) return
        lastTrim = now
        val files = diskDir.listFiles()?.sortedBy { it.lastModified() } ?: return
        var total = files.sumOf { it.length() }
        for (f in files) {
            if (total < 150L * 1024 * 1024) break
            total -= f.length()
            f.delete()
        }
    }

    private val imageExt = setOf("jpg", "jpeg", "png", "gif", "webp", "bmp", "heic", "heif")
    private val videoExt = setOf("mp4", "mkv", "webm", "mov", "avi", "3gp", "m4v")
    private val audioExt = setOf("mp3", "m4a", "flac", "ogg", "aac", "wav", "opus")

    fun canThumb(f: File): Boolean {
        val e = f.extension.lowercase()
        return e in imageExt || e in videoExt || e in audioExt || e == "apk"
    }

    /** Returns (bytes, mime) or null when there's no preview. */
    fun get(f: File, size: Int): Pair<ByteArray, String>? {
        val ext = f.extension.lowercase()
        val png = ext == "apk"
        val key = "${f.path}|${f.lastModified()}|$size"
        val mime = if (png) "image/png" else "image/jpeg"
        cache.get(key)?.let { return it to mime }
        val disk = diskFile(key)
        if (disk.isFile) {
            runCatching { disk.readBytes() }.getOrNull()?.let { bytes ->
                cache.put(key, bytes)
                disk.setLastModified(System.currentTimeMillis())
                return bytes to mime
            }
        }
        busy.acquire()
        try {
            val bmp = runCatching {
                when (ext) {
                    in imageExt -> image(f, size)
                    in videoExt -> video(f, size)
                    in audioExt -> albumArt(f, size)
                    "apk" -> apkIcon(f, size)
                    else -> null
                }
            }.getOrNull() ?: return null
            val out = ByteArrayOutputStream()
            bmp.compress(if (png) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG, 80, out)
            val bytes = out.toByteArray()
            cache.put(key, bytes)
            runCatching { disk.writeBytes(bytes) }
            trimDisk()
            return bytes to if (png) "image/png" else "image/jpeg"
        } finally {
            busy.release()
        }
    }

    private fun image(f: File, size: Int): Bitmap? {
        if (Build.VERSION.SDK_INT >= 29) {
            return ThumbnailUtils.createImageThumbnail(f, Size(size, size), null) // handles EXIF rotation
        }
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, o)
        var sample = 1
        while (o.outWidth / (sample * 2) >= size && o.outHeight / (sample * 2) >= size) sample *= 2
        return BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = sample })?.let { fit(it, size) }
    }

    private fun video(f: File, size: Int): Bitmap? {
        if (Build.VERSION.SDK_INT >= 29) return ThumbnailUtils.createVideoThumbnail(f, Size(size, size), null)
        val r = MediaMetadataRetriever()
        return try {
            r.setDataSource(f.path)
            r.getFrameAtTime(1_000_000)?.let { fit(it, size) }
        } finally {
            runCatching { r.release() }
        }
    }

    private fun albumArt(f: File, size: Int): Bitmap? {
        val r = MediaMetadataRetriever()
        return try {
            r.setDataSource(f.path)
            r.embeddedPicture?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }?.let { fit(it, size) }
        } finally {
            runCatching { r.release() }
        }
    }

    private fun apkIcon(f: File, size: Int): Bitmap? {
        val pm = context.packageManager
        val info = pm.getPackageArchiveInfo(f.path, 0)?.applicationInfo ?: return null
        info.sourceDir = f.path
        info.publicSourceDir = f.path
        return info.loadIcon(pm).toBitmap(size, size)
    }

    private fun fit(b: Bitmap, size: Int): Bitmap {
        val scale = size.toFloat() / maxOf(b.width, b.height)
        if (scale >= 1f) return b
        return Bitmap.createScaledBitmap(b, (b.width * scale).toInt().coerceAtLeast(1), (b.height * scale).toInt().coerceAtLeast(1), true)
    }
}
