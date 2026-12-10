package com.elvisgastelum.einkpomodoro.ui.navigation

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import com.elvisgastelum.einkpomodoro.domain.timer.RunState
import com.elvisgastelum.einkpomodoro.domain.timer.TimerState
import com.elvisgastelum.einkpomodoro.ui.timer.TimerCommand

/** A timer action the user can trigger from anywhere in the app, such as by a double tap. */
enum class TimerShortcut {
    /** What the timer's main button does: start when idle, pause when running, resume when paused. */
    StartPause,

    /** What the Skip button does; it only applies while a session exists. */
    Skip,
}

/**
 * A channel from the app shell to the timer screen holding at most one pending [TimerShortcut].
 *
 * The shell navigates to the timer route and calls [request]; the timer screen [take]s the request
 * once it has loaded and runs it like a button press. Use from the main thread only.
 */
@Stable
class TimerShortcuts {
    /** The request waiting to be taken, or null. */
    var pending: TimerShortcut? by mutableStateOf(null)
        private set

    /** Bumped by every [request], so a repeated request of the same shortcut is seen as new. */
    var requestCount: Int by mutableIntStateOf(0)
        private set

    /** Posts [shortcut]; a newer request replaces an older one that was not taken yet. */
    fun request(shortcut: TimerShortcut) {
        pending = shortcut
        requestCount++
    }

    /** Returns the pending request and clears it, or returns null when there is none. */
    fun take(): TimerShortcut? {
        val current = pending
        pending = null
        return current
    }
}

/** The [TimerShortcuts] provided by the app shell; null outside it. */
val LocalTimerShortcuts = staticCompositionLocalOf<TimerShortcuts?> { null }

/**
 * The command the timer's buttons would send for this shortcut in [state], or null when the
 * shortcut does not apply (Skip without a session).
 */
internal fun TimerShortcut.commandFor(state: TimerState): TimerCommand? {
    val run = state.session?.run
    return when (this) {
        TimerShortcut.StartPause -> when (run) {
            null -> TimerCommand.Start
            is RunState.Running -> TimerCommand.Pause
            is RunState.Paused -> TimerCommand.Resume
        }
        TimerShortcut.Skip -> if (state.session != null) TimerCommand.Skip else null
    }
}
