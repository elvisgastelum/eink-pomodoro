package com.elvisgastelum.einkpomodoro.ui.settings

import com.elvisgastelum.einkpomodoro.alerts.vibratorCapability
import com.elvisgastelum.einkpomodoro.data.portability.DataTransfer
import com.elvisgastelum.einkpomodoro.data.portability.dataTransfer
import com.elvisgastelum.einkpomodoro.data.settings.DisplayCadence
import com.elvisgastelum.einkpomodoro.data.settings.DoubleTapAction
import com.elvisgastelum.einkpomodoro.data.settings.Settings
import com.elvisgastelum.einkpomodoro.data.settings.SettingsRepository
import com.elvisgastelum.einkpomodoro.data.settings.ThemeMode
import com.elvisgastelum.einkpomodoro.di.AppContainer
import com.elvisgastelum.einkpomodoro.permissions.PermissionStatus
import com.elvisgastelum.einkpomodoro.permissions.permissionStatus
import kotlinx.coroutines.flow.Flow

/**
 * The settings the screen reads and edits. Setters throw [java.io.IOException] when the write
 * fails and [IllegalArgumentException] for a rejected value, like [SettingsRepository].
 */
internal interface SettingsStore {
    val settings: Flow<Settings>

    suspend fun setWorkMinutes(value: Int)
    suspend fun setShortBreakMinutes(value: Int)
    suspend fun setLongBreakMinutes(value: Int)
    suspend fun setLongBreakInterval(value: Int)
    suspend fun setDisplayCadence(value: DisplayCadence)
    suspend fun setTheme(value: ThemeMode)
    suspend fun setDoubleTapAction(value: DoubleTapAction)
    suspend fun setKeepScreenOn(value: Boolean)
    suspend fun setSoundEnabled(value: Boolean)
    suspend fun setVibrationEnabled(value: Boolean)
    suspend fun setFullScreenAlertEnabled(value: Boolean)
    suspend fun setAutoStartEnabled(value: Boolean)
}

/** [SettingsStore] backed by the real [repository]. */
internal class RepositorySettingsStore(private val repository: SettingsRepository) : SettingsStore {
    override val settings: Flow<Settings> = repository.settings

    override suspend fun setWorkMinutes(value: Int) = repository.setWorkMinutes(value)
    override suspend fun setShortBreakMinutes(value: Int) = repository.setShortBreakMinutes(value)
    override suspend fun setLongBreakMinutes(value: Int) = repository.setLongBreakMinutes(value)
    override suspend fun setLongBreakInterval(value: Int) = repository.setLongBreakInterval(value)
    override suspend fun setDisplayCadence(value: DisplayCadence) = repository.setDisplayCadence(value)
    override suspend fun setTheme(value: ThemeMode) = repository.setTheme(value)
    override suspend fun setDoubleTapAction(value: DoubleTapAction) = repository.setDoubleTapAction(value)
    override suspend fun setKeepScreenOn(value: Boolean) = repository.setKeepScreenOn(value)
    override suspend fun setSoundEnabled(value: Boolean) = repository.setSoundEnabled(value)
    override suspend fun setVibrationEnabled(value: Boolean) = repository.setVibrationEnabled(value)
    override suspend fun setFullScreenAlertEnabled(value: Boolean) =
        repository.setFullScreenAlertEnabled(value)
    override suspend fun setAutoStartEnabled(value: Boolean) = repository.setAutoStartEnabled(value)
}

/** Everything the settings screen needs from the app. */
internal class SettingsDependencies(
    val store: SettingsStore,
    val permissionStatus: PermissionStatus,
    val hasVibrator: Boolean,
    val dataTransfer: DataTransfer,
)

/** Builds the settings screen's collaborators from the container's base pieces. */
internal fun settingsDependencies(container: AppContainer): SettingsDependencies = SettingsDependencies(
    store = RepositorySettingsStore(container.settingsRepository),
    permissionStatus = permissionStatus(container),
    hasVibrator = vibratorCapability(container).hasVibrator,
    dataTransfer = dataTransfer(container),
)
