package com.kn.explorer.util

import android.content.Context
import android.os.Environment
import android.os.StatFs
import android.text.format.Formatter

data class StorageInfo(val totalBytes: Long, val freeBytes: Long) {
    val usedBytes: Long get() = totalBytes - freeBytes
    val usedFraction: Float get() = if (totalBytes > 0) usedBytes.toFloat() / totalBytes else 0f

    companion object {
        fun internal(): StorageInfo {
            val stat = StatFs(Environment.getExternalStorageDirectory().path)
            return StorageInfo(stat.totalBytes, stat.availableBytes)
        }
    }
}

fun Context.formatSize(bytes: Long): String = Formatter.formatShortFileSize(this, bytes)
