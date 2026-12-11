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
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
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
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkSize
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkSpacing
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkTheme
import com.elvisgastelum.einkpomodoro.ui.navigation.Routes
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TimerHomeTest {

    @get:Rule
    val rule = createComposeRule()

    private val clock = FakeClock()
    private val commands = mutableListOf<TimerCommand>()
    private val navigated = mutableListOf<String>()
    private var state by mutableStateOf<TimerState?>(TimerState())
    private var labelName by mutableStateOf<String?>(null)
    private var battery: BatteryLevelSource = BatteryLevelSource { 85 }
    private var locale: java.util.Locale = java.util.Locale.US

    private fun running(ms: Long = 600_000L, uuid: String = "u1", labelId: Long? = null) =
        TimerState(session = session(RunState.Running(Deadline.after(clock, ms)), uuid, labelId))

    private fun paused(ms: Long = 600_000L, uuid: String = "u1") =
        TimerState(session = session(RunState.Paused(ms), uuid))

    private fun session(run: RunState, uuid: String, labelId: Long? = null) = ActiveSession(
        uuid = uuid,
        phase = Phase.WORK,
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
                    Box(Modifier.requiredSize(width, height)) {
                        TimerContent(
                            state = state,
                            settings = settings,
                            clock = clock,
                            onCommand = { commands += it },
                            navigate = { navigated += it },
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

    private fun top(text: String) = rule.onNodeWithText(text).fetchSemanticsNode().positionInRoot.y

    private fun assertOrder(vararg texts: String) {
        val tops = texts.map { top(it) }
        assertEquals("rows out of order: ${texts.toList()} at $tops", tops.sorted(), tops)
        assertEquals(tops.size, tops.toSet().size)
    }

    // a) menu rows

    @Test
    fun idleMenuRowsInOrder() {
        state = TimerState()
        show(height = 900.dp)
        assertOrder("Start", "Labels", "Stats", "Settings", "Clean screen")
        listOf("Pause", "Resume", "Skip", "Reset").forEach { rule.onAllNodesWithText(it).assertCountEquals(0) }
    }

    @Test
    fun runningMenuRowsInOrder() {
        state = running()
        show(height = 900.dp)
        assertOrder("Pause", "Skip", "Reset", "Labels", "Stats", "Settings", "Clean screen")
        rule.onAllNodesWithText("Start").assertCountEquals(0)
    }

    @Test
    fun pausedMenuRowsStartWithResume() {
        state = paused()
        show(height = 900.dp)
        assertOrder("Resume", "Skip", "Reset", "Labels", "Stats", "Settings", "Clean screen")
        rule.onAllNodesWithText("Pause").assertCountEquals(0)
    }

    @Test
    fun runningControlsWaitForSettings() {
        state = running()
        show(height = 900.dp, settings = null)
        listOf("Pause", "Skip", "Reset").forEach { rule.onAllNodesWithText(it).assertCountEquals(0) }
        listOf("Labels", "Stats", "Settings").forEach { rule.onNodeWithText(it).assertExists() }
    }

    @Test
    fun noticesSitFixedAbovePages() {
        state = TimerState()
        rule.setContent {
            EinkTheme {
                // Fits the test window, so the notice at the top is on screen.
                Box(Modifier.requiredSize(320.dp, 400.dp)) {
                    TimerContent(
                        state = state,
                        settings = Settings(),
                        clock = clock,
                        onCommand = { commands += it },
                        navigate = { navigated += it },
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
        rule.pageTo("Clean screen")
        assertFalse(rule.onNodeWithTag(SCREEN_TITLE_TAG).fetchSemanticsNode().layoutInfo.isPlaced)
        rule.onNodeWithTag("test_notice").assertIsDisplayed()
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
                        navigate = { navigated += it },
                        refreshController = RefreshController { false },
                        labelName = labelName,
                        batteryLevel = battery,
                        notices = { Box(Modifier.testTag("test_notice").fillMaxWidth().height(300.dp)) },
                    )
                }
            }
        }
        rule.onNodeWithTag("test_notice").assertIsDisplayed()
        val notice = rule.onNodeWithTag("test_notice").fetchSemanticsNode().positionInRoot.y
        val title = rule.onNodeWithTag(SCREEN_TITLE_TAG).fetchSemanticsNode().positionInRoot.y
        assertTrue(notice < title)
        rule.pageTo("Settings")
        assertFalse(rule.onNodeWithTag("test_notice").fetchSemanticsNode().layoutInfo.isPlaced)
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
        rule.pageTo(hasTestTag(TIMER_DIGITS_TAG)).assertIsDisplayed()
        listOf("Start", "Labels", "Stats", "Settings", "Clean screen").forEach {
            rule.pageTo(it).assertIsDisplayed()
        }
        rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))
            .assertCountEquals(0)
    }

    // e) page reset

    private fun digitsPlaced() =
        rule.onNodeWithTag(TIMER_DIGITS_TAG).fetchSemanticsNode().layoutInfo.isPlaced

    @Test
    fun sessionChangeReturnsToTheFirstPage() {
        state = TimerState()
        show(width = 320.dp, height = 380.dp)
        rule.pageTo("Clean screen")
        assertFalse(digitsPlaced())
        state = running()
        rule.waitForIdle()
        assertTrue(digitsPlaced())
    }

    @Test
    fun pauseAndResumeKeepThePage() {
        state = running(uuid = "a")
        show(width = 320.dp, height = 380.dp)
        rule.pageTo("Clean screen")
        assertFalse(digitsPlaced())
        state = paused(uuid = "a")
        rule.waitForIdle()
        assertFalse(digitsPlaced())
        state = running(uuid = "a")
        rule.waitForIdle()
        assertFalse(digitsPlaced())
        rule.onNodeWithText("Clean screen").assertIsDisplayed()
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
                        navigate = { navigated += it },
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
    fun tappingARowRunsItsActionOnce() {
        state = TimerState()
        show(height = 900.dp)
        rule.onNodeWithText("Labels").performClick()
        assertEquals(listOf(Routes.LABELS), navigated)
        rule.onNodeWithText("Start").performClick()
        assertEquals(listOf(TimerCommand.Start), commands)
        assertEquals(listOf(Routes.LABELS), navigated)
    }

    // h) button restyle (MVP-68)

    @Test
    fun idleStartRowIsMainAndOtherRowsArePlain() {
        state = TimerState()
        show(width = 320.dp, height = 470.dp)
        assertMainButtonLook(rule, rule.pageTo("Start"), EinkColors.Light)
        assertPlainButtonLook(rule, rule.pageTo("Labels"), EinkColors.Light)
    }

    @Test
    fun runningPauseRowIsMainAndSkipAndResetArePlain() {
        state = running()
        show(width = 320.dp, height = 470.dp)
        assertMainButtonLook(rule, rule.pageTo("Pause"), EinkColors.Light)
        assertPlainButtonLook(rule, rule.pageTo("Skip"), EinkColors.Light)
        assertPlainButtonLook(rule, rule.pageTo("Reset"), EinkColors.Light)
    }

    @Test
    fun homeRowsFollowTheirTextAndKeepTheMinimumTouchTarget() {
        state = TimerState()
        show(width = 320.dp, height = 470.dp)
        listOf("Start", "Labels").forEach {
            val row = rule.pageTo(it)
            // start 4 dp + monogram + 12 dp gap + text + end 16 dp
            assertWidthFollowsText(
                rule,
                row,
                extra = EinkSize.monogram + EinkSpacing.md + EinkSpacing.xs + EinkSpacing.lg,
            )
            row.assertHeightIsAtLeast(48.dp)
        }
    }

    // The monogram ring is 2 dp at rest and 4 dp while the row is focused; 3 dp from the circle's
    // left extreme (4 dp row padding + 3 dp) is outside the rest ring and inside the focused one.
    private val ringProbe = 4.dp + 3.dp

    @Test
    fun focusThickensTheRingOfTheFilledStartRow() {
        state = TimerState()
        show(width = 320.dp, height = 470.dp, keyboardMode = true)
        val row = rule.pageTo("Start")
        assertEquals(EinkColors.Light.content.toArgb(), pixelFromLeft(rule, row, ringProbe))
        row.focus(rule)
        assertEquals(EinkColors.Light.background.toArgb(), pixelFromLeft(rule, row, ringProbe))
    }

    @Test
    fun focusThickensTheRingOfAPlainRow() {
        state = TimerState()
        show(width = 320.dp, height = 470.dp, keyboardMode = true)
        val row = rule.pageTo("Labels")
        assertEquals(EinkColors.Light.background.toArgb(), pixelFromLeft(rule, row, ringProbe))
        row.focus(rule)
        assertEquals(EinkColors.Light.content.toArgb(), pixelFromLeft(rule, row, ringProbe))
    }
}
