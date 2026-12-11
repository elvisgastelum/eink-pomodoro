package com.elvisgastelum.einkpomodoro.ui.navigation

import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.core.app.ApplicationProvider
import com.elvisgastelum.einkpomodoro.EinkPomodoroApp
import com.elvisgastelum.einkpomodoro.R
import com.elvisgastelum.einkpomodoro.data.settings.DoubleTapAction
import com.elvisgastelum.einkpomodoro.data.settings.Settings
import com.elvisgastelum.einkpomodoro.data.settings.ThemeMode
import com.elvisgastelum.einkpomodoro.di.AppContainer
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.renderBitmap
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkColors
import com.elvisgastelum.einkpomodoro.ui.labels.labelRepository
import com.elvisgastelum.einkpomodoro.ui.timer.pageTo
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The shell pads every screen by the system bars and the display cutout once, while its
 * background still draws edge to edge. Insets are dispatched to the compose view by hand, as the
 * system would on a device.
 */
@RunWith(RobolectricTestRunner::class)
// Pinned to mdpi so the pixel insets below stay wider than the screens' own dp padding.
@Config(sdk = [35], qualifiers = "mdpi")
class AppShellSafeAreaTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val container: AppContainer =
        ApplicationProvider.getApplicationContext<EinkPomodoroApp>().container

    private fun str(id: Int) = rule.activity.getString(id)

    private fun show(settings: Settings) {
        rule.setContent { AppShellContent(container, settings, keepScreenOn = false) }
        rule.waitForIdle()
    }

    /** Sends [insets] to the compose view, as the window does on a device. */
    private fun dispatch(insets: WindowInsetsCompat) {
        val view = (rule.onRoot().fetchSemanticsNode().root as ViewRootForTest).view
        rule.runOnUiThread { ViewCompat.dispatchApplyWindowInsets(view, insets) }
        rule.waitForIdle()
    }

    /**
     * A status bar on top, a navigation bar at the bottom and a cutout on the left, so each kind of
     * inset moves a different edge. A shown keyboard reports [ime] from the window bottom, which
     * covers the navigation bar too, as on a device.
     */
    private fun systemInsets(ime: Int = 0): WindowInsetsCompat = WindowInsetsCompat.Builder()
        .setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, STATUS_BAR, 0, 0))
        .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, NAV_BAR))
        .setInsets(WindowInsetsCompat.Type.displayCutout(), Insets.of(CUTOUT, 0, 0, 0))
        .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, ime))
        .setVisible(WindowInsetsCompat.Type.systemBars(), true)
        .setVisible(WindowInsetsCompat.Type.ime(), ime > 0)
        .build()

    private fun rootBounds(): Rect = rule.onRoot().fetchSemanticsNode().boundsInRoot

    /** Every placed node below the shell root, so content and touch targets alike. */
    private fun placedContent(): List<SemanticsNode> =
        rule.onAllNodes(SemanticsMatcher("any node") { true }, useUnmergedTree = true)
            .fetchSemanticsNodes()
            .filter { it.layoutInfo.isPlaced && it.parent != null && !it.isShellRoot() }

    private fun SemanticsNode.isShellRoot() =
        config.getOrNull(SemanticsProperties.TestTag) == APP_SHELL_TAG

    private fun assertContentInsideSafeArea(screen: String) {
        val root = rootBounds()
        val safe = Rect(
            left = root.left + CUTOUT,
            top = root.top + STATUS_BAR,
            right = root.right,
            bottom = root.bottom - NAV_BAR,
        )
        val nodes = placedContent()
        assertTrue("$screen shows content", nodes.isNotEmpty())
        nodes.forEach { node ->
            // Touch bounds add the minimum touch target around small controls.
            listOf("drawn" to node.boundsInRoot, "touch" to node.touchBoundsInRoot).forEach { (kind, b) ->
                val inside = b.left >= safe.left && b.top >= safe.top &&
                    b.right <= safe.right && b.bottom <= safe.bottom
                assertTrue("$screen: ${node.name()} $kind bounds $b are outside the safe area $safe", inside)
            }
        }
    }

    private fun SemanticsNode.name(): String =
        config.getOrNull(SemanticsProperties.TestTag)
            ?: config.getOrNull(SemanticsProperties.Text)?.joinToString()
            ?: config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString()
            ?: "node $id"

    private fun assertShellDrawsEdgeToEdge() {
        val shell = rule.onAllNodes(SemanticsMatcher("shell") { it.isShellRoot() })
            .fetchSemanticsNodes().single().boundsInRoot
        assertEquals(rootBounds(), shell)
    }

    private fun open(id: Int) {
        rule.pageTo(str(id)).performClick()
        rule.waitForIdle()
    }

    @Test
    fun onboardingSitsInsideSystemBarsAndCutout() {
        show(Settings(onboardingDone = false))
        dispatch(systemInsets())
        assertShellDrawsEdgeToEdge()
        assertContentInsideSafeArea("onboarding")
    }

    @Test
    fun everyMainScreenSitsInsideSystemBarsAndCutout() {
        show(Settings(onboardingDone = true))
        dispatch(systemInsets())
        assertShellDrawsEdgeToEdge()
        assertContentInsideSafeArea("timer")
        listOf(
            R.string.nav_open_settings to "settings",
            R.string.nav_open_labels to "labels",
            R.string.nav_open_stats to "stats",
        ).forEach { (link, screen) ->
            open(link)
            assertShellDrawsEdgeToEdge()
            assertContentInsideSafeArea(screen)
            open(R.string.nav_back_to_timer)
        }
    }

    @Test
    fun screensPanelSitsInsideSystemBarsAndCutout() {
        show(Settings(onboardingDone = true))
        dispatch(systemInsets())
        // Start inside the safe area, left of the nav and status bars, and travel well past the swipe distance.
        rule.onNodeWithTag(APP_SHELL_TAG).performTouchInput {
            val start = Offset(width - 60.dp.toPx(), center.y)
            swipe(start, Offset(start.x - 240.dp.toPx(), start.y))
        }
        rule.mainClock.advanceTimeBy(500)
        rule.waitForIdle()
        rule.onNodeWithTag(SCREENS_PANEL_TAG).assertIsDisplayed()
        assertContentInsideSafeArea("screens panel")
    }

    /** Waits for a placed node matching [matcher]; labels load from Room off the compose clock. */
    private fun awaitPlaced(matcher: SemanticsMatcher): SemanticsNode {
        fun placed() = rule.onAllNodes(matcher).fetchSemanticsNodes(atLeastOneRootRequired = false)
            .singleOrNull { it.layoutInfo.isPlaced }
        rule.waitUntil(LOAD_TIMEOUT_MS) { placed() != null }
        return checkNotNull(placed())
    }

    /** Bottom edge of the paged list; it fills the Labels screen down to the screen's padding. */
    private fun pagedListBottom(): Float =
        awaitPlaced(SemanticsMatcher.keyIsDefined(SemanticsActions.PageDown)).boundsInRoot.bottom

    @Test
    fun labelsKeyboardPaddingCountsTheNavigationBarOnce() {
        // Enough labels for more than one page, so the list exposes its page actions.
        runBlocking { labelRepository(container).let { repo -> repeat(LABELS) { repo.create("Label $it") } } }
        show(Settings(onboardingDone = true))
        dispatch(systemInsets())
        open(R.string.nav_open_labels)
        val withoutKeyboard = pagedListBottom()

        dispatch(systemInsets(ime = IME))
        assertContentInsideSafeArea("labels with keyboard")
        // The keyboard inset already covers the navigation bar the shell padded, so the list only
        // moves up by the keyboard part above it.
        assertEquals((IME - NAV_BAR).toFloat(), withoutKeyboard - pagedListBottom(), 0.5f)
    }

    @Test
    fun dialogsKeepThePlatformFitInsideSystemBarsAndCutout() {
        runBlocking { labelRepository(container).create(LABEL) }
        show(Settings(onboardingDone = true))
        dispatch(systemInsets())
        open(R.string.nav_open_labels)
        val row = hasContentDescription(rule.activity.getString(R.string.labels_actions_cd, LABEL))
        awaitPlaced(row)
        rule.onNode(row).performClick()
        rule.waitForIdle()
        val rename = hasContentDescription(rule.activity.getString(R.string.labels_rename_cd, LABEL)) and
            hasAnyAncestor(isDialog())
        rule.onNode(rename).performClick()
        rule.waitForIdle()

        // A dialog is its own window: the platform keeps it inside the system bars and the cutout
        // only while it fits them, which an edge-to-edge dialog turns off.
        val dialogView = (rule.onNode(isDialog()).fetchSemanticsNode().root as ViewRootForTest).view
        val attributes = (dialogView.parent as DialogWindowProvider).window.attributes
        val systemBars = android.view.WindowInsets.Type.systemBars()
        assertEquals(systemBars, attributes.fitInsetsTypes and systemBars)
        assertEquals(android.view.WindowInsets.Side.all(), attributes.fitInsetsSides)
        assertEquals(
            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_DEFAULT,
            attributes.layoutInDisplayCutoutMode,
        )
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun backgroundStillFillsTheBarsAndCutout() {
        show(Settings(onboardingDone = true, theme = ThemeMode.Dark))
        dispatch(systemInsets())
        val (bitmap, bounds) = renderBitmap(rule, APP_SHELL_TAG)
        val dark = EinkColors.Dark.background.toArgb()
        // One pixel inside each inset: the status bar, the navigation bar and the cutout.
        assertEquals(dark, bitmap.getPixel(bounds.center.x.toInt(), STATUS_BAR / 2))
        assertEquals(dark, bitmap.getPixel(bounds.center.x.toInt(), bounds.bottom.toInt() - NAV_BAR / 2))
        assertEquals(dark, bitmap.getPixel(CUTOUT / 2, bounds.center.y.toInt()))
    }

    @Test
    fun doubleTapUnderTheBarsOrCutoutDoesNothing() {
        show(Settings(onboardingDone = true, doubleTapAction = DoubleTapAction.OpenStats))
        dispatch(systemInsets())
        val shell = rule.onNodeWithTag(APP_SHELL_TAG)
        shell.performTouchInput { doubleClick(Offset(centerX, STATUS_BAR / 2f)) }
        shell.performTouchInput { doubleClick(Offset(centerX, bottom - NAV_BAR / 2f)) }
        shell.performTouchInput { doubleClick(Offset(CUTOUT / 2f, centerY)) }
        rule.waitForIdle()
        rule.onNodeWithTag(SCREEN_TITLE_TAG).assertTextEquals(str(R.string.nav_title_timer))

        // The screen's plain title text is empty space inside the safe area, so it still counts.
        rule.onNodeWithTag(SCREEN_TITLE_TAG).performTouchInput { doubleClick() }
        rule.waitForIdle()
        rule.onNodeWithTag(SCREEN_TITLE_TAG).assertTextEquals(str(R.string.nav_title_stats))
    }

    private companion object {
        const val LABEL = "Focus"
        const val STATUS_BAR = 24
        const val NAV_BAR = 48
        const val CUTOUT = 30
        const val IME = 120
        const val LABELS = 30
        const val LOAD_TIMEOUT_MS = 5_000L
    }
}
