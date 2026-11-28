package com.kn.explorer.util

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Keeps the last crash (or handled network error) in a small text file so it can be read in the app. */
object CrashLog {
    private var file: File? = null

    fun install(context: Context) {
        file = File(context.filesDir, "last_crash.txt")
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            runCatching { write("CRASH in thread ${t.name}", e) }
            previous?.uncaughtException(t, e)
        }
    }

    fun note(what: String, e: Throwable) = runCatching { write("ERROR: $what", e) }

    private fun write(title: String, e: Throwable) {
        val f = file ?: return
        val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
        f.writeText("$stamp  $title\n${android.util.Log.getStackTraceString(e).take(6000)}")
    }

    fun read(context: Context): String? =
        File(context.filesDir, "last_crash.txt").takeIf { it.isFile }?.readText()?.takeIf { it.isNotBlank() }

    fun clear(context: Context) {
        File(context.filesDir, "last_crash.txt").delete()
    }
}
