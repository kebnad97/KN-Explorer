package com.kn.explorer.ui.browser

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow

/** Drag and drop of files from one panel to the other (split screen). */
object PaneDrag {
    val active = mutableStateOf(false)
    val count = mutableIntStateOf(0)
    val pos = mutableStateOf(Offset.Zero)
    val from = mutableIntStateOf(-1)
    val bounds = mutableStateMapOf<Int, Rect>()

    fun targetAt(p: Offset): Int? = bounds.entries.firstOrNull { it.value.contains(p) }?.key

    /** The panel under the finger, if it is not the one the drag started in. */
    val hover: Int? get() = if (active.value) targetAt(pos.value)?.takeIf { it != from.intValue } else null

    fun begin(paneIndex: Int, items: Int, at: Offset) {
        from.intValue = paneIndex; count.intValue = items; pos.value = at; active.value = true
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
