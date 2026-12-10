package com.elvisgastelum.einkpomodoro.ui.settings

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.AccessibilityAction
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.performSemanticsAction
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.EINK_PAGE_RAIL_TAG

/**
 * The "page step" of the paged Settings screen, the replacement for `performScrollTo`.
 *
 * Rows of other pages stay composed but are not placed. When no node matching [matcher] is placed,
 * this goes to the first page and then pages forward with the layout's page up/down accessibility
 * actions until one is, and returns it. It reads the current page from the rail's description, so it
 * works whatever dots the rail draws. Throws an [AssertionError] when no page holds the node.
 */
internal fun <A : ComponentActivity> AndroidComposeTestRule<*, A>.pageTo(
    matcher: SemanticsMatcher,
): SemanticsNodeInteraction {
    fun placed() = onAllNodes(matcher).fetchSemanticsNodes().any { it.layoutInfo.isPlaced }
    if (placed()) return onNode(matcher)

    val hasPageDown = SemanticsMatcher.keyIsDefined(SemanticsActions.PageDown)
    fun pagers() = onAllNodes(hasPageDown).fetchSemanticsNodes(atLeastOneRootRequired = false)
    fun railText(): String? = onAllNodes(hasTestTag(EINK_PAGE_RAIL_TAG))
        .fetchSemanticsNodes(atLeastOneRootRequired = false)
        .firstOrNull()
        ?.config
        ?.getOrNull(SemanticsProperties.ContentDescription)
        ?.joinToString()
    fun step(action: SemanticsPropertyKey<AccessibilityAction<() -> Boolean>>): Boolean {
        val before = railText()
        onNode(hasPageDown).performSemanticsAction(action)
        waitForIdle()
        return railText() != before
    }

    if (pagers().isEmpty()) throw AssertionError("No settings page holds: ${matcher.description}")
    while (step(SemanticsActions.PageUp)) Unit
    while (true) {
        if (placed()) return onNode(matcher)
        if (!step(SemanticsActions.PageDown)) break
    }
    throw AssertionError("No settings page holds: ${matcher.description}")
}
