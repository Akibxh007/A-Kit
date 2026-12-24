package com.example.ui.components

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import kotlin.math.abs

/**
 * Enables smooth mouse primary-button click-and-drag scrolling on tablets, Chromebooks, and DeX
 * without interfering with normal mouse clicks on buttons/cards, touch scrolling, or wheel events.
 *
 * Uses [PointerType.Mouse] gating and requires pointer travel beyond `viewConfiguration.touchSlop`
 * before consuming events and forwarding raw scroll deltas to [scrollState].
 */
fun Modifier.mouseDragToScroll(
    scrollState: ScrollableState,
    orientation: Orientation = Orientation.Vertical,
    enabled: Boolean = true,
): Modifier {
    if (!enabled) return this
    return this.pointerInput(scrollState, orientation) {
        val touchSlop = viewConfiguration.touchSlop
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            if (down.type != PointerType.Mouse) return@awaitEachGesture
            if (!currentEvent.buttons.isPrimaryPressed) return@awaitEachGesture

            var accumulated = 0f
            var dragging = false
            val pointerId = down.id

            while (true) {
                val event = awaitPointerEvent()
                if (!event.buttons.isPrimaryPressed) break
                val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                if (!change.pressed) break

                val deltaVec = change.positionChange()
                val primaryDelta = if (orientation == Orientation.Vertical) deltaVec.y else deltaVec.x
                val crossDelta = if (orientation == Orientation.Vertical) deltaVec.x else deltaVec.y

                if (!dragging) {
                    accumulated += primaryDelta
                    if (abs(accumulated) > touchSlop && abs(accumulated) >= abs(crossDelta)) {
                        dragging = true
                        change.consume()
                        scrollState.dispatchRawDelta(-accumulated)
                    } else if (abs(crossDelta) > touchSlop && abs(crossDelta) > abs(accumulated)) {
                        // Let orthogonal scroll containers handle this gesture
                        break
                    }
                } else {
                    if (primaryDelta != 0f) {
                        change.consume()
                        scrollState.dispatchRawDelta(-primaryDelta)
                    }
                }
            }
        }
    }
}

fun Modifier.mouseDragToScroll(
    state: ScrollState,
    orientation: Orientation = Orientation.Vertical,
    enabled: Boolean = true,
): Modifier = mouseDragToScroll(
    scrollState = state as ScrollableState,
    orientation = orientation,
    enabled = enabled,
)

fun Modifier.mouseDragToScroll(
    state: LazyListState,
    orientation: Orientation = Orientation.Vertical,
    enabled: Boolean = true,
): Modifier = mouseDragToScroll(
    scrollState = state as ScrollableState,
    orientation = orientation,
    enabled = enabled,
)

fun Modifier.mouseDragToScroll(
    state: LazyGridState,
    orientation: Orientation = Orientation.Vertical,
    enabled: Boolean = true,
): Modifier = mouseDragToScroll(
    scrollState = state as ScrollableState,
    orientation = orientation,
    enabled = enabled,
)
