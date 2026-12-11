package com.elvisgastelum.einkpomodoro.ui.designsystem.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkColors
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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
class EinkListRowTest {

    @get:Rule
    val rule = createComposeRule()

    private val tag = "row"
    private val colors = EinkColors.Light

    private fun setRow(
        title: String = "Focus length",
        supportingText: String? = null,
        onClick: (() -> Unit)? = {},
        enabled: Boolean = true,
        style: EinkListRowStyle = EinkListRowStyle.Outlined,
        modifier: Modifier = Modifier,
    ) {
        rule.setContent {
            EinkTheme {
                KeyboardInputMode {
                    EinkListRow(
                        title = title,
                        modifier = Modifier.testTag(tag).then(modifier),
                        supportingText = supportingText,
                        onClick = onClick,
                        enabled = enabled,
                        style = style,
                    )
                }
            }
        }
    }

    /**
     * True when any content-colored pixel lies 16 to 40 dp left of the row's right edge, over the
     * row's height inside its outline.
     */
    private fun hasContentPixelInEndStrip(): Boolean {
        val (bitmap, bounds) = renderBitmap(rule, tag)
        val density = rule.density.density
        val from = (bounds.right - 40 * density).toInt()
        val to = (bounds.right - 16 * density).toInt()
        // Skip the rows of the 2 dp outline along the top and bottom edges.
        val inset = 3 * density
        for (y in (bounds.top + inset).toInt() until (bounds.bottom - inset).toInt()) {
            for (x in from until to) {
                if (bitmap.getPixel(x, y) == colors.content.toArgb()) return true
            }
        }
        return false
    }

    @Test
    fun clickableRowExposesButtonRoleTextAndClick() {
        var clicks = 0
        setRow(supportingText = "25 minutes", onClick = { clicks++ })
        val node = rule.onNodeWithTag(tag)
        node.assert(SemanticsMatcher("role is Button") {
            it.config.getOrNull(SemanticsProperties.Role) == Role.Button
        })
        node.assert(hasText("Focus length"))
        node.assert(hasText("25 minutes"))
        node.assert(hasClickAction())
        node.performClick()
        assertEquals(1, clicks)
    }

    @Test
    fun disabledClickableRowIsNotEnabledAndIgnoresClicks() {
        var clicks = 0
        setRow(onClick = { clicks++ }, enabled = false)
        val node = rule.onNodeWithTag(tag)
        node.assertIsNotEnabled()
        node.performClick()
        assertEquals(0, clicks)
    }

    @Test
    fun clickableRowCanBeFocused() {
        setRow()
        rule.onNodeWithTag(tag).focus(rule)
        rule.onNodeWithTag(tag).assertIsFocused()
    }

    @Test
    fun meetsMinimumTouchTarget() {
        setRow(title = "A")
        rule.onNodeWithTag(tag).assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun unfocusedDrawsTwoDpBorder() {
        setRow()
        assertTrue(ringIs(rule, tag, 1.dp, colors.border))
        assertTrue(ringIs(rule, tag, 3.dp, colors.background))
    }

    @Test
    fun focusedDrawsFourDpBorder() {
        setRow()
        rule.onNodeWithTag(tag).focus(rule)
        rule.onNodeWithTag(tag).assertIsFocused()
        assertTrue(ringIs(rule, tag, 3.dp, colors.border))
    }

    @Test
    fun largeFontScaleWrapsWithoutOverflow() {
        val title = "A rather long list row title that wraps"
        rule.setContent {
            EinkTheme {
                WithFontScale(2f) {
                    Box(Modifier.width(160.dp)) {
                        EinkListRow(title, Modifier.testTag(tag), onClick = {})
                    }
                }
            }
        }
        val node = rule.onNodeWithTag(tag)
        node.assert(hasText(title))
        val results = mutableListOf<TextLayoutResult>()
        node.fetchSemanticsNode().config.getOrNull(SemanticsActions.GetTextLayoutResult)
            ?.action?.invoke(results)
        val layout = results.first()
        assertFalse("text must not overflow", layout.hasVisualOverflow)
        assertTrue("text must wrap", layout.lineCount > 1)
        val nodeHeight = node.fetchSemanticsNode().size.height
        assertTrue("node must contain the text", nodeHeight >= layout.size.height)
    }

    @Test
    fun nonClickableRowHasNoClickActionAndKeepsBorder() {
        setRow(supportingText = "Read only", onClick = null)
        val node = rule.onNodeWithTag(tag)
        assertNull(node.fetchSemanticsNode().config.getOrNull(SemanticsActions.OnClick))
        node.assert(hasText("Focus length"))
        node.assert(hasText("Read only"))
        assertTrue(ringIs(rule, tag, 1.dp, colors.border))
        assertTrue(ringIs(rule, tag, 3.dp, colors.background))
    }

    @Test
    fun disabledShowsGrayTextAndDottedOutline() {
        var clicks = 0
        setRow(supportingText = "25 min", onClick = { clicks++ }, enabled = false)
        val node = rule.onNodeWithTag(tag)
        node.assertIsNotEnabled()
        node.performClick()
        assertEquals("A disabled row must not call onClick", 0, clicks)
        assertDisabledLook(rule, node, colors)
    }

    @Test
    fun disabledStaticRowShowsGrayTextAndDottedOutline() {
        setRow(supportingText = "25 min", onClick = null, enabled = false)
        assertDisabledLook(rule, rule.onNodeWithTag(tag), colors)
    }

    @Test
    fun plainRowHasNoOutlineAtRest() {
        setRow(style = EinkListRowStyle.Plain)
        assertPlainButtonLook(rule, rule.onNodeWithTag(tag), colors)
        assertTrue(ringIs(rule, tag, 1.dp, colors.background))
        assertTrue(ringIs(rule, tag, 3.dp, colors.background))
    }

    @Test
    fun plainClickableRowEndsWithAMarkerHiddenFromAssistiveTech() {
        setRow(title = "A", style = EinkListRowStyle.Plain, modifier = Modifier.width(200.dp))
        assertTrue(
            "A plain clickable row must draw an end marker",
            hasContentPixelInEndStrip(),
        )
        rule.onNodeWithTag(tag).assert(!hasText("\u203a", substring = true))
    }

    @Test
    fun trailingContentTakesThePlaceOfThePlainMarker() {
        rule.setContent {
            EinkTheme {
                EinkListRow(
                    title = "A",
                    modifier = Modifier.testTag(tag).width(200.dp),
                    onClick = {},
                    style = EinkListRowStyle.Plain,
                    trailing = { Box(Modifier.size(24.dp).testTag("trailing")) },
                )
            }
        }
        rule.onNodeWithTag("trailing", useUnmergedTree = true).assertExists()
        assertFalse(
            "Trailing content must replace the end marker of a plain row",
            hasContentPixelInEndStrip(),
        )
    }

    @Test
    fun outlinedRowHasNoMarker() {
        setRow(title = "A", modifier = Modifier.width(200.dp))
        assertFalse(
            "An outlined row must not draw an end marker",
            hasContentPixelInEndStrip(),
        )
    }

    @Test
    fun plainRowFocusedDrawsFourDpRing() {
        setRow(style = EinkListRowStyle.Plain)
        rule.onNodeWithTag(tag).focus(rule)
        rule.onNodeWithTag(tag).assertIsFocused()
        assertTrue(ringIs(rule, tag, 1.dp, colors.border))
        assertTrue(ringIs(rule, tag, 3.dp, colors.border))
        assertTrue(ringIs(rule, tag, 5.dp, colors.background))
    }

    @Test
    fun plainRowMeetsMinimumTouchTarget() {
        setRow(title = "A", style = EinkListRowStyle.Plain)
        rule.onNodeWithTag(tag).assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun plainDisabledRowShowsGrayTextWithoutOutlineAndIgnoresClicks() {
        var clicks = 0
        setRow(
            supportingText = "25 min",
            onClick = { clicks++ },
            enabled = false,
            style = EinkListRowStyle.Plain,
        )
        val node = rule.onNodeWithTag(tag)
        node.assertIsNotEnabled()
        node.performClick()
        assertEquals("A disabled row must not call onClick", 0, clicks)
        assertPlainDisabledLook(rule, node, colors)
    }
}
