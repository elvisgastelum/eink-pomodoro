package com.elvisgastelum.einkpomodoro.data.settings

/**
 * What a double tap on empty space does. Stored and exported by its stable [key], never by enum
 * name or ordinal, so renaming an entry keeps its stored value.
 *
 * @property key stable persisted value of this action.
 */
enum class DoubleTapAction(val key: String) {
    /** Redraws the screen to clear e-ink ghosting. This is the default. */
    RefreshScreen("refresh_screen"),

    /** Starts the timer when paused, or pauses it when running. */
    StartPauseTimer("start_pause_timer"),

    /** Ends the current session and moves to the next one. */
    SkipToNextSession("skip_to_next_session"),

    /** Opens the stats screen. */
    OpenStats("open_stats"),

    /** Opens the labels screen. */
    OpenLabels("open_labels"),

    /** Opens the settings screen. */
    OpenSettings("open_settings"),

    /** A double tap does nothing. */
    Off("off");

    companion object {
        /** The action of a fresh install: [RefreshScreen]. */
        val DEFAULT: DoubleTapAction = RefreshScreen

        /** The action stored under [key], or [DEFAULT] when [key] is null or unknown. */
        fun fromKey(key: String?): DoubleTapAction = entries.firstOrNull { it.key == key } ?: DEFAULT
    }
}
