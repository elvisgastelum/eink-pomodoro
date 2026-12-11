package com.elvisgastelum.einkpomodoro.ui.designsystem.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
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
class EinkBannerTest {

    @get:Rule
    val rule = createComposeRule()

    private val tag = "banner"
    private val message = "Notifications are off"

    private val isButton = SemanticsMatcher("role is Button") {
        it.config.getOrNull(SemanticsProperties.Role) == Role.Button
    }

    private fun setBanner(
        mode: EinkThemeMode = EinkThemeMode.Light,
        actionLabel: String? = null,
        onAction: (() -> Unit)? = null,
    ) {
        rule.setContent {
            EinkTheme(mode = mode) {
                EinkBanner(message, Modifier.testTag(tag), actionLabel, onAction)
            }
        }
    }

    @Test
    fun messageIsDisplayedAsPoliteLiveRegion() {
        setBanner()
        val node = rule.onNode(hasText(message))
        node.assertIsDisplayed()
        assertEquals(
            LiveRegionMode.Polite,
            node.fetchSemanticsNode().config.getOrNull(SemanticsProperties.LiveRegion),
        )
    }

    @Test
    fun noActionMeansNoButton() {
        setBanner()
        rule.onAllNodes(isButton).assertCountEquals(0)
    }

    @Test
    fun actionLabelWithoutOnActionMeansNoButton() {
        setBanner(actionLabel = "Open settings")
        rule.onAllNodes(isButton).assertCountEquals(0)
    }

    @Test
    fun actionShowsButtonAndInvokesOnActionOnce() {
        var calls = 0
        setBanner(actionLabel = "Open settings", onAction = { calls++ })
        val button = rule.onNode(isButton and hasText("Open settings"))
        button.assertIsDisplayed()
        button.performClick()
        assertEquals(1, calls)
    }

    @Test
    fun drawsTwoDpBorderInLightTheme() {
        setBanner(mode = EinkThemeMode.Light)
        val colors = EinkColors.Light
        assertTrue(ringIs(rule, tag, 1.dp, colors.border))
        assertTrue(ringIs(rule, tag, 3.dp, colors.background))
    }

    @Test
    fun drawsTwoDpBorderInDarkTheme() {
        setBanner(mode = EinkThemeMode.Dark)
        val colors = EinkColors.Dark
        assertTrue(ringIs(rule, tag, 1.dp, colors.border))
        assertTrue(ringIs(rule, tag, 3.dp, colors.background))
    }

    @Test
    fun largeFontScaleWrapsWithoutOverflow() {
        val long = "Notifications are turned off so the end of a session cannot alert you"
        rule.setContent {
            EinkTheme {
                WithFontScale(2f) {
                    Box(Modifier.width(240.dp)) {
                        EinkBanner(long, Modifier.testTag(tag))
                    }
                }
            }
        }
        val results = mutableListOf<TextLayoutResult>()
        rule.onNode(hasText(long), useUnmergedTree = true).fetchSemanticsNode().config
            .getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(results)
        val layout = results.single()
        assertFalse("text must not overflow", layout.hasVisualOverflow)
        assertTrue("text must wrap", layout.lineCount > 1)
        val bannerHeight = rule.onNodeWithTag(tag).fetchSemanticsNode().size.height
        assertTrue("banner must contain the text", bannerHeight >= layout.size.height)
    }

    @Test
    fun actionButtonMeetsMinimumTouchTarget() {
        setBanner(actionLabel = "OK", onAction = {})
        rule.onNode(isButton).assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
    }
}
