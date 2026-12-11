package com.elvisgastelum.einkpomodoro.alerts

import android.content.Context
import android.content.Intent
import android.view.KeyEvent
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.elvisgastelum.einkpomodoro.EinkPomodoroApp
import com.elvisgastelum.einkpomodoro.R
import com.elvisgastelum.einkpomodoro.domain.timer.Phase
import com.elvisgastelum.einkpomodoro.service.TimerBroadcasts
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.EINK_PAGE_RAIL_TAG
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The alert at 2x system font on the default 320 x 470 dp window: it pages with the rail like every
 * other screen once its text needs two pages (in Spanish), Dismiss stays fixed under the pages, and
 * the volume keys turn its pages.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AlertActivityLargeTextTest {

    @get:Rule
    val rule = createEmptyComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext<EinkPomodoroApp>()

    @Before
    fun largeSystemFont() {
        // The system font scale reaches the activity's own window; a LocalDensity override can't.
        RuntimeEnvironment.setFontScale(2f)
    }

    /** The focus alert, which has the longest title. */
    private fun launch(): ActivityScenario<AlertActivity> = ActivityScenario.launch(
        Intent(context, AlertActivity::class.java).putExtra(TimerBroadcasts.EXTRA_PHASE, Phase.WORK.name),
    )

    private fun pager() = rule.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.PageDown))

    private fun isPlaced(text: String) = rule.onNodeWithText(text).fetchSemanticsNode().layoutInfo.isPlaced

    /** The alert's page step: goes back to the first page, then pages forward to the row with [text]. */
    private fun pageTo(text: String): SemanticsNode {
        repeat(MAX_PAGES) {
            pager().performSemanticsAction(SemanticsActions.PageUp)
            rule.waitForIdle()
        }
        repeat(MAX_PAGES) {
            if (isPlaced(text)) return rule.onNodeWithText(text).fetchSemanticsNode()
            pager().performSemanticsAction(SemanticsActions.PageDown)
            rule.waitForIdle()
        }
        throw AssertionError("No page of the first $MAX_PAGES holds: $text")
    }

    /** [node]'s unclipped bottom: bounds in root are already clipped by the page. */
    private fun bottomOf(node: SemanticsNode): Float = node.positionInRoot.y + node.size.height

    /** Presses and releases [code]; returns whether the alert consumed both. */
    private fun AlertActivity.pageKey(code: Int): Boolean =
        onKeyDown(code, KeyEvent(KeyEvent.ACTION_DOWN, code)) and
            onKeyUp(code, KeyEvent(KeyEvent.ACTION_UP, code))

    @Test
    fun englishAlertFitsOnePageWithDismissOnScreen() {
        launch().use {
            // The English title and body fit one page at 2x, so no rail shows and the volume keys
            // keep the system volume.
            rule.onNodeWithTag(EINK_PAGE_RAIL_TAG).assertDoesNotExist()
            val textBottom = listOf(R.string.alert_title_focus, R.string.alert_body).map { id ->
                bottomOf(rule.onNodeWithText(context.getString(id)).assertIsDisplayed().fetchSemanticsNode())
            }.max()
            val button = assertDismissWholeOnScreen()
            assertTrue(
                "Dismiss starts at ${button.positionInRoot.y}, over the text ending at $textBottom",
                button.positionInRoot.y >= textBottom - 0.5f,
            )
        }
    }

    @Test
    @Config(qualifiers = "es")
    fun spanishAlertPagesWithDismissOnScreenOnEveryPage() {
        launch().use {
            // The Spanish title and body don't fit one page at 2x, so the rail shows.
            rule.onNodeWithTag(EINK_PAGE_RAIL_TAG).assertIsDisplayed()
            val pageBottom = bottomOf(pager().fetchSemanticsNode())
            listOf(R.string.alert_title_focus, R.string.alert_body).map(context::getString).forEach { text ->
                val row = pageTo(text)
                assertTrue(
                    "$text ends at ${bottomOf(row)}, past the page bottom $pageBottom",
                    bottomOf(row) <= pageBottom + 0.5f,
                )
                // Dismiss sits fixed under the pages: whole and on screen on every page.
                val button = assertDismissWholeOnScreen()
                assertTrue(
                    "Dismiss starts at ${button.positionInRoot.y}, over the pages ending at $pageBottom",
                    button.positionInRoot.y >= pageBottom - 0.5f,
                )
            }
        }
    }

    /** Dismiss is displayed and ends inside the alert's content area; returns its node. */
    private fun assertDismissWholeOnScreen(): SemanticsNode {
        val screenBottom = bottomOf(rule.onNodeWithTag(ALERT_SAFE_AREA_TAG).fetchSemanticsNode())
        val button = rule.onNodeWithText(context.getString(R.string.alert_dismiss))
            .assertIsDisplayed()
            .fetchSemanticsNode()
        assertTrue(
            "Dismiss ends at ${bottomOf(button)}, past the screen bottom $screenBottom",
            bottomOf(button) <= screenBottom + 0.5f,
        )
        return button
    }

    @Test
    @Config(qualifiers = "es")
    fun volumeKeysTurnTheAlertPages() {
        launch().use { scenario ->
            val title = context.getString(R.string.alert_title_focus)
            assertTrue(isPlaced(title))
            var consumed = false

            scenario.onActivity { consumed = it.pageKey(KeyEvent.KEYCODE_VOLUME_DOWN) }
            rule.waitForIdle()
            assertTrue("volume down is consumed", consumed)
            assertFalse("volume down shows the next page", isPlaced(title))

            scenario.onActivity { consumed = it.pageKey(KeyEvent.KEYCODE_VOLUME_UP) }
            rule.waitForIdle()
            assertTrue("volume up is consumed", consumed)
            assertTrue("volume up shows the first page again", isPlaced(title))
        }
    }

    private companion object {
        const val MAX_PAGES = 10
    }
}
