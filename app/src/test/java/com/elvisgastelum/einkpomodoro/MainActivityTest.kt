package com.elvisgastelum.einkpomodoro

import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MainActivityTest {

    @get:Rule
    val rule = createEmptyComposeRule()

    @Test
    fun freshInstallShowsOnboarding() {
        val context = ApplicationProvider.getApplicationContext<EinkPomodoroApp>()
        ActivityScenario.launch(MainActivity::class.java).use {
            rule.waitUntil(5_000) {
                rule.onAllNodesWithTag("screen_title").fetchSemanticsNodes().isNotEmpty()
            }
            rule.onNodeWithTag("screen_title")
                .assertTextEquals(context.getString(R.string.nav_title_onboarding))
        }
    }
}
