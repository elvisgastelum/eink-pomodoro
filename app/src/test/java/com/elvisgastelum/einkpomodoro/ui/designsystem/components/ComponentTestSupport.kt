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
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkColors
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkSpacing
import kotlin.math.abs
import org.junit.Assert.assertTrue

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

/** Renders the root view and returns the bitmap with the bounds of [node] in it. */
private fun renderNode(
    rule: ComposeContentTestRule,
    node: SemanticsNodeInteraction,
): Pair<Bitmap, Rect> {
    rule.waitForIdle()
    val semantics = node.fetchSemanticsNode()
    val view = (semantics.root as ViewRootForTest).view
    val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
    view.draw(Canvas(bitmap))
    return bitmap to semantics.boundsInRoot
}

/** Every pixel (ARGB) inside the bounds of [node]. */
fun nodePixels(rule: ComposeContentTestRule, node: SemanticsNodeInteraction): List<Int> {
    val (bitmap, bounds) = renderNode(rule, node)
    val pixels = mutableListOf<Int>()
    for (y in bounds.top.toInt() until bounds.bottom.toInt()) {
        for (x in bounds.left.toInt() until bounds.right.toInt()) {
            pixels += bitmap.getPixel(x, y)
        }
    }
    return pixels
}

/** The full row of pixels [insetDp] below the top edge of [node], from its left to its right. */
fun topEdgePixels(
    rule: ComposeContentTestRule,
    node: SemanticsNodeInteraction,
    insetDp: Dp,
): List<Int> {
    val (bitmap, bounds) = renderNode(rule, node)
    val y = bounds.top.toInt() + (insetDp.value * rule.density.density).toInt()
    return (bounds.left.toInt() until bounds.right.toInt()).map { bitmap.getPixel(it, y) }
}

/**
 * Asserts [node] looks disabled: no full-contrast pixel, some gray pixels, and a dotted outline
 * (the top edge alternates between the disabled gray and the background).
 */
fun assertDisabledLook(
    rule: ComposeContentTestRule,
    node: SemanticsNodeInteraction,
    colors: EinkColors,
) {
    val pixels = nodePixels(rule, node)
    assertTrue(
        "A disabled node must not draw any full-contrast content pixel",
        pixels.none { it == colors.content.toArgb() },
    )
    assertTrue(
        "A disabled node must draw at least one disabled gray pixel",
        pixels.any { it == colors.disabled.toArgb() },
    )
    val edge = topEdgePixels(rule, node, 1.dp)
    assertTrue(
        "The disabled outline must contain disabled gray dots",
        edge.any { it == colors.disabled.toArgb() },
    )
    assertTrue(
        "The disabled outline must be dotted, with background gaps between the dots",
        edge.any { it == colors.background.toArgb() },
    )
}

/**
 * Asserts [node] looks like an [EinkButtonStyle.Main] button at rest: the row of pixels just inside
 * its top edge is the solid fill in the content color.
 */
fun assertMainButtonLook(
    rule: ComposeContentTestRule,
    node: SemanticsNodeInteraction,
    colors: EinkColors,
) {
    val edge = topEdgePixels(rule, node, 1.dp)
    assertTrue(
        "A main button must be filled with the content color edge to edge",
        edge.all { it == colors.content.toArgb() },
    )
}

/**
 * Asserts [node] looks like an [EinkButtonStyle.Plain] button at rest: no fill and no outline, so
 * the row of pixels just inside its top edge is the background color.
 */
fun assertPlainButtonLook(
    rule: ComposeContentTestRule,
    node: SemanticsNodeInteraction,
    colors: EinkColors,
) {
    val edge = topEdgePixels(rule, node, 1.dp)
    assertTrue(
        "A plain button must draw no box and no outline",
        edge.all { it == colors.background.toArgb() },
    )
}

/**
 * Asserts [node] looks like a disabled plain action (a plain button, a plain list row or a stepper
 * button): no full-contrast pixel, some disabled gray pixels, and no outline, not even a dotted one,
 * so the row of pixels just inside its top edge is the background color.
 */
fun assertPlainDisabledLook(
    rule: ComposeContentTestRule,
    node: SemanticsNodeInteraction,
    colors: EinkColors,
) {
    val pixels = nodePixels(rule, node)
    assertTrue(
        "A disabled plain node must not draw any full-contrast content pixel",
        pixels.none { it == colors.content.toArgb() },
    )
    assertTrue(
        "A disabled plain node must draw at least one disabled gray pixel",
        pixels.any { it == colors.disabled.toArgb() },
    )
    assertTrue(
        "A disabled plain node must draw no outline, not even a dotted one",
        topEdgePixels(rule, node, 1.dp).all { it == colors.background.toArgb() },
    )
}

/**
 * Asserts [node] is as wide as its text plus [extra] (within 1 px): the width of a button that
 * follows its label and never stretches. For an [EinkButton], [extra] is its horizontal padding.
 */
fun assertWidthFollowsText(
    rule: ComposeContentTestRule,
    node: SemanticsNodeInteraction,
    extra: Dp = EinkSpacing.lg * 2,
) {
    rule.waitForIdle()
    val semantics = node.fetchSemanticsNode()
    val results = mutableListOf<TextLayoutResult>()
    semantics.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(results)
    val expected = results.single().size.width + with(rule.density) { extra.toPx() }
    val width = semantics.size.width
    assertTrue(
        "The node must be as wide as its text plus $extra ($width px vs $expected px)",
        abs(width - expected) <= 1f,
    )
}

/** The pixel (ARGB) [insetDp] right of the left edge of [node], at its vertical middle. */
fun pixelFromLeft(
    rule: ComposeContentTestRule,
    node: SemanticsNodeInteraction,
    insetDp: Dp,
): Int {
    val (bitmap, bounds) = renderNode(rule, node)
    val x = bounds.left.toInt() + (insetDp.value * rule.density.density).toInt()
    val y = ((bounds.top + bounds.bottom) / 2).toInt()
    return bitmap.getPixel(x, y)
}
