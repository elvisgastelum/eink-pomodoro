package com.elvisgastelum.einkpomodoro.ui.navigation

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import com.elvisgastelum.einkpomodoro.data.settings.Settings
import com.elvisgastelum.einkpomodoro.data.settings.ThemeMode
import com.elvisgastelum.einkpomodoro.di.AppContainer
import com.elvisgastelum.einkpomodoro.domain.timer.RunState
import com.elvisgastelum.einkpomodoro.domain.timer.TimerState
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.LocalEinkPageKeyRouter
import com.elvisgastelum.einkpomodoro.ui.designsystem.layout.SafeAreaInsets
import com.elvisgastelum.einkpomodoro.ui.designsystem.refresh.FullRefreshFlash
import com.elvisgastelum.einkpomodoro.ui.designsystem.refresh.RefreshController
import com.elvisgastelum.einkpomodoro.ui.designsystem.refresh.rememberRefreshController
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkTheme
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkThemeMode
import com.elvisgastelum.einkpomodoro.ui.labels.LabelsScreen
import com.elvisgastelum.einkpomodoro.ui.onboarding.OnboardingScreen
import com.elvisgastelum.einkpomodoro.ui.settings.SettingsScreen
import com.elvisgastelum.einkpomodoro.ui.stats.StatsScreen
import com.elvisgastelum.einkpomodoro.ui.timer.TimerScreen

/** Test tag of the shell's root box. */
const val APP_SHELL_TAG = "app_shell"

/** Maps the stored theme choice to the design-system theme mode. */
fun ThemeMode.toEinkThemeMode(): EinkThemeMode = when (this) {
    ThemeMode.Light -> EinkThemeMode.Light
    ThemeMode.Dark -> EinkThemeMode.Dark
    ThemeMode.FollowSystem -> EinkThemeMode.FollowSystem
}

/**
 * True when the screen must stay on. The ticket says "only when on" and [Settings.keepScreenOn]
 * says "while the timer runs"; both must hold, so the setting must be on and the timer running.
 */
fun shouldKeepScreenOn(settings: Settings, timer: TimerState?): Boolean =
    settings.keepScreenOn && timer?.session?.run is RunState.Running

/**
 * The app's root: themes the screens and routes between them. Renders nothing until the stored
 * settings load, so a first run never flashes the timer.
 */
@Composable
fun AppShell(container: AppContainer) {
    val settings = container.settingsRepository.settings.collectAsState(initial = null).value
    val timer = container.timerRepository.state.collectAsState(initial = null).value
    if (settings != null) {
        AppShellContent(container, settings, shouldKeepScreenOn(settings, timer))
    }
}

/**
 * The shell for loaded [settings]; [keepScreenOn] is applied to the window. It hosts the one
 * app-wide full-refresh flash and runs [Settings.doubleTapAction] on a double tap on empty space.
 *
 * The app draws edge to edge: the background fills the whole window, and the full-refresh flash
 * covers it all, while every screen and the double-tap area are padded once, here, by
 * [SafeAreaInsets]. That padding consumes those insets, so a screen's `imePadding` adds only the
 * part of the keyboard above the navigation bar. Dialogs are separate windows that keep the
 * platform's default fit inside the system bars and cutout.
 *
 * On the screens in [SCREENS_PANEL_ROUTES] a right-to-left swipe opens the [ScreensPanel] over the
 * screen, inside the same padding; Back or a left-to-right swipe closes it. The swipe may start
 * anywhere on the screen, so it works when started a little inside the right edge, where gesture
 * navigation keeps its own Back swipe. TalkBack can't perform the swipe, so each of those screens
 * offers a "Go to" accessibility action that opens the panel; on a keyboard Ctrl+G, or the Menu key
 * where there is one, opens and closes it, also with nothing focused (see [ScreensPanelKeyRouter]).
 * The screen stays composed underneath, hidden from accessibility, keyboard focus and the volume
 * keys, so closing returns to the same page. Moving to another screen through the panel or a double
 * tap closes it. Onboarding has no panel.
 *
 * @param refreshController the app-wide flash controller; tests pass their own.
 */
@Composable
fun AppShellContent(
    container: AppContainer,
    settings: Settings,
    keepScreenOn: Boolean,
    refreshController: RefreshController = rememberRefreshController(),
) {
    EinkTheme(mode = settings.theme.toEinkThemeMode()) {
        KeepScreenOnEffect(keepScreenOn)
        val navigator = rememberAppNavigator(startRouteFor(settings))
        BackHandler(enabled = navigator.canGoBack) { navigator.back() }
        val panelOpen = rememberSaveable { mutableStateOf(false) }
        val panelAllowed = navigator.current in SCREENS_PANEL_ROUTES
        val showPanel = panelOpen.value && panelAllowed
        // Registered after the navigator's handler, so Back closes the open panel first.
        BackHandler(enabled = showPanel) { panelOpen.value = false }
        val goTo: (String) -> Unit = { route ->
            panelOpen.value = false
            navigator.navigate(route)
        }
        val openPanel = remember(panelOpen) { { panelOpen.value = true } }
        val panelKeyRouter = LocalScreensPanelKeyRouter.current
        if (panelAllowed && panelKeyRouter != null) {
            DisposableEffect(panelKeyRouter, panelOpen) {
                val toggle = { panelOpen.value = !panelOpen.value }
                panelKeyRouter.register(toggle)
                onDispose { panelKeyRouter.unregister(toggle) }
            }
        }
        val timerShortcuts = remember { TimerShortcuts() }
        // The single app-wide flash host; screens request flashes through LocalRefreshController.
        FullRefreshFlash(refreshController, Modifier.fillMaxSize()) {
            CompositionLocalProvider(LocalTimerShortcuts provides timerShortcuts) {
                DoubleTapHost(
                    onDoubleTap = doubleTapHandler(
                        settings.doubleTapAction,
                        navigator.current,
                        goTo,
                        { refreshController.request() },
                        timerShortcuts,
                    ),
                    modifier = Modifier
                        .fillMaxSize()
                        .background(EinkTheme.colors.background)
                        .testTag(APP_SHELL_TAG)
                        .windowInsetsPadding(SafeAreaInsets)
                        .then(
                            if (panelAllowed) {
                                Modifier.screensPanelSwipe(panelOpen).screensPanelMenuKey(panelOpen)
                            } else {
                                Modifier
                            },
                        ),
                ) {
                    // Under the open panel the screen is hidden from accessibility, focus can't
                    // enter it, and it gets no volume keys; it registers again, as the newest
                    // pager, when the panel closes.
                    val underPanel = if (showPanel) {
                        Modifier
                            .clearAndSetSemantics {}
                            .focusProperties { onEnter = { cancelFocusChange() } }
                            .focusGroup()
                    } else {
                        Modifier
                    }
                    val pageKeyRouter = LocalEinkPageKeyRouter.current
                    Box(Modifier.fillMaxSize().then(underPanel)) {
                        CompositionLocalProvider(
                            LocalEinkPageKeyRouter provides if (showPanel) null else pageKeyRouter,
                        ) {
                            when (navigator.current) {
                                Routes.TIMER -> TimerScreen(container, onOpenScreens = openPanel)
                                Routes.ONBOARDING -> OnboardingScreen(container, navigator::navigate)
                                Routes.SETTINGS ->
                                    SettingsScreen(container, onOpenScreens = openPanel, navigate = navigator::navigate)
                                Routes.LABELS ->
                                    LabelsScreen(container, onOpenScreens = openPanel, navigate = navigator::navigate)
                                Routes.STATS ->
                                    StatsScreen(container, onOpenScreens = openPanel, navigate = navigator::navigate)
                            }
                        }
                    }
                    if (showPanel) {
                        ScreensPanel(
                            current = navigator.current,
                            onGoTo = { route ->
                                if (route == navigator.current) panelOpen.value = false else goTo(route)
                            },
                        )
                    }
                }
            }
        }
    }
}

/** Adds or clears the window's keep-screen-on flag; clears it on leaving. No-op without an Activity. */
@Composable
fun KeepScreenOnEffect(enabled: Boolean) {
    val context = LocalContext.current
    DisposableEffect(enabled) {
        val window = context.findActivity()?.window
        if (enabled) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose { window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }
}

private fun Context.findActivity(): Activity? {
    var current: Context? = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return null
}
