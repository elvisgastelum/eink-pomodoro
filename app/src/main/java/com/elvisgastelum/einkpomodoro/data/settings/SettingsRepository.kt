package com.elvisgastelum.einkpomodoro.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** Name of the Preferences DataStore file that holds user settings. Timer state lives in a separate store. */
const val SETTINGS_DATASTORE_NAME = "settings"

/**
 * Replaces an unreadable (corrupt) settings file with empty preferences, so every setting reads
 * as its default and later writes succeed instead of failing forever.
 */
internal val settingsCorruptionHandler: ReplaceFileCorruptionHandler<Preferences> =
    ReplaceFileCorruptionHandler { emptyPreferences() }

/**
 * The single per-process settings DataStore, backed by the [SETTINGS_DATASTORE_NAME] file.
 * Kept separate from any timer-state store. A corrupt file is reset via [settingsCorruptionHandler].
 */
internal val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = SETTINGS_DATASTORE_NAME,
    corruptionHandler = settingsCorruptionHandler,
)

/**
 * Persists every user setting in a Preferences [DataStore].
 *
 * Missing keys read as the defaults in [Settings.DEFAULT]. Setters write atomically through
 * [DataStore.edit] and propagate any write [IOException] to the caller.
 *
 * @param dataStore the store to read and write settings in.
 */
class SettingsRepository(private val dataStore: DataStore<Preferences>) {

    /**
     * Creates a repository over the process-wide settings store (the [SETTINGS_DATASTORE_NAME] file).
     *
     * @param context any context; its application context is used.
     */
    constructor(context: Context) : this(context.applicationContext.settingsDataStore)

    /**
     * Current settings, re-emitted on every change and never repeating an equal value.
     * Missing keys and stored enum names or keys that no longer match yield that field's default.
     * After an [IOException] while reading, the flow emits the defaults once and then completes
     * (no further emissions); other exceptions are rethrown.
     */
    val settings: Flow<Settings> = dataStore.data
        .catch { e ->
            if (e is IOException) emit(emptyPreferences()) else throw e
        }
        .map { it.toSettings() }
        .distinctUntilChanged()

    /**
     * Sets the work session length.
     * @throws IllegalArgumentException if [value] is not positive.
     */
    suspend fun setWorkMinutes(value: Int) {
        require(value > 0) { "workMinutes must be > 0" }
        dataStore.edit { it[Keys.WORK_MINUTES] = value }
    }

    /**
     * Sets the short break length.
     * @throws IllegalArgumentException if [value] is not positive.
     */
    suspend fun setShortBreakMinutes(value: Int) {
        require(value > 0) { "shortBreakMinutes must be > 0" }
        dataStore.edit { it[Keys.SHORT_BREAK_MINUTES] = value }
    }

    /**
     * Sets the long break length.
     * @throws IllegalArgumentException if [value] is not positive.
     */
    suspend fun setLongBreakMinutes(value: Int) {
        require(value > 0) { "longBreakMinutes must be > 0" }
        dataStore.edit { it[Keys.LONG_BREAK_MINUTES] = value }
    }

    /**
     * Sets how many work sessions precede a long break.
     * @throws IllegalArgumentException if [value] is not positive.
     */
    suspend fun setLongBreakInterval(value: Int) {
        require(value > 0) { "longBreakInterval must be > 0" }
        dataStore.edit { it[Keys.LONG_BREAK_INTERVAL] = value }
    }

    /** Sets the display refresh cadence, stored by enum name. */
    suspend fun setDisplayCadence(value: DisplayCadence) {
        dataStore.edit { it[Keys.DISPLAY_CADENCE] = value.name }
    }

    /** Sets the theme mode, stored by enum name. */
    suspend fun setTheme(value: ThemeMode) {
        dataStore.edit { it[Keys.THEME] = value.name }
    }

    /** Sets the double-tap action, stored by its stable [DoubleTapAction.key]. */
    suspend fun setDoubleTapAction(value: DoubleTapAction) {
        dataStore.edit { it[Keys.DOUBLE_TAP_ACTION] = value.key }
    }

    /** Sets whether the screen stays on while the timer runs. */
    suspend fun setKeepScreenOn(value: Boolean) {
        dataStore.edit { it[Keys.KEEP_SCREEN_ON] = value }
    }

    /** Sets whether a sound plays when a session ends. */
    suspend fun setSoundEnabled(value: Boolean) {
        dataStore.edit { it[Keys.SOUND_ENABLED] = value }
    }

    /** Sets whether the device vibrates when a session ends. */
    suspend fun setVibrationEnabled(value: Boolean) {
        dataStore.edit { it[Keys.VIBRATION_ENABLED] = value }
    }

    /** Sets whether a full-screen alert shows when a session ends. */
    suspend fun setFullScreenAlertEnabled(value: Boolean) {
        dataStore.edit { it[Keys.FULL_SCREEN_ALERT_ENABLED] = value }
    }

    /** Sets whether the next session starts automatically. */
    suspend fun setAutoStartEnabled(value: Boolean) {
        dataStore.edit { it[Keys.AUTO_START_ENABLED] = value }
    }

    /** Sets the last used Room label id; null removes the stored key, meaning no label used yet. */
    suspend fun setLastUsedLabelId(value: Long?) {
        dataStore.edit {
            if (value == null) it.remove(Keys.LAST_USED_LABEL_ID) else it[Keys.LAST_USED_LABEL_ID] = value
        }
    }

    /** Sets whether onboarding is finished. */
    suspend fun setOnboardingDone(value: Boolean) {
        dataStore.edit { it[Keys.ONBOARDING_DONE] = value }
    }

    private fun Preferences.toSettings(): Settings {
        val d = Settings.DEFAULT
        return Settings(
            workMinutes = this[Keys.WORK_MINUTES] ?: d.workMinutes,
            shortBreakMinutes = this[Keys.SHORT_BREAK_MINUTES] ?: d.shortBreakMinutes,
            longBreakMinutes = this[Keys.LONG_BREAK_MINUTES] ?: d.longBreakMinutes,
            longBreakInterval = this[Keys.LONG_BREAK_INTERVAL] ?: d.longBreakInterval,
            displayCadence = DisplayCadence.entries.firstOrNull { it.name == this[Keys.DISPLAY_CADENCE] }
                ?: d.displayCadence,
            theme = ThemeMode.entries.firstOrNull { it.name == this[Keys.THEME] } ?: d.theme,
            doubleTapAction = DoubleTapAction.fromKey(this[Keys.DOUBLE_TAP_ACTION]),
            keepScreenOn = this[Keys.KEEP_SCREEN_ON] ?: d.keepScreenOn,
            soundEnabled = this[Keys.SOUND_ENABLED] ?: d.soundEnabled,
            vibrationEnabled = this[Keys.VIBRATION_ENABLED] ?: d.vibrationEnabled,
            fullScreenAlertEnabled = this[Keys.FULL_SCREEN_ALERT_ENABLED] ?: d.fullScreenAlertEnabled,
            autoStartEnabled = this[Keys.AUTO_START_ENABLED] ?: d.autoStartEnabled,
            lastUsedLabelId = this[Keys.LAST_USED_LABEL_ID],
            onboardingDone = this[Keys.ONBOARDING_DONE] ?: d.onboardingDone,
        )
    }

    /** Stable on-disk key names; renaming one discards users' stored value. */
    private object Keys {
        val WORK_MINUTES = intPreferencesKey("work_minutes")
        val SHORT_BREAK_MINUTES = intPreferencesKey("short_break_minutes")
        val LONG_BREAK_MINUTES = intPreferencesKey("long_break_minutes")
        val LONG_BREAK_INTERVAL = intPreferencesKey("long_break_interval")
        val DISPLAY_CADENCE = stringPreferencesKey("display_cadence")
        val THEME = stringPreferencesKey("theme")
        val DOUBLE_TAP_ACTION = stringPreferencesKey("double_tap_action")
        val KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")
        val SOUND_ENABLED = booleanPreferencesKey("sound_enabled")
        val VIBRATION_ENABLED = booleanPreferencesKey("vibration_enabled")
        val FULL_SCREEN_ALERT_ENABLED = booleanPreferencesKey("full_screen_alert_enabled")
        val AUTO_START_ENABLED = booleanPreferencesKey("auto_start_enabled")
        val LAST_USED_LABEL_ID = longPreferencesKey("last_used_label_id")
        val ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")
    }
}
