package com.elvisgastelum.einkpomodoro.ui.designsystem.refresh

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.Display
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDisplay

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class FullRefreshFlashTest {

    @get:Rule
    val rule = createComposeRule()

    private val tag = "content"
    private val grey = Color(0xFF808080).toArgb()
    private val black = Color.Black.toArgb()
    private val white = Color.White.toArgb()

    private lateinit var controller: RefreshController
    private var show by mutableStateOf(true)

    @Before
    fun setUp() {
        setDisplayState(Display.STATE_ON)
        rule.mainClock.autoAdvance = false
    }

    private fun setDisplayState(state: Int) {
        shadowOf(ShadowDisplay.getDefaultDisplay()).setState(state)
    }

    private fun setFlashContent(blackMillis: Long = DEFAULT_FLASH_PHASE_MILLIS, whiteMillis: Long = DEFAULT_FLASH_PHASE_MILLIS) {
        rule.setContent {
            controller = rememberRefreshController()
            if (show) {
                FullRefreshFlash(
                    controller = controller,
                    blackDurationMillis = blackMillis,
                    whiteDurationMillis = whiteMillis,
                ) {
                    Box(Modifier.testTag(tag).fillMaxSize().background(Color(0xFF808080)))
                }
            }
        }
        // Precondition: the content is visible before any flash is requested.
        assertEquals(grey, centrePixel())
    }

    private fun request(): Boolean {
        var result = false
        rule.runOnIdle { result = controller.request() }
        return result
    }

    private fun advance(millis: Long) {
        // Apply pending state writes first, otherwise the paused clock skips the frame that
        // should pick them up and every phase starts one advance late.
        rule.waitForIdle()
        rule.mainClock.advanceTimeBy(millis)
        rule.waitForIdle()
    }

    private fun centrePixel(): Int {
        val node = rule.onNodeWithTag(tag).fetchSemanticsNode()
        val view = (node.root as ViewRootForTest).view
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        return bitmap.getPixel(view.width / 2, view.height / 2)
    }

    // Phases start on the first frame after the request (~16 ms) and switch on frame boundaries,
    // so every checkpoint sits at least 2 frames (32 ms) away from a phase boundary.
    @Test
    fun defaultTimingFlashesBlackThenWhiteThenContent() {
        setFlashContent()
        assertTrue(request())
        // Black ends at ~166-182 ms, white ends at ~316-348 ms.
        advance(100)
        assertEquals(black, centrePixel())
        advance(140)
        assertEquals(white, centrePixel())
        advance(160)
        assertEquals(grey, centrePixel())
    }

    @Test
    fun configurableTimingIsHonoured() {
        setFlashContent(blackMillis = 300, whiteMillis = 200)
        assertTrue(request())
        // Black ends at ~316-332 ms, white ends at ~516-550 ms.
        advance(250)
        assertEquals(black, centrePixel())
        advance(150)
        assertEquals(white, centrePixel())
        advance(200)
        assertEquals(grey, centrePixel())
    }

    @Test
    fun repeatRequestsDuringFlashDoNotExtendIt() {
        setFlashContent()
        assertTrue(request())
        advance(50)
        assertFalse(request())
        advance(150)
        assertFalse(request())
        // A restart at +200 ms would end no earlier than +500 ms, so grey at +400 ms proves no extension.
        advance(200)
        assertEquals(grey, centrePixel())
    }

    @Test
    fun displayOffRequestIsIgnoredAndNotReplayed() {
        setFlashContent()
        setDisplayState(Display.STATE_OFF)
        assertFalse(request())
        advance(50)
        assertEquals(grey, centrePixel())
        setDisplayState(Display.STATE_ON)
        advance(1000)
        assertEquals(grey, centrePixel())
        assertEquals(RefreshPhase.Idle, controller.phase)
    }

    @Test
    fun displayDozingRequestIsIgnored() {
        setFlashContent()
        setDisplayState(Display.STATE_DOZE)
        assertFalse(request())
        advance(50)
        assertEquals(grey, centrePixel())
        assertEquals(RefreshPhase.Idle, controller.phase)
    }

    @Test
    fun leavingCompositionMidFlashResetsToIdle() {
        setFlashContent()
        assertTrue(request())
        advance(50)
        assertEquals(RefreshPhase.Black, controller.phase)
        show = false
        advance(16)
        assertEquals(RefreshPhase.Idle, controller.phase)
        show = true
        advance(16)
        assertEquals(grey, centrePixel())
        assertTrue(request())
        advance(50)
        assertEquals(black, centrePixel())
    }

    @Test
    fun requestWhileHostNotComposedIsDroppedAndNotReplayed() {
        setFlashContent()
        show = false
        advance(16)
        assertFalse(request())
        show = true
        advance(1000)
        assertEquals(grey, centrePixel())
        assertEquals(RefreshPhase.Idle, controller.phase)
    }

    @Test
    fun sequentialEventsEachProduceFullFlash() {
        setFlashContent()
        assertTrue(request())
        advance(400)
        assertEquals(grey, centrePixel())
        assertTrue(request())
        advance(100)
        assertEquals(black, centrePixel())
        advance(140)
        assertEquals(white, centrePixel())
        advance(160)
        assertEquals(grey, centrePixel())
    }

    @Test
    fun contentInsideHostReadsTheHostController() {
        var seen: RefreshController? = null
        rule.setContent {
            controller = rememberRefreshController()
            FullRefreshFlash(controller) {
                seen = LocalRefreshController.current
            }
        }
        rule.waitForIdle()
        assertSame(controller, seen)
    }

    @Test
    fun outsideAnyHostTheLocalIsNull() {
        var seen: RefreshController? = RefreshController { true }
        rule.setContent {
            seen = LocalRefreshController.current
        }
        rule.waitForIdle()
        assertNull(seen)
    }
}
