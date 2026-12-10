package com.elvisgastelum.einkpomodoro.ui.timer

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.elvisgastelum.einkpomodoro.data.settings.Settings
import com.elvisgastelum.einkpomodoro.di.AppContainer
import com.elvisgastelum.einkpomodoro.domain.clock.Clock
import com.elvisgastelum.einkpomodoro.domain.timer.TimerState
import com.elvisgastelum.einkpomodoro.ui.designsystem.refresh.RefreshController
import com.elvisgastelum.einkpomodoro.ui.designsystem.refresh.rememberRefreshController
import com.elvisgastelum.einkpomodoro.ui.navigation.Routes
import kotlinx.coroutines.flow.Flow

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
    val timerFlow = remember(container) { container.timerRepository.state }
    val settingsFlow = remember(container) { container.settingsRepository.settings }
    TimerScreen(
        timerState = timerFlow,
        settings = settingsFlow,
        clock = container.clock,
        onCommand = { context.startForegroundService(it.intent(context)) },
        navigate = navigate,
    )
}

@Composable
internal fun TimerScreen(
    timerState: Flow<TimerState>,
    settings: Flow<Settings>,
    clock: Clock,
    onCommand: (TimerCommand) -> Unit,
    navigate: (String) -> Unit,
    refreshController: RefreshController = rememberRefreshController(),
) {
    // Lifecycle-aware: a session change made while the app is in the background arrives on return,
    // so its flash runs once where the user can see it.
    val state by timerState.collectAsStateWithLifecycle(initialValue = null)
    val currentSettings by settings.collectAsStateWithLifecycle(initialValue = null)
    TimerContent(
        state = state,
        settings = currentSettings,
        clock = clock,
        onCommand = onCommand,
        navigate = navigate,
        refreshController = refreshController,
    )
}
