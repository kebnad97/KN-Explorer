package com.kn.explorer.util

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Android
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.automirrored.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Slideshow
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.kn.explorer.data.FileItem
import com.kn.explorer.ui.theme.KnColors

enum class FileKind(val icon: ImageVector, val color: Color) {
    FOLDER(Icons.Outlined.Folder, KnColors.Turquoise),
    IMAGE(Icons.Outlined.Image, KnColors.Blue),
    VIDEO(Icons.Outlined.Movie, KnColors.Purple),
    AUDIO(Icons.Outlined.MusicNote, KnColors.Indigo),
    PDF(Icons.Outlined.PictureAsPdf, KnColors.Red),
    DOC(Icons.Outlined.Description, KnColors.Green),
    SHEET(Icons.Outlined.TableChart, KnColors.Green),
    SLIDES(Icons.Outlined.Slideshow, Color(0xFFF0997B)),
    ARCHIVE(Icons.Outlined.FolderZip, KnColors.Amber),
    APK(Icons.Outlined.Android, KnColors.Lime),
    CODE(Icons.Outlined.Code, KnColors.Muted),
    OTHER(Icons.AutoMirrored.Outlined.InsertDriveFile, KnColors.Muted);

    val hasThumbnail: Boolean get() = this == IMAGE || this == VIDEO
}

object FileTypes {
    private val map: Map<String, FileKind> = buildMap {
        listOf("jpg", "jpeg", "png", "gif", "webp", "bmp", "heic", "heif").forEach { put(it, FileKind.IMAGE) }
        listOf("mp4", "mkv", "avi", "mov", "webm", "3gp", "m4v", "ts").forEach { put(it, FileKind.VIDEO) }
        listOf("mp3", "wav", "m4a", "aac", "flac", "ogg", "opus", "amr").forEach { put(it, FileKind.AUDIO) }
        put("pdf", FileKind.PDF)
        listOf("doc", "docx", "odt", "rtf", "txt", "md", "log").forEach { put(it, FileKind.DOC) }
        listOf("xls", "xlsx", "ods", "csv").forEach { put(it, FileKind.SHEET) }
        listOf("ppt", "pptx", "odp").forEach { put(it, FileKind.SLIDES) }
        listOf("zip", "rar", "7z", "tar", "gz", "tgz", "bz2", "xz").forEach { put(it, FileKind.ARCHIVE) }
        listOf("apk", "apks", "xapk").forEach { put(it, FileKind.APK) }
        listOf("html", "htm", "js", "css", "json", "xml", "kt", "java", "py", "sh").forEach { put(it, FileKind.CODE) }
    }

    fun kindOf(item: FileItem): FileKind =
        if (item.isDirectory) FileKind.FOLDER else map[item.extension] ?: FileKind.OTHER
}
