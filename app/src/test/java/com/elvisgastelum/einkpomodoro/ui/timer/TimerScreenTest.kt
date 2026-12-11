package com.elvisgastelum.einkpomodoro.ui.timer

import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.elvisgastelum.einkpomodoro.EinkPomodoroApp
import com.elvisgastelum.einkpomodoro.di.AppContainer
import com.elvisgastelum.einkpomodoro.service.TimerServiceIntents
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TimerScreenTest {

    @get:Rule
    val rule = createComposeRule()

    private val app = ApplicationProvider.getApplicationContext<EinkPomodoroApp>()
    private val container: AppContainer = app.container

    @Test
    fun showsTitleAndStartsTheServiceFromIdle() {
        rule.setContent { EinkTheme { TimerScreen(container) { } } }
        rule.onNodeWithTag("screen_title").assertTextEquals("Timer")
        rule.waitUntil(timeoutMillis = 10_000) {
            rule.onAllNodesWithText("Start").fetchSemanticsNodes().isNotEmpty()
        }
        rule.pageTo("Start").performClick()
        // A Start tapped before the labels load from the database runs once they have.
        rule.waitUntil(timeoutMillis = 10_000) { shadowOf(app).peekNextStartedService() != null }
        val started = shadowOf(app).nextStartedService
        assertEquals(TimerServiceIntents.ACTION_START, started?.action)
    }
}
