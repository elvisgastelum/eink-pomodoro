package com.elvisgastelum.einkpomodoro.ui.timer

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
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
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.EinkDialog
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.EinkPagedLayout
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.EinkPagedState
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.rememberEinkPagedState
import com.elvisgastelum.einkpomodoro.ui.designsystem.refresh.LocalRefreshController
import com.elvisgastelum.einkpomodoro.ui.designsystem.refresh.RefreshController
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

private const val MINUTE_MS = 60_000L
private const val MIN_DIGIT_SP = 32

// Sentinels for the last session key seen by the flash effect.
private const val KEY_NOT_SEEN = "\u0000not-seen"
private const val KEY_IDLE = "\u0000idle"

private class HomeMenuItem(
    val key: String,
    val textRes: Int,
    val onClick: () -> Unit,
)

// The full list of menu labels, so a row's monogram never changes between timer states.
private val MENU_TEXTS = listOf(
    R.string.timer_start,
    R.string.timer_pause,
    R.string.timer_resume,
    R.string.timer_skip,
    R.string.timer_reset,
    R.string.nav_open_labels,
    R.string.nav_open_stats,
    R.string.nav_open_settings,
    R.string.timer_clean_screen,
)

/**
 * Stateless body of the timer screen: an inkOS-style home inside a paged layout, so it never
 * scrolls. The first page holds the title, the clock, the date and battery line and the menu rows;
 * rows that do not fit flow onto more pages. [notices] sit fixed above the pages so they stay
 * visible on every page, unless they would take more than half of the height left for notices and
 * pages; then they are the first row of the first page. The phase, status and label sit in a fixed footer under the pages. A
 * session change brings the user back to the first page.
 *
 * @param state the timer state, or null while it loads.
 * @param settings the settings, or null while they load. The clock, the timer rows and the footer
 *   wait for both.
 * @param refreshController requests flashes from the app-wide host; null outside a host, then
 *   requests are skipped.
 * @param labelName name of the running session's label, shown in the footer; null for none.
 * @param batteryLevel source of the battery charge for the meta line.
 * @param notices extra banners. They sit fixed above the pages, visible on every page, when they take
 *   at most half of the height available to notices and pages; otherwise they are the first row of
 *   the first page, before the title. The slot is composed twice (a hidden copy measures it), so
 *   its content must be stateless and safe to run twice: no dialogs or one-shot effects.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TimerContent(
    state: TimerState?,
    settings: Settings?,
    clock: Clock,
    onCommand: (TimerCommand) -> Unit,
    navigate: (String) -> Unit,
    modifier: Modifier = Modifier,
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

    val texts = MENU_TEXTS.map { stringResource(it) }
    val letters = remember(texts) { uniqueMonograms(texts) }
    val menuItems = buildList {
        if (loaded && run == null) {
            add(HomeMenuItem("primary", R.string.timer_start) { onCommand(TimerCommand.Start) })
        }
        if (loaded && run is RunState.Running) {
            add(HomeMenuItem("primary", R.string.timer_pause) { onCommand(TimerCommand.Pause) })
        }
        if (loaded && run is RunState.Paused) {
            add(HomeMenuItem("primary", R.string.timer_resume) { onCommand(TimerCommand.Resume) })
        }
        if (loaded && run != null) {
            add(HomeMenuItem("skip", R.string.timer_skip) { onCommand(TimerCommand.Skip) })
            add(HomeMenuItem("reset", R.string.timer_reset) { confirmReset = true })
        }
        add(HomeMenuItem("labels", R.string.nav_open_labels) { navigate(Routes.LABELS) })
        add(HomeMenuItem("stats", R.string.nav_open_stats) { navigate(Routes.STATS) })
        add(HomeMenuItem("settings", R.string.nav_open_settings) { navigate(Routes.SETTINGS) })
    }
    val utilityItems = buildList {
        if (loaded) {
            add(HomeMenuItem("clean", R.string.timer_clean_screen) { refreshController?.request() })
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(EinkTheme.colors.background)
            .padding(EinkSpacing.lg),
    ) {
        // One layout pass: the notices are measured first, then they either sit fixed above the
        // pages or join the first page, so the pages keep their height and nothing re-lays out.
        SubcomposeLayout(Modifier.fillMaxSize()) { constraints ->
            val width = constraints.maxWidth
            val footer = if (state != null && settings != null) {
                subcompose("footer") { Box { HomeFooter(state, labelName) } }
                    .map { it.measure(Constraints(maxWidth = width)) }
            } else {
                emptyList()
            }
            val footerHeight = footer.sumOf { it.height }
            val available = (constraints.maxHeight - footerHeight).coerceAtLeast(0)
            // The probe only measures: it is never placed and hidden from semantics.
            val noticesHeight = subcompose("notices_probe") {
                Column(Modifier.clearAndSetSemantics { }) { notices() }
            }.sumOf { it.measure(Constraints(maxWidth = width)).height }
            val fixed = noticesHeight * 2 <= available
            val fixedNotices = if (fixed && noticesHeight > 0) {
                subcompose("notices") { Column { notices() } }
                    .map { it.measure(Constraints(maxWidth = width)) }
            } else {
                emptyList()
            }
            val noticesInPages = !fixed
            // The placed copy's height, so the footer stays on screen even if it ever differs
            // from the probe; never below 0.
            val pagesHeight = (available - fixedNotices.sumOf { it.height }).coerceAtLeast(0)
            val pages = subcompose("pages") {
                EinkPagedLayout(
                    modifier = Modifier.fillMaxSize(),
                    state = pagedState,
                    rowSpacing = EinkSpacing.xs,
                ) {
                    section("home") {
                        if (noticesInPages) {
                            row("notices") { Column(Modifier.fillMaxWidth()) { notices() } }
                        }
                        row("title") {
                            BasicText(
                                text = stringResource(R.string.nav_title_timer),
                                modifier = Modifier.testTag(SCREEN_TITLE_TAG).semantics { heading() },
                                style = typography.meta.copy(color = content),
                            )
                        }
                        if (readoutState != null) {
                            row("clock") { ClockDigits(readoutState.value, cadence) }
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
                                modifier = Modifier.padding(bottom = EinkSpacing.md),
                                style = typography.meta.copy(color = content),
                            )
                        }
                        rows(menuItems, key = { it.key }) { item -> MenuRow(item, letters) }
                        rows(utilityItems, key = { it.key }) { item -> MenuRow(item, letters) }
                    }
                }
            }.map { it.measure(Constraints.fixed(width, pagesHeight)) }
            layout(width, constraints.maxHeight) {
                var y = 0
                fixedNotices.forEach { it.placeRelative(0, y); y += it.height }
                pages.forEach { it.placeRelative(0, y); y += it.height }
                footer.forEach { it.placeRelative(0, y); y += it.height }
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

@Composable
private fun MenuRow(item: HomeMenuItem, letters: List<String>) {
    HomeMenuRow(
        text = stringResource(item.textRes),
        letters = letters[MENU_TEXTS.indexOf(item.textRes)],
        onClick = item.onClick,
    )
}

/**
 * The remaining time in the inkOS clock style. Its size stops growing above
 * [MAX_DIGIT_FONT_SCALE] and shrinks to fit the width, so "25:00" is never clipped.
 */
@Composable
private fun ClockDigits(readout: TimerReadout, cadence: DisplayCadence) {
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
        modifier = Modifier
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
 * Fixed line under the pages: phase, status and, while a session runs, its label. Each part is
 * its own text node, so each can be found and read on its own.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HomeFooter(state: TimerState, labelName: String?) {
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
        modifier = Modifier.fillMaxWidth().padding(top = EinkSpacing.sm),
        horizontalArrangement = Arrangement.Start,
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
