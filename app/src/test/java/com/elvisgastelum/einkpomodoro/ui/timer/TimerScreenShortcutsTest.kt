package com.elvisgastelum.einkpomodoro.ui.timer

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.performClick
import com.elvisgastelum.einkpomodoro.data.db.LabelEntity
import com.elvisgastelum.einkpomodoro.data.settings.Settings
import com.elvisgastelum.einkpomodoro.domain.clock.Deadline
import com.elvisgastelum.einkpomodoro.domain.clock.FakeClock
import com.elvisgastelum.einkpomodoro.domain.timer.ActiveSession
import com.elvisgastelum.einkpomodoro.domain.timer.LabelChoice
import com.elvisgastelum.einkpomodoro.domain.timer.Phase
import com.elvisgastelum.einkpomodoro.domain.timer.RunState
import com.elvisgastelum.einkpomodoro.domain.timer.TimerSettings
import com.elvisgastelum.einkpomodoro.domain.timer.TimerState
import com.elvisgastelum.einkpomodoro.ui.designsystem.refresh.RefreshController
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkTheme
import com.elvisgastelum.einkpomodoro.ui.navigation.LocalTimerShortcuts
import com.elvisgastelum.einkpomodoro.ui.navigation.TimerShortcut
import com.elvisgastelum.einkpomodoro.ui.navigation.TimerShortcuts
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TimerScreenShortcutsTest {

    @get:Rule
    val rule = createComposeRule()

    private val clock = FakeClock()
    private val timer = MutableStateFlow(TimerState())
    private val labels = MutableStateFlow(listOf<LabelEntity>())
    private val default = MutableStateFlow<Long?>(null)
    private val commands = mutableListOf<TimerCommand>()
    private val started = mutableListOf<LabelChoice>()
    private val shortcuts = TimerShortcuts()

    private fun label(id: Long, name: String) = LabelEntity(id = id, uuid = "u$id", name = name, createdAt = id)

    private fun session(run: RunState) = ActiveSession(
        uuid = "u1",
        phase = Phase.WORK,
        labelId = null,
        settings = TimerSettings(),
        plannedMs = 25 * 60_000L,
        startWall = 0L,
        cycleIndex = 0,
        run = run,
    )

    private fun running() = TimerState(session = session(RunState.Running(Deadline.after(clock, 60_000L))))

    private fun paused() = TimerState(session = session(RunState.Paused(60_000L)))

    private fun show(labelFlow: Flow<List<LabelEntity>> = labels, provide: Boolean = true) {
        rule.setContent {
            EinkTheme {
                val body: @androidx.compose.runtime.Composable () -> Unit = {
                    TimerScreen(
                        timerState = timer,
                        settings = flowOf(Settings()),
                        clock = clock,
                        onCommand = { commands += it },
                        refreshController = RefreshController { false },
                        activeLabels = labelFlow,
                        defaultLabelId = default,
                        onStart = { started += it },
                    )
                }
                if (provide) {
                    CompositionLocalProvider(LocalTimerShortcuts provides shortcuts, body)
                } else {
                    body()
                }
            }
        }
        rule.waitForIdle()
    }

    private fun post(shortcut: TimerShortcut) {
        rule.runOnIdle { shortcuts.request(shortcut) }
        rule.waitForIdle()
    }

    private fun pickShown() = rule.onAllNodes(hasText("No label") and hasAnyAncestor(isDialog()))
        .fetchSemanticsNodes().isNotEmpty()

    @Test
    fun startPauseBeforeWorkWithLabelsOpensThePick() {
        labels.value = listOf(label(1, "Alpha"))
        show()
        post(TimerShortcut.StartPause)
        assertTrue(pickShown())
        assertTrue(started.isEmpty())
        assertTrue(commands.isEmpty())
        assertNull(shortcuts.pending)
    }

    @Test
    fun startPauseBeforeWorkWithoutLabelsStartsWithDefault() {
        show()
        post(TimerShortcut.StartPause)
        assertEquals(listOf<LabelChoice>(LabelChoice.Default), started)
        assertTrue(commands.isEmpty())
        assertTrue(!pickShown())
        assertNull(shortcuts.pending)
    }

    @Test
    fun startPauseBeforeABreakStartsWithDefault() {
        labels.value = listOf(label(1, "Alpha"))
        timer.value = TimerState(nextPhase = Phase.SHORT_BREAK)
        show()
        post(TimerShortcut.StartPause)
        assertEquals(listOf<LabelChoice>(LabelChoice.Default), started)
        assertTrue(commands.isEmpty())
        assertTrue(!pickShown())
        assertNull(shortcuts.pending)
    }

    @Test
    fun startPauseWhileRunningPauses() {
        timer.value = running()
        show()
        post(TimerShortcut.StartPause)
        assertEquals(listOf(TimerCommand.Pause), commands)
        assertTrue(started.isEmpty())
        assertTrue(!pickShown())
        assertNull(shortcuts.pending)
    }

    @Test
    fun aRepeatedRequestMadeWhileRunningTheFirstIsStillRun() {
        timer.value = running()
        rule.setContent {
            EinkTheme {
                CompositionLocalProvider(LocalTimerShortcuts provides shortcuts) {
                    TimerScreen(
                        timerState = timer,
                        settings = flowOf(Settings()),
                        clock = clock,
                        onCommand = {
                            commands += it
                            if (commands.size == 1) shortcuts.request(TimerShortcut.StartPause)
                        },
                        refreshController = RefreshController { false },
                        activeLabels = labels,
                        defaultLabelId = default,
                        onStart = { started += it },
                    )
                }
            }
        }
        rule.waitForIdle()
        post(TimerShortcut.StartPause)
        assertEquals(listOf(TimerCommand.Pause, TimerCommand.Pause), commands)
        assertNull(shortcuts.pending)
    }

    @Test
    fun startPauseWhilePausedResumes() {
        timer.value = paused()
        show()
        post(TimerShortcut.StartPause)
        assertEquals(listOf(TimerCommand.Resume), commands)
        assertTrue(started.isEmpty())
        assertTrue(!pickShown())
        assertNull(shortcuts.pending)
    }

    @Test
    fun skipWhileRunningSkips() {
        timer.value = running()
        show()
        post(TimerShortcut.Skip)
        assertEquals(listOf(TimerCommand.Skip), commands)
        assertTrue(started.isEmpty())
        assertTrue(!pickShown())
        assertNull(shortcuts.pending)
    }

    @Test
    fun skipWhileIdleDoesNothing() {
        labels.value = listOf(label(1, "Alpha"))
        show()
        post(TimerShortcut.Skip)
        assertTrue(commands.isEmpty())
        assertTrue(started.isEmpty())
        assertTrue(!pickShown())
        assertNull(shortcuts.pending)
    }

    @Test
    fun requestWaitsForTheLabelListToLoad() {
        val loading = MutableSharedFlow<List<LabelEntity>>()
        show(labelFlow = loading)
        post(TimerShortcut.StartPause)
        assertEquals(TimerShortcut.StartPause, shortcuts.pending)
        assertTrue(commands.isEmpty())
        assertTrue(started.isEmpty())
        assertTrue(!pickShown())
        // The screen collects on the test dispatcher, which a blocking emit on this thread would
        // stall: emit from IO and keep the test running until the screen has taken the list.
        val emit = CoroutineScope(Dispatchers.IO).launch { loading.emit(listOf(label(1, "Alpha"))) }
        rule.waitUntil(5_000) { emit.isCompleted }
        rule.waitForIdle()
        assertTrue(pickShown())
        assertTrue(started.isEmpty())
        assertTrue(commands.isEmpty())
        assertNull(shortcuts.pending)
    }

    @Test
    fun requestLeftWaitingWhenTheScreenLeavesIsDroppedNotReplayed() {
        val loading = MutableSharedFlow<List<LabelEntity>>()
        var shown by mutableStateOf(true)
        var labelFlow by mutableStateOf<Flow<List<LabelEntity>>>(loading)
        rule.setContent {
            EinkTheme {
                CompositionLocalProvider(LocalTimerShortcuts provides shortcuts) {
                    if (shown) {
                        TimerScreen(
                            timerState = timer,
                            settings = flowOf(Settings()),
                            clock = clock,
                            onCommand = { commands += it },
                            refreshController = RefreshController { false },
                            activeLabels = labelFlow,
                            defaultLabelId = default,
                            onStart = { started += it },
                        )
                    }
                }
            }
        }
        rule.waitForIdle()
        post(TimerShortcut.StartPause)
        assertEquals(TimerShortcut.StartPause, shortcuts.pending)
        shown = false
        rule.waitForIdle()
        assertNull(shortcuts.pending)
        // The second visit loads its labels at once, so a replayed request would open the pick.
        labelFlow = MutableStateFlow(listOf(label(1, "Alpha")))
        shown = true
        rule.waitForIdle()
        assertTrue(commands.isEmpty())
        assertTrue(started.isEmpty())
        assertTrue(!pickShown())
        assertNull(shortcuts.pending)
    }

    @Test
    fun withoutAProviderTheStartButtonStillOpensThePick() {
        labels.value = listOf(label(1, "Alpha"))
        show(provide = false)
        rule.waitUntil(10_000) {
            rule.onAllNodes(hasText("Start") and !hasAnyAncestor(isDialog())).fetchSemanticsNodes().isNotEmpty()
        }
        rule.pageTo("Start").performClick()
        rule.waitForIdle()
        assertTrue(pickShown())
        assertTrue(started.isEmpty())
        assertTrue(commands.isEmpty())
    }
}
