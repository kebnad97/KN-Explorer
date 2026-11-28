package com.kn.explorer.data.transfer

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.kn.explorer.R
import com.kn.explorer.data.remote.AppContext
import com.kn.explorer.data.smb.SmbEntry
import com.kn.explorer.data.smb.SmbStore
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID
import java.util.concurrent.TimeUnit

enum class SyncDir { UP, DOWN, BOTH }

/** Keeps a phone folder and a folder on a server/cloud in step. Nothing is ever deleted by a sync. */
data class SyncTask(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val localDir: String,
    val serverId: String, val share: String, val remoteDir: String,
    val dir: SyncDir = SyncDir.UP,
    val wifiOnly: Boolean = true,
    val chargingOnly: Boolean = false,
    /** 0 = only when you tap "Sync now" */
    val everyHours: Int = 0,
    val lastRun: Long = 0,
    val lastResult: String = "",
)

object SyncStore {
    private val _tasks = MutableStateFlow<List<SyncTask>>(emptyList())
    val tasks: StateFlow<List<SyncTask>> = _tasks
    @Volatile private var loaded = false
    private fun prefs() = AppContext.app.getSharedPreferences("sync", 0)

    @Synchronized
    fun load() {
        if (loaded) return
        loaded = true
        _tasks.value = runCatching {
            val a = JSONArray(prefs().getString("tasks", "[]"))
            (0 until a.length()).map {
                val o = a.getJSONObject(it)
                SyncTask(
                    o.getString("id"), o.optString("name"), o.optString("local"), o.optString("server"), o.optString("share"), o.optString("remote"),
                    runCatching { SyncDir.valueOf(o.optString("dir")) }.getOrDefault(SyncDir.UP), o.optBoolean("wifi", true), o.optBoolean("chg"),
                    o.optInt("every"), o.optLong("last"), o.optString("res"),
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun save() {
        val a = JSONArray()
        _tasks.value.forEach {
            a.put(JSONObject().put("id", it.id).put("name", it.name).put("local", it.localDir).put("server", it.serverId).put("share", it.share)
                .put("remote", it.remoteDir).put("dir", it.dir.name).put("wifi", it.wifiOnly).put("chg", it.chargingOnly)
                .put("every", it.everyHours).put("last", it.lastRun).put("res", it.lastResult))
        }
        prefs().edit().putString("tasks", a.toString()).apply()
    }

    fun get(id: String) = _tasks.value.firstOrNull { it.id == id }

    fun upsert(t: SyncTask) {
        load()
        _tasks.value = _tasks.value.filter { it.id != t.id } + t
        save()
        SyncScheduler.schedule(t)
    }

    fun remove(id: String) {
        load()
        _tasks.value = _tasks.value.filter { it.id != id }
        save()
        WorkManager.getInstance(AppContext.app).cancelUniqueWork("sync-$id")
    }

    fun setResult(id: String, result: String) {
        _tasks.value = _tasks.value.map { if (it.id == id) it.copy(lastRun = System.currentTimeMillis(), lastResult = result) else it }
        save()
    }
}

object SyncScheduler {
    private fun constraints(t: SyncTask) = Constraints.Builder()
        .setRequiredNetworkType(if (t.wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
        .setRequiresCharging(t.chargingOnly).build()

    fun schedule(t: SyncTask) {
        val wm = WorkManager.getInstance(AppContext.app)
        if (t.everyHours <= 0) { wm.cancelUniqueWork("sync-${t.id}"); return }
        val req = PeriodicWorkRequestBuilder<SyncWorker>(t.everyHours.toLong(), TimeUnit.HOURS)
            .setConstraints(constraints(t)).setInputData(workDataOf("id" to t.id)).build()
        wm.enqueueUniquePeriodicWork("sync-${t.id}", ExistingPeriodicWorkPolicy.UPDATE, req)
    }

    fun runNow(t: SyncTask) {
        val req = OneTimeWorkRequestBuilder<SyncWorker>().setInputData(workDataOf("id" to t.id)).build()
        WorkManager.getInstance(AppContext.app).enqueueUniqueWork("sync-now-${t.id}", ExistingWorkPolicy.REPLACE, req)
    }
}

object SyncEngine {
    /** Text shown on the sync screen while a task runs, by task id. */
    val progress = MutableStateFlow<Map<String, String>>(emptyMap())

    private suspend fun tree(side: Side, root: String): Map<String, SmbEntry> {
        val out = HashMap<String, SmbEntry>()
        suspend fun walk(dir: String) {
            for (e in side.list(dir)) {
                if (e.isDirectory) walk(e.path)
                else out[e.path.removePrefix(root).trim('/', '\\')] = e
            }
        }
        walk(root)
        return out
    }

    private fun slash(p: String) = p.replace('\\', '/')

    suspend fun run(t: SyncTask): String {
        SmbStore.load(AppContext.app)
        fun say(s: String) { progress.value = progress.value + (t.id to s) }
        try {
            val local = Side(null, "")
            val remote = Side(t.serverId, t.share)
            File(t.localDir).mkdirs()
            say("…")
            val lm = tree(local, t.localDir).mapKeys { slash(it.key) }
            val rm = runCatching { tree(remote, t.remoteDir) }.getOrElse { remote.mkdir(t.remoteDir); emptyMap() }.mapKeys { slash(it.key) }
            val up = ArrayList<Pair<String, SmbEntry>>()
            val down = ArrayList<Pair<String, SmbEntry>>()
            val since = t.lastRun
            for ((rel, le) in lm) {
                val re = rm[rel]
                val canUp = t.dir != SyncDir.DOWN
                if (!canUp) continue
                when {
                    re == null -> up.add(rel to le)
                    le.size != re.size && (t.dir == SyncDir.UP || le.mtime >= re.mtime) -> up.add(rel to le)
                    since > 0 && le.mtime > since && le.mtime > re.mtime + 2000 && (t.dir == SyncDir.UP || le.mtime > re.mtime) -> up.add(rel to le)
                }
            }
            for ((rel, re) in rm) {
                val le = lm[rel]
                if (t.dir == SyncDir.UP) continue
                when {
                    le == null -> down.add(rel to re)
                    re.size != le.size && re.mtime > le.mtime -> down.add(rel to re)
                    since > 0 && re.mtime > since && re.mtime > le.mtime + 2000 && t.dir == SyncDir.DOWN -> down.add(rel to re)
                }
            }
            val total = up.sumOf { it.second.size } + down.sumOf { it.second.size }
            var done = 0L
            var okUp = 0
            var okDown = 0
            var failed = 0
            val ctl = object : Ctl { override suspend fun checkpoint() { currentCoroutineContext().ensureActive() } }
            val madeDirs = HashSet<String>()
            suspend fun ensureRemoteDirs(rel: String) {
                var cur = t.remoteDir
                for (seg in rel.substringBeforeLast('/', "").split('/').filter { it.isNotEmpty() }) {
                    cur = remote.join(cur, seg)
                    if (madeDirs.add(cur)) remote.mkdir(cur)
                }
            }
            suspend fun go(list: List<Pair<String, SmbEntry>>, from: Side, to: Side, toRoot: String, isUp: Boolean) {
                for ((rel, e) in list) {
                    ctl.checkpoint()
                    if (isUp) ensureRemoteDirs(rel)
                    val target = to.join(toRoot, rel).let { if (to.isLocal) File(toRoot, rel).path else it }
                    var good = true
                    copyTree(from, e, to, target, ctl, false, { n -> done += n; say("${(done * 100 / maxOf(total, 1))} %") }, { n -> say(n) }, { if (isUp) okUp++ else okDown++ }, { _, _ -> good = false; failed++ })
                    if (!good) continue
                }
            }
            go(up, local, remote, t.remoteDir, true)
            go(down, remote, local, t.localDir, false)
            val res = buildString {
                if (up.isNotEmpty() || t.dir != SyncDir.DOWN) append("↑ $okUp  ")
                if (down.isNotEmpty() || t.dir != SyncDir.UP) append("↓ $okDown  ")
                if (failed > 0) append("✗ $failed")
                if (up.isEmpty() && down.isEmpty()) append("✓")
            }.trim()
            SyncStore.setResult(t.id, res)
            return res
        } catch (c: kotlinx.coroutines.CancellationException) {
            throw c
        } catch (e: Throwable) {
            com.kn.explorer.util.CrashLog.note("Sync ${t.name}", e)
            val msg = "✗ " + (e.message ?: e.javaClass.simpleName).take(80)
            SyncStore.setResult(t.id, msg)
            return msg
        } finally {
            progress.value = progress.value - t.id
        }
    }
}

class SyncWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val id = inputData.getString("id") ?: return Result.success()
        SyncStore.load()
        val t = SyncStore.get(id) ?: return Result.success()
        runCatching { setForeground(foreground(t.name)) }
        SyncEngine.run(t)
        return Result.success()
    }

    private fun foreground(name: String): ForegroundInfo {
        val nm = applicationContext.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel("transfers") == null) {
            nm.createNotificationChannel(NotificationChannel("transfers", applicationContext.getString(R.string.transfers_title), NotificationManager.IMPORTANCE_LOW))
        }
        val n = NotificationCompat.Builder(applicationContext, "transfers")
            .setSmallIcon(R.drawable.ic_stat_web).setContentTitle(applicationContext.getString(R.string.sync_running)).setContentText(name)
            .setOngoing(true).setColor(0xFF40E0D0.toInt()).build()
        return if (Build.VERSION.SDK_INT >= 29) ForegroundInfo(8082, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC) else ForegroundInfo(8082, n)
    }
}
