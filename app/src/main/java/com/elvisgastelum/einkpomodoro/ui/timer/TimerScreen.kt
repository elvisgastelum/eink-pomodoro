package com.elvisgastelum.einkpomodoro.ui.timer

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.elvisgastelum.einkpomodoro.di.AppContainer
import com.elvisgastelum.einkpomodoro.ui.navigation.Routes

/**
 * The timer screen (route [Routes.TIMER]): shows the current session and sends commands to the
 * timer service.
 *
 * MVP-34 plugs the label pick into the Start handling in `onCommand` here, and the
 * notifications-denied banner into the `notices` slot of [TimerContent].
 */
@Composable
fun TimerScreen(container: AppContainer, navigate: (route: String) -> Unit) {
    val context = LocalContext.current
    // Lifecycle-aware: a session change made while the app is in the background arrives on return,
    // so its flash runs once where the user can see it.
    val timerFlow = remember(container) { container.timerRepository.state }
    val settingsFlow = remember(container) { container.settingsRepository.settings }
    val state by timerFlow.collectAsStateWithLifecycle(initialValue = null)
    val settings by settingsFlow.collectAsStateWithLifecycle(initialValue = null)
    TimerContent(
        state = state,
        settings = settings,
        clock = container.clock,
        onCommand = { context.startForegroundService(it.intent(context)) },
        navigate = navigate,
    )
}
