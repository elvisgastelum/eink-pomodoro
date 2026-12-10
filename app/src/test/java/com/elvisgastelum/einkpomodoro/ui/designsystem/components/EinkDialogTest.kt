package com.elvisgastelum.einkpomodoro.ui.designsystem.components

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.window.DialogWindowProvider
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkColors
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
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
class EinkDialogTest {
    @get:Rule
    val rule = createComposeRule()

    private fun show(
        onConfirm: () -> Unit = {},
        onDismiss: () -> Unit = {},
        dismissText: String? = null,
    ) {
        rule.setContent {
            EinkTheme {
                if (dismissText != null) {
                    EinkDialog(
                        onDismissRequest = {},
                        title = "Reset timer",
                        confirmText = "Reset",
                        onConfirm = onConfirm,
                        dismissText = dismissText,
                        onDismiss = onDismiss,
                    )
                } else {
                    EinkDialog(
                        onDismissRequest = onDismiss,
                        title = "Reset timer",
                        confirmText = "Reset",
                        onConfirm = onConfirm,
                    )
                }
            }
        }
        rule.waitForIdle()
    }

    private val isHeading = SemanticsMatcher("is heading") {
        it.config.getOrNull(SemanticsProperties.Heading) != null
    }

    private fun hasButtonRole(text: String) = hasText(text) and
        SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button)

    private fun dialogView(): View =
        (rule.onNode(isDialog()).fetchSemanticsNode().root as ViewRootForTest).view

    @Test
    fun showsDialogWithHeadingTitleAndBothButtons() {
        show()
        rule.onNode(isDialog()).assertExists()
        rule.onNodeWithText("Reset timer").assertIsDisplayed().assert(isHeading)
        rule.onNode(hasButtonRole("Reset")).assertExists()
        rule.onNode(hasButtonRole("Cancel")).assertExists()
    }

    @Test
    fun confirmAndDismissInvokeTheirCallbacks() {
        var confirmed = 0
        var dismissed = 0
        show(onConfirm = { confirmed++ }, onDismiss = { dismissed++ }, dismissText = "No")
        rule.onNode(hasButtonRole("Reset")).performClick()
        assertEquals(1, confirmed)
        assertEquals(0, dismissed)
        rule.onNode(hasButtonRole("No")).performClick()
        assertEquals(1, dismissed)
    }

    @Test
    fun dialogWindowHasNoWindowAnimation() {
        show()
        var parent: Any? = dialogView()
        while (parent != null && parent !is DialogWindowProvider) parent = (parent as View).parent
        val window = (parent as? DialogWindowProvider)?.window
        assertNotNull(window)
        assertEquals(0, window!!.attributes.windowAnimations)
    }

    @Test
    fun dialogSurfaceDrawsAtLeastTwoDpBorder() {
        show()
        val node = rule.onNode(
            SemanticsMatcher("has pane title") {
                it.config.getOrNull(SemanticsProperties.PaneTitle) == "Reset timer"
            },
        ).fetchSemanticsNode()
        val view = dialogView()
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        val bounds = node.boundsInRoot
        val inset = rule.density.density.toInt()
        val midX = ((bounds.left + bounds.right) / 2).toInt()
        val midY = ((bounds.top + bounds.bottom) / 2).toInt()
        val expected = androidx.compose.ui.graphics.Color.Black.toArgb()
        assertTrue(bounds.width > 0f)
        assertEquals(expected, bitmap.getPixel(midX, bounds.top.toInt() + inset))
        assertEquals(expected, bitmap.getPixel(midX, bounds.bottom.toInt() - 1 - inset))
        assertEquals(expected, bitmap.getPixel(bounds.left.toInt() + inset, midY))
        assertEquals(expected, bitmap.getPixel(bounds.right.toInt() - 1 - inset, midY))
        // A thin border: three dp in is already the surface background, so a 4 dp border fails.
        val inner = (3 * rule.density.density).toInt()
        val background = EinkColors.Light.background.toArgb()
        assertEquals(background, bitmap.getPixel(midX, bounds.top.toInt() + inner))
        assertEquals(background, bitmap.getPixel(midX, bounds.bottom.toInt() - 1 - inner))
        assertEquals(background, bitmap.getPixel(bounds.left.toInt() + inner, midY))
        assertEquals(background, bitmap.getPixel(bounds.right.toInt() - 1 - inner, midY))
    }

    @Test
    fun defaultDismissTextIsCancelInEnglish() {
        show()
        rule.onNode(hasButtonRole("Cancel")).assertExists()
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "es")
class EinkDialogSpanishTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun defaultDismissTextIsCancelarInSpanish() {
        rule.setContent {
            EinkTheme {
                EinkDialog(
                    onDismissRequest = {},
                    title = "Titulo",
                    confirmText = "Si",
                    onConfirm = {},
                )
            }
        }
        rule.onNodeWithText("Cancelar").assertExists()
    }
}
