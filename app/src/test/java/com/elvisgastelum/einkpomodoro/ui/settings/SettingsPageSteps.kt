package com.elvisgastelum.einkpomodoro.ui.settings

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.performClick
import com.elvisgastelum.einkpomodoro.R

/**
 * The "page step" of the paged Settings screen, the replacement for `performScrollTo`.
 *
 * Rows of other pages stay composed but are not placed. When no node matching [matcher] is placed,
 * this taps the rail dots in turn (page 1, 2, 3...) until one is, and returns it. Throws an
 * [AssertionError] when no page holds the node.
 */
internal fun <A : ComponentActivity> AndroidComposeTestRule<*, A>.pageTo(
    matcher: SemanticsMatcher,
): SemanticsNodeInteraction {
    fun placed() = onAllNodes(matcher).fetchSemanticsNodes().any { it.layoutInfo.isPlaced }
    if (placed()) return onNode(matcher)
    var page = 1
    while (true) {
        val dot = hasContentDescription(activity.getString(R.string.designsystem_paged_go_to_page, page))
        if (onAllNodes(dot).fetchSemanticsNodes(atLeastOneRootRequired = false).isEmpty()) break
        onNode(dot).performClick()
        waitForIdle()
        if (placed()) return onNode(matcher)
        page++
    }
    throw AssertionError("No settings page holds: ${matcher.description}")
}
