package com.elvisgastelum.einkpomodoro.ui.designsystem.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkColors
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkSpacing
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkTheme
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkThemeMode
import kotlin.math.abs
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
        style: EinkButtonStyle = EinkButtonStyle.Plain,
        mode: EinkThemeMode = EinkThemeMode.Light,
        onClick: () -> Unit = {},
    ) {
        rule.setContent {
            EinkTheme(mode = mode) {
                KeyboardInputMode {
                    EinkButton(text, onClick, Modifier.testTag(tag), enabled, style)
                }
            }
        }
    }

    private fun textLayout(node: SemanticsNodeInteraction): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        node.fetchSemanticsNode().config.getOrNull(SemanticsActions.GetTextLayoutResult)
            ?.action?.invoke(results)
        return results.single()
    }

    @Test
    fun defaultStyleIsPlain() {
        rule.setContent {
            EinkTheme { EinkButton("Back", {}, Modifier.testTag(tag)) }
        }
        assertPlainButtonLook(rule, rule.onNodeWithTag(tag), colors)
    }

    @Test
    fun exposesButtonRoleTextAndClickAction() {
        setButton("Start", style = EinkButtonStyle.Main)
        val node = rule.onNodeWithTag(tag)
        node.assert(SemanticsMatcher("role is Button") {
            it.config.getOrNull(SemanticsProperties.Role) == Role.Button
        })
        node.assertTextEquals("Start")
        node.assert(hasClickAction())
    }

    @Test
    fun plainCanBeFocused() {
        setButton()
        rule.onNodeWithTag(tag).focus(rule)
        rule.onNodeWithTag(tag).assertIsFocused()
    }

    @Test
    fun mainCanBeFocused() {
        setButton(style = EinkButtonStyle.Main)
        rule.onNodeWithTag(tag).focus(rule)
        rule.onNodeWithTag(tag).assertIsFocused()
    }

    @Test
    fun plainMeetsMinimumTouchTargetForShortText() {
        setButton("OK")
        rule.onNodeWithTag(tag).assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun mainMeetsMinimumTouchTargetForShortText() {
        setButton("OK", style = EinkButtonStyle.Main)
        rule.onNodeWithTag(tag).assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun plainHasNoBoxOrOutlineAtRest() {
        setButton()
        assertPlainButtonLook(rule, rule.onNodeWithTag(tag), colors)
        assertTrue(ringIs(rule, tag, 1.dp, colors.background))
        assertTrue(ringIs(rule, tag, 3.dp, colors.background))
    }

    @Test
    fun plainTextIsTheContentColor() {
        setButton()
        assertTrue(nodePixels(rule, rule.onNodeWithTag(tag)).any { it == colors.content.toArgb() })
    }

    @Test
    fun plainFocusedDrawsFourDpRing() {
        setButton()
        rule.onNodeWithTag(tag).focus(rule)
        rule.onNodeWithTag(tag).assertIsFocused()
        assertTrue(ringIs(rule, tag, 1.dp, colors.border))
        assertTrue(ringIs(rule, tag, 3.dp, colors.border))
        assertTrue(ringIs(rule, tag, 5.dp, colors.background))
    }

    @Test
    fun mainIsFilledWithoutOutlineAtRest() {
        setButton(style = EinkButtonStyle.Main)
        assertMainButtonLook(rule, rule.onNodeWithTag(tag), colors)
        assertTrue(ringIs(rule, tag, 1.dp, colors.content))
        assertTrue(ringIs(rule, tag, 3.dp, colors.content))
    }

    @Test
    fun mainTextIsTheBackgroundColorOnTheFill() {
        setButton(style = EinkButtonStyle.Main)
        assertTrue(nodePixels(rule, rule.onNodeWithTag(tag)).any { it == colors.background.toArgb() })
    }

    @Test
    fun mainFocusedDrawsARingInsideTheFill() {
        setButton(style = EinkButtonStyle.Main)
        rule.onNodeWithTag(tag).focus(rule)
        rule.onNodeWithTag(tag).assertIsFocused()
        assertTrue(ringIs(rule, tag, 1.dp, colors.content))
        assertTrue(ringIs(rule, tag, 3.dp, colors.background))
        assertTrue(ringIs(rule, tag, 5.dp, colors.content))
    }

    @Test
    fun mainInDarkThemeIsAWhiteFillWithBlackText() {
        setButton(style = EinkButtonStyle.Main, mode = EinkThemeMode.Dark)
        val node = rule.onNodeWithTag(tag)
        assertMainButtonLook(rule, node, EinkColors.Dark)
        assertTrue(nodePixels(rule, node).any { it == EinkColors.Dark.background.toArgb() })
    }

    @Test
    fun widthFollowsTheTextPlusPaddingNeverTheFullWidth() {
        val container = 300.dp
        rule.setContent {
            EinkTheme {
                Column(Modifier.width(container)) {
                    EinkButton("Start", {}, Modifier.testTag("main"), style = EinkButtonStyle.Main)
                    EinkButton("Skip", {}, Modifier.testTag("plain"), style = EinkButtonStyle.Plain)
                }
            }
        }
        val containerPx = with(rule.density) { container.toPx() }
        val paddingPx = with(rule.density) { (EinkSpacing.lg * 2).toPx() }
        for (buttonTag in listOf("main", "plain")) {
            val node = rule.onNodeWithTag(buttonTag)
            val width = node.fetchSemanticsNode().size.width
            val expected = textLayout(node).size.width + paddingPx
            assertTrue("$buttonTag must be narrower than its container", width < containerPx)
            assertTrue(
                "$buttonTag must be as wide as its text plus padding ($width vs $expected)",
                abs(width - expected) <= 1f,
            )
        }
    }

    @Test
    fun largeFontScaleWrapsWithoutOverflow() {
        val label = "Start a long focus session now"
        rule.setContent {
            EinkTheme {
                WithFontScale(2f) {
                    Box(Modifier.width(120.dp)) {
                        EinkButton(label, {}, Modifier.testTag(tag), style = EinkButtonStyle.Main)
                    }
                }
            }
        }
        val node = rule.onNodeWithTag(tag)
        node.assert(hasText(label))
        val layout = textLayout(node)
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
    fun plainDisabledShowsGrayTextWithoutOutlineAndIgnoresClicks() {
        var clicks = 0
        setButton(enabled = false, onClick = { clicks++ })
        val node = rule.onNodeWithTag(tag)
        node.assertIsNotEnabled()
        node.performClick()
        assertEquals("A disabled button must not call onClick", 0, clicks)
        val pixels = nodePixels(rule, node)
        assertTrue("No full-contrast pixel", pixels.none { it == colors.content.toArgb() })
        assertTrue("Gray text", pixels.any { it == colors.disabled.toArgb() })
        assertPlainButtonLook(rule, node, colors)
    }

    @Test
    fun mainDisabledShowsAGrayFillAndIgnoresClicks() {
        var clicks = 0
        setButton(enabled = false, style = EinkButtonStyle.Main, onClick = { clicks++ })
        val node = rule.onNodeWithTag(tag)
        node.assertIsNotEnabled()
        node.performClick()
        assertEquals("A disabled button must not call onClick", 0, clicks)
        val pixels = nodePixels(rule, node)
        assertTrue("No full-contrast fill", pixels.none { it == colors.content.toArgb() })
        assertTrue(
            "The fill must be the disabled gray edge to edge",
            topEdgePixels(rule, node, 1.dp).all { it == colors.disabled.toArgb() },
        )
        assertTrue("Text in the background color", pixels.any { it == colors.background.toArgb() })
    }

    @Test
    fun disabledLooksDisabledInDarkTheme() {
        val dark = EinkColors.Dark
        rule.setContent {
            EinkTheme(mode = EinkThemeMode.Dark) {
                Column {
                    EinkButton("Start", {}, Modifier.testTag("main"), false, EinkButtonStyle.Main)
                    EinkButton("Skip", {}, Modifier.testTag("plain"), false, EinkButtonStyle.Plain)
                }
            }
        }
        val main = rule.onNodeWithTag("main")
        main.assertIsNotEnabled()
        assertTrue(topEdgePixels(rule, main, 1.dp).all { it == dark.disabled.toArgb() })
        assertTrue(nodePixels(rule, main).none { it == dark.content.toArgb() })
        val plain = rule.onNodeWithTag("plain")
        plain.assertIsNotEnabled()
        assertTrue(nodePixels(rule, plain).none { it == dark.content.toArgb() })
        assertTrue(nodePixels(rule, plain).any { it == dark.disabled.toArgb() })
        assertPlainButtonLook(rule, plain, dark)
    }
}
