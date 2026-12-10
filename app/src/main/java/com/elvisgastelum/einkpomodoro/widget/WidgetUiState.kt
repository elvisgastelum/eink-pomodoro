package com.elvisgastelum.einkpomodoro.widget

import com.elvisgastelum.einkpomodoro.domain.clock.Clock
import com.elvisgastelum.einkpomodoro.domain.timer.Phase
import com.elvisgastelum.einkpomodoro.domain.timer.TimerState
import com.elvisgastelum.einkpomodoro.notification.OngoingNotificationState

/** What the home-screen widget shows; derived from the stored [TimerState]. */
sealed interface WidgetUiState {

    /** No session; [nextPhase] is what Start begins. */
    data class Idle(val nextPhase: Phase) : WidgetUiState

    /**
     * Counting down.
     *
     * @property endsAtWallMs wall-clock ms when the session ends.
     */
    data class Running(val phase: Phase, val endsAtWallMs: Long) : WidgetUiState

    /**
     * Frozen.
     *
     * @property remainingMs ms left when it was paused.
     */
    data class Paused(val phase: Phase, val remainingMs: Long) : WidgetUiState

    companion object {

        /** Maps [state] to a widget state using [clock] for the current wall time. */
        fun from(state: TimerState, clock: Clock): WidgetUiState {
            val session = state.session ?: return Idle(state.nextPhase)
            return when (val shown = OngoingNotificationState.from(session, clock)) {
                is OngoingNotificationState.Running -> Running(shown.phase, shown.endsAtWallMs)
                is OngoingNotificationState.Paused -> Paused(shown.phase, shown.remainingMs)
            }
        }
    }
}
