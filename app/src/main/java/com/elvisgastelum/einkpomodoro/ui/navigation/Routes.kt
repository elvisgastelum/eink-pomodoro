package com.elvisgastelum.einkpomodoro.ui.navigation

/** Test tag of every screen's title node. */
internal const val SCREEN_TITLE_TAG = "screen_title"

/** Route names of the app's screens. [TIMER] is the start destination. */
object Routes {
    /** The timer; home and start destination once onboarding is done. */
    const val TIMER = "timer"

    /** First-run onboarding. */
    const val ONBOARDING = "onboarding"

    /** Settings. */
    const val SETTINGS = "settings"

    /** Label management. */
    const val LABELS = "labels"

    /** Statistics. */
    const val STATS = "stats"

    /** Every valid route. */
    val ALL: List<String> = listOf(TIMER, ONBOARDING, SETTINGS, LABELS, STATS)
}
