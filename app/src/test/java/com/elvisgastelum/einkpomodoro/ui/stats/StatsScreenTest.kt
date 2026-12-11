package com.elvisgastelum.einkpomodoro.ui.stats

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.elvisgastelum.einkpomodoro.EinkPomodoroApp
import com.elvisgastelum.einkpomodoro.di.AppContainer
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.assertPlainButtonLook
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.assertWidthFollowsText
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkColors
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkTheme
import com.elvisgastelum.einkpomodoro.ui.navigation.Routes
import com.elvisgastelum.einkpomodoro.ui.navigation.SCREEN_TITLE_TAG
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Smoke test of the public [StatsScreen]; state behavior lives in [StatsScreenStateTest]. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class StatsScreenTest {

    @get:Rule
    val rule = createComposeRule()

    private val container: AppContainer =
        ApplicationProvider.getApplicationContext<EinkPomodoroApp>().container

    @Test
    fun showsTitleAndNavigatesBackToTimer() {
        val routes = mutableListOf<String>()
        rule.setContent { EinkTheme { StatsScreen(container) { routes += it } } }
        rule.waitUntil(timeoutMillis = 10_000) {
            rule.onAllNodesWithTag(SCREEN_TITLE_TAG).fetchSemanticsNodes().isNotEmpty() &&
                rule.onAllNodesWithText("Back to timer").fetchSemanticsNodes().isNotEmpty()
        }
        rule.onNodeWithText("Back to timer").performClick()
        assertEquals(listOf(Routes.TIMER), routes)
    }

    @Test
    fun backToTimerLooksPlainAndFollowsItsText() {
        rule.setContent { EinkTheme { StatsScreen(container) {} } }
        rule.waitUntil(timeoutMillis = 10_000) {
            rule.onAllNodesWithText("Back to timer").fetchSemanticsNodes().isNotEmpty()
        }
        val back = rule.onNodeWithText("Back to timer")
        assertPlainButtonLook(rule, back, EinkColors.Light)
        assertWidthFollowsText(rule, back)
    }
}
