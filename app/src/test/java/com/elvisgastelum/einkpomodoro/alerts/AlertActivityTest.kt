package com.elvisgastelum.einkpomodoro.alerts

import android.content.Context
import android.content.Intent
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.elvisgastelum.einkpomodoro.EinkPomodoroApp
import com.elvisgastelum.einkpomodoro.R
import com.elvisgastelum.einkpomodoro.service.TimerBroadcasts
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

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
