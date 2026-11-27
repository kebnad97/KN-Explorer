package com.kn.explorer.data

import java.io.File

data class FileItem(
    val path: String,
    val name: String,
    val isDirectory: Boolean,
    val size: Long,
    val lastModified: Long,
    val childCount: Int,
    val isHidden: Boolean,
) {
    val file: File get() = File(path)
    val extension: String
        get() = if (isDirectory) "" else name.substringAfterLast('.', "").lowercase()
}
