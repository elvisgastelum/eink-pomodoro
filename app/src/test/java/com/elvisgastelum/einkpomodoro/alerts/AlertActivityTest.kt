package com.elvisgastelum.einkpomodoro.alerts

import android.content.Context
import android.content.Intent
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
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AlertActivityTest {

    @get:Rule
    val rule = createEmptyComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext<EinkPomodoroApp>()

    private fun launch(phase: String): ActivityScenario<AlertActivity> =
        ActivityScenario.launch(
            Intent(context, AlertActivity::class.java).putExtra(TimerBroadcasts.EXTRA_PHASE, phase),
        )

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
    fun dismissFinishesTheActivity() {
        launch("WORK").use { scenario ->
            rule.onNodeWithText(context.getString(R.string.alert_dismiss)).performClick()
            rule.waitForIdle()

            var finishing = false
            scenario.onActivity { finishing = it.isFinishing }
            assertTrue(finishing)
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
