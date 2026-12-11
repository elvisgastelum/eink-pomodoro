package com.elvisgastelum.einkpomodoro.ui.navigation

import android.content.Context
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.elvisgastelum.einkpomodoro.R
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue

/**
 * Where a test swipe that opens the screens panel starts, measured in from the right edge. With
 * gesture navigation a swipe from the edge itself is the system Back gesture, so users start the
 * panel swipe a little inside the screen, and so do the tests.
 */
internal val PANEL_SWIPE_EDGE_INSET = 48.dp

/** How long a test waits for a screen opened through the panel to show its title. */
internal const val SCREEN_LOAD_TIMEOUT_MS = 5_000L

private val TITLES = mapOf(
    Routes.TIMER to R.string.nav_title_timer,
    Routes.STATS to R.string.nav_title_stats,
    Routes.LABELS to R.string.nav_title_labels,
    Routes.SETTINGS to R.string.nav_title_settings,
)

/** The title [route] shows in its [SCREEN_TITLE_TAG] node. */
internal fun screenTitle(route: String): String =
    ApplicationProvider.getApplicationContext<Context>().getString(TITLES.getValue(route))

/**
 * Swipes the shell right to left, from [PANEL_SWIPE_EDGE_INSET] inside its right edge across 240 dp
 * at mid height, which opens the screens panel on a panel screen.
 */
internal fun ComposeTestRule.swipePanelOpen() {
    onNodeWithTag(APP_SHELL_TAG).performTouchInput {
        val start = Offset(right - PANEL_SWIPE_EDGE_INSET.toPx(), center.y)
        swipe(start, Offset(start.x - 240.dp.toPx(), start.y))
    }
    waitForIdle()
}

/**
 * Opens [route] the way a user does now that the timer has no screen rows: swipes the screens
 * panel open, taps the route's row, then waits until the screen title is the route's title. A
 * screen that never shows fails here, naming the title it found, instead of in a later step.
 */
internal fun ComposeTestRule.openThroughPanel(route: String) {
    swipePanelOpen()
    onNodeWithTag(screensPanelRowTag(route)).performClick()
    awaitScreenTitle(route)
}

/** Waits until the only screen title on screen is [route]'s; fails naming what it found instead. */
internal fun ComposeTestRule.awaitScreenTitle(route: String) {
    val expected = screenTitle(route)
    fun titles() = onAllNodesWithTag(SCREEN_TITLE_TAG).fetchSemanticsNodes(atLeastOneRootRequired = false)
        .map { node -> node.config.getOrNull(SemanticsProperties.Text)?.joinToString().orEmpty() }
    try {
        waitUntil(SCREEN_LOAD_TIMEOUT_MS) { titles() == listOf(expected) }
    } catch (e: ComposeTimeoutException) {
        throw AssertionError(
            "expected the \"$expected\" screen within $SCREEN_LOAD_TIMEOUT_MS ms, but the titles are ${titles()}",
            e,
        )
    }
}

/**
 * Runs the "Go to" accessibility action of the node tagged [tag], as TalkBack's actions menu does,
 * and fails when the node has no such action.
 */
internal fun ComposeTestRule.performGoToAction(tag: String) = performGoToAction(hasTestTag(tag))

/** Runs the "Go to" accessibility action of the one node matching [matcher]; see the tag overload. */
internal fun ComposeTestRule.performGoToAction(matcher: SemanticsMatcher) {
    val label = ApplicationProvider.getApplicationContext<Context>().getString(R.string.nav_panel_title)
    val action = onNode(matcher).fetchSemanticsNode().config
        .getOrNull(SemanticsActions.CustomActions)
        ?.singleOrNull { it.label == label }
    assertNotNull("no $label action on ${matcher.description}", action)
    runOnIdle { assertTrue(action!!.action()) }
}
