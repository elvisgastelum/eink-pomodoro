package com.elvisgastelum.einkpomodoro.ui.timer

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.elvisgastelum.einkpomodoro.data.settings.DisplayCadence
import com.elvisgastelum.einkpomodoro.data.settings.Settings
import com.elvisgastelum.einkpomodoro.domain.clock.Deadline
import com.elvisgastelum.einkpomodoro.domain.clock.FakeClock
import com.elvisgastelum.einkpomodoro.domain.timer.ActiveSession
import com.elvisgastelum.einkpomodoro.domain.timer.Phase
import com.elvisgastelum.einkpomodoro.domain.timer.RunState
import com.elvisgastelum.einkpomodoro.domain.timer.TimerSettings
import com.elvisgastelum.einkpomodoro.domain.timer.TimerState
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.WithFontScale
import com.elvisgastelum.einkpomodoro.ui.designsystem.refresh.FullRefreshFlash
import com.elvisgastelum.einkpomodoro.ui.designsystem.refresh.RefreshController
import com.elvisgastelum.einkpomodoro.ui.designsystem.refresh.RefreshPhase
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkTheme
import com.elvisgastelum.einkpomodoro.ui.navigation.SCREEN_TITLE_TAG
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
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
class TimerContentTest {

    @get:Rule
    val rule = createComposeRule()

    private val clock = FakeClock()
    private val commands = mutableListOf<TimerCommand>()
    private var state by mutableStateOf<TimerState?>(null)
    private var settings by mutableStateOf<Settings?>(Settings())

    private fun running(ms: Long, uuid: String = "u1", phase: Phase = Phase.WORK) =
        TimerState(session = session(RunState.Running(Deadline.after(clock, ms)), uuid, phase))

    private fun paused(ms: Long, uuid: String = "u1") =
        TimerState(session = session(RunState.Paused(ms), uuid))

    private fun session(run: RunState, uuid: String = "u1", phase: Phase = Phase.WORK) = ActiveSession(
        uuid = uuid,
        phase = phase,
        labelId = null,
        settings = TimerSettings(),
        plannedMs = 25 * 60_000L,
        startWall = 0L,
        cycleIndex = 0,
        run = run,
    )

    private fun show(
        controller: RefreshController = RefreshController { false },
        fontScale: Float? = null,
        onOpenScreens: (() -> Unit)? = null,
    ) {
        rule.setContent {
            EinkTheme {
                val body: @androidx.compose.runtime.Composable () -> Unit = {
                    Box(Modifier.width(360.dp).height(480.dp)) {
                        TimerContent(state, settings, clock, { commands += it }, onOpenScreens = onOpenScreens, refreshController = controller)
                    }
                }
                if (fontScale != null) WithFontScale(fontScale, body) else body()
            }
        }
    }

    private fun digits() = rule.onNodeWithTag("timer_digits")

    private fun advance(ms: Long) {
        clock.advanceBy(ms)
        rule.mainClock.advanceTimeBy(ms)
    }

    private fun advanceFrames(ms: Long) {
        // Apply pending state writes first so the paused clock does not skip the frame that picks them up.
        rule.waitForIdle()
        rule.mainClock.advanceTimeBy(ms)
        rule.waitForIdle()
    }

    // a) readouts

    @Test
    fun perMinuteRunningShowsWholeMinutes() {
        state = running(25 * 60_000L)
        show()
        digits().assertTextEquals("25")
        digits().assertContentDescriptionEquals("25 minutes left")
        rule.onNodeWithText("Running").assertIsDisplayed()
        rule.onNodeWithText("Work").assertIsDisplayed()
        rule.onAllNodesWithTag("timer_last_minute").assertCountEquals(0)
    }

    @Test
    fun lastMinuteHasItsOwnState() {
        state = running(59_000L)
        show()
        digits().assertTextEquals("01")
        digits().assertContentDescriptionEquals("Less than a minute left")
        rule.onNodeWithTag("timer_last_minute").assertTextEquals("Last minute")
    }

    @Test
    fun perSecondShowsMinutesAndSecondsAndCounts() {
        settings = Settings(displayCadence = DisplayCadence.PerSecond)
        state = running(25 * 60_000L)
        show()
        rule.mainClock.autoAdvance = false
        rule.mainClock.advanceTimeByFrame()
        digits().assertTextEquals("25:00")
        digits().assertContentDescriptionEquals("25 min 0 s left")
        advance(1_100L)
        digits().assertTextEquals("24:59")
        rule.onAllNodesWithTag("timer_last_minute").assertCountEquals(0)
    }

    @Test
    fun pausedShowsResumeAndStaticDigits() {
        state = paused(10 * 60_000L)
        show()
        rule.mainClock.autoAdvance = false
        digits().assertTextEquals("10")
        rule.onNodeWithText("Paused").assertIsDisplayed()
        rule.onNodeWithText("Resume").assertIsDisplayed()
        rule.onAllNodesWithText("Start").assertCountEquals(0)
        advance(5 * 60_000L)
        digits().assertTextEquals("10")
    }

    @Test
    fun idleShowsStartAndPlannedMinutes() {
        settings = Settings(workMinutes = 40)
        state = TimerState()
        show()
        digits().assertTextEquals("40")
        rule.onNodeWithText("Ready").assertIsDisplayed()
        rule.onNodeWithText("Start").assertIsDisplayed().assertIsEnabled()
        rule.onAllNodesWithText("Pause").assertCountEquals(0)
        // Reset and Skip need a session: shown, but disabled.
        rule.onNodeWithText("Reset").assertIsDisplayed().assertIsNotEnabled()
        rule.onNodeWithText("Skip").assertIsDisplayed().assertIsNotEnabled()
    }

    @Test
    fun idleBreakShowsBreakName() {
        settings = Settings(shortBreakMinutes = 7)
        state = TimerState(nextPhase = Phase.SHORT_BREAK)
        show()
        rule.onNodeWithText("Short break").assertIsDisplayed()
        digits().assertTextEquals("07")
    }

    @Test
    fun loadingShowsOnlyTheTitle() {
        state = null
        show()
        rule.onNodeWithTag("screen_title").assertTextEquals("Timer")
        rule.onAllNodesWithTag("timer_digits").assertCountEquals(0)
        rule.onAllNodesWithTag(TIMER_SESSION_LINE_TAG).assertCountEquals(0)
        rule.onAllNodesWithTag(TIMER_CONTROLS_TAG).assertCountEquals(0)
        rule.onAllNodes(hasClickAction()).assertCountEquals(0)
    }

    @Test
    fun settingsNotLoadedShowsNoDigits() {
        settings = null
        state = TimerState()
        show()
        rule.onNodeWithTag("screen_title").assertTextEquals("Timer")
        rule.onAllNodesWithTag("timer_digits").assertCountEquals(0)
        rule.onAllNodesWithText("Start").assertCountEquals(0)
        rule.onAllNodesWithTag(TIMER_CONTROLS_TAG).assertCountEquals(0)
    }

    // b) redraw cadence

    @Test
    fun perMinuteRedrawsOncePerMinute() {
        rule.mainClock.autoAdvance = false
        state = running(25 * 60_000L)
        var compositions = 0
        val seen = mutableListOf<String>()
        rule.setContent {
            val readout by rememberTimerReadout(
                (state!!.session!!.run), 0L, DisplayCadence.PerMinute, clock,
            )
            val digits = readout.digits
            SideEffect {
                compositions++
                seen += digits
            }
        }
        rule.mainClock.advanceTimeByFrame()
        repeat(181) { advance(1_000L) }
        assertEquals(listOf("25", "24", "23", "22"), seen)
        assertEquals(1 + 3, compositions)
    }

    @Test
    fun reachingZeroShowsZeroAndStops() {
        state = running(90_000L)
        show()
        rule.mainClock.autoAdvance = false
        rule.mainClock.advanceTimeByFrame()
        digits().assertTextEquals("02")
        repeat(100) { advance(1_000L) }
        digits().assertTextEquals("00")
        rule.onAllNodesWithTag("timer_last_minute").assertCountEquals(0)
        repeat(30) { advance(1_000L) }
        digits().assertTextEquals("00")
    }

    // c) buttons

    @Test
    fun startPauseResumeSkipSendOneCommandEach() {
        state = TimerState()
        show()
        rule.pageTo("Start").performClick()
        assertEquals(listOf(TimerCommand.Start), commands)

        state = running(60_000L * 10)
        rule.waitForIdle()
        rule.pageTo("Pause").performClick()
        rule.pageTo("Skip").performClick()
        assertEquals(listOf(TimerCommand.Start, TimerCommand.Pause, TimerCommand.Skip), commands)

        state = paused(60_000L * 10)
        rule.waitForIdle()
        rule.pageTo("Resume").performClick()
        assertEquals(
            listOf(TimerCommand.Start, TimerCommand.Pause, TimerCommand.Skip, TimerCommand.Resume),
            commands,
        )
    }

    @Test
    fun resetAsksBeforeSending() {
        state = running(60_000L * 10)
        show()
        rule.pageTo("Reset").performClick()
        rule.onNodeWithText("Reset this session?").assertIsDisplayed()
        rule.onNodeWithText("This stops the current session.").assertIsDisplayed()
        assertTrue(commands.isEmpty())

        rule.onNodeWithText("Reset session").performClick()
        assertEquals(listOf(TimerCommand.Reset), commands)
        rule.onAllNodesWithText("Reset this session?").assertCountEquals(0)
    }

    @Test
    fun dismissingResetSendsNothing() {
        state = running(60_000L * 10)
        show()
        rule.pageTo("Reset").performClick()
        rule.onNodeWithText("Cancel").performClick()
        assertTrue(commands.isEmpty())
        rule.onAllNodesWithText("Reset this session?").assertCountEquals(0)
    }

    @Test
    fun resetDialogClosesWhenSessionEnds() {
        state = running(60_000L * 10)
        show()
        rule.pageTo("Reset").performClick()
        rule.onNodeWithText("Reset this session?").assertIsDisplayed()
        state = TimerState()
        rule.waitForIdle()
        rule.onAllNodesWithText("Reset this session?").assertCountEquals(0)
    }

    @Test
    fun resetDialogSurvivesRecreation() {
        state = running(60_000L * 10, uuid = "a")
        val tester = StateRestorationTester(rule)
        tester.setContent {
            EinkTheme {
                Box(Modifier.width(360.dp).height(480.dp)) {
                    TimerContent(state, settings, clock, { commands += it })
                }
            }
        }
        rule.pageTo("Reset").performClick()
        rule.onNodeWithText("Reset this session?").assertIsDisplayed()
        // The first frame after recreation has no loaded state yet, then the same running session returns.
        state = null
        tester.emulateSavedInstanceStateRestore()
        rule.waitForIdle()
        state = running(60_000L * 10, uuid = "a")
        rule.waitForIdle()
        rule.onNodeWithText("Reset this session?").assertIsDisplayed()
        assertTrue(commands.isEmpty())
    }

    // d) flash

    private var blackCount = 0

    private fun showWithFlash(controller: RefreshController) {
        rule.mainClock.autoAdvance = false
        rule.setContent {
            LaunchedEffect(controller) {
                snapshotFlow { controller.phase }.collect { if (it == RefreshPhase.Black) blackCount++ }
            }
            EinkTheme {
                FullRefreshFlash(controller) {
                    TimerContent(state, settings, clock, { commands += it })
                }
            }
        }
        advanceFrames(500)
    }

    @Test
    fun firstLoadDoesNotFlash() {
        state = running(60_000L * 10)
        showWithFlash(RefreshController { true })
        assertEquals(0, blackCount)
    }

    @Test
    fun loadingThenFirstValueDoesNotFlash() {
        state = null
        showWithFlash(RefreshController { true })
        state = running(60_000L * 10)
        advanceFrames(500)
        assertEquals(0, blackCount)
    }

    @Test
    fun homeHasNoCleanScreenButton() {
        state = TimerState()
        show()
        // A clean screen is the double tap on empty space; the only buttons are the three controls.
        rule.onAllNodesWithText("Clean screen").assertCountEquals(0)
        val texts = rule.onAllNodes(hasClickAction()).fetchSemanticsNodes()
            .map { it.config.getOrNull(SemanticsProperties.Text)?.joinToString() }
        assertEquals(listOf("Reset", "Start", "Skip"), texts)
    }

    @Test
    fun sessionChangeFlashesExactlyOnce() {
        state = running(60_000L * 10, uuid = "a")
        showWithFlash(RefreshController { true })
        state = running(60_000L * 10, uuid = "b")
        advanceFrames(500)
        assertEquals(1, blackCount)
        state = TimerState()
        advanceFrames(500)
        assertEquals(2, blackCount)
        state = running(60_000L * 10, uuid = "c")
        advanceFrames(500)
        assertEquals(3, blackCount)
    }

    @Test
    fun pauseAndResumeOfSameSessionDoNotFlash() {
        state = running(60_000L * 10, uuid = "a")
        showWithFlash(RefreshController { true })
        state = paused(60_000L * 10, uuid = "a")
        advanceFrames(500)
        state = running(60_000L * 9, uuid = "a")
        advanceFrames(500)
        assertEquals(0, blackCount)
    }

    @Test
    fun recreationDoesNotFlashAgain() {
        state = running(60_000L * 10, uuid = "a")
        val tester = StateRestorationTester(rule)
        val controller = RefreshController { true }
        rule.mainClock.autoAdvance = false
        tester.setContent {
            LaunchedEffect(controller) {
                snapshotFlow { controller.phase }.collect { if (it == RefreshPhase.Black) blackCount++ }
            }
            EinkTheme {
                FullRefreshFlash(controller) {
                    TimerContent(state, settings, clock, { commands += it })
                }
            }
        }
        advanceFrames(500)
        tester.emulateSavedInstanceStateRestore()
        advanceFrames(500)
        assertEquals(0, blackCount)
    }

    // e) semantics and font scale

    @Test
    fun everyButtonHasRoleAndMinimumHeight() {
        state = running(60_000L * 10)
        show()
        val buttons = rule.onAllNodes(hasClickAction())
        val nodes = buttons.fetchSemanticsNodes()
        // Reset, Pause and Skip; the screens and the clean screen have no buttons of their own.
        assertEquals(3, nodes.size)
        val texts = nodes.map { it.config.getOrNull(SemanticsProperties.Text)?.joinToString() }
        assertEquals(listOf("Reset", "Pause", "Skip"), texts)
        texts.forEachIndexed { i, text ->
            val node = if (text != null) rule.pageTo(text) else buttons[i]
            node.assertHeightIsAtLeast(48.dp)
            val role = node.fetchSemanticsNode().config[SemanticsProperties.Role]
            assertEquals(Role.Button, role)
        }
    }

    @Test
    fun digitsHaveContentDescription() {
        state = running(60_000L * 10)
        show()
        digits().assertContentDescriptionEquals("10 minutes left")
    }

    @Test
    fun digitsStopGrowingAboveFontScaleCap() {
        state = running(60_000L * 10)
        rule.setContent {
            EinkTheme {
                Column {
                    WithFontScale(1.5f) {
                        Box(Modifier.requiredSize(1000.dp, 480.dp)) {
                            TimerContent(state, settings, clock, { })
                        }
                    }
                    WithFontScale(2f) {
                        Box(Modifier.requiredSize(1000.dp, 480.dp)) {
                            TimerContent(state, settings, clock, { })
                        }
                    }
                }
            }
        }
        val all = rule.onAllNodesWithTag("timer_digits")
        all.assertCountEquals(2)
        val capped = all[0].fetchSemanticsNode().size.height
        val larger = all[1].fetchSemanticsNode().size.height
        assertEquals(capped, larger)
    }

    @Test
    fun controlsStayOnScreenAtLargeFontScale() {
        state = running(60_000L * 10)
        show(fontScale = 2f)
        // The controls are a fixed footer: on screen without paging, wrapped rather than clipped.
        listOf("Reset", "Pause", "Skip").forEach { rule.onNodeWithText(it).assertIsDisplayed() }
    }

    // f) screens panel for TalkBack

    private fun openScreensAction(tag: String): CustomAccessibilityAction? =
        rule.onNodeWithTag(tag).fetchSemanticsNode().config
            .getOrNull(SemanticsActions.CustomActions)
            ?.singleOrNull { it.label == "Go to" }

    @Test
    fun titleAndClockOfferAnActionThatOpensTheScreensPanel() {
        var opened = 0
        state = TimerState()
        show(onOpenScreens = { opened++ })
        listOf(SCREEN_TITLE_TAG, TIMER_DIGITS_TAG).forEachIndexed { index, tag ->
            val action = openScreensAction(tag)
            assertNotNull("no Go to action on $tag", action)
            assertTrue(action!!.action())
            assertEquals(index + 1, opened)
        }
        assertTrue(commands.isEmpty())
    }

    @Test
    fun noScreensPanelActionWithoutAPanel() {
        state = TimerState()
        show()
        assertNull(openScreensAction(SCREEN_TITLE_TAG))
        assertNull(openScreensAction(TIMER_DIGITS_TAG))
    }
}
