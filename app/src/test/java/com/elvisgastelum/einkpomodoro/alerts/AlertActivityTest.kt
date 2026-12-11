package com.elvisgastelum.einkpomodoro.alerts

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.view.KeyEvent
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.elvisgastelum.einkpomodoro.EinkPomodoroApp
import com.elvisgastelum.einkpomodoro.R
import com.elvisgastelum.einkpomodoro.service.TimerBroadcasts
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.assertMainButtonLook
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.assertWidthFollowsText
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AlertActivityTest {

    @get:Rule
    val rule = createEmptyComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext<EinkPomodoroApp>()

    private val notifications = shadowOf(context.getSystemService(NotificationManager::class.java))

    private fun launch(phase: String): ActivityScenario<AlertActivity> =
        ActivityScenario.launch(
            Intent(context, AlertActivity::class.java).putExtra(TimerBroadcasts.EXTRA_PHASE, phase),
        )

    /** Posts the session-end notification the alert belongs to. */
    private fun postSessionEnd() {
        SessionEndNotifier(context).post(
            SessionEndedEvent(phase = "WORK", status = null, completed = true, sessionUuid = "u1", nextStarted = false),
            fullScreen = false,
        )
        assertNotNull(notifications.getNotification(SessionEndNotifier.NOTIFICATION_ID))
    }

    private fun assertFinishedAndNotificationCleared(scenario: ActivityScenario<AlertActivity>) {
        var finishing = false
        scenario.onActivity { finishing = it.isFinishing }
        assertTrue(finishing)
        assertNull(notifications.getNotification(SessionEndNotifier.NOTIFICATION_ID))
    }

    @Test
    fun showsFocusTitleForWorkPhase() {
        launch("WORK").use {
            rule.onNodeWithText(context.getString(R.string.alert_title_focus)).assertExists()
        }
    }

    @Test
    fun showsBreakTitleForBreakPhase() {
        launch("SHORT_BREAK").use {
            rule.onNodeWithText(context.getString(R.string.alert_title_break)).assertExists()
        }
    }

    @Test
    fun dismissFinishesTheActivityAndClearsTheNotification() {
        postSessionEnd()
        launch("WORK").use { scenario ->
            rule.onNodeWithText(context.getString(R.string.alert_dismiss)).performClick()
            rule.waitForIdle()

            assertFinishedAndNotificationCleared(scenario)
        }
    }

    @Test
    fun backClearsTheNotificationAsDismissDoes() {
        postSessionEnd()
        launch("WORK").use { scenario ->
            // Through the activity's own key handling, which also routes the volume keys.
            scenario.onActivity { activity ->
                activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BACK))
                activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BACK))
            }
            rule.waitForIdle()

            assertFinishedAndNotificationCleared(scenario)
        }
    }

    @Test
    fun dismissCentersUnderTheText() {
        launch("WORK").use {
            fun centerOf(id: Int): Float {
                val node = rule.onNodeWithText(context.getString(id)).fetchSemanticsNode()
                return node.positionInRoot.x + node.size.width / 2f
            }
            val title = centerOf(R.string.alert_title_focus)
            val dismiss = centerOf(R.string.alert_dismiss)
            assertEquals("Dismiss centers at $dismiss, the title at $title", title, dismiss, 0.5f)
        }
    }

    @Test
    fun volumeKeysKeepTheSystemVolumeWhileTheAlertFitsOnePage() {
        launch("WORK").use { scenario ->
            scenario.onActivity { activity ->
                listOf(KeyEvent.KEYCODE_VOLUME_DOWN, KeyEvent.KEYCODE_VOLUME_UP).forEach { code ->
                    assertFalse(activity.onKeyDown(code, KeyEvent(KeyEvent.ACTION_DOWN, code)))
                    assertFalse(activity.onKeyUp(code, KeyEvent(KeyEvent.ACTION_UP, code)))
                }
            }
        }
    }
}

/** The Dismiss button's look, in its own class because pixel tests need native graphics. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AlertActivityButtonTest {

    @get:Rule
    val rule = createAndroidComposeRule<AlertActivity>()

    @Test
    fun dismissLooksMainAndFollowsItsText() {
        val dismiss = rule.onNodeWithText(rule.activity.getString(R.string.alert_dismiss))
        assertMainButtonLook(rule, dismiss, EinkColors.Light)
        assertWidthFollowsText(rule, dismiss)
    }
}
