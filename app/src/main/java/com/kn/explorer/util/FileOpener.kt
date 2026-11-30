package com.kn.explorer.util

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.core.content.FileProvider
import com.kn.explorer.R
import com.kn.explorer.data.UserStore
import java.io.File

object FileOpener {

    fun mimeOf(file: File): String {
        val ext = file.extension.lowercase()
        if (ext == "apk") return "application/vnd.android.package-archive"
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "*/*"
    }

    fun share(context: Context, files: List<File>) {
        val onlyFiles = files.filter { it.isFile }
        if (onlyFiles.isEmpty()) {
            Toast.makeText(context, R.string.share_no_folders, Toast.LENGTH_SHORT).show()
            return
        }
        val uris = ArrayList(onlyFiles.map {
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", it)
        })
        val mimes = onlyFiles.map { mimeOf(it) }.distinct()
        val type = if (mimes.size == 1) mimes[0] else "*/*"
        val intent = if (uris.size == 1) {
            Intent(Intent.ACTION_SEND).setType(type).putExtra(Intent.EXTRA_STREAM, uris[0])
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).setType(type).putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
        }
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(
            Intent.createChooser(intent, context.getString(R.string.action_share)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    /** Built-in viewer for text, photos, PDF and media (can be turned off in Settings); other types go to another app. */
    fun open(context: Context, file: File) {
        // PDFs always go to the "Open with" chooser (the built-in PDF viewer is paused)
        if (file.isFile && com.kn.explorer.data.ViewerPrefs.builtIn(context) &&
            com.kn.explorer.ui.viewer.ViewerKinds.kindOf(file).let { it != null && it != com.kn.explorer.ui.viewer.VKind.PDF }
        ) {
            com.kn.explorer.ui.viewer.ViewerActivity.start(context, file)
            UserStore.addRecent(context, file.absolutePath)
            return
        }
        openExternal(context, file)
    }

    fun openExternal(context: Context, file: File) {
        try {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, mimeOf(file))
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            context.startActivity(
                Intent.createChooser(intent, context.getString(R.string.open_with))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            UserStore.addRecent(context, file.absolutePath)
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(context, R.string.no_app, Toast.LENGTH_SHORT).show()
        } catch (e: IllegalArgumentException) {
            Toast.makeText(context, R.string.no_app, Toast.LENGTH_SHORT).show()
        }
    }
}
