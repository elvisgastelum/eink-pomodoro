package com.elvisgastelum.einkpomodoro.ui.timer

import androidx.compose.ui.semantics.AccessibilityAction
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.performSemanticsAction

/**
 * The "page step" of the paged timer home, the replacement for `performScrollTo`.
 *
 * Rows of other pages stay composed but are not placed. When the node matching [matcher] is not
 * placed, this takes the paged container that holds it (the home and a dialog can both be paged at
 * the same time), goes back to its first page and then pages forward with the page down action
 * until the node is placed. Throws an [AssertionError] when no page within [maxPages] holds it.
 */
internal fun ComposeContentTestRule.pageTo(
    matcher: SemanticsMatcher,
    maxPages: Int = 20,
): SemanticsNodeInteraction {
    fun placed() = onNode(matcher).fetchSemanticsNode().layoutInfo.isPlaced
    if (placed()) return onNode(matcher)

    val container = SemanticsMatcher.keyIsDefined(SemanticsActions.PageDown) and hasAnyDescendant(matcher)
    fun step(action: SemanticsPropertyKey<AccessibilityAction<() -> Boolean>>) {
        onNode(container).performSemanticsAction(action)
        waitForIdle()
    }
    repeat(maxPages) { step(SemanticsActions.PageUp) }
    repeat(maxPages) {
        if (placed()) return onNode(matcher)
        step(SemanticsActions.PageDown)
    }
    if (placed()) return onNode(matcher)
    throw AssertionError("No page of the first ${maxPages + 1} holds: ${matcher.description}")
}

/** Pages the home to the node with exactly [text], ignoring dialogs. */
internal fun ComposeContentTestRule.pageTo(text: String, maxPages: Int = 20): SemanticsNodeInteraction =
    pageTo(hasText(text) and !hasAnyAncestor(isDialog()), maxPages)
