package com.kn.explorer.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

object FileRepository {

    suspend fun list(dir: File, showHidden: Boolean): List<FileItem> = withContext(Dispatchers.IO) {
        val files = dir.listFiles() ?: return@withContext emptyList()
        files.asSequence()
            .filter { showHidden || !it.isHidden }
            .map { f ->
                val isDir = f.isDirectory
                FileItem(
                    path = f.absolutePath,
                    name = f.name,
                    isDirectory = isDir,
                    size = if (isDir) 0L else f.length(),
                    lastModified = f.lastModified(),
                    childCount = if (isDir) {
                        f.list()?.let { names ->
                            if (showHidden) names.size else names.count { !it.startsWith(".") }
                        } ?: 0
                    } else 0,
                    isHidden = f.isHidden,
                )
            }
            .toList()
    }
}
