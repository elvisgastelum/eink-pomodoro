package com.elvisgastelum.einkpomodoro.notification

import com.elvisgastelum.einkpomodoro.domain.clock.Clock
import com.elvisgastelum.einkpomodoro.domain.timer.ActiveSession
import com.elvisgastelum.einkpomodoro.domain.timer.Phase
import com.elvisgastelum.einkpomodoro.domain.timer.RunState

/** What the ongoing notification shows; derived from an [ActiveSession] at a state event. */
sealed interface OngoingNotificationState {

    /** The session's phase. */
    val phase: Phase

    /**
     * Counting down.
     *
     * @property endsAtWallMs wall-clock ms when the session ends.
     */
    data class Running(override val phase: Phase, val endsAtWallMs: Long) : OngoingNotificationState

    /**
     * Frozen.
     *
     * @property remainingMs ms left when it was paused.
     */
    data class Paused(override val phase: Phase, val remainingMs: Long) : OngoingNotificationState

    companion object {

        /** Maps [session] to a notification state using [clock] for the current wall time. */
        fun from(session: ActiveSession, clock: Clock): OngoingNotificationState =
            when (val run = session.run) {
                is RunState.Running ->
                    Running(session.phase, clock.wallNow() + run.deadline.remaining(clock))
                is RunState.Paused -> Paused(session.phase, run.remainingMs)
            }
    }
}
