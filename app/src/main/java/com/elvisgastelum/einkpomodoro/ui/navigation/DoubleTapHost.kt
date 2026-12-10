package com.elvisgastelum.einkpomodoro.ui.navigation

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Hosts [content] and runs [onDoubleTap] when the user double taps empty space: two quick taps
 * that no child consumed.
 *
 * Controls (anything clickable, such as buttons and page rail dots, enabled or not), swipes and
 * drags never count.
 * The host only observes pointer events and never consumes them, so every tap reaches the
 * children unchanged and without added delay. When [onDoubleTap] is null no pointer handler is
 * installed. A changed callback is used without restarting the detector. Dialogs are separate
 * windows, so taps inside them never reach this host.
 */
@Composable
fun DoubleTapHost(
    onDoubleTap: (() -> Unit)?,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val latest by rememberUpdatedState(onDoubleTap)
    val detector = if (onDoubleTap == null) {
        Modifier
    } else {
        Modifier.pointerInput(Unit) { detectEmptySpaceDoubleTap { latest?.invoke() } }
    }
    Box(modifier.then(detector), content = content)
}

/**
 * Calls [onDoubleTap] after two taps in a row that no child consumed and that stayed within the
 * touch slop. Observes in the default [androidx.compose.ui.input.pointer.PointerEventPass.Main]
 * pass, where children have already handled and consumed the event. Never consumes anything.
 */
internal suspend fun PointerInputScope.detectEmptySpaceDoubleTap(onDoubleTap: () -> Unit) {
    awaitEachGesture {
        val firstUp = awaitEmptySpaceTap(awaitFirstDown(requireUnconsumed = false))
            ?: return@awaitEachGesture
        val secondDown = withTimeoutOrNull(viewConfiguration.doubleTapTimeoutMillis) {
            val minUptime = firstUp.uptimeMillis + viewConfiguration.doubleTapMinTimeMillis
            var down: PointerInputChange
            do {
                down = awaitFirstDown(requireUnconsumed = false)
            } while (down.uptimeMillis < minUptime)
            down
        } ?: return@awaitEachGesture
        if (awaitEmptySpaceTap(secondDown) != null) onDoubleTap()
    }
}

/**
 * Follows [down] until it lifts and returns the lift change, or null when the touch is not an
 * empty space tap: consumed, multi-touch or moved beyond the touch slop.
 */
private suspend fun AwaitPointerEventScope.awaitEmptySpaceTap(
    down: PointerInputChange,
): PointerInputChange? {
    if (down.isConsumed) return null
    while (true) {
        val event = awaitPointerEvent()
        if (event.changes.any { it.isConsumed }) return null
        if (event.changes.count { it.pressed } > 1) return null
        val change = event.changes.firstOrNull { it.id == down.id } ?: return null
        if ((change.position - down.position).getDistance() > viewConfiguration.touchSlop) return null
        if (!change.pressed) return change
    }
}
