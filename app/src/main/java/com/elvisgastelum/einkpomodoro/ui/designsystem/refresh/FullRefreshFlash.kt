package com.elvisgastelum.einkpomodoro.ui.designsystem.refresh

import android.view.Display
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import kotlinx.coroutines.delay

/** Phases of a full-screen anti-ghosting flash. */
enum class RefreshPhase { Idle, Black, White }

/** Default duration of each flash phase (black, then white), in milliseconds. */
const val DEFAULT_FLASH_PHASE_MILLIS: Long = 150L

/**
 * Drives a black-then-white full-screen flash that clears e-ink ghosting.
 *
 * The flash is shown by the [FullRefreshFlash] that hosts this controller. A
 * controller must have exactly one [FullRefreshFlash] host at a time. While no
 * host is composed, [request] is dropped, never replayed when a host appears.
 * Intended callers are a session change (for example a work/break transition)
 * and a manual "clean screen" action.
 *
 * [request] must be called on the main thread. The display check uses
 * [Display.STATE_ON] only: dozing, off and unknown states skip the flash.
 *
 * @param isDisplayOn returns true only while the display is fully on.
 */
@Stable
class RefreshController(private val isDisplayOn: () -> Boolean) {
    /** Current flash phase. Only the controller and its host change it. */
    var phase: RefreshPhase by mutableStateOf(RefreshPhase.Idle)
        private set

    private var hostCount = 0

    /**
     * Starts a flash. Must be called on the main thread.
     *
     * Returns false and changes nothing when no [FullRefreshFlash] hosts this
     * controller, when a flash is already running (repeats never stack, extend
     * or restart it) or when the display is not on. A rejected request is
     * dropped, never replayed later, for example when a host is composed
     * afterwards. Returns true when started.
     */
    fun request(): Boolean {
        if (hostCount == 0) return false
        if (phase != RefreshPhase.Idle) return false
        if (!isDisplayOn()) return false
        phase = RefreshPhase.Black
        return true
    }

    internal fun attach() {
        hostCount++
    }

    internal fun detach() {
        if (hostCount > 0) hostCount--
    }

    internal fun advance() {
        phase = when (phase) {
            RefreshPhase.Black -> RefreshPhase.White
            RefreshPhase.White -> RefreshPhase.Idle
            RefreshPhase.Idle -> RefreshPhase.Idle
        }
    }

    internal fun reset() {
        phase = RefreshPhase.Idle
    }
}

/**
 * Remembers a [RefreshController] whose display check reads the hosting view's
 * display and accepts [Display.STATE_ON] only.
 */
@Composable
fun rememberRefreshController(): RefreshController {
    val view = LocalView.current
    return remember(view) { RefreshController { view.display?.state == Display.STATE_ON } }
}

/**
 * The controller of the nearest [FullRefreshFlash] host, null outside one. The app shell hosts
 * the single app-wide flash, so screens request flashes through this local instead of hosting
 * their own.
 */
val LocalRefreshController = staticCompositionLocalOf<RefreshController?> { null }

/**
 * Shows [content], and on request covers it with black, then white, then
 * reveals [content] again. Each phase lasts [DEFAULT_FLASH_PHASE_MILLIS] by
 * default.
 *
 * The overlay colors are literal pure black and white regardless of theme: the
 * flash is a physical e-ink refresh, not a themed surface. The overlay consumes
 * pointer input so taps do not reach the hidden content. Phases use plain
 * state and `delay`; no animation APIs are involved. Leaving composition
 * mid-flash returns the controller to idle. It provides [controller] to
 * [content] through [LocalRefreshController].
 *
 * @param blackDurationMillis duration of the black phase, must be greater than 0.
 * @param whiteDurationMillis duration of the white phase, must be greater than 0.
 */
@Composable
fun FullRefreshFlash(
    controller: RefreshController,
    modifier: Modifier = Modifier,
    blackDurationMillis: Long = DEFAULT_FLASH_PHASE_MILLIS,
    whiteDurationMillis: Long = DEFAULT_FLASH_PHASE_MILLIS,
    content: @Composable () -> Unit,
) {
    require(blackDurationMillis > 0) { "blackDurationMillis must be > 0" }
    require(whiteDurationMillis > 0) { "whiteDurationMillis must be > 0" }

    val phase = controller.phase

    LaunchedEffect(controller, phase, blackDurationMillis, whiteDurationMillis) {
        when (phase) {
            RefreshPhase.Black -> {
                delay(blackDurationMillis)
                controller.advance()
            }
            RefreshPhase.White -> {
                delay(whiteDurationMillis)
                controller.advance()
            }
            RefreshPhase.Idle -> Unit
        }
    }

    DisposableEffect(controller) {
        controller.attach()
        onDispose {
            controller.reset()
            controller.detach()
        }
    }

    Box(modifier) {
        CompositionLocalProvider(LocalRefreshController provides controller) { content() }
        val overlay = when (phase) {
            RefreshPhase.Black -> Color.Black
            RefreshPhase.White -> Color.White
            RefreshPhase.Idle -> null
        }
        if (overlay != null) {
            Box(
                Modifier
                    .matchParentSize()
                    .background(overlay)
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent()
                                event.changes.forEach { it.consume() }
                            }
                        }
                    },
            )
        }
    }
}
