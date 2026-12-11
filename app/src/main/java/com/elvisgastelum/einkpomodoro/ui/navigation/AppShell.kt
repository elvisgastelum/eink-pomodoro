package com.elvisgastelum.einkpomodoro.ui.navigation

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import com.elvisgastelum.einkpomodoro.data.settings.Settings
import com.elvisgastelum.einkpomodoro.data.settings.ThemeMode
import com.elvisgastelum.einkpomodoro.di.AppContainer
import com.elvisgastelum.einkpomodoro.domain.timer.RunState
import com.elvisgastelum.einkpomodoro.domain.timer.TimerState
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
 * The insets no screen content or touch target may sit under: the status and navigation bars and
 * any display cutout.
 */
private val SafeAreaInsets: WindowInsets
    @Composable get() = WindowInsets.systemBars.union(WindowInsets.displayCutout)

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
        val timerShortcuts = remember { TimerShortcuts() }
        // The single app-wide flash host; screens request flashes through LocalRefreshController.
        FullRefreshFlash(refreshController, Modifier.fillMaxSize()) {
            CompositionLocalProvider(LocalTimerShortcuts provides timerShortcuts) {
                DoubleTapHost(
                    onDoubleTap = doubleTapHandler(
                        settings.doubleTapAction,
                        navigator.current,
                        navigator::navigate,
                        { refreshController.request() },
                        timerShortcuts,
                    ),
                    modifier = Modifier
                        .fillMaxSize()
                        .background(EinkTheme.colors.background)
                        .testTag(APP_SHELL_TAG)
                        .windowInsetsPadding(SafeAreaInsets),
                ) {
                    when (navigator.current) {
                        Routes.TIMER -> TimerScreen(container, navigator::navigate)
                        Routes.ONBOARDING -> OnboardingScreen(container, navigator::navigate)
                        Routes.SETTINGS -> SettingsScreen(container, navigator::navigate)
                        Routes.LABELS -> LabelsScreen(container, navigator::navigate)
                        Routes.STATS -> StatsScreen(container, navigator::navigate)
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
