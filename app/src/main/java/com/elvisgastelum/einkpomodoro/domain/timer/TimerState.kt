package com.elvisgastelum.einkpomodoro.domain.timer

import com.elvisgastelum.einkpomodoro.domain.clock.Deadline

/**
 * Completed work sessions on one local day; resets at local midnight.
 *
 * @property epochDay the local day (days since the epoch) the count belongs to.
 * @property completedWork completed work sessions on that day.
 */
data class CycleCounter(val epochDay: Long = 0L, val completedWork: Int = 0)

/** Whether an active session is counting down or frozen. */
sealed interface RunState {

    /**
     * Counting down.
     *
     * @property deadline covers the remaining time of the current running segment.
     */
    data class Running(val deadline: Deadline) : RunState

    /**
     * Frozen; persists indefinitely (no timeout).
     *
     * @property remainingMs ms left when it was paused.
     */
    data class Paused(val remainingMs: Long) : RunState
}

/**
 * A session in progress.
 *
 * @property uuid unique id, carried into the final record.
 * @property phase the kind of session.
 * @property labelId work label; null for breaks or unlabeled work.
 * @property settings snapshot taken at start.
 * @property plannedMs planned length, `settings.durationOf(phase)`.
 * @property startWall wall ms when the session started.
 * @property cycleIndex completed work sessions today before this one started.
 * @property run counting or frozen.
 * @property resetRequested true while a reset waits for confirmation.
 */
data class ActiveSession(
    val uuid: String,
    val phase: Phase,
    val labelId: Long?,
    val settings: TimerSettings,
    val plannedMs: Long,
    val startWall: Long,
    val cycleIndex: Int,
    val run: RunState,
    val resetRequested: Boolean = false,
)

/**
 * Complete timer state; plain immutable data that MVP-20 persists.
 *
 * @property nextPhase phase the next start begins.
 * @property counter today's completed work sessions.
 * @property lastLabelId legacy last label the user picked; used only as a fallback default when
 *   `Settings.lastUsedLabelId` is unset.
 * @property session the session in progress, or null when idle.
 */
data class TimerState(
    val nextPhase: Phase = Phase.WORK,
    val counter: CycleCounter = CycleCounter(),
    val lastLabelId: Long? = null,
    val session: ActiveSession? = null,
)
