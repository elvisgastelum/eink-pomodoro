package com.elvisgastelum.einkpomodoro.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.elvisgastelum.einkpomodoro.di.AppContainer
import com.elvisgastelum.einkpomodoro.ui.navigation.Routes

/**
 * Settings screen (route [Routes.SETTINGS]): timer lengths, display, alerts and permission status,
 * all written to the settings repository as they change and applied from the next session. Later
 * tickets keep this signature and route.
 */
@Composable
fun SettingsScreen(container: AppContainer, navigate: (route: String) -> Unit) {
    val deps = remember(container) { settingsDependencies(container) }
    SettingsContent(deps.store, deps.permissionStatus, deps.hasVibrator, navigate, deps.dataTransfer)
}
