package com.elvisgastelum.einkpomodoro.ui.designsystem.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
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
    ) {
        rule.setContent {
            EinkTheme {
                KeyboardInputMode {
                    EinkListRow(
                        title = title,
                        modifier = Modifier.testTag(tag),
                        supportingText = supportingText,
                        onClick = onClick,
                        enabled = enabled,
                    )
                }
            }
        }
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
}
