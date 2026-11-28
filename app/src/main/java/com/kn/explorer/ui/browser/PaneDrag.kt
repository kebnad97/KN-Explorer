package com.kn.explorer.ui.browser

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow

/** A folder row on screen that can receive dropped files. */
class DropSlot(val pane: Int, val path: String, val rect: Rect)

/** Where a drop would land: a folder row inside [pane], or the folder that panel is showing when [folder] is null. */
data class DropTarget(val pane: Int, val folder: String?)

/** Drag and drop of files between the two panels (split screen), onto a panel or onto one of its folders. */
object PaneDrag {
    val active = mutableStateOf(false)
    val count = mutableIntStateOf(0)
    val pos = mutableStateOf(Offset.Zero)
    val from = mutableIntStateOf(-1)
    val bounds = mutableStateMapOf<Int, Rect>()
    /** Folder rows currently on screen (plain map: only read while dragging). */
    val folders = HashMap<String, DropSlot>()
    private var dragging: Set<String> = emptySet()

    fun targetAt(p: Offset): Int? = bounds.entries.firstOrNull { it.value.contains(p) }?.key

    private fun compute(p: Offset): DropTarget? {
        val slot = folders.values.firstOrNull { it.rect.contains(p) && it.path !in dragging }
        if (slot != null) return DropTarget(slot.pane, slot.path)
        val pane = targetAt(p)
        return if (pane != null && pane != from.intValue) DropTarget(pane, null) else null
    }

    /** Recomputed as the finger moves; only notifies readers when the target actually changes. */
    val target: State<DropTarget?> = derivedStateOf { if (active.value) compute(pos.value) else null }

    /** The other panel as a whole (not a folder inside it), for the panel highlight. */
    val hover: Int? get() = target.value?.takeIf { it.folder == null }?.pane

    fun begin(paneIndex: Int, paths: Set<String>, at: Offset) {
        from.intValue = paneIndex; count.intValue = paths.size; dragging = paths; pos.value = at; active.value = true
    }

    fun end() { active.value = false }
}

class DragHooks(val onStart: (Offset) -> Unit, val onMove: (Offset) -> Unit, val onEnd: () -> Unit)

/** Lets a click that ends a long press be ignored (the long press already did its job). */
class DragGate { var suppress = false }

/** Long-press then drag: starts a panel-to-panel drag. Does nothing when [hooks] is null. */
@Composable
fun Modifier.paneDrag(hooks: DragHooks?, gate: DragGate): Modifier {
    var origin by remember { mutableStateOf(Offset.Zero) }
    val h by rememberUpdatedState(hooks)
    if (hooks == null) return this
    return this
        .onGloballyPositioned { origin = it.positionInWindow() }
        .pointerInput(Unit) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                gate.suppress = false
            }
        }
        .pointerInput(Unit) {
            detectDragGesturesAfterLongPress(
                onDragStart = { off -> gate.suppress = true; h?.onStart?.invoke(origin + off) },
                onDrag = { change, amount -> change.consume(); h?.onMove?.invoke(amount) },
                onDragEnd = { h?.onEnd?.invoke() },
                onDragCancel = { h?.onEnd?.invoke() },
            )
        }
}

/** Registers a folder row as a drop target while it is on screen. */
@Composable
fun Modifier.dropSlot(pane: Int, path: String): Modifier {
    val key = "$pane|$path"
    DisposableEffect(key) { onDispose { PaneDrag.folders.remove(key) } }
    return this.onGloballyPositioned { PaneDrag.folders[key] = DropSlot(pane, path, it.boundsInWindow()) }
}
