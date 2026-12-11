package com.elvisgastelum.einkpomodoro.ui.designsystem.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkColors
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class EinkStepperTest {

    @get:Rule
    val rule = createComposeRule()

    private val root = "stepper"
    private val colors = EinkColors.Light

    private fun setStepper(
        initial: Int = 5,
        range: IntRange = 0..10,
        step: Int = 1,
        label: String = "Minutes",
        enabled: Boolean = true,
        onChange: (Int) -> Unit = {},
    ) {
        rule.setContent {
            EinkTheme {
                KeyboardInputMode {
                    var value by remember { mutableIntStateOf(initial) }
                    EinkStepper(
                        value = value,
                        onValueChange = { value = it; onChange(it) },
                        label = label,
                        range = range,
                        step = step,
                        enabled = enabled,
                        modifier = Modifier.testTag(root),
                    )
                }
            }
        }
    }

    private fun decreaseNode() = rule.onNode(hasContentDescription("Decrease Minutes"))

    private fun increaseNode() = rule.onNode(hasContentDescription("Increase Minutes"))

    private fun valueNode() = rule.onNode(
        SemanticsMatcher("is live region") {
            it.config.getOrNull(SemanticsProperties.LiveRegion) != null
        },
    )

    /** True when the ring of [node] at [insetDp] is [color] at all four side midpoints. */
    private fun buttonRingIs(node: SemanticsNodeInteraction, insetDp: Dp, color: Color): Boolean {
        val (bitmap, _) = renderBitmap(rule, root)
        val bounds = node.fetchSemanticsNode().boundsInRoot
        val inset = (insetDp.value * rule.density.density).toInt()
        val midX = ((bounds.left + bounds.right) / 2).toInt()
        val midY = ((bounds.top + bounds.bottom) / 2).toInt()
        val pixels = listOf(
            bitmap.getPixel(midX, bounds.top.toInt() + inset),
            bitmap.getPixel(midX, bounds.bottom.toInt() - 1 - inset),
            bitmap.getPixel(bounds.left.toInt() + inset, midY),
            bitmap.getPixel(bounds.right.toInt() - 1 - inset, midY),
        )
        return pixels.all { it == color.toArgb() }
    }

    /** Asserts [inner] lies fully inside [outer], allowing a 0.5 px tolerance. */
    private fun assertWithin(outer: Rect, inner: Rect, name: String) {
        val tolerance = 0.5f
        assertTrue("$name must not overflow the left edge", inner.left >= outer.left - tolerance)
        assertTrue("$name must not overflow the top edge", inner.top >= outer.top - tolerance)
        assertTrue("$name must not overflow the right edge", inner.right <= outer.right + tolerance)
        assertTrue(
            "$name must not overflow the bottom edge",
            inner.bottom <= outer.bottom + tolerance,
        )
    }

    private fun isButton() = SemanticsMatcher("role is Button") {
        it.config.getOrNull(SemanticsProperties.Role) == Role.Button
    }

    @Test
    fun buttonsExposeRoleAndContentDescriptionAndValueIsShown() {
        setStepper()
        decreaseNode().assert(isButton()).assertContentDescriptionEquals("Decrease Minutes")
        increaseNode().assert(isButton()).assertContentDescriptionEquals("Increase Minutes")
        valueNode().assertTextEquals("5")
    }

    @Test
    fun clickingChangesValueByStep() {
        setStepper(initial = 10, range = 0..100, step = 5)
        increaseNode().performClick()
        valueNode().assertTextEquals("15")
        decreaseNode().performClick()
        decreaseNode().performClick()
        valueNode().assertTextEquals("5")
    }

    @Test
    fun boundsDisableButtonsAndClampValue() {
        setStepper(initial = 1, range = 0..2, step = 5)
        decreaseNode().performClick()
        valueNode().assertTextEquals("0")
        decreaseNode().assertIsNotEnabled()
        increaseNode().performClick()
        valueNode().assertTextEquals("2")
        increaseNode().assertIsNotEnabled()
    }

    @Test
    fun valueBelowRangeIsPulledInsideRangeByIncrease() {
        setStepper(initial = -10, range = 0..10, step = 1)
        increaseNode().assertIsEnabled()
        increaseNode().performClick()
        valueNode().assertTextEquals("0")
    }

    @Test
    fun valueAboveRangeIsPulledInsideRangeByDecrease() {
        setStepper(initial = 50, range = 0..10, step = 1)
        decreaseNode().assertIsEnabled()
        decreaseNode().performClick()
        valueNode().assertTextEquals("10")
    }

    @Test
    fun stepZeroThrows() {
        var thrown: Throwable? = null
        try {
            setStepper(step = 0)
        } catch (e: Throwable) {
            thrown = e
        }
        var cause: Throwable? = thrown
        while (cause != null && cause !is IllegalArgumentException) cause = cause.cause
        assertTrue("step 0 must throw IllegalArgumentException, got $thrown", cause != null)
    }

    @Test
    fun emptyRangeThrows() {
        var thrown: Throwable? = null
        try {
            setStepper(range = 5..4)
        } catch (e: Throwable) {
            thrown = e
        }
        var cause: Throwable? = thrown
        while (cause != null && cause !is IllegalArgumentException) cause = cause.cause
        assertTrue("empty range must throw IllegalArgumentException, got $thrown", cause != null)
    }

    @Test
    fun buttonsAreFocusableAndMeetTouchTarget() {
        setStepper()
        for (node in listOf(decreaseNode(), increaseNode())) {
            node.focus(rule)
            node.assertIsFocused()
            node.assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
        }
    }

    @Test
    fun buttonsHaveNoOutlineAtRest() {
        setStepper()
        for (node in listOf(decreaseNode(), increaseNode())) {
            assertPlainButtonLook(rule, node, colors)
            assertTrue(buttonRingIs(node, 1.dp, colors.background))
            assertTrue(buttonRingIs(node, 3.dp, colors.background))
        }
    }

    @Test
    fun focusedDrawsFourDpRing() {
        setStepper()
        for (node in listOf(decreaseNode(), increaseNode())) {
            node.focus(rule)
            node.assertIsFocused()
            assertTrue(buttonRingIs(node, 1.dp, colors.border))
            assertTrue(buttonRingIs(node, 3.dp, colors.border))
        }
    }

    @Test
    fun focusedButtonLosesItsRingWhenItReachesItsBound() {
        setStepper(initial = 9, range = 0..10)
        increaseNode().focus(rule)
        increaseNode().assertIsFocused()
        increaseNode().performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
        valueNode().assertTextEquals("10")
        increaseNode().assertIsNotEnabled()
        assertTrue(buttonRingIs(increaseNode(), 1.dp, colors.background))
        assertTrue(buttonRingIs(increaseNode(), 3.dp, colors.background))
    }

    @Test
    fun largeFontScaleWrapsLabelWithoutOverflow() {
        val label = "Focus session length in minutes"
        rule.setContent {
            EinkTheme {
                WithFontScale(2f) {
                    Box(Modifier.width(160.dp)) {
                        EinkStepper(
                            value = 5,
                            onValueChange = {},
                            label = label,
                            modifier = Modifier.testTag(root),
                        )
                    }
                }
            }
        }
        val node = rule.onNodeWithText(label)
        node.assert(hasText(label))
        val results = mutableListOf<TextLayoutResult>()
        node.fetchSemanticsNode().config.getOrNull(SemanticsActions.GetTextLayoutResult)
            ?.action?.invoke(results)
        val layout = results.single()
        assertFalse("text must not overflow", layout.hasVisualOverflow)
        assertTrue(
            "node must contain the text",
            node.fetchSemanticsNode().size.height >= layout.size.height,
        )
        assertEquals(label, layout.layoutInput.text.text)

        val valueResults = mutableListOf<TextLayoutResult>()
        valueNode().fetchSemanticsNode().config.getOrNull(SemanticsActions.GetTextLayoutResult)
            ?.action?.invoke(valueResults)
        // Centered text reports didOverflowWidth when narrower than its slot, so check containment.
        val valueLayout = valueResults.single()
        val rootBounds = rule.onNodeWithTag(root).fetchSemanticsNode().boundsInRoot
        assertWithin(rootBounds, valueNode().fetchSemanticsNode().boundsInRoot, "value")
        assertWithin(
            rootBounds,
            rule.onNode(hasContentDescription("Decrease $label")).fetchSemanticsNode().boundsInRoot,
            "decrease",
        )
        assertWithin(
            rootBounds,
            rule.onNode(hasContentDescription("Increase $label")).fetchSemanticsNode().boundsInRoot,
            "increase",
        )
        assertEquals(
            valueLayout.layoutInput.text.length,
            valueLayout.getLineEnd(valueLayout.lineCount - 1, visibleEnd = true),
        )
        rule.onNode(hasContentDescription("Decrease $label"))
            .assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
        rule.onNode(hasContentDescription("Increase $label"))
            .assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
    }

    @Test
    @Config(sdk = [35], qualifiers = "es")
    fun spanishContentDescription() {
        setStepper(label = "Minutos")
        rule.onNode(hasContentDescription("Aumentar Minutos")).assertExists()
        rule.onNode(hasContentDescription("Disminuir Minutos")).assertExists()
    }

    @Test
    fun disabledShowsGrayTextWithoutOutline() {
        var changes = 0
        setStepper(enabled = false, onChange = { changes++ })
        decreaseNode().assertIsNotEnabled()
        increaseNode().assertIsNotEnabled()
        decreaseNode().performClick()
        increaseNode().performClick()
        assertEquals("A disabled stepper must not call onValueChange", 0, changes)
        assertPlainDisabledLook(rule, decreaseNode(), colors)
        assertPlainDisabledLook(rule, increaseNode(), colors)
        val valuePixels = nodePixels(rule, valueNode())
        assertTrue(
            "The disabled value text must not use the content color",
            valuePixels.none { it == colors.content.toArgb() },
        )
        assertTrue(
            "The disabled value text must use the disabled color",
            valuePixels.any { it == colors.disabled.toArgb() },
        )
    }

    @Test
    fun stepButtonAtItsBoundLooksDisabled() {
        setStepper(initial = 0, range = 0..10)
        assertPlainDisabledLook(rule, decreaseNode(), colors)
        assertPlainButtonLook(rule, increaseNode(), colors)
        assertTrue(
            "The increase button must keep its full-contrast glyph",
            nodePixels(rule, increaseNode()).any { it == colors.content.toArgb() },
        )
    }
}
