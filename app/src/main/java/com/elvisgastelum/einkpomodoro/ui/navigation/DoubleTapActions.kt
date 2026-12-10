package com.elvisgastelum.einkpomodoro.ui.navigation

import com.elvisgastelum.einkpomodoro.data.settings.DoubleTapAction

/**
 * The handler for a double tap on empty space, or null when a double tap does nothing there.
 *
 * - [DoubleTapAction.Off] does nothing on any route.
 * - On [Routes.ONBOARDING] only [DoubleTapAction.RefreshScreen] works, so a double tap never skips
 *   onboarding.
 * - [DoubleTapAction.RefreshScreen] calls [refresh].
 * - [DoubleTapAction.StartPauseTimer] and [DoubleTapAction.SkipToNextSession] open the timer with
 *   [navigate] and then post [TimerShortcut.StartPause] or [TimerShortcut.Skip] on [timerShortcuts];
 *   the timer screen runs them like its buttons, so a work session still opens the label pick.
 * - [DoubleTapAction.OpenStats], [DoubleTapAction.OpenLabels] and [DoubleTapAction.OpenSettings]
 *   navigate to that screen.
 */
internal fun doubleTapHandler(
    action: DoubleTapAction,
    route: String,
    navigate: (String) -> Unit,
    refresh: () -> Unit,
    timerShortcuts: TimerShortcuts,
): (() -> Unit)? {
    if (action == DoubleTapAction.Off) return null
    if (route == Routes.ONBOARDING && action != DoubleTapAction.RefreshScreen) return null
    return when (action) {
        DoubleTapAction.Off -> null
        DoubleTapAction.RefreshScreen -> refresh
        DoubleTapAction.StartPauseTimer -> {
            {
                navigate(Routes.TIMER)
                timerShortcuts.request(TimerShortcut.StartPause)
            }
        }
        DoubleTapAction.SkipToNextSession -> {
            {
                navigate(Routes.TIMER)
                timerShortcuts.request(TimerShortcut.Skip)
            }
        }
        DoubleTapAction.OpenStats -> { { navigate(Routes.STATS) } }
        DoubleTapAction.OpenLabels -> { { navigate(Routes.LABELS) } }
        DoubleTapAction.OpenSettings -> { { navigate(Routes.SETTINGS) } }
    }
}
