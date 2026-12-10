package com.elvisgastelum.einkpomodoro.data.settings

/** How often the timer display refreshes, chosen to limit e-ink redraws. */
enum class DisplayCadence {
    /** Refresh once per minute. This is the default. */
    PerMinute,

    /** Refresh once per second. */
    PerSecond,
}
