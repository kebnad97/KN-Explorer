package com.kn.explorer.ui.viewer

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.kn.explorer.ui.theme.KnExplorerTheme
import java.io.File

enum class VKind { TEXT, IMAGE, PDF, VIDEO, AUDIO }

object ViewerKinds {
    private val text = setOf(
        "txt", "md", "log", "csv", "tsv", "json", "xml", "html", "htm", "js", "css", "kt", "java", "py", "sh", "ini", "conf", "cfg",
        "yml", "yaml", "properties", "gradle", "toml", "sql", "bat", "cmd", "php", "c", "h", "cpp", "ts", "tsx", "jsx", "srt", "vtt",
        "env", "gitignore", "rb", "go", "rs", "swift", "lua", "svg", "kts", "pro", "ps1",
    )
    private val image = setOf("jpg", "jpeg", "png", "gif", "webp", "bmp", "heic", "heif")
    private val video = setOf("mp4", "mkv", "avi", "mov", "webm", "3gp", "m4v", "ts_")
    private val audio = setOf("mp3", "wav", "m4a", "aac", "flac", "ogg", "opus", "amr")
    fun kindOf(f: File): VKind? {
        val e = f.extension.lowercase()
        return when {
            e in image -> VKind.IMAGE
            e == "pdf" -> VKind.PDF
            e in video -> VKind.VIDEO
            e in audio -> VKind.AUDIO
            e in text || (e.isEmpty() && f.name.lowercase() in setOf("readme", "license", "makefile", "dockerfile")) -> VKind.TEXT
            else -> null
        }
    }
}

/** Built-in viewers: text/code editor, photos, PDF, video and music. */
class ViewerActivity : ComponentActivity() {
    companion object {
        fun start(context: Context, file: File) {
            val i = Intent(context, ViewerActivity::class.java).putExtra("path", file.absolutePath)
            if (context !is android.app.Activity) i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(i)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val file = File(intent.getStringExtra("path") ?: "").takeIf { it.isFile }
        val kind = file?.let { ViewerKinds.kindOf(it) }
        if (file == null || kind == null) { finish(); return }
        if (kind == VKind.VIDEO || kind == VKind.AUDIO) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (kind == VKind.IMAGE || kind == VKind.VIDEO) {
            WindowCompat.getInsetsController(window, window.decorView).apply {
                systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        }
        setContent {
            val onBlack = kind != VKind.TEXT
            // lightSystemIcons = false: photos, video, music and PDF are on a dark page, so the status bar icons stay white
            KnExplorerTheme(lightSystemIcons = !onBlack) {
                // Base surface: without it text and icons default to black (invisible on the dark page)
                androidx.compose.material3.Surface(
                    modifier = androidx.compose.ui.Modifier.fillMaxSize(),
                    color = if (onBlack) androidx.compose.ui.graphics.Color.Black else com.kn.explorer.ui.theme.KnColors.Background,
                    contentColor = if (onBlack) androidx.compose.ui.graphics.Color.White else com.kn.explorer.ui.theme.KnColors.Text,
                ) {
                    when (kind) {
                        VKind.TEXT -> TextEditor(file) { finish() }
                        VKind.IMAGE -> ImageViewer(file) { finish() }
                        VKind.PDF -> PdfViewer(file) { finish() }
                        VKind.VIDEO -> MediaViewer(file, true) { finish() }
                        VKind.AUDIO -> MediaViewer(file, false) { finish() }
                    }
                }
            }
        }
    }
}
