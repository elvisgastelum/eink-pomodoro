package com.elvisgastelum.einkpomodoro

import android.view.KeyEvent
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.elvisgastelum.einkpomodoro.ui.navigation.SCREENS_PANEL_TAG
import com.elvisgastelum.einkpomodoro.ui.navigation.SCREEN_TITLE_TAG
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MainActivityScreensPanelKeysTest {

    @get:Rule
    val rule = createEmptyComposeRule()

    private val app = ApplicationProvider.getApplicationContext<EinkPomodoroApp>()

    private val ctrl = KeyEvent.META_CTRL_ON or KeyEvent.META_CTRL_LEFT_ON

    private fun event(action: Int, code: Int, metaState: Int = 0) = KeyEvent(0L, 0L, action, code, 0, metaState)

    private fun titles(): List<String> =
        rule.onAllNodesWithTag(SCREEN_TITLE_TAG).fetchSemanticsNodes(atLeastOneRootRequired = false)
            .map { it.config.getOrNull(SemanticsProperties.Text)?.joinToString().orEmpty() }

    private fun panelShown(): Boolean =
        rule.onAllNodesWithTag(SCREENS_PANEL_TAG).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()

    @Test
    fun ctrlGAndMenuReachTheScreensPanelThroughTheWindow() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                var toggles = 0
                activity.screensPanelKeyRouter.register { toggles++ }

                // Dispatched like the window does, so the views see the key before the Activity.
                assertTrue(activity.dispatchKeyEvent(event(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_G, ctrl)))
                assertEquals(0, toggles)
                assertTrue(activity.dispatchKeyEvent(event(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_G, ctrl)))
                assertEquals(1, toggles)

                assertTrue(activity.dispatchKeyEvent(event(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MENU)))
                assertTrue(activity.dispatchKeyEvent(event(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MENU)))
                assertEquals(2, toggles)
            }
        }
    }

    @Test
    fun ctrlGOpensTheAppsScreensPanelOnTheTimer() {
        val timer = app.getString(R.string.nav_title_timer)
        val skip = app.getString(R.string.onboarding_skip)
        try {
            showTimerAndPressCtrlG(timer, skip)
        } finally {
            // Skipping onboarding stored onboardingDone; later tests expect a fresh install.
            runBlocking { app.container.settingsRepository.setOnboardingDone(false) }
        }
    }

    private fun showTimerAndPressCtrlG(timer: String, skip: String) {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            // A fresh install starts on onboarding, which has no panel; skipping every step opens
            // the timer.
            rule.waitUntil(5_000) { titles().isNotEmpty() }
            repeat(10) {
                if (titles() != listOf(timer) && rule.onAllNodesWithText(skip).fetchSemanticsNodes().isNotEmpty()) {
                    rule.onNodeWithText(skip).performClick()
                    rule.waitForIdle()
                }
            }
            rule.waitUntil(5_000) { titles() == listOf(timer) }

            // The shell registered with the Activity's own router, so the key opens the real panel.
            scenario.onActivity { activity ->
                assertTrue(activity.dispatchKeyEvent(event(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_G, ctrl)))
                assertTrue(activity.dispatchKeyEvent(event(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_G, ctrl)))
            }
            rule.waitUntil(5_000) { panelShown() }
        }
    }
}
