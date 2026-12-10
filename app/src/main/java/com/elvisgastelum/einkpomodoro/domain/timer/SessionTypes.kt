package com.elvisgastelum.einkpomodoro.domain.timer

/** The kind of a timed session. */
enum class Phase {
    /** A focus session. */
    WORK,

    /** The short rest between work sessions. */
    SHORT_BREAK,

    /** The longer rest after every Nth completed work session. */
    LONG_BREAK,
}

/** How a session ended. */
enum class SessionStatus {
    /** The timer ran to its end. */
    COMPLETED,

    /** The user moved on before the end. */
    SKIPPED,

    /** The user confirmed a reset before the end. */
    RESET,

    /** The device was off past the end, so the session was never observed finishing. */
    MISSED,
}

/**
 * One finished session. Fields mirror the Room Session entity (MVP-11); MVP-20 maps them.
 * All times are in milliseconds.
 *
 * @property uuid unique id of the session.
 * @property phase the kind of session.
 * @property status how it ended.
 * @property startWall wall ms when the session started.
 * @property endWall wall ms when it ended: now for completed, skipped and reset sessions,
 *   the deadline's wall end for missed ones.
 * @property plannedMs planned length from the settings snapshot taken at start.
 * @property focusedMs exact focused ms, pauses excluded, no rounding; always 0 for breaks and missed sessions.
 * @property cycleIndex completed work sessions today before this session started.
 * @property labelId work label; always null for breaks.
 */
data class SessionRecord(
    val uuid: String,
    val phase: Phase,
    val status: SessionStatus,
    val startWall: Long,
    val endWall: Long,
    val plannedMs: Long,
    val focusedMs: Long,
    val cycleIndex: Int,
    val labelId: Long?,
) {
    /** True only for a completed work session: the Pomodoro count. */
    val countsAsPomodoro: Boolean get() = phase == Phase.WORK && status == SessionStatus.COMPLETED
}
