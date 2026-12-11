package com.elvisgastelum.einkpomodoro.ui.timer

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.elvisgastelum.einkpomodoro.R
import com.elvisgastelum.einkpomodoro.data.settings.DisplayCadence
import com.elvisgastelum.einkpomodoro.data.settings.Settings
import com.elvisgastelum.einkpomodoro.domain.clock.Clock
import com.elvisgastelum.einkpomodoro.domain.timer.Phase
import com.elvisgastelum.einkpomodoro.domain.timer.RunState
import com.elvisgastelum.einkpomodoro.domain.timer.TimerState
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.EinkButton
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.EinkButtonStyle
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.EinkDialog
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.EinkPagedScaffold
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.EinkPagedState
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.rememberEinkPagedState
import com.elvisgastelum.einkpomodoro.ui.designsystem.refresh.LocalRefreshController
import com.elvisgastelum.einkpomodoro.ui.designsystem.refresh.RefreshController
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkSpacing
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkTheme
import com.elvisgastelum.einkpomodoro.ui.navigation.SCREEN_TITLE_TAG
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay

/** Test tag of the timer digits. */
internal const val TIMER_DIGITS_TAG = "timer_digits"

/** Test tag of the extra "Last minute" text. */
internal const val TIMER_LAST_MINUTE_TAG = "timer_last_minute"

/** Test tag of the session line: phase, status and label. */
internal const val TIMER_SESSION_LINE_TAG = "timer_session_line"

/** Test tag of the row of controls: Reset, the main action and Skip. */
internal const val TIMER_CONTROLS_TAG = "timer_controls"

/** The digits stop growing above this font scale, so they never overflow the screen. */
internal const val MAX_DIGIT_FONT_SCALE = 1.5f

private const val MINUTE_MS = 60_000L
private const val MIN_DIGIT_SP = 32

// Sentinels for the last session key seen by the flash effect.
private const val KEY_NOT_SEEN = "\u0000not-seen"
private const val KEY_IDLE = "\u0000idle"

/**
 * Stateless body of the timer screen: an inkOS-style home inside a paged layout, so it never
 * scrolls. The pages hold the title, the clock and the date and battery line at the top; rows that
 * do not fit flow onto more pages. [notices] sit fixed above the pages so they stay visible on every
 * page, unless they would take more than half of the height left for notices and pages; then they
 * are the first row of the first page ([EinkPagedScaffold] holds this rule).
 *
 * A footer at the bottom holds the session line (phase, status and, while a session runs, its
 * label) and under it the controls, centered: Reset, the main action and Skip. The main action is a
 * [EinkButtonStyle.Main] button: Start before a session, Pause while running, Resume while paused.
 * Reset and Skip are plain buttons, disabled before a session starts, so the three keep their
 * places. Each button is as wide as its text; when the three do not fit on one line, they wrap onto
 * more centered lines instead of being clipped. The footer is fixed, on screen on every page, while
 * it takes at most half of the height and leaves the notices room to show whole; a large font on a
 * short screen breaks that, and then the session line and the controls become the last rows of the
 * pages, after the meta line ([EinkPagedScaffold] holds this rule too). A session change brings the
 * user back to the first page.
 *
 * The home has no buttons for other screens or for a clean screen: the shell's right-to-left swipe
 * opens the screens panel and a double tap on empty space runs the double-tap action. TalkBack
 * can't perform that swipe, so the title and the clock carry an accessibility action, named like
 * the panel, that calls [onOpenScreens].
 *
 * @param state the timer state, or null while it loads.
 * @param settings the settings, or null while they load. The clock and the footer wait for both.
 * @param onOpenScreens opens the screens panel; null when there is none, then no action is offered.
 * @param refreshController requests flashes from the app-wide host; null outside a host, then
 *   requests are skipped.
 * @param labelName name of the running session's label, shown in the footer; null for none.
 * @param batteryLevel source of the battery charge for the meta line.
 * @param notices extra banners. They sit fixed above the pages, visible on every page, when they take
 *   at most half of the height available to notices and pages; otherwise they are the first row of
 *   the first page, before the title. The slot is composed more than once (hidden copies measure
 *   it), so its content must be stateless and safe to run several times: no dialogs or one-shot
 *   effects.
 */
@Composable
internal fun TimerContent(
    state: TimerState?,
    settings: Settings?,
    clock: Clock,
    onCommand: (TimerCommand) -> Unit,
    modifier: Modifier = Modifier,
    onOpenScreens: (() -> Unit)? = null,
    refreshController: RefreshController? = LocalRefreshController.current,
    labelName: String? = null,
    batteryLevel: BatteryLevelSource = rememberBatteryLevelSource(),
    notices: @Composable ColumnScope.() -> Unit = {},
) {
    val pagedState = rememberEinkPagedState()
    FlashOnSessionChange(
        loaded = state != null,
        sessionKey = state?.session?.uuid,
        controller = refreshController,
        pagedState = pagedState,
    )
    val content = EinkTheme.colors.content
    val typography = EinkTheme.typography
    val session = state?.session
    val run = session?.run
    // Waits for both stored values, so the first drawn digits are already the right ones.
    val loaded = state != null && settings != null
    val cadence = settings?.displayCadence ?: DisplayCadence.PerMinute
    val idleMs = if (state != null && settings != null) {
        plannedMinutes(settings, state.nextPhase) * MINUTE_MS
    } else {
        0L
    }
    val readoutState: State<TimerReadout>? =
        if (loaded) rememberTimerReadout(run, idleMs, cadence, clock) else null
    val meta by rememberHomeMeta(clock, batteryLevel)

    var confirmReset by rememberSaveable { mutableStateOf(false) }
    // Only a loaded state without a session closes the dialog; the not-yet-loaded null state must not.
    val sessionEnded = state != null && state.session == null
    LaunchedEffect(sessionEnded) { if (sessionEnded) confirmReset = false }

    val openScreens = Modifier.openScreensAction(stringResource(R.string.nav_panel_title), onOpenScreens)

    EinkPagedScaffold(
        modifier = modifier
            .fillMaxSize()
            .background(EinkTheme.colors.background)
            .padding(EinkSpacing.lg),
        state = pagedState,
        rowSpacing = EinkSpacing.xs,
        notices = { row("notices") { Column(Modifier.fillMaxWidth()) { notices() } } },
        footer = if (state != null && settings != null) {
            {
                row("session_line") { SessionLine(state, labelName) }
                row("controls") { HomeControls(run, onCommand, onReset = { confirmReset = true }) }
            }
        } else {
            null
        },
    ) {
        section("home") {
            row("title") {
                BasicText(
                    text = stringResource(R.string.nav_title_timer),
                    modifier = Modifier.testTag(SCREEN_TITLE_TAG).semantics { heading() }.then(openScreens),
                    style = typography.meta.copy(color = content),
                )
            }
            if (readoutState != null) {
                row("clock") { ClockDigits(readoutState.value, cadence, openScreens) }
            }
            if (readoutState != null && cadence == DisplayCadence.PerMinute &&
                readoutState.value.lastMinute
            ) {
                row("last_minute") {
                    BasicText(
                        text = stringResource(R.string.timer_last_minute),
                        modifier = Modifier.testTag(TIMER_LAST_MINUTE_TAG),
                        style = typography.meta.copy(color = content),
                    )
                }
            }
            row("meta") {
                BasicText(
                    text = meta,
                    style = typography.meta.copy(color = content),
                )
            }
        }
    }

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
                style = typography.body.copy(color = content),
            )
        }
    }
}

/**
 * Adds the accessibility action [label] (the panel's title) that calls [onOpenScreens], or nothing
 * when [onOpenScreens] is null.
 */
private fun Modifier.openScreensAction(label: String, onOpenScreens: (() -> Unit)?): Modifier =
    if (onOpenScreens == null) {
        this
    } else {
        semantics { customActions = listOf(CustomAccessibilityAction(label) { onOpenScreens(); true }) }
    }

/**
 * The remaining time in the inkOS clock style. Its size stops growing above
 * [MAX_DIGIT_FONT_SCALE] and shrinks to fit the width, so "25:00" is never clipped.
 */
@Composable
private fun ClockDigits(readout: TimerReadout, cadence: DisplayCadence, modifier: Modifier = Modifier) {
    val description = when {
        cadence == DisplayCadence.PerMinute && readout.lastMinute ->
            stringResource(R.string.timer_less_than_minute_left)
        cadence == DisplayCadence.PerMinute ->
            pluralStringResource(R.plurals.timer_minutes_left, readout.minutes, readout.minutes)
        else -> stringResource(R.string.timer_time_left_seconds, readout.minutes, readout.seconds)
    }
    val clock = EinkTheme.typography.clock
    val density = LocalDensity.current
    val size = with(density) {
        (clock.fontSize.value * minOf(density.fontScale, MAX_DIGIT_FONT_SCALE)).dp.toSp()
    }
    BasicText(
        text = readout.digits,
        modifier = modifier
            .testTag(TIMER_DIGITS_TAG)
            .semantics { contentDescription = description },
        style = clock.copy(
            color = EinkTheme.colors.content,
            fontSize = size,
            lineHeight = (clock.lineHeight.value / clock.fontSize.value).em,
            textAlign = TextAlign.Start,
        ),
        maxLines = 1,
        softWrap = false,
        autoSize = TextAutoSize.StepBased(minFontSize = MIN_DIGIT_SP.sp, maxFontSize = size),
    )
}

/**
 * Phase, status and, while a session runs, its label, centered and wrapping onto more lines when
 * they do not fit. Each part is its own text node, so each can be found and read on its own.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SessionLine(state: TimerState, labelName: String?) {
    val style = EinkTheme.typography.meta.copy(color = EinkTheme.colors.content)
    val session = state.session
    val phaseName = when (session?.phase ?: state.nextPhase) {
        Phase.WORK -> stringResource(R.string.timer_phase_work)
        Phase.SHORT_BREAK -> stringResource(R.string.timer_phase_short_break)
        Phase.LONG_BREAK -> stringResource(R.string.timer_phase_long_break)
    }
    val status = when (session?.run) {
        null -> stringResource(R.string.timer_status_ready)
        is RunState.Running -> stringResource(R.string.timer_status_running)
        is RunState.Paused -> stringResource(R.string.timer_status_paused)
    }
    FlowRow(
        modifier = Modifier.fillMaxWidth().padding(top = EinkSpacing.sm).testTag(TIMER_SESSION_LINE_TAG),
        horizontalArrangement = Arrangement.Center,
    ) {
        BasicText(text = phaseName, style = style)
        Separator(style)
        BasicText(text = status, style = style)
        if (session != null && labelName != null) {
            Separator(style)
            BasicText(text = labelName, style = style)
        }
    }
}

/**
 * Reset, the main action and Skip, in that order, centered. The main action follows [run]: Start
 * with no session, Pause while running, Resume while paused. Reset and Skip need a session, so they
 * are disabled without one. A line that can't hold all three wraps, keeping the order.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HomeControls(run: RunState?, onCommand: (TimerCommand) -> Unit, onReset: () -> Unit) {
    val (mainText, mainCommand) = when (run) {
        null -> R.string.timer_start to TimerCommand.Start
        is RunState.Running -> R.string.timer_pause to TimerCommand.Pause
        is RunState.Paused -> R.string.timer_resume to TimerCommand.Resume
    }
    FlowRow(
        modifier = Modifier.fillMaxWidth().padding(top = EinkSpacing.sm).testTag(TIMER_CONTROLS_TAG),
        horizontalArrangement = Arrangement.spacedBy(EinkSpacing.xs, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(EinkSpacing.xs),
    ) {
        EinkButton(
            text = stringResource(R.string.timer_reset),
            onClick = onReset,
            enabled = run != null,
        )
        EinkButton(
            text = stringResource(mainText),
            onClick = { onCommand(mainCommand) },
            style = EinkButtonStyle.Main,
        )
        EinkButton(
            text = stringResource(R.string.timer_skip),
            onClick = { onCommand(TimerCommand.Skip) },
            enabled = run != null,
        )
    }
}

@Composable
private fun Separator(style: androidx.compose.ui.text.TextStyle) {
    BasicText(text = " · ", modifier = Modifier.clearAndSetSemantics {}, style = style)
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
 * On a session change, flashes the screen once and returns the home to its first page (the clock).
 * The first loaded value is only recorded, so first load, recreation and returning to the app do
 * neither; pause and resume keep the same key and the page.
 */
@Composable
private fun FlashOnSessionChange(
    loaded: Boolean,
    sessionKey: String?,
    controller: RefreshController?,
    pagedState: EinkPagedState,
) {
    var lastKey by rememberSaveable { mutableStateOf(KEY_NOT_SEEN) }
    val key = sessionKey ?: KEY_IDLE
    LaunchedEffect(loaded, key) {
        if (!loaded) return@LaunchedEffect
        if (lastKey != KEY_NOT_SEEN && lastKey != key) {
            controller?.request()
            pagedState.goToPage(0)
        }
        lastKey = key
    }
}
