package com.elvisgastelum.einkpomodoro.ui.navigation

import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.test.core.app.ApplicationProvider
import com.elvisgastelum.einkpomodoro.EinkPomodoroApp
import com.elvisgastelum.einkpomodoro.R
import com.elvisgastelum.einkpomodoro.data.settings.Settings
import com.elvisgastelum.einkpomodoro.di.AppContainer
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.KeyboardInputMode
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.focus
import com.elvisgastelum.einkpomodoro.ui.designsystem.refresh.RefreshController
import com.elvisgastelum.einkpomodoro.ui.settings.pageTo
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Opening the screens panel without the swipe: Ctrl+G (and Menu) from a keyboard, routed through
 * the Activity so they work with nothing focused, and the "Go to" accessibility action TalkBack
 * offers on every panel screen.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], shadows = [CtrlLetterKeyCharacterMapShadow::class])
class OpenScreensPanelTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val app = ApplicationProvider.getApplicationContext<EinkPomodoroApp>()
    private val container: AppContainer = app.container
    private val controller = RefreshController { true }
    private val keys = ScreensPanelKeyRouter()

    private val ctrl = KeyEvent.META_CTRL_ON or KeyEvent.META_CTRL_LEFT_ON

    private fun show(settings: Settings = Settings(onboardingDone = true)) {
        rule.setContent {
            CompositionLocalProvider(LocalScreensPanelKeyRouter provides keys) {
                KeyboardInputMode {
                    AppShellContent(container, settings, keepScreenOn = false, refreshController = controller)
                }
            }
        }
        advance(500)
    }

    private fun advance(millis: Long) {
        rule.mainClock.advanceTimeBy(millis)
        rule.waitForIdle()
    }

    /**
     * Presses and releases [keyCode] with [metaState] the way MainActivity gets it: the window gives
     * the key to the views first, and a key none of them consumed reaches the Activity, which
     * forwards it to [keys]. Returns true when the press was consumed by either.
     */
    private fun press(keyCode: Int, metaState: Int = 0): Boolean {
        var consumed = false
        rule.runOnUiThread {
            val down = KeyEvent(0L, 0L, KeyEvent.ACTION_DOWN, keyCode, 0, metaState)
            consumed = rule.activity.dispatchKeyEvent(down) || keys.onKeyDown(keyCode, down)
            val up = KeyEvent(0L, 0L, KeyEvent.ACTION_UP, keyCode, 0, metaState)
            if (!rule.activity.dispatchKeyEvent(up)) keys.onKeyUp(keyCode, up)
        }
        advance(500)
        return consumed
    }

    private fun pressCtrlG(): Boolean = press(KeyEvent.KEYCODE_G, ctrl)

    /** Presses [key] on the focused node, as a keyboard's Tab or Enter does. */
    private fun pressComposeKey(key: Key) {
        rule.onRoot().performKeyInput { pressKey(key) }
        advance(500)
    }

    private fun pressBack() {
        rule.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        advance(500)
    }

    private fun assertNothingFocused() {
        rule.onAllNodes(isFocused(), useUnmergedTree = true).assertCountEquals(0)
    }

    /** The panel is open over [current]: its row is the selected one. */
    private fun assertPanelFor(current: String) {
        rule.onNodeWithTag(SCREENS_PANEL_TAG).assertIsDisplayed()
        SCREENS_PANEL_ROUTES.forEach { route ->
            val row = rule.onNodeWithTag(screensPanelRowTag(route))
            if (route == current) row.assertIsSelected() else row.assertIsNotSelected()
        }
    }

    private fun assertPanelGone() {
        rule.onNodeWithTag(SCREENS_PANEL_TAG).assertDoesNotExist()
    }

    /** Tabs through the open panel until [route]'s row has focus. */
    private fun tabToRow(route: String) {
        val row = hasTestTag(screensPanelRowTag(route))
        repeat(SCREENS_PANEL_ROUTES.size + 2) {
            if (rule.onAllNodes(row and isFocused()).fetchSemanticsNodes().isNotEmpty()) return@repeat
            pressComposeKey(Key.Tab)
        }
        rule.onNode(row).assert(isFocused())
    }

    @Test
    fun ctrlGOpensClosesAndPicksAScreenOnEveryPanelScreen() {
        show()
        rule.awaitScreenTitle(Routes.TIMER)
        // A fresh screen: nothing has focus yet, which a key handler in the composition never sees.
        assertNothingFocused()
        val tour = listOf(Routes.TIMER, Routes.STATS, Routes.LABELS, Routes.SETTINGS, Routes.TIMER)
        tour.zipWithNext().forEach { (from, to) ->
            assertTrue(pressCtrlG())
            assertPanelFor(from)
            assertTrue(pressCtrlG())
            assertPanelGone()
            rule.awaitScreenTitle(from)
            assertTrue(pressCtrlG())
            assertPanelFor(from)
            tabToRow(to)
            pressComposeKey(Key.Enter)
            assertPanelGone()
            rule.awaitScreenTitle(to)
        }
    }

    @Test
    fun menuKeyOpensAndClosesThePanelWithNothingFocused() {
        show()
        rule.awaitScreenTitle(Routes.TIMER)
        assertNothingFocused()
        assertTrue(press(KeyEvent.KEYCODE_MENU))
        assertPanelFor(Routes.TIMER)
        assertTrue(press(KeyEvent.KEYCODE_MENU))
        assertPanelGone()
        rule.awaitScreenTitle(Routes.TIMER)
    }

    @Test
    fun typingInTheLabelsFieldNeverOpensThePanelButCtrlGDoes() {
        show()
        rule.openThroughPanel(Routes.LABELS)
        val field = rule.onNode(hasSetTextAction())
        field.focus(rule)
        press(KeyEvent.KEYCODE_G)
        press(KeyEvent.KEYCODE_G, KeyEvent.META_SHIFT_ON or KeyEvent.META_SHIFT_LEFT_ON)
        assertPanelGone()
        field.assertTextContains("gG")
        // Ctrl+G types nothing, so the field passes it on and it still reaches the panel.
        assertTrue(pressCtrlG())
        assertPanelFor(Routes.LABELS)
        pressBack()
        assertPanelGone()
        field.assertTextContains("gG")
    }

    @Test
    fun ctrlGPassesThroughOnOnboarding() {
        show(Settings(onboardingDone = false))
        rule.waitForIdle()
        assertFalse(pressCtrlG())
        assertPanelGone()
    }

    @Test
    fun goToActionOpensThePanelOnStatsLabelsAndSettings() {
        // TalkBack can't swipe: like the timer, every other panel screen offers "Go to" on its title.
        show()
        listOf(Routes.STATS, Routes.LABELS, Routes.SETTINGS).forEach { route ->
            rule.openThroughPanel(route)
            rule.performGoToAction(SCREEN_TITLE_TAG)
            advance(500)
            assertPanelFor(route)
            pressBack()
            assertPanelGone()
            rule.awaitScreenTitle(route)
        }
    }

    @Test
    fun goToActionOpensThePanelFromEverySettingsSection() {
        // Each Settings section starts a page, so its heading carries "Go to" as well as the title
        // on the first page; closing the panel returns to the same page.
        show()
        rule.openThroughPanel(Routes.SETTINGS)
        val isHeading = SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)
        listOf(
            R.string.settings_display_heading,
            R.string.settings_double_tap_heading,
            R.string.settings_alerts_heading,
            R.string.settings_permissions_heading,
            R.string.portability_heading,
        ).forEach { id ->
            val heading = hasText(rule.activity.getString(id)) and isHeading
            rule.pageTo(heading)
            rule.performGoToAction(heading)
            advance(500)
            assertPanelFor(Routes.SETTINGS)
            pressBack()
            assertPanelGone()
            assertTrue(rule.onAllNodes(heading).fetchSemanticsNodes().single().layoutInfo.isPlaced)
        }
    }
}
