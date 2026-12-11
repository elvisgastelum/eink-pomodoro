package com.elvisgastelum.einkpomodoro.ui.designsystem.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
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
class NoIndicationTest {

    @get:Rule
    val rule = createComposeRule()

    private val tag = "target"
    private val source = MutableInteractionSource()

    @Composable
    private fun Target() {
        Box(
            Modifier
                .testTag(tag)
                .size(48.dp)
                .background(Color.White)
                .clickable(interactionSource = source, indication = LocalIndication.current) {},
        )
    }

    private fun pressedPixels(): List<Int> {
        val press = PressInteraction.Press(Offset.Zero)
        rule.runOnIdle { kotlinx.coroutines.runBlocking { source.emit(press) } }
        rule.waitForIdle()
        // captureToImage() waits on a real draw pass, which never happens under the paused
        // Robolectric looper, so the compose root view is drawn into a software bitmap instead.
        val node = rule.onNodeWithTag(tag).fetchSemanticsNode()
        val view = (node.root as ViewRootForTest).view
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        val bounds = node.boundsInRoot
        return List(bounds.width.toInt() * bounds.height.toInt()) {
            val w = bounds.width.toInt()
            bitmap.getPixel(bounds.left.toInt() + it % w, bounds.top.toInt() + it / w)
        }
    }

    @Test
    fun noIndicationLeavesPressedPixelsUnchanged() {
        rule.setContent { EinkTheme { Target() } }
        val pixels = pressedPixels()
        assertTrue(pixels.isNotEmpty())
        pixels.forEach { assertTrue(it == Color.White.toArgb()) }
    }

    @Test
    fun defaultIndicationShowsPressFeedback() {
        rule.setContent { Target() }
        val pixels = pressedPixels()
        assertTrue("default indication should alter pixels", pixels.any { it != Color.White.toArgb() })
    }
}
