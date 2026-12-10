package com.elvisgastelum.einkpomodoro.ui.designsystem.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkColors
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkTheme
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkThemeMode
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
class EinkButtonTest {

    @get:Rule
    val rule = createComposeRule()

    private val tag = "button"
    private val colors = EinkColors.Light

    private fun setButton(
        text: String = "Start",
        enabled: Boolean = true,
        onClick: () -> Unit = {},
    ) {
        rule.setContent {
            EinkTheme {
                KeyboardInputMode {
                    EinkButton(text, onClick, Modifier.testTag(tag), enabled)
                }
            }
        }
    }

    @Test
    fun exposesButtonRoleTextAndClickAction() {
        setButton("Start")
        val node = rule.onNodeWithTag(tag)
        node.assert(SemanticsMatcher("role is Button") {
            it.config.getOrNull(SemanticsProperties.Role) == Role.Button
        })
        node.assertTextEquals("Start")
        node.assert(hasClickAction())
    }

    @Test
    fun canBeFocused() {
        setButton()
        rule.onNodeWithTag(tag).focus(rule)
        rule.onNodeWithTag(tag).assertIsFocused()
    }

    @Test
    fun meetsMinimumTouchTargetForShortText() {
        setButton("OK")
        rule.onNodeWithTag(tag).assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun unfocusedDrawsTwoDpBorder() {
        setButton()
        assertTrue(ringIs(rule, tag, 1.dp, colors.border))
        assertTrue(ringIs(rule, tag, 3.dp, colors.background))
    }

    @Test
    fun focusedDrawsFourDpBorder() {
        setButton()
        rule.onNodeWithTag(tag).focus(rule)
        rule.onNodeWithTag(tag).assertIsFocused()
        assertTrue(ringIs(rule, tag, 3.dp, colors.border))
    }

    @Test
    fun largeFontScaleWrapsWithoutOverflow() {
        val label = "Start a long focus session now"
        rule.setContent {
            EinkTheme {
                WithFontScale(2f) {
                    Box(Modifier.width(120.dp)) {
                        EinkButton(label, {}, Modifier.testTag(tag))
                    }
                }
            }
        }
        val node = rule.onNodeWithTag(tag)
        node.assert(hasText(label))
        val results = mutableListOf<TextLayoutResult>()
        node.fetchSemanticsNode().config.getOrNull(SemanticsActions.GetTextLayoutResult)
            ?.action?.invoke(results)
        val layout = results.single()
        assertFalse("text must not overflow", layout.hasVisualOverflow)
        assertEquals(label, layout.layoutInput.text.text)
        val nodeHeight = node.fetchSemanticsNode().size.height
        assertTrue("node must contain the text", nodeHeight >= layout.size.height)
    }

    @Test
    fun clickInvokesOnClick() {
        var clicks = 0
        setButton(onClick = { clicks++ })
        rule.onNodeWithTag(tag).performClick()
        assertEquals(1, clicks)
    }

    @Test
    fun disabledIsNotEnabledAndIgnoresClicks() {
        var clicks = 0
        setButton(enabled = false, onClick = { clicks++ })
        rule.onNodeWithTag(tag).assertIsNotEnabled()
        rule.onNodeWithTag(tag).performClick()
        assertEquals(0, clicks)
    }

    @Test
    fun disabledShowsGrayTextAndDottedOutline() {
        var clicks = 0
        setButton(enabled = false, onClick = { clicks++ })
        val node = rule.onNodeWithTag(tag)
        node.assertIsNotEnabled()
        node.performClick()
        assertEquals("A disabled button must not call onClick", 0, clicks)
        assertDisabledLook(rule, node, colors)
    }

    @Test
    fun disabledLooksDisabledInDarkTheme() {
        var clicks = 0
        rule.setContent {
            EinkTheme(mode = EinkThemeMode.Dark) {
                KeyboardInputMode {
                    EinkButton("Start", { clicks++ }, Modifier.testTag(tag), enabled = false)
                }
            }
        }
        val node = rule.onNodeWithTag(tag)
        node.assertIsNotEnabled()
        node.performClick()
        assertEquals("A disabled button must not call onClick", 0, clicks)
        assertDisabledLook(rule, node, EinkColors.Dark)
    }

    @Test
    fun enabledOutlineIsSolid() {
        setButton()
        val edge = topEdgePixels(rule, rule.onNodeWithTag(tag), 1.dp)
        assertTrue(
            "An enabled outline must be solid, without background gaps",
            edge.none { it == colors.background.toArgb() },
        )
    }
}
