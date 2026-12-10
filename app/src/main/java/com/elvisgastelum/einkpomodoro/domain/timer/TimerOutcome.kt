package com.elvisgastelum.einkpomodoro.domain.timer

/** Why a command was not applied. */
enum class Rejection {
    /** A session is already in progress. */
    NOT_IDLE,

    /** There is no session. */
    NO_SESSION,

    /** The session is not running. */
    NOT_RUNNING,

    /** The session is not paused. */
    NOT_PAUSED,

    /** The deadline has not been reached yet. */
    NOT_EXPIRED,

    /** No reset was requested. */
    NO_RESET_REQUESTED,
}

/**
 * Result of one command. A rejected command returns the input state unchanged and no record.
 *
 * @property state the state after the command.
 * @property record the session that finished because of the command, if any.
 * @property rejection why the command was refused, or null when accepted.
 */
data class TimerOutcome(
    val state: TimerState,
    val record: SessionRecord? = null,
    val rejection: Rejection? = null,
) {
    /** True when the command was applied. */
    val accepted: Boolean get() = rejection == null
}
