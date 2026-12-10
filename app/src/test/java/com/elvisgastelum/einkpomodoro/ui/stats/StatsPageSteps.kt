package com.elvisgastelum.einkpomodoro.ui.stats

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction

/** A node counts as on screen when placed; rows of other pages stay composed but unplaced. */
internal fun ComposeContentTestRule.isPlaced(text: String): Boolean =
    onAllNodesWithText(text).fetchSemanticsNodes(atLeastOneRootRequired = false).any { it.layoutInfo.isPlaced }

/** Pages forward until [text] is placed, then returns its node; fails after [maxPages] page steps. */
internal fun ComposeContentTestRule.pageTo(text: String, maxPages: Int = 20): SemanticsNodeInteraction {
    repeat(maxPages) {
        if (isPlaced(text)) return onNodeWithText(text)
        onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.PageDown))
            .performSemanticsAction(SemanticsActions.PageDown)
        waitForIdle()
    }
    if (isPlaced(text)) return onNodeWithText(text)
    throw AssertionError("\"$text\" is not on any of the first ${maxPages + 1} pages")
}
