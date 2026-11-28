package com.kn.explorer.data.transfer

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.kn.explorer.data.remote.AppContext
import com.kn.explorer.data.smb.SmbEntry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

enum class JobState { QUEUED, RUNNING, PAUSED, DONE, FAILED, CANCELLED }

/** A copy/move between any two places: phone storage or a saved server. */
data class TransferJob(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val srcServer: String?, val srcShare: String, val items: List<SmbEntry>,
    val dstServer: String?, val dstShare: String, val dstDir: String,
    val move: Boolean = false,
    val overwrite: Boolean = false,
    val skipSame: Boolean = false,
    val state: JobState = JobState.QUEUED,
    val doneBytes: Long = 0, val totalBytes: Long = 0,
    val current: String = "",
    val okFiles: Int = 0, val failedFiles: Int = 0,
    val error: String? = null,
) {
    val fraction: Float get() = if (totalBytes <= 0) (if (state == JobState.DONE) 1f else 0f) else (doneBytes.toFloat() / totalBytes).coerceIn(0f, 1f)
    val finished: Boolean get() = state == JobState.DONE || state == JobState.FAILED || state == JobState.CANCELLED
}

/** What "Copy" / "Cut" put aside in the network browser, waiting for "Paste here". */
object RemoteClip {
    data class Clip(val serverId: String?, val share: String, val items: List<SmbEntry>, val move: Boolean)
    val clip = MutableStateFlow<Clip?>(null)
}

/** One-at-a-time background queue with pause / resume / cancel / retry. Survives the screen closing (runs in a foreground service). */
object TransferQueue {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _jobs = MutableStateFlow<List<TransferJob>>(emptyList())
    val jobs: StateFlow<List<TransferJob>> = _jobs
    private val paused = ConcurrentHashMap.newKeySet<String>()
    private val running = ConcurrentHashMap<String, kotlinx.coroutines.Job>()
    private val busy = AtomicBoolean(false)
    @Volatile private var restored = false

    private fun prefs() = AppContext.app.getSharedPreferences("transfers", 0)

    @Synchronized
    fun restore() {
        if (restored) return
        restored = true
        val list = runCatching {
            val a = JSONArray(prefs().getString("jobs", "[]"))
            (0 until a.length()).map { fromJson(a.getJSONObject(it)) }
        }.getOrDefault(emptyList())
        // Whatever was running when the app died starts again from the beginning
        _jobs.value = list.map { if (it.state == JobState.RUNNING) it.copy(state = JobState.QUEUED, doneBytes = 0) else it }
        if (_jobs.value.any { it.state == JobState.QUEUED }) kick()
    }

    private fun save() {
        val a = JSONArray()
        _jobs.value.takeLast(60).forEach { a.put(toJson(it)) }
        prefs().edit().putString("jobs", a.toString()).apply()
    }

    private fun entryJson(e: SmbEntry) = JSONObject().put("n", e.name).put("p", e.path).put("d", e.isDirectory).put("s", e.size).put("m", e.mtime)
    private fun toJson(j: TransferJob) = JSONObject()
        .put("id", j.id).put("title", j.title).put("ss", j.srcServer ?: "").put("sh", j.srcShare)
        .put("items", JSONArray().also { a -> j.items.forEach { a.put(entryJson(it)) } })
        .put("ds", j.dstServer ?: "").put("dh", j.dstShare).put("dd", j.dstDir)
        .put("mv", j.move).put("ow", j.overwrite).put("sk", j.skipSame).put("st", j.state.name)
        .put("ok", j.okFiles).put("fl", j.failedFiles).put("er", j.error ?: "").put("tb", j.totalBytes).put("db", j.doneBytes)
    private fun fromJson(o: JSONObject): TransferJob {
        val a = o.getJSONArray("items")
        return TransferJob(
            id = o.getString("id"), title = o.optString("title"),
            srcServer = o.optString("ss").ifEmpty { null }, srcShare = o.optString("sh"),
            items = (0 until a.length()).map { val e = a.getJSONObject(it); SmbEntry(e.getString("n"), e.getString("p"), e.getBoolean("d"), e.getLong("s"), e.getLong("m")) },
            dstServer = o.optString("ds").ifEmpty { null }, dstShare = o.optString("dh"), dstDir = o.optString("dd"),
            move = o.optBoolean("mv"), overwrite = o.optBoolean("ow"), skipSame = o.optBoolean("sk"),
            state = runCatching { JobState.valueOf(o.getString("st")) }.getOrDefault(JobState.FAILED),
            okFiles = o.optInt("ok"), failedFiles = o.optInt("fl"), error = o.optString("er").ifEmpty { null },
            totalBytes = o.optLong("tb"), doneBytes = o.optLong("db"),
        )
    }

    private fun update(id: String, force: Boolean = true, f: (TransferJob) -> TransferJob) {
        _jobs.value = _jobs.value.map { if (it.id == id) f(it) else it }
        if (force) save()
    }

    fun enqueue(job: TransferJob) {
        restore()
        _jobs.value = _jobs.value + job
        save()
        kick()
    }

    fun pause(id: String) {
        val j = _jobs.value.firstOrNull { it.id == id } ?: return
        when (j.state) {
            JobState.RUNNING -> { paused.add(id); update(id) { it.copy(state = JobState.PAUSED) } }
            JobState.QUEUED -> update(id) { it.copy(state = JobState.PAUSED) }
            else -> Unit
        }
    }

    fun resume(id: String) {
        val j = _jobs.value.firstOrNull { it.id == id } ?: return
        if (j.state != JobState.PAUSED) return
        if (running.containsKey(id)) { paused.remove(id); update(id) { it.copy(state = JobState.RUNNING) } }
        else { update(id) { it.copy(state = JobState.QUEUED) }; kick() }
    }

    fun cancel(id: String) {
        val r = running[id]
        if (r != null) { paused.remove(id); r.cancel() }
        else update(id) { if (it.finished) it else it.copy(state = JobState.CANCELLED) }
    }

    fun retry(id: String) {
        update(id) { it.copy(state = JobState.QUEUED, doneBytes = 0, okFiles = 0, failedFiles = 0, error = null, current = "") }
        kick()
    }

    fun remove(id: String) { _jobs.value = _jobs.value.filter { it.id != id }; save() }
    fun clearFinished() { _jobs.value = _jobs.value.filter { !it.finished }; save() }

    private fun nextQueued() = _jobs.value.firstOrNull { it.state == JobState.QUEUED }

    private fun kick() {
        if (!busy.compareAndSet(false, true)) return
        val ctx = AppContext.app
        runCatching { ContextCompat.startForegroundService(ctx, Intent(ctx, TransferService::class.java)) }
        scope.launch {
            try {
                while (true) {
                    val next = nextQueued()
                    if (next == null) {
                        busy.set(false)
                        if (nextQueued() != null && busy.compareAndSet(false, true)) continue
                        break
                    }
                    runCatching { runJob(next) }
                }
            } finally {
                busy.set(false)
                runCatching { ctx.stopService(Intent(ctx, TransferService::class.java)) }
            }
        }
    }

    private suspend fun runJob(job: TransferJob) {
        val id = job.id
        running[id] = currentCoroutineContext()[kotlinx.coroutines.Job]!!
        update(id) { it.copy(state = JobState.RUNNING, doneBytes = 0, okFiles = 0, failedFiles = 0, error = null) }
        val ctl = object : Ctl {
            override suspend fun checkpoint() {
                currentCoroutineContext().ensureActive()
                while (paused.contains(id)) { delay(300); currentCoroutineContext().ensureActive() }
            }
        }
        try {
            val src = Side(job.srcServer, job.srcShare)
            val dst = Side(job.dstServer, job.dstShare)
            val total = job.items.sumOf { src.sizeOf(it) }
            update(id) { it.copy(totalBytes = total) }
            val taken = if (job.overwrite) mutableSetOf() else dst.list(job.dstDir).map { it.name.lowercase() }.toMutableSet()
            var done = 0L
            var ok = 0
            var failed = 0
            var firstError: String? = null
            var lastPush = 0L
            for (e in job.items) {
                ctl.checkpoint()
                val name = if (job.overwrite) e.name else dst.freeName(e.name, e.isDirectory, taken)
                var itemFailed = false
                copyTree(
                    src, e, dst, dst.join(job.dstDir, name), ctl, job.skipSame,
                    onBytes = { n ->
                        done += n
                        val now = System.currentTimeMillis()
                        if (now - lastPush > 250) { lastPush = now; update(id, force = false) { it.copy(doneBytes = done) } }
                    },
                    onFile = { f -> update(id, force = false) { it.copy(current = f) } },
                    onDone = { ok++ },
                    onFail = { f, t -> failed++; itemFailed = true; if (firstError == null) firstError = "${f.name}: ${t.message ?: t.javaClass.simpleName}" },
                )
                if (job.move && !itemFailed) runCatching { src.delete(e) }
            }
            update(id) { it.copy(doneBytes = done, okFiles = ok, failedFiles = failed, current = "", error = firstError, state = if (failed > 0 && ok == 0) JobState.FAILED else JobState.DONE) }
            if (dst.isLocal) com.kn.explorer.data.SharedState.notifyChanged()
        } catch (c: kotlinx.coroutines.CancellationException) {
            update(id) { it.copy(state = JobState.CANCELLED, current = "") }
        } catch (t: Throwable) {
            com.kn.explorer.util.CrashLog.note("Transfer ${job.title}", t)
            update(id) { it.copy(state = JobState.FAILED, error = t.message ?: t.javaClass.simpleName, current = "") }
        } finally {
            running.remove(id)
            paused.remove(id)
        }
    }
}
