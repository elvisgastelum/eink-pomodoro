package com.elvisgastelum.einkpomodoro.domain.timer

/** An input to [PomodoroStateMachine.reduce]. */
sealed interface TimerCommand {

    /**
     * Start [TimerState.nextPhase] from idle. Work takes the [label] choice: [LabelChoice.Chosen] its
     * id, [LabelChoice.None] no label, [LabelChoice.Default] [defaultLabelId]. Breaks never carry a label.
     * The caller (TimerRepository) resolves [defaultLabelId]; the state machine never reads it from state.
     *
     * @property settings settings to snapshot into the new session.
     * @property label how the label of a work session was picked; ignored for breaks.
     * @property defaultLabelId the usable default label, or null when there is none.
     */
    data class Start(
        val settings: TimerSettings,
        val label: LabelChoice = LabelChoice.Default,
        val defaultLabelId: Long? = null,
    ) : TimerCommand

    /** Freeze a running session. */
    data object Pause : TimerCommand

    /** Continue a paused session. */
    data object Resume : TimerCommand

    /** End the session early, recording it as skipped. */
    data object Skip : TimerCommand

    /** Ask to reset; nothing ends until [ConfirmReset]. */
    data object RequestReset : TimerCommand

    /** Confirm a requested reset, recording the session as reset. */
    data object ConfirmReset : TimerCommand

    /** Withdraw a requested reset. */
    data object CancelReset : TimerCommand

    /**
     * The deadline fired. It is MISSED only when the boot is known to have changed (both boot
     * counts known and different); an unknown boot count is treated as a live completion.
     *
     * @property settings current settings, used only for an auto-started next session.
     * @property serviceAlive whether the timer service is alive to start the next session.
     * @property defaultLabelId label for an auto-started work session, resolved by the caller
     *   (TimerRepository); null means no label.
     */
    data class Complete(
        val settings: TimerSettings,
        val serviceAlive: Boolean,
        val defaultLabelId: Long? = null,
    ) : TimerCommand

    /**
     * Called once after process start or boot with the persisted state. Past the end, a boot not
     * known to be the same (including an unknown boot count) is MISSED, since a power-off cannot be ruled out.
     */
    data object Restore : TimerCommand

    /**
     * Sent after the wall clock changes. Only a running session's `wallEndMs` moves, recomputed from
     * the remaining elapsed time; remaining time is unchanged. Never rejected, and a no-op when idle or paused.
     */
    data object RebaseWallClock : TimerCommand
}
