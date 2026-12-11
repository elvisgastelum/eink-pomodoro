package com.elvisgastelum.einkpomodoro.ui.timer

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.elvisgastelum.einkpomodoro.data.db.LabelEntity
import com.elvisgastelum.einkpomodoro.data.settings.Settings
import com.elvisgastelum.einkpomodoro.domain.clock.Deadline
import com.elvisgastelum.einkpomodoro.domain.clock.FakeClock
import com.elvisgastelum.einkpomodoro.domain.timer.ActiveSession
import com.elvisgastelum.einkpomodoro.domain.timer.Phase
import com.elvisgastelum.einkpomodoro.domain.timer.RunState
import com.elvisgastelum.einkpomodoro.domain.timer.TimerSettings
import com.elvisgastelum.einkpomodoro.domain.timer.TimerState
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.KeyboardInputMode
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.WithFontScale
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.assertMainButtonLook
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.assertPlainButtonLook
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.assertWidthFollowsText
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.focus
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.pixelFromLeft
import com.elvisgastelum.einkpomodoro.ui.designsystem.refresh.RefreshController
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkColors
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkSpacing
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkTheme
import com.elvisgastelum.einkpomodoro.ui.navigation.SCREEN_TITLE_TAG
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val BOX_TAG = "home_box"

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TimerHomeTest {

    @get:Rule
    val rule = createComposeRule()

    private val clock = FakeClock()
    private val commands = mutableListOf<TimerCommand>()
    private var state by mutableStateOf<TimerState?>(TimerState())
    private var labelName by mutableStateOf<String?>(null)
    private var battery: BatteryLevelSource = BatteryLevelSource { 85 }
    private var locale: java.util.Locale = java.util.Locale.US

    private fun running(
        ms: Long = 600_000L,
        uuid: String = "u1",
        labelId: Long? = null,
        phase: Phase = Phase.WORK,
    ) = TimerState(session = session(RunState.Running(Deadline.after(clock, ms)), uuid, labelId, phase))

    private fun paused(ms: Long = 600_000L, uuid: String = "u1") =
        TimerState(session = session(RunState.Paused(ms), uuid))

    private fun session(run: RunState, uuid: String, labelId: Long? = null, phase: Phase = Phase.WORK) = ActiveSession(
        uuid = uuid,
        phase = phase,
        labelId = labelId,
        settings = TimerSettings(),
        plannedMs = 25 * 60_000L,
        startWall = 0L,
        cycleIndex = 0,
        run = run,
    )

    private fun show(
        width: Dp = 360.dp,
        height: Dp = 480.dp,
        fontScale: Float? = null,
        settings: Settings? = Settings(),
        keyboardMode: Boolean = false,
    ) {
        rule.setContent {
            EinkTheme {
                locale = LocalConfiguration.current.locales[0]
                val body: @Composable () -> Unit = {
                    Box(Modifier.requiredSize(width, height).testTag(BOX_TAG)) {
                        TimerContent(
                            state = state,
                            settings = settings,
                            clock = clock,
                            onCommand = { commands += it },
                            refreshController = RefreshController { false },
                            labelName = labelName,
                            batteryLevel = battery,
                        )
                    }
                }
                val scaled: @Composable () -> Unit = {
                    if (fontScale != null) WithFontScale(fontScale, body) else body()
                }
                if (keyboardMode) KeyboardInputMode(scaled) else scaled()
            }
        }
    }

    private fun bounds(matcher: SemanticsMatcher): Rect = rule.onNode(matcher).fetchSemanticsNode().boundsInRoot

    private fun bounds(text: String): Rect = bounds(hasText(text))

    private fun px(dp: Dp): Float = with(rule.density) { dp.toPx() }

    private fun isPlaced(matcher: SemanticsMatcher): Boolean =
        rule.onNode(matcher).fetchSemanticsNode().layoutInfo.isPlaced

    /**
     * Asserts the controls are [texts] from left to right on one line, centered in the box's
     * content width (the box minus its [EinkSpacing.lg] padding).
     */
    private fun assertCenteredRow(vararg texts: String) {
        val all = texts.map { bounds(it) }
        all.zipWithNext().forEach { (left, right) ->
            assertEquals("controls not on one line: ${texts.toList()} at $all", left.top, right.top, 1f)
            assertTrue("controls out of order: ${texts.toList()} at $all", left.right <= right.left)
        }
        val box = bounds(hasTestTag(BOX_TAG))
        val leftGap = all.first().left - (box.left + px(EinkSpacing.lg))
        val rightGap = (box.right - px(EinkSpacing.lg)) - all.last().right
        assertEquals("controls not centered: gaps $leftGap and $rightGap", leftGap, rightGap, 1f)
    }

    /** Asserts the clock and meta line sit at the top, and the session line above the controls at the bottom. */
    private fun assertHomeLayout(meta: String) {
        val box = bounds(hasTestTag(BOX_TAG))
        val title = bounds(hasTestTag(SCREEN_TITLE_TAG))
        val digits = bounds(hasTestTag(TIMER_DIGITS_TAG))
        val metaLine = bounds(meta)
        val sessionLine = bounds(hasTestTag(TIMER_SESSION_LINE_TAG))
        val controls = bounds(hasTestTag(TIMER_CONTROLS_TAG))
        assertEquals(box.top + px(EinkSpacing.lg), title.top, 1f)
        assertTrue(title.bottom <= digits.top && digits.bottom <= metaLine.top)
        assertTrue("the meta line overlaps the footer", metaLine.bottom <= sessionLine.top)
        assertTrue("the session line is not above the controls", sessionLine.bottom <= controls.top)
        assertEquals("the controls are not at the bottom", box.bottom - px(EinkSpacing.lg), controls.bottom, 1f)
    }

    private val meta get() = homeMetaLine(homeDate(clock.wall, locale), "85%")

    private val screenRows = listOf("Labels", "Stats", "Settings", "Clean screen")

    // a) layout and controls in each timer state

    @Test
    fun idleHomeShowsResetStartSkipAtTheBottomWithResetAndSkipDisabled() {
        state = TimerState()
        show()
        assertHomeLayout(meta)
        assertCenteredRow("Reset", "Start", "Skip")
        rule.onNodeWithText("Start").assertIsEnabled()
        rule.onNodeWithText("Reset").assertIsNotEnabled()
        rule.onNodeWithText("Skip").assertIsNotEnabled()
        listOf("Pause", "Resume").forEach { rule.onAllNodesWithText(it).assertCountEquals(0) }
        screenRows.forEach { rule.onAllNodesWithText(it).assertCountEquals(0) }
    }

    @Test
    fun runningHomeShowsTheSessionLineAboveResetPauseSkip() {
        state = running(phase = Phase.SHORT_BREAK)
        show()
        assertHomeLayout(meta)
        assertCenteredRow("Reset", "Pause", "Skip")
        listOf("Reset", "Pause", "Skip").forEach { rule.onNodeWithText(it).assertIsEnabled() }
        listOf("Start", "Resume").forEach { rule.onAllNodesWithText(it).assertCountEquals(0) }
        screenRows.forEach { rule.onAllNodesWithText(it).assertCountEquals(0) }
        // The session line reads "Short break · Running" left to right.
        val phase = bounds("Short break")
        val status = bounds("Running")
        val line = bounds(hasTestTag(TIMER_SESSION_LINE_TAG))
        assertEquals(phase.top, status.top, 1f)
        assertTrue(phase.right <= status.left)
        assertTrue(line.contains(phase.center) && line.contains(status.center))
    }

    @Test
    fun pausedHomeShowsResetResumeSkip() {
        state = paused()
        show()
        assertHomeLayout(meta)
        assertCenteredRow("Reset", "Resume", "Skip")
        listOf("Reset", "Resume", "Skip").forEach { rule.onNodeWithText(it).assertIsEnabled() }
        listOf("Start", "Pause").forEach { rule.onAllNodesWithText(it).assertCountEquals(0) }
        screenRows.forEach { rule.onAllNodesWithText(it).assertCountEquals(0) }
    }

    @Test
    fun runningControlsWaitForSettings() {
        state = running()
        show(settings = null)
        rule.onAllNodesWithTag(TIMER_CONTROLS_TAG).assertCountEquals(0)
        listOf("Reset", "Pause", "Skip").forEach { rule.onAllNodesWithText(it).assertCountEquals(0) }
        screenRows.forEach { rule.onAllNodesWithText(it).assertCountEquals(0) }
    }

    @Test
    fun noticesSitFixedAbovePages() {
        state = TimerState()
        rule.setContent {
            EinkTheme {
                // Fits the test window, so the notice at the top is on screen; short enough that the
                // meta line flows onto a second page.
                Box(Modifier.requiredSize(320.dp, 300.dp)) {
                    TimerContent(
                        state = state,
                        settings = Settings(),
                        clock = clock,
                        onCommand = { commands += it },
                        refreshController = RefreshController { false },
                        labelName = labelName,
                        batteryLevel = battery,
                        notices = { BasicText("Notice", Modifier.testTag("test_notice")) },
                    )
                }
            }
        }
        rule.onNodeWithTag("test_notice").assertIsDisplayed()
        val notice = rule.onNodeWithTag("test_notice").fetchSemanticsNode().positionInRoot.y
        val title = rule.onNodeWithTag(SCREEN_TITLE_TAG).fetchSemanticsNode().positionInRoot.y
        assertTrue(notice < title)
        rule.pageTo(hasText(meta))
        assertFalse(isPlaced(hasTestTag(SCREEN_TITLE_TAG)))
        rule.onNodeWithTag("test_notice").assertIsDisplayed()
        // The controls are a fixed footer: they stay on screen on the second page too.
        rule.onNodeWithText("Start").assertIsDisplayed()
    }

    @Test
    fun noticesJoinThePagesWhenTall() {
        state = TimerState()
        rule.setContent {
            EinkTheme {
                Box(Modifier.requiredSize(320.dp, 400.dp)) {
                    TimerContent(
                        state = state,
                        settings = Settings(),
                        clock = clock,
                        onCommand = { commands += it },
                        refreshController = RefreshController { false },
                        labelName = labelName,
                        batteryLevel = battery,
                        notices = { Box(Modifier.testTag("test_notice").fillMaxWidth().height(240.dp)) },
                    )
                }
            }
        }
        rule.onNodeWithTag("test_notice").assertIsDisplayed()
        val notice = rule.onNodeWithTag("test_notice").fetchSemanticsNode().positionInRoot.y
        val title = rule.onNodeWithTag(SCREEN_TITLE_TAG).fetchSemanticsNode().positionInRoot.y
        assertTrue(notice < title)
        rule.onNodeWithText("Start").assertIsDisplayed()
        rule.pageTo(hasTestTag(TIMER_DIGITS_TAG))
        assertFalse(isPlaced(hasTestTag("test_notice")))
        rule.onNodeWithText("Start").assertIsDisplayed()
    }

    // b) meta line

    @Test
    fun metaLineShowsDateAndBattery() {
        show()
        rule.onNodeWithText(homeMetaLine(homeDate(clock.wall, locale), "85%")).assertIsDisplayed()
    }

    @Test
    fun metaLineWithoutBatteryIsTheDateOnly() {
        battery = BatteryLevelSource { null }
        show()
        rule.onNodeWithText(homeDate(clock.wall, locale)).assertIsDisplayed()
        rule.onAllNodesWithText("·", substring = true).assertCountEquals(0)
    }

    // c) footer

    @Test
    fun footerShowsPhaseStatusAndLabelOfARunningSession() {
        state = running()
        labelName = "Reading"
        show()
        rule.onNodeWithText("Work").assertIsDisplayed()
        rule.onNodeWithText("Running").assertIsDisplayed()
        rule.onNodeWithText("Reading").assertIsDisplayed()
    }

    @Test
    fun idleFooterHidesTheLabel() {
        state = TimerState()
        labelName = "Reading"
        show()
        rule.onNodeWithText("Ready").assertIsDisplayed()
        rule.onAllNodesWithText("Reading").assertCountEquals(0)
    }

    // d) no scroll

    @Test
    fun noScrollAtLargeFontScaleAndEverythingIsReachable() {
        state = TimerState()
        show(width = 320.dp, height = 470.dp, fontScale = 2f)
        rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))
            .assertCountEquals(0)
        // The controls are the fixed footer, on screen on every page; they wrap onto more lines
        // instead of being clipped.
        listOf("Reset", "Start", "Skip").forEach { rule.onNodeWithText(it).assertIsDisplayed() }
        rule.pageTo(hasTestTag(TIMER_DIGITS_TAG)).assertIsDisplayed()
        listOf("Reset", "Start", "Skip").forEach { rule.onNodeWithText(it).assertIsDisplayed() }
        rule.pageTo(hasText(meta)).assertIsDisplayed()
        listOf("Reset", "Start", "Skip").forEach { rule.onNodeWithText(it).assertIsDisplayed() }
        rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))
            .assertCountEquals(0)
    }

    // e) page reset

    private fun digitsPlaced() =
        rule.onNodeWithTag(TIMER_DIGITS_TAG).fetchSemanticsNode().layoutInfo.isPlaced

    @Test
    fun sessionChangeReturnsToTheFirstPage() {
        state = TimerState()
        show(width = 320.dp, height = 280.dp)
        rule.pageTo(hasText(meta))
        assertFalse(digitsPlaced())
        state = running()
        rule.waitForIdle()
        assertTrue(digitsPlaced())
    }

    @Test
    fun pauseAndResumeKeepThePage() {
        state = running(uuid = "a")
        show(width = 320.dp, height = 280.dp)
        rule.pageTo(hasText(meta))
        assertFalse(digitsPlaced())
        state = paused(uuid = "a")
        rule.waitForIdle()
        assertFalse(digitsPlaced())
        state = running(uuid = "a")
        rule.waitForIdle()
        assertFalse(digitsPlaced())
        rule.onNodeWithText(meta).assertIsDisplayed()
    }

    // f) label name through the screen

    @Test
    fun screenShowsTheNameOfAnArchivedLabel() {
        val archived = LabelEntity(id = 7, uuid = "l7", name = "Reading", archived = true, createdAt = 1L)
        rule.setContent {
            EinkTheme {
                Box(Modifier.requiredSize(360.dp, 480.dp)) {
                    TimerScreen(
                        timerState = flowOf(running(labelId = 7)),
                        settings = flowOf(Settings()),
                        clock = clock,
                        onCommand = { commands += it },
                        refreshController = RefreshController { false },
                        allLabels = flowOf(listOf(archived)),
                    )
                }
            }
        }
        rule.waitForIdle()
        rule.onNodeWithText("Reading").assertIsDisplayed()
    }

    // g) taps

    @Test
    fun tappingAControlRunsItsActionOnce() {
        state = TimerState()
        show()
        rule.onNodeWithText("Start").performClick()
        assertEquals(listOf(TimerCommand.Start), commands)
        // Disabled before a session: Reset and Skip do nothing.
        rule.onNodeWithText("Reset").performClick()
        rule.onNodeWithText("Skip").performClick()
        assertEquals(listOf(TimerCommand.Start), commands)
        state = running()
        rule.waitForIdle()
        // The dialog needs a session, so only now would a wrongly enabled Reset have opened it.
        rule.onAllNodesWithText("Reset this session?").assertCountEquals(0)
        rule.onNodeWithText("Skip").performClick()
        assertEquals(listOf(TimerCommand.Start, TimerCommand.Skip), commands)
    }

    // h) button styles (MVP-68): the middle control is the main, filled one

    @Test
    fun idleStartIsMainAndResetAndSkipArePlain() {
        state = TimerState()
        show(width = 320.dp, height = 470.dp)
        assertMainButtonLook(rule, rule.onNodeWithText("Start"), EinkColors.Light)
        // Disabled plain buttons still draw no box: only their text turns gray.
        assertPlainButtonLook(rule, rule.onNodeWithText("Reset"), EinkColors.Light)
        assertPlainButtonLook(rule, rule.onNodeWithText("Skip"), EinkColors.Light)
    }

    @Test
    fun runningPauseIsMainAndResetAndSkipArePlain() {
        state = running()
        show(width = 320.dp, height = 470.dp)
        assertMainButtonLook(rule, rule.onNodeWithText("Pause"), EinkColors.Light)
        assertPlainButtonLook(rule, rule.onNodeWithText("Reset"), EinkColors.Light)
        assertPlainButtonLook(rule, rule.onNodeWithText("Skip"), EinkColors.Light)
    }

    @Test
    fun pausedResumeIsMain() {
        state = paused()
        show(width = 320.dp, height = 470.dp)
        assertMainButtonLook(rule, rule.onNodeWithText("Resume"), EinkColors.Light)
        assertPlainButtonLook(rule, rule.onNodeWithText("Skip"), EinkColors.Light)
    }

    @Test
    fun controlsFollowTheirTextAndKeepTheMinimumTouchTarget() {
        state = running()
        show(width = 320.dp, height = 470.dp)
        listOf("Reset", "Pause", "Skip").forEach {
            val button = rule.onNodeWithText(it)
            assertWidthFollowsText(rule, button, extra = EinkSpacing.lg * 2)
            button.assertHeightIsAtLeast(48.dp)
        }
    }

    @Test
    fun focusShowsOnTheFilledMainControl() {
        state = TimerState()
        show(width = 320.dp, height = 470.dp, keyboardMode = true)
        val start = rule.onNodeWithText("Start")
        // 3 dp in from the edge is the fill at rest and, focused, the 2 dp ring drawn 2 dp inside the
        // edge in the background color.
        assertEquals(EinkColors.Light.content.toArgb(), pixelFromLeft(rule, start, 3.dp))
        start.focus(rule)
        assertEquals(EinkColors.Light.background.toArgb(), pixelFromLeft(rule, start, 3.dp))
    }
}
