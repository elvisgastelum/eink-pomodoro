package com.elvisgastelum.einkpomodoro.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.EinkButton
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.EinkPagedLayout
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.EinkPagedState
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class DoubleTapHostTest {

    @get:Rule
    val rule = createComposeRule()

    private var doubleTaps = 0
    private var buttonClicks = 0

    private fun TouchInjectionScope.empty() = Offset(width * 0.5f, height * 0.8f)
    private fun TouchInjectionScope.onButton() = Offset(width * 0.5f, height * 0.1f)

    private fun setHost(onDoubleTap: (() -> Unit)? = { doubleTaps++ }) {
        rule.setContent {
            EinkTheme {
                DoubleTapHost(onDoubleTap, Modifier.size(320.dp, 480.dp).testTag("host")) {
                    EinkButton(
                        text = "Go",
                        onClick = { buttonClicks++ },
                        modifier = Modifier.fillMaxWidth().height(96.dp).testTag("button"),
                    )
                }
            }
        }
        rule.waitForIdle()
    }

    private fun settle() {
        rule.mainClock.advanceTimeBy(1_000)
        rule.waitForIdle()
    }

    @Test
    fun doubleTapOnEmptySpaceRunsTheCallbackOnce() {
        setHost()
        rule.onNodeWithTag("host").performTouchInput { click(empty()); advanceEventTime(100); click(empty()) }
        settle()
        assertEquals(1, doubleTaps)
        assertEquals(0, buttonClicks)
    }

    @Test
    fun singleTapDoesNothing() {
        setHost()
        rule.onNodeWithTag("host").performTouchInput { click(empty()) }
        settle()
        assertEquals(0, doubleTaps)
        assertEquals(0, buttonClicks)
    }

    @Test
    fun tapsFartherApartThanTheTimeoutDoNothing() {
        setHost()
        rule.onNodeWithTag("host").performTouchInput { click(empty()); advanceEventTime(1_000); click(empty()) }
        settle()
        assertEquals(0, doubleTaps)
        assertEquals(0, buttonClicks)
    }

    @Test
    fun doubleTapOnTheButtonClicksTwiceAndNeverRunsTheCallback() {
        setHost()
        rule.onNodeWithTag("host").performTouchInput { click(onButton()); advanceEventTime(100); click(onButton()) }
        settle()
        assertEquals(2, buttonClicks)
        assertEquals(0, doubleTaps)
    }

    @Test
    fun doubleTapOnADisabledButtonNeverRunsTheCallbackNorClicks() {
        rule.setContent {
            EinkTheme {
                DoubleTapHost({ doubleTaps++ }, Modifier.size(320.dp, 480.dp).testTag("host")) {
                    EinkButton(
                        text = "Go",
                        onClick = { buttonClicks++ },
                        enabled = false,
                        modifier = Modifier.fillMaxWidth().height(96.dp).testTag("button"),
                    )
                }
            }
        }
        rule.waitForIdle()
        rule.onNodeWithTag("host").performTouchInput { click(onButton()); advanceEventTime(100); click(onButton()) }
        settle()
        assertEquals(0, buttonClicks)
        assertEquals(0, doubleTaps)
    }

    @Test
    fun emptyTapThenButtonTapDoesNothing() {
        setHost()
        rule.onNodeWithTag("host").performTouchInput { click(empty()); advanceEventTime(100); click(onButton()) }
        settle()
        assertEquals(0, doubleTaps)
        assertEquals(1, buttonClicks)
    }

    @Test
    fun buttonTapThenEmptyTapDoesNothing() {
        setHost()
        rule.onNodeWithTag("host").performTouchInput { click(onButton()); advanceEventTime(100); click(empty()) }
        settle()
        assertEquals(0, doubleTaps)
        assertEquals(1, buttonClicks)
    }

    @Test
    fun swipeDoesNothing() {
        setHost()
        rule.onNodeWithTag("host").performTouchInput { swipeUp() }
        settle()
        assertEquals(0, doubleTaps)
        assertEquals(0, buttonClicks)
    }

    @Test
    fun twoQuickSwipesDoNothing() {
        setHost()
        rule.onNodeWithTag("host").performTouchInput { swipeUp(); advanceEventTime(100); swipeUp() }
        settle()
        assertEquals(0, doubleTaps)
        assertEquals(0, buttonClicks)
    }

    @Test
    fun nullCallbackDoesNothingAndTheButtonStillClicks() {
        setHost(onDoubleTap = null)
        rule.onNodeWithTag("host").performTouchInput { click(empty()); advanceEventTime(100); click(empty()) }
        settle()
        assertEquals(0, doubleTaps)
        rule.onNodeWithTag("button").performClick()
        settle()
        assertEquals(1, buttonClicks)
        assertEquals(0, doubleTaps)
    }

    @Test
    fun switchingTheCallbackToNullStopsIt() {
        var callback by mutableStateOf<(() -> Unit)?>({ doubleTaps++ })
        rule.setContent {
            EinkTheme { DoubleTapHost(callback, Modifier.size(320.dp, 480.dp).testTag("host")) {} }
        }
        rule.waitForIdle()
        rule.onNodeWithTag("host").performTouchInput { click(empty()); advanceEventTime(100); click(empty()) }
        settle()
        assertEquals(1, doubleTaps)
        callback = null
        rule.waitForIdle()
        rule.onNodeWithTag("host").performTouchInput { click(empty()); advanceEventTime(100); click(empty()) }
        settle()
        assertEquals(1, doubleTaps)
    }

    @Test
    fun switchingBetweenCallbacksRunsTheLatest() {
        var first = 0
        var second = 0
        var callback by mutableStateOf<(() -> Unit)?>({ first++ })
        rule.setContent {
            EinkTheme { DoubleTapHost(callback, Modifier.size(320.dp, 480.dp).testTag("host")) {} }
        }
        rule.waitForIdle()
        callback = { second++ }
        rule.waitForIdle()
        rule.onNodeWithTag("host").performTouchInput { click(empty()); advanceEventTime(100); click(empty()) }
        settle()
        assertEquals(0, first)
        assertEquals(1, second)
    }

    @Test
    fun singleButtonClickRunsImmediatelyWithoutWaitingForASecondTap() {
        setHost()
        rule.mainClock.autoAdvance = false
        rule.onNodeWithTag("button").performClick()
        assertEquals(1, buttonClicks)
        assertEquals(0, doubleTaps)
        rule.mainClock.autoAdvance = true
        settle()
        assertEquals(1, buttonClicks)
        assertEquals(0, doubleTaps)
    }

    private fun setPaged(state: EinkPagedState) {
        rule.setContent {
            EinkTheme {
                DoubleTapHost({ doubleTaps++ }, Modifier.size(320.dp, 480.dp)) {
                    EinkPagedLayout(Modifier.size(320.dp, 480.dp).testTag("paged"), state) {
                        section("a") {
                            rows((0 until 12).toList(), key = { it }) { i ->
                                Box(Modifier.fillMaxWidth().height(100.dp)) { BasicText("r$i") }
                            }
                        }
                    }
                }
            }
        }
        rule.waitForIdle()
    }

    @Test
    fun doubleTapOnAPagedRowRunsTheCallbackAndKeepsThePage() {
        val state = EinkPagedState()
        setPaged(state)
        rule.onNodeWithTag("paged").performTouchInput { val away = Offset(width * 0.4f, height * 0.5f); click(away); advanceEventTime(100); click(away) }
        settle()
        assertEquals(1, doubleTaps)
        assertEquals(0, state.currentPage)
    }

    @Test
    fun swipeOnThePagedLayoutChangesPageWithoutTheCallback() {
        val state = EinkPagedState()
        setPaged(state)
        rule.onNodeWithTag("paged").performTouchInput { swipeUp() }
        settle()
        assertEquals(1, state.currentPage)
        assertEquals(0, doubleTaps)
    }

    @Test
    fun railDotTapsChangeThePageWithoutTheCallback() {
        val state = EinkPagedState()
        setPaged(state)
        rule.onNodeWithContentDescription("Go to page 3").performClick()
        settle()
        assertEquals(2, state.currentPage)
        rule.onNodeWithContentDescription("Go to page 3").performTouchInput {
            click(); advanceEventTime(100); click()
        }
        settle()
        assertEquals(2, state.currentPage)
        assertEquals(0, doubleTaps)
    }
}
