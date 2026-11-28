package com.kn.explorer.ui.browser

import android.app.Application
import android.os.Environment
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.annotation.StringRes
import com.kn.explorer.R
import com.kn.explorer.data.BrowserPrefs
import com.kn.explorer.data.ArchiveFormat
import com.kn.explorer.data.Archives
import com.kn.explorer.data.BrowserPrefsRepository
import com.kn.explorer.data.Clipboard
import com.kn.explorer.data.SharedState
import com.kn.explorer.data.UndoManager
import com.kn.explorer.data.Tags
import com.kn.explorer.data.FileOps
import com.kn.explorer.data.OpResult
import com.kn.explorer.data.RecycleBin
import com.kn.explorer.data.FileItem
import com.kn.explorer.data.FileRepository
import com.kn.explorer.data.SortOrder
import com.kn.explorer.data.ViewMode
import com.kn.explorer.data.sortedFor
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

/** A running copy / move / delete. fraction is 0..1. */
data class OpProgress(@StringRes val label: Int, val fraction: Float)

/** One fully loaded folder, ready to draw. */
data class DirState(val dir: File, val items: List<FileItem>, val depth: Int)

class BrowserViewModel(app: Application) : AndroidViewModel(app) {

    val root: File = Environment.getExternalStorageDirectory()
    private val prefsRepo = BrowserPrefsRepository(app)

    val prefs: StateFlow<BrowserPrefs> =
        prefsRepo.prefs.stateIn(viewModelScope, SharingStarted.Eagerly, BrowserPrefs())

    private val _dir = MutableStateFlow(root)
    val dir: StateFlow<File> = _dir

    private val raw = MutableStateFlow<Pair<File, List<FileItem>>?>(null)

    /** Show only files carrying this tag (index into Tags), or null for everything. */
    private val _tagFilter = MutableStateFlow<Int?>(null)
    val tagFilter: StateFlow<Int?> = _tagFilter
    fun setTagFilter(tag: Int?) { _tagFilter.value = tag }

    val state: StateFlow<DirState?> = combine(raw, prefs, _tagFilter, Tags.version) { r, p, tf, _ ->
        r?.let { (d, items) ->
            val shown = if (tf == null) items else items.filter { tf in Tags.of(it.path) }
            DirState(d, shown.sortedFor(p.sortFor(d.absolutePath), p.foldersFirst), depthOf(d))
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private var loadJob: Job? = null

    init {
        load(root)
        // Reload when "show hidden files" changes
        viewModelScope.launch {
            prefsRepo.prefs.map { it.showHidden }.distinctUntilChanged().drop(1).collect { refresh() }
        }
        // Refresh when another pane or tab changes files
        viewModelScope.launch {
            SharedState.changes.drop(1).collect { refresh() }
        }
    }

    val isAtRoot: Boolean get() = _dir.value.absolutePath == root.absolutePath

    // ---------- Selection ----------
    private val _selected = MutableStateFlow<Set<String>>(emptySet())
    val selected: StateFlow<Set<String>> = _selected

    fun toggleSelect(path: String) {
        _selected.value = _selected.value.let { if (path in it) it - path else it + path }
    }

    fun selectAll() {
        _selected.value = state.value?.items?.map { it.path }?.toSet() ?: emptySet()
    }

    fun clearSelection() { _selected.value = emptySet() }

    fun selectedFiles(): List<File> = _selected.value.map { File(it) }

    // ---------- Clipboard ----------
    val clipboard: StateFlow<Clipboard?> = SharedState.clipboard

    fun copySelection(cut: Boolean) {
        if (_selected.value.isEmpty()) return
        SharedState.clipboard.value = Clipboard(_selected.value.toList(), cut)
        clearSelection()
    }

    fun cancelClipboard() { SharedState.clipboard.value = null }

    fun paste() {
        val clip = SharedState.clipboard.value ?: return
        val dest = _dir.value
        val files = clip.paths.map { File(it) }
        SharedState.clipboard.value = null
        val moved = mutableListOf<Pair<File, File>>()
        runOp(if (clip.cut) R.string.op_moving else R.string.op_copying, files, onDone = { offerMoveUndo(moved) }) { onFraction ->
            if (clip.cut) FileOps.moveLogged(files, dest, moved, onFraction) else FileOps.copy(files, dest, onFraction)
        }
    }

    /** Shows the Undo bar after a move that actually relocated something. */
    private fun offerMoveUndo(moved: List<Pair<File, File>>) {
        if (moved.isEmpty()) return
        val snapshot = moved.toList()
        UndoManager.offer(getApplication<Application>().getString(R.string.undo_moved, snapshot.size)) { UndoManager.moveBack(snapshot) }
    }

    // ---------- Operations ----------
    private val _op = MutableStateFlow<OpProgress?>(null)
    val op: StateFlow<OpProgress?> = _op
    private var opJob: Job? = null

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val events: SharedFlow<String> = _events

    private fun msg(@StringRes id: Int, vararg args: Any) {
        _events.tryEmit(getApplication<Application>().getString(id, *args))
    }

    private fun runOp(
        @StringRes label: Int,
        touched: List<File>,
        onDone: (OpResult) -> Unit = {},
        block: suspend ((Float) -> Unit) -> OpResult,
    ) {
        if (opJob?.isActive == true) return
        opJob = viewModelScope.launch {
            _op.value = OpProgress(label, 0f)
            val result = runCatching { block { f -> _op.value = OpProgress(label, f) } }
                .getOrElse { OpResult(0, touched.size) }
            _op.value = null
            FileOps.scan(getApplication<Application>(), touched.map { it.absolutePath } + _dir.value.absolutePath)
            if (result.failed == 0) msg(R.string.op_done, result.ok) else msg(R.string.op_failed, result.failed)
            SharedState.notifyChanged()
            if (result.ok > 0) onDone(result)
        }
    }

    fun cancelOp() {
        opJob?.cancel()
        _op.value = null
        refresh()
    }

    /** Split screen: copy or move the selection straight into [dest] (the other pane). */
    fun sendSelectionTo(dest: File, move: Boolean) {
        val files = selectedFiles()
        if (files.isEmpty()) return
        clearSelection()
        val moved = mutableListOf<Pair<File, File>>()
        runOp(if (move) R.string.op_moving else R.string.op_copying, files, onDone = { if (move) offerMoveUndo(moved) }) { onFraction ->
            if (move) FileOps.moveLogged(files, dest, moved, onFraction) else FileOps.copy(files, dest, onFraction)
        }
    }

    /** Creates an archive of the selection in the current folder. */
    fun compressSelection(name: String, format: ArchiveFormat, password: String?) {
        val files = selectedFiles()
        if (files.isEmpty()) return
        FileOps.validateName(name)?.let { msg(it); return }
        val fileName = if (name.lowercase().endsWith(".${format.extension}")) name.trim() else "${name.trim()}.${format.extension}"
        val target = FileOps.uniqueTarget(_dir.value, fileName, false)
        clearSelection()
        runOp(R.string.op_compressing, listOf(target)) { onFraction ->
            Archives.create(files, target, format, password, onFraction)
        }
    }

    fun deleteSelection(permanent: Boolean) {
        val files = selectedFiles()
        if (files.isEmpty()) return
        clearSelection()
        val paths = files.map { it.absolutePath }.toSet()
        val since = System.currentTimeMillis()
        runOp(
            R.string.op_deleting, files,
            onDone = { r ->
                if (!permanent) UndoManager.offer(getApplication<Application>().getString(R.string.undo_deleted, r.ok)) {
                    val back = RecycleBin.restoreByPaths(paths, since)
                    SharedState.notifyChanged()
                    back.ok > 0 && back.failed == 0
                }
            },
        ) { onFraction ->
            if (permanent) FileOps.deletePermanently(files, onFraction) else RecycleBin.moveToBin(files, onFraction)
        }
    }

    fun rename(file: File, newName: String) {
        FileOps.validateName(newName)?.let { msg(it); return }
        clearSelection()
        viewModelScope.launch {
            if (FileOps.rename(file, newName)) {
                val renamed = File(file.parentFile, newName.trim())
                FileOps.scan(getApplication<Application>(), listOf(file.absolutePath, renamed.absolutePath))
                SharedState.notifyChanged()
                UndoManager.offer(getApplication<Application>().getString(R.string.undo_renamed, renamed.name)) {
                    val back = FileOps.rename(renamed, file.name)
                    if (back) {
                        FileOps.scan(getApplication<Application>(), listOf(file.absolutePath, renamed.absolutePath))
                        SharedState.notifyChanged()
                    }
                    back
                }
            } else msg(R.string.err_name_exists)
        }
    }

    fun createFolder(name: String) {
        FileOps.validateName(name)?.let { msg(it); return }
        viewModelScope.launch {
            if (FileOps.createFolder(_dir.value, name)) SharedState.notifyChanged() else msg(R.string.err_name_exists)
        }
    }

    fun open(dir: File) {
        if (!dir.isDirectory) return
        clearSelection()
        _dir.value = dir
        load(dir)
    }

    /** Returns false when already at the storage root. */
    fun up(): Boolean {
        if (isAtRoot) return false
        _dir.value.parentFile?.let { open(it) }
        return true
    }

    fun refresh() = load(_dir.value)

    private fun load(dir: File) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            val items = FileRepository.list(dir, prefs.value.showHidden)
            raw.value = dir to items
        }
    }

    fun currentSort(): SortOrder = prefs.value.sortFor(_dir.value.absolutePath)

    fun setSort(order: SortOrder) {
        viewModelScope.launch { prefsRepo.setFolderSort(_dir.value.absolutePath, order) }
    }

    fun applySortToAll(order: SortOrder) {
        viewModelScope.launch { prefsRepo.applySortToAll(order) }
    }

    fun setFoldersFirst(v: Boolean) { viewModelScope.launch { prefsRepo.setFoldersFirst(v) } }
    fun setShowHidden(v: Boolean) { viewModelScope.launch { prefsRepo.setShowHidden(v) } }
    fun toggleViewMode() {
        val next = if (prefs.value.viewMode == ViewMode.LIST) ViewMode.GRID else ViewMode.LIST
        viewModelScope.launch { prefsRepo.setViewMode(next) }
    }

    /** Folders from the storage root down to [dir], for the breadcrumb bar. */
    fun breadcrumbs(dir: File): List<File> {
        val out = ArrayList<File>()
        var f: File? = dir
        val rootPath = root.absolutePath
        while (f != null && f.absolutePath.startsWith(rootPath)) {
            out.add(f)
            if (f.absolutePath == rootPath) break
            f = f.parentFile
        }
        return out.reversed()
    }

    private fun depthOf(f: File) = f.absolutePath.count { it == '/' }
}
