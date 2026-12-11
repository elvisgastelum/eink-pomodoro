package com.elvisgastelum.einkpomodoro.ui.designsystem.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkColors
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkSize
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
class EinkMonogramTest {

    @get:Rule
    val rule = createComposeRule()

    private val tag = "monogram"
    private val colors = EinkColors.Light

    @Test
    fun lettersFromOneWordAreTitleCasedFirstTwoLetters() {
        assertEquals("As", monogramLetters("Asana"))
        assertEquals("Au", monogramLetters("auxio"))
        assertEquals("Ca", monogramLetters("CALENDAR"))
        assertEquals("X", monogramLetters("x"))
        assertEquals("Fo", monogramLetters("#focus"))
    }

    @Test
    fun lettersFromSeveralWordsAreTwoInitials() {
        assertEquals("DW", monogramLetters("Deep work"))
        assertEquals("DW", monogramLetters("deep   work session"))
        assertEquals("2M", monogramLetters("25 min"))
    }

    @Test
    fun lettersIgnoreSymbolsAndEmoji() {
        assertEquals("Re", monogramLetters("📚 Reading"))
        assertEquals("Fo", monogramLetters("#focus"))
    }

    @Test
    fun blankLabelHasNoLetters() {
        assertEquals("", monogramLetters(""))
        assertEquals("", monogramLetters("   "))
    }

    @Test
    fun decorativeMonogramIsAFortyEightDpCircleWithoutClickAction() {
        rule.setContent { EinkTheme { EinkMonogram("Asana", Modifier.testTag(tag)) } }
        val node = rule.onNodeWithTag(tag)
        node.assertWidthIsEqualTo(48.dp).assertHeightIsEqualTo(48.dp)
        assertFalse(
            node.fetchSemanticsNode().config.contains(SemanticsActions.OnClick),
        )
        assertTrue(ringIs(rule, tag, 1.dp, colors.border))
        assertTrue(nodePixels(rule, node).any { it == colors.content.toArgb() })
    }

    @Test
    fun widestLettersFitTheCircleAtTheDefaultFontScale() {
        rule.setContent { EinkTheme { EinkMonogram("Ww", Modifier.testTag(tag), letters = "WW") } }
        rule.onNodeWithTag(tag)
            .assertWidthIsEqualTo(EinkSize.monogram)
            .assertHeightIsEqualTo(EinkSize.monogram)
    }

    @Test
    fun clickableMonogramHasTouchTargetAndAnnouncesLabel() {
        var clicks = 0
        rule.setContent {
            EinkTheme { EinkMonogram("Asana", Modifier.testTag(tag), onClick = { clicks++ }) }
        }
        val node = rule.onNodeWithTag(tag)
        node.assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
        node.assert(hasClickAction())
        node.assert(SemanticsMatcher("content description is Asana") {
            it.config.getOrNull(SemanticsProperties.ContentDescription) == listOf("Asana")
        })
        node.assert(SemanticsMatcher("role is Button") {
            it.config.getOrNull(SemanticsProperties.Role) == Role.Button
        })
        node.performClick()
        assertEquals(1, clicks)
    }

    @Test
    fun focusedClickableMonogramDrawsThickRing() {
        rule.setContent {
            EinkTheme {
                KeyboardInputMode {
                    EinkMonogram("Asana", Modifier.testTag(tag), onClick = {})
                }
            }
        }
        // The circle fills the 48 dp touch target: 3 dp in is inside the 4 dp focus ring but outside the 2 dp ring.
        assertTrue(ringIs(rule, tag, 3.dp, colors.background))
        rule.onNodeWithTag(tag).focus(rule)
        assertTrue(ringIs(rule, tag, 3.dp, colors.border))
    }

    @Test
    fun decorativeMonogramDrawsThickRingWhileTheRowHoldingItIsFocused() {
        rule.setContent {
            EinkTheme {
                KeyboardInputMode {
                    val source = remember { MutableInteractionSource() }
                    Row(Modifier.clickable(interactionSource = source, indication = null) {}) {
                        EinkMonogram("Asana", Modifier.testTag(tag), interactionSource = source)
                        androidx.compose.foundation.text.BasicText("Asana")
                    }
                }
            }
        }
        val monogram = rule.onNodeWithTag(tag, useUnmergedTree = true)
        // 3 dp into the 40 dp circle: background with the thin ring, border color with the thick one.
        assertTrue(ringIsNode(rule, monogram, 3.dp, colors.background))
        rule.onNodeWithText("Asana").focus(rule)
        assertTrue(ringIsNode(rule, monogram, 3.dp, colors.border))
    }

    @Test
    fun disabledMonogramIsNotClickableAndLooksDisabled() {
        var clicks = 0
        rule.setContent {
            EinkTheme {
                EinkMonogram(
                    "Asana",
                    Modifier.testTag(tag),
                    onClick = { clicks++ },
                    enabled = false,
                )
            }
        }
        val node = rule.onNodeWithTag(tag)
        node.assertIsNotEnabled()
        node.performClick()
        assertEquals(0, clicks)
        val pixels = nodePixels(rule, node)
        assertTrue(pixels.none { it == colors.content.toArgb() })
        assertTrue(pixels.any { it == colors.disabled.toArgb() })
        // The circle fills the 48 dp touch target, so its top edge is the node's top edge.
        val edge = topEdgePixels(rule, node, (EinkSize.minTouchTarget - EinkSize.monogram) / 2 + 1.dp)
        assertTrue(edge.any { it == colors.disabled.toArgb() })
        assertTrue(edge.any { it == colors.background.toArgb() })
    }

    @Test
    fun disabledDecorativeMonogramLooksDisabled() {
        rule.setContent {
            EinkTheme { EinkMonogram("Asana", Modifier.testTag(tag), enabled = false) }
        }
        assertDisabledLook(rule, rule.onNodeWithTag(tag), colors)
    }

    @Test
    fun largeFontScaleGrowsTheCircleToFitTheLetters() {
        rule.setContent {
            EinkTheme {
                WithFontScale(3f) {
                    EinkMonogram("Ww", Modifier.testTag(tag), letters = "WW")
                }
            }
        }
        val node = rule.onNodeWithTag(tag)
        node.assertWidthIsAtLeast(EinkSize.monogram + 1.dp)
        val size = node.fetchSemanticsNode().size
        assertTrue("circle must be square", kotlin.math.abs(size.width - size.height) <= 1)
    }

    @Test
    fun darkThemeDrawsWhiteRing() {
        rule.setContent {
            EinkTheme(mode = EinkThemeMode.Dark) {
                EinkMonogram("Asana", Modifier.testTag(tag))
            }
        }
        assertTrue(ringIs(rule, tag, 1.dp, EinkColors.Dark.border))
    }

    @Test
    fun diameterKeepsTheTextBoxCornersInsideTheFocusRing() {
        val minDiameter = 40
        val ring = 4
        listOf(0 to 0, 20 to 20, 80 to 40, 200 to 50).forEach { (w, h) ->
            val result = monogramDiameterPx(w, h, minDiameter, ring)
            assertTrue("($w, $h) must not shrink below the minimum", result >= minDiameter)
            val inner = result / 2.0 - ring
            val corner = (w / 2.0) * (w / 2.0) + (h / 2.0) * (h / 2.0)
            assertTrue("($w, $h) corners must clear the ring", inner * inner >= corner)
        }
    }

    @Test
    fun diameterOfSmallTextStaysTheMinimum() {
        assertEquals(40, monogramDiameterPx(20, 20, 40, 4))
    }
}
