package com.kn.explorer.data

import android.content.Context
import android.os.Environment
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.kn.explorer.data.remote.AppContext
import com.kn.explorer.util.FileKind
import com.kn.explorer.util.FileTypes
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID
import java.util.concurrent.TimeUnit

/** What a rule does with the files it matches. */
enum class OrgAction { MOVE, COPY, TRASH, TAG }

/**
 * One auto-organize rule: look in [source], pick files that match every condition that is set,
 * then [action] them. Empty [kinds] means any type; 0 for [olderDays] / [minSizeMb] means no limit.
 */
data class OrgRule(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "",
    val enabled: Boolean = true,
    val source: String = "",
    val kinds: Set<String> = emptySet(),
    val nameContains: String = "",
    val olderDays: Int = 0,
    val minSizeMb: Int = 0,
    val subfolders: Boolean = false,
    val action: OrgAction = OrgAction.MOVE,
    val dest: String = "",
    val tag: Int = 0,
)

data class OrgRun(val at: Long, val rule: String, val ok: Int, val failed: Int, val auto: Boolean)

object Organizer {
    val KIND_CHOICES = listOf(FileKind.IMAGE, FileKind.VIDEO, FileKind.AUDIO, FileKind.PDF, FileKind.DOC, FileKind.SHEET, FileKind.ARCHIVE, FileKind.APK)
    val AGE_CHOICES = listOf(0, 7, 30, 90)
    val SIZE_CHOICES = listOf(0, 10, 50, 100)

    private fun p() = AppContext.app.getSharedPreferences("organize", 0)
    private val root: File get() = Environment.getExternalStorageDirectory()

    // ---------- Storage ----------
    fun rules(): List<OrgRule> = runCatching {
        val arr = JSONArray(p().getString("rules", "[]"))
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            OrgRule(
                id = o.getString("id"), name = o.optString("name"), enabled = o.optBoolean("on", true),
                source = o.optString("src"),
                kinds = o.optString("kinds").split(',').filter { it.isNotBlank() }.toSet(),
                nameContains = o.optString("contains"), olderDays = o.optInt("older"), minSizeMb = o.optInt("size"),
                subfolders = o.optBoolean("sub"),
                action = runCatching { OrgAction.valueOf(o.optString("act", "MOVE")) }.getOrDefault(OrgAction.MOVE),
                dest = o.optString("dest"), tag = o.optInt("tag"),
            )
        }
    }.getOrDefault(emptyList())

    fun saveRules(list: List<OrgRule>) {
        val arr = JSONArray()
        list.forEach { r ->
            arr.put(
                JSONObject().put("id", r.id).put("name", r.name).put("on", r.enabled).put("src", r.source)
                    .put("kinds", r.kinds.joinToString(",")).put("contains", r.nameContains).put("older", r.olderDays)
                    .put("size", r.minSizeMb).put("sub", r.subfolders).put("act", r.action.name).put("dest", r.dest).put("tag", r.tag)
            )
        }
        p().edit().putString("rules", arr.toString()).apply()
    }

    fun upsert(rule: OrgRule) {
        val list = rules().toMutableList()
        val i = list.indexOfFirst { it.id == rule.id }
        if (i >= 0) list[i] = rule else list.add(rule)
        saveRules(list)
    }

    fun remove(id: String) = saveRules(rules().filter { it.id != id })

    /** 0 = only when you tap Run, 1 = daily, 2 = weekly. */
    var schedule: Int
        get() = p().getInt("schedule", 0)
        set(v) { p().edit().putInt("schedule", v).apply(); reschedule() }

    fun log(): List<OrgRun> = runCatching {
        val arr = JSONArray(p().getString("log", "[]"))
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            OrgRun(o.getLong("at"), o.getString("rule"), o.getInt("ok"), o.getInt("failed"), o.optBoolean("auto"))
        }
    }.getOrDefault(emptyList())

    private fun addLog(run: OrgRun) {
        val all = (listOf(run) + log()).take(40)
        val arr = JSONArray()
        all.forEach { arr.put(JSONObject().put("at", it.at).put("rule", it.rule).put("ok", it.ok).put("failed", it.failed).put("auto", it.auto)) }
        p().edit().putString("log", arr.toString()).apply()
    }

    // ---------- Matching ----------
    /** A rule is only valid inside shared storage; this stops a bad rule from touching system folders. */
    fun isValid(rule: OrgRule): Boolean {
        val src = File(rule.source)
        val okSrc = src.isDirectory && src.absolutePath.startsWith(root.absolutePath)
        val okDest = when (rule.action) {
            OrgAction.MOVE, OrgAction.COPY -> rule.dest.isNotBlank() && File(rule.dest).absolutePath.startsWith(root.absolutePath)
            else -> true
        }
        return okSrc && okDest
    }

    private fun matches(rule: OrgRule, f: File, now: Long): Boolean {
        if (!f.isFile || f.name.startsWith(".")) return false
        if (rule.kinds.isNotEmpty()) {
            val kind = FileTypes.kindOf(FileItem(f.absolutePath, f.name, false, f.length(), f.lastModified(), 0, false))
            if (kind.name !in rule.kinds) return false
        }
        if (rule.nameContains.isNotBlank() && !f.name.contains(rule.nameContains.trim(), ignoreCase = true)) return false
        if (rule.olderDays > 0 && now - f.lastModified() < TimeUnit.DAYS.toMillis(rule.olderDays.toLong())) return false
        if (rule.minSizeMb > 0 && f.length() < rule.minSizeMb * 1024L * 1024L) return false
        return true
    }

    /** The files this rule would act on right now. Never includes the destination folder's own files. */
    fun matching(rule: OrgRule): List<File> {
        if (!isValid(rule)) return emptyList()
        val src = File(rule.source)
        val dest = rule.dest.takeIf { it.isNotBlank() }?.let { File(it).absolutePath }
        val now = System.currentTimeMillis()
        val seq = if (rule.subfolders) src.walkTopDown().onEnter { !it.name.startsWith(".") } else src.walkTopDown().maxDepth(1)
        return seq.filter { f ->
            matches(rule, f, now) && (dest == null || f.parentFile?.absolutePath != dest)
        }.take(5000).toList()
    }

    // ---------- Running ----------
    /** Applies one rule. Moves and copies go through the normal file operations; deletes go to the recycle bin. */
    suspend fun apply(rule: OrgRule, auto: Boolean): OpResult {
        val files = matching(rule)
        if (files.isEmpty()) return OpResult(0, 0)
        val result = when (rule.action) {
            OrgAction.MOVE -> File(rule.dest).also { it.mkdirs() }.let { FileOps.move(files, it) {} }
            OrgAction.COPY -> File(rule.dest).also { it.mkdirs() }.let { FileOps.copy(files, it) {} }
            OrgAction.TRASH -> RecycleBin.moveToBin(files) {}
            OrgAction.TAG -> { Tags.set(files, rule.tag, true); OpResult(files.size, 0) }
        }
        val paths = files.map { it.absolutePath } + listOfNotNull(rule.dest.takeIf { it.isNotBlank() })
        FileOps.scan(AppContext.app, paths)
        addLog(OrgRun(System.currentTimeMillis(), rule.name.ifBlank { File(rule.source).name }, result.ok, result.failed, auto))
        return result
    }

    suspend fun runAll(auto: Boolean): OpResult {
        var ok = 0; var failed = 0
        rules().filter { it.enabled }.forEach { r ->
            val res = runCatching { apply(r, auto) }.getOrDefault(OpResult(0, 1))
            ok += res.ok; failed += res.failed
        }
        if (ok + failed > 0) SharedState.notifyChanged()
        return OpResult(ok, failed)
    }

    // ---------- Background ----------
    fun reschedule() {
        val wm = WorkManager.getInstance(AppContext.app)
        val days = when (schedule) { 1 -> 1L; 2 -> 7L; else -> 0L }
        if (days == 0L) { wm.cancelUniqueWork("organize"); return }
        val req = PeriodicWorkRequestBuilder<OrganizeWorker>(days, TimeUnit.DAYS).build()
        wm.enqueueUniquePeriodicWork("organize", ExistingPeriodicWorkPolicy.UPDATE, req)
    }

    /** Once a day, empties what the recycle bin should no longer keep. */
    fun schedulePurge() {
        val req = PeriodicWorkRequestBuilder<PurgeWorker>(1, TimeUnit.DAYS).build()
        WorkManager.getInstance(AppContext.app).enqueueUniquePeriodicWork("bin-purge", ExistingPeriodicWorkPolicy.KEEP, req)
    }
}

class OrganizeWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        runCatching { Organizer.runAll(auto = true) }
        return Result.success()
    }
}

class PurgeWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        runCatching { RecycleBin.purgeExpired() }
        return Result.success()
    }
}
