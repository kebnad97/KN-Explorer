package com.kn.explorer.ui.apps

import android.app.Application
import androidx.annotation.StringRes
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.kn.explorer.R
import com.kn.explorer.data.AppInfo
import com.kn.explorer.data.AppRepository
import com.kn.explorer.data.FileOps
import com.kn.explorer.data.SharedState
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

enum class AppFilter { USER, SYSTEM, ALL }
enum class AppSort { NAME, SIZE, INSTALLED, UPDATED }

class AppsViewModel(app: Application) : AndroidViewModel(app) {

    private val _apps = MutableStateFlow<List<AppInfo>?>(null)
    val apps: StateFlow<List<AppInfo>?> = _apps

    val filter = MutableStateFlow(AppFilter.USER)
    val query = MutableStateFlow("")
    val sort = MutableStateFlow(AppSort.NAME)

    val visible: StateFlow<List<AppInfo>?> = combine(_apps, filter, query, sort) { list, f, q, s ->
        list?.asSequence()
            ?.filter {
                when (f) {
                    AppFilter.USER -> !it.isSystem
                    AppFilter.SYSTEM -> it.isSystem
                    AppFilter.ALL -> true
                }
            }
            ?.filter { q.isBlank() || it.label.contains(q, true) || it.packageName.contains(q, true) }
            ?.let { seq ->
                when (s) {
                    AppSort.NAME -> seq.sortedBy { it.label.lowercase() }
                    AppSort.SIZE -> seq.sortedByDescending { it.size }
                    AppSort.INSTALLED -> seq.sortedByDescending { it.installed }
                    AppSort.UPDATED -> seq.sortedByDescending { it.updated }
                }
            }
            ?.toList()
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _selected = MutableStateFlow<Set<String>>(emptySet())
    val selected: StateFlow<Set<String>> = _selected

    /** 0..1 while extracting, null otherwise. */
    private val _progress = MutableStateFlow<Float?>(null)
    val progress: StateFlow<Float?> = _progress
    private var job: Job? = null

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val events: SharedFlow<String> = _events

    init { reload() }

    fun reload() {
        viewModelScope.launch { _apps.value = AppRepository.load(getApplication()) }
    }

    fun toggle(pkg: String) {
        _selected.value = _selected.value.let { if (pkg in it) it - pkg else it + pkg }
    }

    fun selectAllVisible() { _selected.value = visible.value?.map { it.packageName }?.toSet() ?: emptySet() }
    fun clearSelection() { _selected.value = emptySet() }

    fun selectedApps(): List<AppInfo> = _apps.value?.filter { it.packageName in _selected.value } ?: emptyList()

    private fun msg(@StringRes id: Int, vararg args: Any) {
        _events.tryEmit(getApplication<Application>().getString(id, *args))
    }

    /** Saves APKs to KN Explorer/APKs, or to the cache when [forShare] (then [onDone] gets the files). */
    fun extract(apps: List<AppInfo>, forShare: Boolean = false, onDone: (List<File>) -> Unit = {}) {
        if (apps.isEmpty() || job?.isActive == true) return
        clearSelection()
        val outDir = if (forShare) {
            File(getApplication<Application>().cacheDir, "share").apply { deleteRecursively(); mkdirs() }
        } else AppRepository.outputDir
        job = viewModelScope.launch {
            _progress.value = 0f
            val (files, failed) = try {
                AppRepository.extractAll(apps, outDir) { _progress.value = it }
            } finally {
                _progress.value = null
            }
            if (!forShare) {
                FileOps.scan(getApplication<Application>(), files.map { it.absolutePath })
                SharedState.notifyChanged()
                if (failed == 0) msg(R.string.apk_saved, files.size) else msg(R.string.op_failed, failed)
            } else if (failed > 0) {
                msg(R.string.op_failed, failed)
            }
            onDone(files)
        }
    }

    fun cancel() {
        job?.cancel()
        _progress.value = null
    }
}
