package com.elvisgastelum.einkpomodoro.ui.timer

import com.elvisgastelum.einkpomodoro.data.settings.DisplayCadence

private const val MINUTE_MS = 60_000L
private const val SECOND_MS = 1_000L

/** What the timer screen shows for a remaining time. */
internal data class TimerReadout(
    val digits: String,
    val minutes: Int,
    val seconds: Int,
    val lastMinute: Boolean,
)

/**
 * Builds the readout for [remainingMs]; negative values count as zero.
 * Per-minute mode shows whole minutes only, so it redraws once per minute boundary.
 * Recompute from the stored end time on each wake instead of counting ticks.
 */
internal fun timerReadout(remainingMs: Long, cadence: DisplayCadence): TimerReadout {
    val ms = remainingMs.coerceAtLeast(0L)
    val lastMinute = ms in 1..MINUTE_MS
    return when (cadence) {
        DisplayCadence.PerMinute -> {
            val minutes = ((ms + MINUTE_MS - 1) / MINUTE_MS).toInt()
            TimerReadout(minutes.toString().padStart(2, '0'), minutes, 0, lastMinute)
        }
        DisplayCadence.PerSecond -> {
            val totalSeconds = ((ms + SECOND_MS - 1) / SECOND_MS).toInt()
            val minutes = totalSeconds / 60
            val seconds = totalSeconds % 60
            val digits = minutes.toString().padStart(2, '0') + ":" +
                seconds.toString().padStart(2, '0')
            TimerReadout(digits, minutes, seconds, lastMinute)
        }
    }
}

/**
 * Milliseconds until the displayed value next changes, or null when no redraw is needed
 * because [remainingMs] is zero or less.
 */
internal fun nextRedrawDelayMs(remainingMs: Long, cadence: DisplayCadence): Long? {
    if (remainingMs <= 0L) return null
    val unit = when (cadence) {
        DisplayCadence.PerMinute -> MINUTE_MS
        DisplayCadence.PerSecond -> SECOND_MS
    }
    val rest = remainingMs % unit
    return if (rest == 0L) unit else rest
}
