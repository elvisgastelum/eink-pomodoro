package com.elvisgastelum.einkpomodoro.domain.timer

/**
 * Settings the state machine reads; a copy is snapshotted into each session at start.
 *
 * @property workMs length of a work session in ms.
 * @property shortBreakMs length of a short break in ms.
 * @property longBreakMs length of a long break in ms.
 * @property longBreakEvery a long break follows every this-many completed work sessions.
 * @property autoStart whether the next session starts by itself when the service is alive.
 */
data class TimerSettings(
    val workMs: Long = 25 * 60_000L,
    val shortBreakMs: Long = 5 * 60_000L,
    val longBreakMs: Long = 15 * 60_000L,
    val longBreakEvery: Int = 4,
    val autoStart: Boolean = false,
) {
    init {
        require(workMs > 0) { "workMs must be > 0, was $workMs" }
        require(shortBreakMs > 0) { "shortBreakMs must be > 0, was $shortBreakMs" }
        require(longBreakMs > 0) { "longBreakMs must be > 0, was $longBreakMs" }
        require(longBreakEvery >= 1) { "longBreakEvery must be >= 1, was $longBreakEvery" }
    }

    /** Planned length in ms of a session of [phase]. */
    fun durationOf(phase: Phase): Long = when (phase) {
        Phase.WORK -> workMs
        Phase.SHORT_BREAK -> shortBreakMs
        Phase.LONG_BREAK -> longBreakMs
    }
}
