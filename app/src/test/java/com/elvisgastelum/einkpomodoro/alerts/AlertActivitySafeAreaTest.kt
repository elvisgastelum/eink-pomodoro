package com.elvisgastelum.einkpomodoro.alerts

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onRoot
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.elvisgastelum.einkpomodoro.EinkPomodoroApp
import com.elvisgastelum.einkpomodoro.R
import com.elvisgastelum.einkpomodoro.domain.timer.Phase
import com.elvisgastelum.einkpomodoro.service.TimerBroadcasts
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The alert is its own activity, outside the app shell, so it keeps its content inside the system
 * bars and the display cutout itself, while its background still fills the window. Insets are
 * dispatched to the compose view by hand, as the system would on a device that draws it edge to
 * edge.
 */
@RunWith(RobolectricTestRunner::class)
// Pinned to mdpi, as the shell's safe-area test is. The alert's own 24dp padding can hide insets this
// small, so the test checks the tagged content area, which only the insets move.
@Config(sdk = [35], qualifiers = "mdpi")
class AlertActivitySafeAreaTest {

    @get:Rule
    val rule = createEmptyComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext<EinkPomodoroApp>()

    /** The focus alert, which has the longest title. */
    private fun launch(): ActivityScenario<AlertActivity> = ActivityScenario.launch(
        Intent(context, AlertActivity::class.java).putExtra(TimerBroadcasts.EXTRA_PHASE, Phase.WORK.name),
    )

    private fun composeView(): View = (rule.onRoot().fetchSemanticsNode().root as ViewRootForTest).view

    /** Sends [insets] to the compose view, as the window does on a device. */
    private fun dispatch(insets: WindowInsetsCompat) {
        val view = composeView()
        rule.runOnUiThread { ViewCompat.dispatchApplyWindowInsets(view, insets) }
        rule.waitForIdle()
    }

    /** A status bar on top, a navigation bar at the bottom and a cutout on the left. */
    private fun systemInsets(): WindowInsetsCompat = WindowInsetsCompat.Builder()
        .setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, STATUS_BAR, 0, 0))
        .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, NAV_BAR))
        .setInsets(WindowInsetsCompat.Type.displayCutout(), Insets.of(CUTOUT, 0, 0, 0))
        .setVisible(WindowInsetsCompat.Type.systemBars(), true)
        .build()

    private fun rootBounds(): Rect = rule.onRoot().fetchSemanticsNode().boundsInRoot

    /** Every placed node below the root: the content area, its text and the button alike. */
    private fun placedContent(): List<SemanticsNode> =
        rule.onAllNodes(SemanticsMatcher("any node") { true }, useUnmergedTree = true)
            .fetchSemanticsNodes()
            .filter { it.layoutInfo.isPlaced && it.parent != null }

    private fun SemanticsNode.name(): String =
        config.getOrNull(SemanticsProperties.TestTag)
            ?: config.getOrNull(SemanticsProperties.Text)?.joinToString()
            ?: "node $id"

    @Test
    fun contentAndButtonsSitInsideSystemBarsAndCutout() {
        launch().use {
            dispatch(systemInsets())
            val root = rootBounds()
            val safe = Rect(
                left = root.left + CUTOUT,
                top = root.top + STATUS_BAR,
                right = root.right,
                bottom = root.bottom - NAV_BAR,
            )
            val nodes = placedContent()
            val names = nodes.map { it.name() }
            assertTrue("the alert marks its content area: $names", ALERT_SAFE_AREA_TAG in names)
            assertTrue("the alert shows its title: $names", context.getString(R.string.alert_title_focus) in names)
            assertTrue("the alert shows its button: $names", context.getString(R.string.alert_dismiss) in names)
            nodes.forEach { node ->
                // Touch bounds add the minimum touch target around small controls.
                listOf("drawn" to node.boundsInRoot, "touch" to node.touchBoundsInRoot).forEach { (kind, b) ->
                    val inside = b.left >= safe.left && b.top >= safe.top &&
                        b.right <= safe.right && b.bottom <= safe.bottom
                    assertTrue("${node.name()} $kind bounds $b are outside the safe area $safe", inside)
                }
            }
        }
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun backgroundStillFillsTheBarsAndCutout() {
        launch().use {
            dispatch(systemInsets())
            // Draws only the compose view, so a pixel it leaves unpainted stays transparent.
            val view = composeView()
            val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            rule.runOnUiThread { view.draw(Canvas(bitmap)) }
            val background = EinkColors.Light.background.toArgb()
            // One pixel inside each inset: the status bar, the navigation bar and the cutout.
            assertEquals(background, bitmap.getPixel(view.width / 2, STATUS_BAR / 2))
            assertEquals(background, bitmap.getPixel(view.width / 2, view.height - NAV_BAR / 2))
            assertEquals(background, bitmap.getPixel(CUTOUT / 2, view.height / 2))
        }
    }

    private companion object {
        const val STATUS_BAR = 24
        const val NAV_BAR = 48
        const val CUTOUT = 30
    }
}
