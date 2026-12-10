package com.elvisgastelum.einkpomodoro.data.settings

/**
 * Immutable snapshot of every user setting. Each property defaults to the decided MVP value,
 * which is what a fresh install or a missing stored key yields.
 *
 * @property workMinutes length of a work session in minutes. Default 25.
 * @property shortBreakMinutes length of a short break in minutes. Default 5.
 * @property longBreakMinutes length of a long break in minutes. Default 15.
 * @property longBreakInterval number of work sessions before a long break. Default 4.
 * @property displayCadence how often the timer display refreshes. Default [DisplayCadence.PerMinute].
 * @property theme color scheme selection. Default [ThemeMode.Light].
 * @property doubleTapAction what a double tap on empty space does. Default [DoubleTapAction.RefreshScreen].
 * @property keepScreenOn whether the screen stays awake while the timer runs. Default false.
 * @property soundEnabled whether a sound plays when a session ends. Default true.
 * @property vibrationEnabled whether the device vibrates when a session ends. Default true.
 * @property fullScreenAlertEnabled whether a full-screen alert shows when a session ends. Default true.
 * @property autoStartEnabled whether the next session starts automatically. Default false.
 * @property lastUsedLabelId Room label id last used, or null when no label has been used yet. Default null.
 * @property onboardingDone whether the user finished onboarding. Default false.
 */
data class Settings(
    val workMinutes: Int = 25,
    val shortBreakMinutes: Int = 5,
    val longBreakMinutes: Int = 15,
    val longBreakInterval: Int = 4,
    val displayCadence: DisplayCadence = DisplayCadence.PerMinute,
    val theme: ThemeMode = ThemeMode.Light,
    val doubleTapAction: DoubleTapAction = DoubleTapAction.DEFAULT,
    val keepScreenOn: Boolean = false,
    val soundEnabled: Boolean = true,
    val vibrationEnabled: Boolean = true,
    val fullScreenAlertEnabled: Boolean = true,
    val autoStartEnabled: Boolean = false,
    val lastUsedLabelId: Long? = null,
    val onboardingDone: Boolean = false,
) {
    companion object {
        /** The settings of a fresh install: every property at its default. */
        val DEFAULT = Settings()
    }
}
