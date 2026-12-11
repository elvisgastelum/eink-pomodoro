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
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.assertWidthIsAtLeast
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
class EinkToggleTest {

    @get:Rule
    val rule = createComposeRule()

    private val tag = "toggle"
    private val colors = EinkColors.Light

    private fun setToggle(
        checked: Boolean = false,
        label: String = "Sound",
        enabled: Boolean = true,
        onCheckedChange: (Boolean) -> Unit = {},
    ) {
        rule.setContent {
            EinkTheme {
                KeyboardInputMode {
                    EinkToggle(checked, onCheckedChange, label, Modifier.testTag(tag), enabled)
                }
            }
        }
    }

    private fun stateDescription(): String? =
        rule.onNodeWithTag(tag).fetchSemanticsNode().config
            .getOrNull(SemanticsProperties.StateDescription)

    @Test
    fun exposesSwitchRoleLabelAndOnState() {
        setToggle(checked = true, label = "Sound")
        val node = rule.onNodeWithTag(tag)
        node.assert(SemanticsMatcher("role is Switch") {
            it.config.getOrNull(SemanticsProperties.Role) == Role.Switch
        })
        node.assertTextEquals("Sound")
        node.assertIsOn()
        assertEquals("On", stateDescription())
    }

    @Test
    fun exposesOffState() {
        setToggle(checked = false)
        rule.onNodeWithTag(tag).assertIsOff()
        assertEquals("Off", stateDescription())
    }

    @Test
    fun clickRequestsOppositeValue() {
        val changes = mutableListOf<Boolean>()
        setToggle(checked = false, onCheckedChange = { changes += it })
        rule.onNodeWithTag(tag).performClick()
        assertEquals(listOf(true), changes)
    }

    @Test
    fun canBeFocused() {
        setToggle()
        rule.onNodeWithTag(tag).focus(rule)
        rule.onNodeWithTag(tag).assertIsFocused()
    }

    @Test
    fun meetsMinimumTouchTarget() {
        setToggle(label = "A")
        rule.onNodeWithTag(tag).assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun unfocusedDrawsTwoDpBorder() {
        setToggle()
        assertTrue(ringIs(rule, tag, 1.dp, colors.border))
        assertTrue(ringIs(rule, tag, 3.dp, colors.background))
    }

    @Test
    fun focusedDrawsFourDpBorder() {
        setToggle()
        rule.onNodeWithTag(tag).focus(rule)
        rule.onNodeWithTag(tag).assertIsFocused()
        assertTrue(ringIs(rule, tag, 3.dp, colors.border))
    }

    @Test
    fun largeFontScaleWrapsWithoutOverflow() {
        val label = "Play a sound at the end of a long focus"
        rule.setContent {
            EinkTheme {
                WithFontScale(2f) {
                    Box(Modifier.width(200.dp)) {
                        EinkToggle(false, {}, label, Modifier.testTag(tag))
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
        assertTrue("text must wrap", layout.lineCount > 1)
        val nodeHeight = node.fetchSemanticsNode().size.height
        assertTrue("node must contain the text", nodeHeight >= layout.size.height)
    }

    @Test
    @Config(sdk = [35], qualifiers = "es")
    fun spanishStateDescription() {
        setToggle(checked = true)
        assertEquals("Activado", stateDescription())
    }

    @Test
    fun disabledShowsGrayTextAndDottedOutline() {
        var changes = 0
        setToggle(checked = true, enabled = false, onCheckedChange = { changes++ })
        val node = rule.onNodeWithTag(tag)
        node.assertIsNotEnabled()
        node.performClick()
        assertEquals("A disabled toggle must not call onCheckedChange", 0, changes)
        assertDisabledLook(rule, node, colors)
    }
}
