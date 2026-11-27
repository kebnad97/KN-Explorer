package com.kn.explorer.data

import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.Environment
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.pm.PackageInfoCompat
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import net.lingala.zip4j.ZipFile
import net.lingala.zip4j.model.ZipParameters
import net.lingala.zip4j.model.enums.CompressionMethod
import java.io.File

data class AppInfo(
    val packageName: String,
    val label: String,
    val versionName: String,
    val versionCode: Long,
    val isSystem: Boolean,
    val apkPath: String,
    val splitPaths: List<String>,
    val size: Long,
    val installed: Long,
    val updated: Long,
    val targetSdk: Int,
    val minSdk: Int,
) {
    val isSplit: Boolean get() = splitPaths.isNotEmpty()
}

object AppRepository {

    /** Where extracted APKs are saved. */
    val outputDir: File get() = File(Environment.getExternalStorageDirectory(), "KN Explorer/APKs")

    suspend fun load(context: Context): List<AppInfo> = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        pm.getInstalledPackages(0).mapNotNull { pi ->
            val ai = pi.applicationInfo ?: return@mapNotNull null
            val base = ai.sourceDir ?: return@mapNotNull null
            val splits = ai.splitSourceDirs?.toList() ?: emptyList()
            AppInfo(
                packageName = pi.packageName,
                label = ai.loadLabel(pm).toString(),
                versionName = pi.versionName ?: "",
                versionCode = PackageInfoCompat.getLongVersionCode(pi),
                isSystem = ai.flags and ApplicationInfo.FLAG_SYSTEM != 0,
                apkPath = base,
                splitPaths = splits,
                size = File(base).length() + splits.sumOf { File(it).length() },
                installed = pi.firstInstallTime,
                updated = pi.lastUpdateTime,
                targetSdk = ai.targetSdkVersion,
                minSdk = ai.minSdkVersion,
            )
        }
    }

    // ---------- Icons (cached; loading them is slow) ----------
    private val icons = LruCache<String, ImageBitmap>(300)

    suspend fun icon(context: Context, packageName: String): ImageBitmap? {
        icons.get(packageName)?.let { return it }
        return withContext(Dispatchers.IO) {
            runCatching {
                context.packageManager.getApplicationIcon(packageName).toBitmap(128, 128).asImageBitmap()
            }.getOrNull()?.also { icons.put(packageName, it) }
        }
    }

    // ---------- Extract ----------
    private fun safeName(s: String) = s.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim().ifEmpty { "app" }

    /**
     * Copies the app's APK to [outDir]. Split apps become one ".apks" bundle
     * (base + all splits) so they can be reinstalled with an APKS installer.
     */
    suspend fun extract(app: AppInfo, outDir: File, progress: Progress): File = withContext(Dispatchers.IO) {
        outDir.mkdirs()
        val version = app.versionName.ifEmpty { app.versionCode.toString() }
        val base = "${safeName(app.label)}_$version"
        if (!app.isSplit) {
            val target = FileOps.uniqueTarget(outDir, "$base.apk", false)
            File(app.apkPath).inputStream().use { input ->
                target.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        progress.add(n.toLong())
                    }
                }
            }
            target
        } else {
            val target = FileOps.uniqueTarget(outDir, "$base.apks", false)
            try {
                ZipFile(target).use { zip ->
                    (listOf(app.apkPath) + app.splitPaths).forEach { path ->
                        currentCoroutineContext().ensureActive()
                        val f = File(path)
                        val params = ZipParameters().apply {
                            compressionMethod = CompressionMethod.STORE // APKs are already compressed
                            fileNameInZip = f.name
                        }
                        zip.addFile(f, params)
                        progress.add(f.length())
                    }
                }
            } catch (e: Exception) {
                target.delete()
                throw e
            }
            target
        }
    }

    /** Extracts several apps, reporting progress across all of them. */
    suspend fun extractAll(apps: List<AppInfo>, outDir: File, onFraction: (Float) -> Unit): Pair<List<File>, Int> {
        val progress = Progress(apps.sumOf { it.size }, onFraction)
        val done = ArrayList<File>()
        var failed = 0
        for (app in apps) {
            try {
                done.add(extract(app, outDir, progress))
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                failed++
            }
        }
        return done to failed
    }

    fun launchIntent(context: Context, packageName: String) =
        context.packageManager.getLaunchIntentForPackage(packageName)

}
