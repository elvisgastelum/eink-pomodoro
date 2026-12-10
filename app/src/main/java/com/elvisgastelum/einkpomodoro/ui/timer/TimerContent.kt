package com.elvisgastelum.einkpomodoro.ui.timer

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.elvisgastelum.einkpomodoro.R
import com.elvisgastelum.einkpomodoro.data.settings.DisplayCadence
import com.elvisgastelum.einkpomodoro.data.settings.Settings
import com.elvisgastelum.einkpomodoro.domain.clock.Clock
import com.elvisgastelum.einkpomodoro.domain.timer.Phase
import com.elvisgastelum.einkpomodoro.domain.timer.RunState
import com.elvisgastelum.einkpomodoro.domain.timer.TimerState
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.EinkButton
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.EinkDialog
import com.elvisgastelum.einkpomodoro.ui.designsystem.refresh.FullRefreshFlash
import com.elvisgastelum.einkpomodoro.ui.designsystem.refresh.RefreshController
import com.elvisgastelum.einkpomodoro.ui.designsystem.refresh.rememberRefreshController
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkSpacing
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkTheme
import com.elvisgastelum.einkpomodoro.ui.navigation.Routes
import com.elvisgastelum.einkpomodoro.ui.navigation.SCREEN_TITLE_TAG
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay

/** Test tag of the timer digits. */
internal const val TIMER_DIGITS_TAG = "timer_digits"

/** Test tag of the extra "Last minute" text. */
internal const val TIMER_LAST_MINUTE_TAG = "timer_last_minute"

/** The digits stop growing above this font scale, so they never overflow the screen. */
internal const val MAX_DIGIT_FONT_SCALE = 1.5f

private const val DIGIT_BASE_DP = 64f
private const val DIGIT_LINE_HEIGHT_RATIO = 72f / 64f
private const val MINUTE_MS = 60_000L

// Sentinels for the last session key seen by the flash effect.
private const val KEY_NOT_SEEN = "\u0000not-seen"
private const val KEY_IDLE = "\u0000idle"

/**
 * Stateless body of the timer screen.
 *
 * @param state the timer state, or null while it loads.
 * @param settings the settings, or null while they load. Digits and controls wait for both.
 * @param notices extra banners shown under the title.
 */
@Composable
internal fun TimerContent(
    state: TimerState?,
    settings: Settings?,
    clock: Clock,
    onCommand: (TimerCommand) -> Unit,
    navigate: (String) -> Unit,
    modifier: Modifier = Modifier,
    refreshController: RefreshController = rememberRefreshController(),
    notices: @Composable ColumnScope.() -> Unit = {},
) {
    FlashOnSessionChange(
        loaded = state != null,
        sessionKey = state?.session?.uuid,
        controller = refreshController,
    )
    FullRefreshFlash(refreshController, modifier) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(EinkTheme.colors.background)
                .verticalScroll(rememberScrollState())
                .padding(EinkSpacing.lg),
        ) {
            BasicText(
                text = stringResource(R.string.nav_title_timer),
                modifier = Modifier.testTag(SCREEN_TITLE_TAG),
                style = EinkTheme.typography.headline.copy(color = EinkTheme.colors.content),
            )
            // Navigation sits above the timer so it stays reachable without scrolling.
            EinkButton(
                text = stringResource(R.string.nav_open_settings),
                onClick = { navigate(Routes.SETTINGS) },
                modifier = Modifier.padding(top = EinkSpacing.md),
            )
            EinkButton(
                text = stringResource(R.string.nav_open_labels),
                onClick = { navigate(Routes.LABELS) },
                modifier = Modifier.padding(top = EinkSpacing.md),
            )
            EinkButton(
                text = stringResource(R.string.nav_open_stats),
                onClick = { navigate(Routes.STATS) },
                modifier = Modifier.padding(top = EinkSpacing.md),
            )
            notices()
            // Waits for both stored values, so the first drawn digits are already the right ones.
            if (state != null && settings != null) {
                TimerBody(state, settings, clock, onCommand, refreshController)
            }
        }
    }
}

@Composable
private fun TimerBody(
    state: TimerState,
    settings: Settings,
    clock: Clock,
    onCommand: (TimerCommand) -> Unit,
    refreshController: RefreshController,
) {
    val content = EinkTheme.colors.content
    val session = state.session
    val run = session?.run
    val cadence = settings.displayCadence
    val idleMs = plannedMinutes(settings, state.nextPhase) * MINUTE_MS
    val readout by rememberTimerReadout(run, idleMs, cadence, clock)

    val phaseName = when (session?.phase ?: state.nextPhase) {
        Phase.WORK -> stringResource(R.string.timer_phase_work)
        Phase.SHORT_BREAK -> stringResource(R.string.timer_phase_short_break)
        Phase.LONG_BREAK -> stringResource(R.string.timer_phase_long_break)
    }
    val status = when (run) {
        null -> stringResource(R.string.timer_status_ready)
        is RunState.Running -> stringResource(R.string.timer_status_running)
        is RunState.Paused -> stringResource(R.string.timer_status_paused)
    }
    BasicText(
        text = phaseName,
        modifier = Modifier.padding(top = EinkSpacing.lg),
        style = EinkTheme.typography.title.copy(color = content),
    )
    BasicText(
        text = status,
        modifier = Modifier.padding(top = EinkSpacing.xs),
        style = EinkTheme.typography.body.copy(color = content),
    )

    val description = when {
        cadence == DisplayCadence.PerMinute && readout.lastMinute ->
            stringResource(R.string.timer_less_than_minute_left)
        cadence == DisplayCadence.PerMinute ->
            pluralStringResource(R.plurals.timer_minutes_left, readout.minutes, readout.minutes)
        else -> stringResource(R.string.timer_time_left_seconds, readout.minutes, readout.seconds)
    }
    val density = LocalDensity.current
    val size = with(density) {
        (DIGIT_BASE_DP * minOf(density.fontScale, MAX_DIGIT_FONT_SCALE)).dp.toSp()
    }
    BasicText(
        text = readout.digits,
        modifier = Modifier
            .padding(top = EinkSpacing.md)
            .testTag(TIMER_DIGITS_TAG)
            .semantics { contentDescription = description },
        style = EinkTheme.typography.display.copy(
            color = content,
            fontSize = size,
            lineHeight = size * DIGIT_LINE_HEIGHT_RATIO,
            textAlign = TextAlign.Start,
        ),
        maxLines = 1,
        softWrap = false,
    )
    if (cadence == DisplayCadence.PerMinute && readout.lastMinute) {
        BasicText(
            text = stringResource(R.string.timer_last_minute),
            modifier = Modifier.testTag(TIMER_LAST_MINUTE_TAG),
            style = EinkTheme.typography.title.copy(color = content),
        )
    }

    var confirmReset by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(session == null) { if (session == null) confirmReset = false }

    when (run) {
        null -> Control(R.string.timer_start) { onCommand(TimerCommand.Start) }
        is RunState.Running -> Control(R.string.timer_pause) { onCommand(TimerCommand.Pause) }
        is RunState.Paused -> Control(R.string.timer_resume) { onCommand(TimerCommand.Resume) }
    }
    if (run != null) {
        Control(R.string.timer_skip) { onCommand(TimerCommand.Skip) }
        Control(R.string.timer_reset) { confirmReset = true }
    }
    Control(R.string.timer_clean_screen) { refreshController.request() }

    if (confirmReset && session != null) {
        EinkDialog(
            onDismissRequest = { confirmReset = false },
            title = stringResource(R.string.timer_reset_title),
            confirmText = stringResource(R.string.timer_reset_confirm),
            onConfirm = {
                confirmReset = false
                onCommand(TimerCommand.Reset)
            },
        ) {
            BasicText(
                text = stringResource(R.string.timer_reset_body),
                style = EinkTheme.typography.body.copy(color = content),
            )
        }
    }
}

@Composable
private fun Control(textRes: Int, onClick: () -> Unit) {
    EinkButton(
        text = stringResource(textRes),
        onClick = onClick,
        modifier = Modifier.padding(top = EinkSpacing.md),
    )
}

private fun plannedMinutes(settings: Settings, phase: Phase): Int = when (phase) {
    Phase.WORK -> settings.workMinutes
    Phase.SHORT_BREAK -> settings.shortBreakMinutes
    Phase.LONG_BREAK -> settings.longBreakMinutes
}

private fun remainingMs(run: RunState?, idleMs: Long, clock: Clock): Long = when (run) {
    is RunState.Running -> run.deadline.remaining(clock)
    is RunState.Paused -> run.remainingMs
    null -> idleMs
}

/**
 * The readout for the timer, recomputed from [clock] only when the displayed value is due to
 * change. The returned state holds the readout, so readers recompose only when it changes: once
 * a minute in per-minute mode. Nothing ticks while paused, idle or in the background, and ticking
 * ends at zero.
 */
@Composable
internal fun rememberTimerReadout(
    run: RunState?,
    idleMs: Long,
    cadence: DisplayCadence,
    clock: Clock,
): State<TimerReadout> {
    val readout = remember(run, idleMs, cadence, clock) {
        mutableStateOf(timerReadout(remainingMs(run, idleMs, clock), cadence))
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(run, idleMs, cadence, clock, lifecycle) {
        if (run !is RunState.Running) return@LaunchedEffect
        // Ticks only while started. Each start recomputes from the stored end time first, so the
        // value is current on return to the app even if the device slept through a scheduled wake.
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                val remaining = remainingMs(run, idleMs, clock)
                readout.value = timerReadout(remaining, cadence)
                delay(nextRedrawDelayMs(remaining, cadence) ?: break)
            }
        }
    }
    return readout
}

/**
 * Flashes the screen once per session change. The first loaded value is only recorded, so first
 * load, recreation and returning to the app do not flash; pause and resume keep the same key.
 */
@Composable
private fun FlashOnSessionChange(loaded: Boolean, sessionKey: String?, controller: RefreshController) {
    var lastKey by rememberSaveable { mutableStateOf(KEY_NOT_SEEN) }
    val key = sessionKey ?: KEY_IDLE
    LaunchedEffect(loaded, key) {
        if (!loaded) return@LaunchedEffect
        if (lastKey != KEY_NOT_SEEN && lastKey != key) controller.request()
        lastKey = key
    }
}
