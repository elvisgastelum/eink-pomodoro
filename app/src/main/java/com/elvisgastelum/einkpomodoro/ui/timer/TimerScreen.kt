package com.elvisgastelum.einkpomodoro.ui.timer

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.elvisgastelum.einkpomodoro.data.db.LabelEntity
import com.elvisgastelum.einkpomodoro.data.settings.Settings
import com.elvisgastelum.einkpomodoro.di.AppContainer
import com.elvisgastelum.einkpomodoro.domain.clock.Clock
import com.elvisgastelum.einkpomodoro.domain.timer.LabelChoice
import com.elvisgastelum.einkpomodoro.domain.timer.Phase
import com.elvisgastelum.einkpomodoro.domain.timer.TimerState
import com.elvisgastelum.einkpomodoro.permissions.PermissionStatus
import com.elvisgastelum.einkpomodoro.permissions.permissionStatus
import com.elvisgastelum.einkpomodoro.service.TimerServiceIntents
import com.elvisgastelum.einkpomodoro.ui.designsystem.refresh.LocalRefreshController
import com.elvisgastelum.einkpomodoro.ui.designsystem.refresh.RefreshController
import com.elvisgastelum.einkpomodoro.ui.navigation.LocalTimerShortcuts
import com.elvisgastelum.einkpomodoro.ui.navigation.Routes
import com.elvisgastelum.einkpomodoro.ui.navigation.commandFor
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf

/**
 * The timer screen (route [Routes.TIMER]): shows the current session and sends commands to the
 * timer service. Before a work session it offers an optional label pick, and it shows a banner
 * while notifications are denied. A Start tap made while the screen is still loading, and shortcut
 * requests from [LocalTimerShortcuts], run through the same path as the buttons once the screen has
 * loaded. The footer names the session's label, archived or not.
 *
 * @param onOpenScreens opens the screens panel; it backs the accessibility action that lets
 *   TalkBack users, who can't swipe the panel open, reach the other screens. Null offers no action.
 */
@Composable
fun TimerScreen(container: AppContainer, onOpenScreens: (() -> Unit)? = null) {
    val context = LocalContext.current
    val timerFlow = remember(container) { container.timerRepository.state }
    val settingsFlow = remember(container) { container.settingsRepository.settings }
    val labelsFlow = remember(container) { container.labelDao.observeActive() }
    val allLabelsFlow = remember(container) { container.labelDao.observeAll() }
    val defaultFlow = remember(container) { container.timerRepository.defaultLabelId }
    val permissions = remember(container) { permissionStatus(container) }
    TimerScreen(
        timerState = timerFlow,
        settings = settingsFlow,
        clock = container.clock,
        onCommand = { context.startForegroundService(it.intent(context)) },
        onOpenScreens = onOpenScreens,
        activeLabels = labelsFlow,
        allLabels = allLabelsFlow,
        defaultLabelId = defaultFlow,
        onStart = { context.startForegroundService(TimerServiceIntents.start(context, it)) },
        permissionStatus = permissions,
    )
}

@Composable
internal fun TimerScreen(
    timerState: Flow<TimerState>,
    settings: Flow<Settings>,
    clock: Clock,
    onCommand: (TimerCommand) -> Unit,
    onOpenScreens: (() -> Unit)? = null,
    refreshController: RefreshController? = LocalRefreshController.current,
    activeLabels: Flow<List<LabelEntity>> = flowOf(emptyList()),
    allLabels: Flow<List<LabelEntity>> = flowOf(emptyList()),
    defaultLabelId: Flow<Long?> = flowOf(null),
    onStart: (LabelChoice) -> Unit = { onCommand(TimerCommand.Start) },
    permissionStatus: PermissionStatus? = null,
) {
    // Lifecycle-aware: a session change made while the app is in the background arrives on return,
    // so its flash runs once where the user can see it.
    val state by timerState.collectAsStateWithLifecycle(initialValue = null)
    val currentSettings by settings.collectAsStateWithLifecycle(initialValue = null)
    // Labels and last-used label are collected together; null until both have loaded.
    val pickFlow = remember(activeLabels, defaultLabelId) {
        combine(activeLabels, defaultLabelId) { active, default -> LabelPickData(active, default) }
    }
    val pickData by pickFlow.collectAsStateWithLifecycle(initialValue = null)
    var showPick by rememberSaveable { mutableStateOf(false) }
    val sessionActive = state?.session != null
    // A session started elsewhere while the dialog is open makes the pick moot.
    LaunchedEffect(sessionActive) { if (sessionActive) showPick = false }

    // A Start tap made before the timer state and labels have loaded; it runs once they have.
    // Plain remember: it leaves with the screen, so it is never replayed on a later visit.
    var startHeld by remember { mutableStateOf(false) }

    val handleCommand: (TimerCommand) -> Unit = { command ->
        val current = state
        val data = pickData
        when {
            command != TimerCommand.Start -> onCommand(command)
            current == null || data == null -> startHeld = true
            current.session == null && current.nextPhase == Phase.WORK && data.active.isNotEmpty() ->
                showPick = true
            // Default makes the service start with the last-used label, which it already checks
            // against archived labels, so breaks and no labels need no pick.
            else -> onStart(LabelChoice.Default)
        }
    }

    // A held Start or a shortcut request waits until the timer state and labels have loaded, so a
    // still-loading label list never skips the pick; it then runs through the same path as the buttons.
    val shortcuts = LocalTimerShortcuts.current
    LaunchedEffect(shortcuts, shortcuts?.requestCount, startHeld, state != null && pickData != null) {
        val currentState = state
        if (currentState == null || pickData == null) return@LaunchedEffect
        if (startHeld) {
            startHeld = false
            handleCommand(TimerCommand.Start)
        }
        val shortcut = shortcuts?.take() ?: return@LaunchedEffect
        shortcut.commandFor(currentState)?.let(handleCommand)
    }
    // A request the screen could not run before leaving is dropped, never replayed on a later visit.
    DisposableEffect(shortcuts) { onDispose { shortcuts?.take() } }

    // Includes archived labels, so a running session keeps showing the name of its label.
    val labels by allLabels.collectAsStateWithLifecycle(initialValue = emptyList())
    val labelName = state?.session?.labelId?.let { id -> labels.firstOrNull { it.id == id }?.name }

    // Collected here, once: the notices slot below may be composed more than once.
    val notificationsDenied = if (permissionStatus != null) collectNotificationsDenied(permissionStatus) else false

    TimerContent(
        state = state,
        settings = currentSettings,
        clock = clock,
        onCommand = handleCommand,
        onOpenScreens = onOpenScreens,
        refreshController = refreshController,
        labelName = labelName,
        notices = { if (notificationsDenied && permissionStatus != null) NotificationsNotice(permissionStatus) },
    )

    val data = pickData
    if (showPick && !sessionActive && data != null) {
        LabelPickDialog(
            data = data,
            onStart = {
                showPick = false
                onStart(it)
            },
            onDismiss = { showPick = false },
        )
    }
}
