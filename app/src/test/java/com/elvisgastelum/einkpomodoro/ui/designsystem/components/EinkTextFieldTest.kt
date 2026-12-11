package com.elvisgastelum.einkpomodoro.ui.designsystem.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalCursorBlinkEnabled
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkColors
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkTheme
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkThemeMode
import org.junit.Assert.assertEquals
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
class EinkTextFieldTest {

    @get:Rule
    val rule = createComposeRule()

    private val tag = "field"
    private val colors = EinkColors.Light

    private fun field(): SemanticsNodeInteraction =
        rule.onNode(hasContentDescription("Label name") and hasAnyAncestor(hasTestTag(tag)))

    private fun setField(
        initial: String = "Work",
        label: String = "Label name",
        errorMessage: String? = null,
        enabled: Boolean = true,
        mode: EinkThemeMode = EinkThemeMode.Light,
        keyboard: Boolean = true,
        onValueChange: (String) -> Unit = {},
        onImeAction: (() -> Unit)? = null,
    ) {
        rule.setContent {
            EinkTheme(mode) {
                MaybeKeyboardInputMode(keyboard) {
                    var text by remember { mutableStateOf(initial) }
                    EinkTextField(
                        value = text,
                        onValueChange = {
                            text = it
                            onValueChange(it)
                        },
                        label = label,
                        modifier = Modifier.testTag(tag),
                        errorMessage = errorMessage,
                        enabled = enabled,
                        onImeAction = onImeAction,
                    )
                }
            }
        }
    }

    @androidx.compose.runtime.Composable
    private fun MaybeKeyboardInputMode(
        keyboard: Boolean,
        content: @androidx.compose.runtime.Composable () -> Unit,
    ) {
        if (keyboard) KeyboardInputMode(content) else content()
    }

    /** True when the ring at [insetDp] inside the editable node bounds is [color] on all sides. */
    private fun fieldRingIs(insetDp: Dp, color: Color): Boolean {
        rule.waitForIdle()
        val node = field().fetchSemanticsNode()
        val view = (node.root as ViewRootForTest).view
        val bitmap = android.graphics.Bitmap.createBitmap(
            view.width, view.height, android.graphics.Bitmap.Config.ARGB_8888,
        )
        view.draw(android.graphics.Canvas(bitmap))
        val b = node.boundsInRoot
        val inset = (insetDp.value * rule.density.density).toInt()
        val midX = ((b.left + b.right) / 2).toInt()
        val midY = ((b.top + b.bottom) / 2).toInt()
        val pixels = listOf(
            bitmap.getPixel(midX, b.top.toInt() + inset),
            bitmap.getPixel(midX, b.bottom.toInt() - 1 - inset),
            bitmap.getPixel(b.left.toInt() + inset, midY),
            bitmap.getPixel(b.right.toInt() - 1 - inset, midY),
        )
        return pixels.all { it == color.toArgb() }
    }

    @Test
    fun exposesValueAndLabelWithoutError() {
        setField(initial = "Work", label = "Label name")
        field().assertTextEquals("Work")
        val config = field().fetchSemanticsNode().config
        assertEquals(listOf("Label name"), config.getOrNull(SemanticsProperties.ContentDescription))
        assertNull(config.getOrNull(SemanticsProperties.Error))
    }

    @Test
    fun errorMessageIsExposedOnFieldOnly() {
        setField(errorMessage = "Name already exists")
        val error = field().fetchSemanticsNode().config.getOrNull(SemanticsProperties.Error)
        assertEquals("Name already exists", error)
        rule.onAllNodesWithText("Name already exists", useUnmergedTree = true).assertCountEquals(0)
        rule.onAllNodesWithText("Label name", useUnmergedTree = true).assertCountEquals(0)
    }

    @Test
    fun errorMessageIsDrawnBelowField() {
        var message by mutableStateOf<String?>(null)
        rule.setContent {
            EinkTheme {
                EinkTextField("x", {}, "Label name", Modifier.testTag(tag), errorMessage = message)
            }
        }
        val without = rule.onNodeWithTag(tag).fetchSemanticsNode().size.height
        message = "Name already exists"
        rule.waitForIdle()
        val with = rule.onNodeWithTag(tag).fetchSemanticsNode().size.height
        assertTrue("error must add height: $without -> $with", with > without)
    }

    @Test
    fun typingReportsNewValue() {
        val changes = mutableListOf<String>()
        setField(initial = "", onValueChange = { changes += it })
        field().performTextInput("Study")
        assertEquals("Study", changes.last())
        field().performTextReplacement("Read")
        assertEquals("Read", changes.last())
        field().assertTextEquals("Read")
    }

    @Test
    fun imeDoneInvokesCallback() {
        var calls = 0
        setField(onImeAction = { calls++ })
        field().performImeAction()
        assertEquals(1, calls)
    }

    @Test
    fun imeActionWithoutCallbackDoesNotThrow() {
        setField(onImeAction = null)
        field().performImeAction()
        field().assertTextEquals("Work")
    }

    @Test
    fun disabledFieldIsNotEnabled() {
        setField(enabled = false)
        field().assertIsNotEnabled()
    }

    @Test
    fun meetsMinimumTouchTarget() {
        setField()
        field().assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun unfocusedDrawsTwoDpBorder() {
        setField(keyboard = false)
        assertTrue(fieldRingIs(1.dp, colors.border))
        assertTrue(fieldRingIs(3.dp, colors.background))
    }

    @Test
    fun focusedDrawsFourDpBorder() {
        setField()
        field().focus(rule)
        field().assertIsFocused()
        assertTrue(fieldRingIs(3.dp, colors.border))
    }

    @Test
    fun fieldReadsCursorBlinkCompositionLocalAsDisabled() {
        var blink: Boolean? = null
        rule.setContent {
            EinkTheme {
                blink = LocalCursorBlinkEnabled.current
                EinkTextField("a", {}, "Label")
            }
        }
        rule.waitForIdle()
        assertEquals(false, blink)
    }

    @Test
    fun darkThemeDrawsDarkBorder() {
        setField(mode = EinkThemeMode.Dark, keyboard = false)
        assertTrue(fieldRingIs(1.dp, EinkColors.Dark.border))
    }

    @Test
    fun largeFontScaleWrapsWithoutOverflow() {
        val label = "A rather long label name for the field"
        val error = "That name is already used by another label"
        var scale by mutableStateOf(1f)
        rule.setContent {
            EinkTheme {
                WithFontScale(scale) {
                    Box(Modifier.width(160.dp)) {
                        EinkTextField(
                            "x", {}, label, Modifier.testTag(tag), errorMessage = error,
                        )
                    }
                }
            }
        }
        val normal = rule.onNodeWithTag(tag).fetchSemanticsNode().size.height
        scale = 2f
        rule.waitForIdle()
        val large = rule.onNodeWithTag(tag).fetchSemanticsNode().size.height
        assertTrue("column must grow with font scale: $normal -> $large", large > normal)
        rule.onNode(hasContentDescription(label) and hasAnyAncestor(hasTestTag(tag)))
            .assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun disabledShowsGrayTextAndDottedOutline() {
        val changes = mutableListOf<String>()
        setField(
            initial = "Work",
            errorMessage = "Name is taken",
            enabled = false,
            onValueChange = { changes += it },
        )
        field().assertIsNotEnabled()
        // A disabled field exposes no SetText action, so nothing can type into it.
        assertNull(
            "A disabled field must not accept input",
            field().fetchSemanticsNode().config.getOrNull(SemanticsActions.SetText),
        )
        assertTrue(changes.isEmpty())
        assertDisabledLook(rule, field(), colors)
        // The label and error texts sit outside the outline, so only the colors are checked.
        val pixels = nodePixels(rule, rule.onNodeWithTag(tag))
        assertTrue(
            "No pixel of a disabled control may use the content color",
            pixels.none { it == colors.content.toArgb() },
        )
    }
}
