package com.elvisgastelum.einkpomodoro.ui.designsystem.components

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp

/**
 * Draws the compose root view into a software bitmap. captureToImage() waits on a real draw pass,
 * which never happens under the paused Robolectric looper.
 */
fun renderBitmap(
    rule: ComposeContentTestRule,
    tag: String,
): Pair<Bitmap, androidx.compose.ui.geometry.Rect> {
    rule.waitForIdle()
    val node = rule.onNodeWithTag(tag).fetchSemanticsNode()
    val view = (node.root as ViewRootForTest).view
    val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
    view.draw(Canvas(bitmap))
    return bitmap to node.boundsInRoot
}

/** Pixel at [insetDp] inside the node bounds, at the midpoint of the given side. */
fun ringPixels(rule: ComposeContentTestRule, tag: String, insetDp: Dp): List<Int> {
    val (bitmap, bounds) = renderBitmap(rule, tag)
    val inset = (insetDp.value * rule.density.density).toInt()
    val midX = ((bounds.left + bounds.right) / 2).toInt()
    val midY = ((bounds.top + bounds.bottom) / 2).toInt()
    val left = bounds.left.toInt()
    val top = bounds.top.toInt()
    val right = bounds.right.toInt() - 1
    val bottom = bounds.bottom.toInt() - 1
    return listOf(
        bitmap.getPixel(midX, top + inset),
        bitmap.getPixel(midX, bottom - inset),
        bitmap.getPixel(left + inset, midY),
        bitmap.getPixel(right - inset, midY),
    )
}

/** True when the ring at [insetDp] is [color] at all four side midpoints. */
fun ringIs(rule: ComposeContentTestRule, tag: String, insetDp: Dp, color: Color): Boolean =
    ringPixels(rule, tag, insetDp).all { it == color.toArgb() }

/** Switches to keyboard input mode so focus is reported on focusable nodes. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun KeyboardInputMode(content: @Composable () -> Unit) {
    val inputModeManager = LocalInputModeManager.current
    androidx.compose.runtime.SideEffect { inputModeManager.requestInputMode(InputMode.Keyboard) }
    content()
}

/** Moves focus to the node. */
fun SemanticsNodeInteraction.focus(rule: ComposeContentTestRule) {
    performSemanticsAction(SemanticsActions.RequestFocus)
    rule.waitForIdle()
}

/** Renders [content] with the font scale multiplied to [fontScale]. */
@Composable
fun WithFontScale(fontScale: Float, content: @Composable () -> Unit) {
    val density = LocalDensity.current
    CompositionLocalProvider(
        LocalDensity provides Density(density.density, fontScale),
        content = content,
    )
}

/** Like [ringIs] but for a node resolved without a test tag (for example by text). */
fun ringIsNode(
    rule: ComposeContentTestRule,
    node: SemanticsNodeInteraction,
    insetDp: Dp,
    color: Color,
): Boolean {
    rule.waitForIdle()
    val semantics = node.fetchSemanticsNode()
    val view = (semantics.root as ViewRootForTest).view
    val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
    view.draw(Canvas(bitmap))
    val bounds = semantics.boundsInRoot
    val inset = (insetDp.value * rule.density.density).toInt()
    val midX = ((bounds.left + bounds.right) / 2).toInt()
    val midY = ((bounds.top + bounds.bottom) / 2).toInt()
    val left = bounds.left.toInt()
    val top = bounds.top.toInt()
    val right = bounds.right.toInt() - 1
    val bottom = bounds.bottom.toInt() - 1
    return listOf(
        bitmap.getPixel(midX, top + inset),
        bitmap.getPixel(midX, bottom - inset),
        bitmap.getPixel(left + inset, midY),
        bitmap.getPixel(right - inset, midY),
    ).all { it == color.toArgb() }
}
