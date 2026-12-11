package com.elvisgastelum.einkpomodoro.ui.navigation

import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.cancel
import androidx.compose.ui.test.click
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.down
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.moveBy
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.up
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.elvisgastelum.einkpomodoro.EinkPomodoroApp
import com.elvisgastelum.einkpomodoro.R
import com.elvisgastelum.einkpomodoro.data.db.LabelEntity
import com.elvisgastelum.einkpomodoro.data.settings.DoubleTapAction
import com.elvisgastelum.einkpomodoro.data.settings.Settings
import com.elvisgastelum.einkpomodoro.di.AppContainer
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.EinkPageKeyRouter
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.KeyboardInputMode
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.LocalEinkPageKeyRouter
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.assertPlainButtonLook
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.focus
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.pixelFromLeft
import com.elvisgastelum.einkpomodoro.ui.designsystem.refresh.RefreshController
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkColors
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkTheme
import com.elvisgastelum.einkpomodoro.ui.timer.TIMER_DIGITS_TAG
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The screens panel: a right-to-left swipe on the shell opens a full-screen list of the four
 * screens; rows navigate, Back and a left-to-right swipe close it on the same screen and page.
 * Settings is the multi-page screen used for the page checks.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ScreensPanelTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val app = ApplicationProvider.getApplicationContext<EinkPomodoroApp>()
    private val container: AppContainer = app.container
    private val controller = RefreshController { true }

    private fun str(id: Int) = rule.activity.getString(id)

    @Composable
    private fun ShellContent(settings: Settings, router: EinkPageKeyRouter?, keyboardMode: Boolean) {
        CompositionLocalProvider(LocalEinkPageKeyRouter provides router) {
            if (keyboardMode) {
                KeyboardInputMode { AppShellContent(container, settings, keepScreenOn = false, refreshController = controller) }
            } else {
                AppShellContent(container, settings, keepScreenOn = false, refreshController = controller)
            }
        }
    }

    private fun show(
        settings: Settings = Settings(onboardingDone = true),
        router: EinkPageKeyRouter? = null,
        keyboardMode: Boolean = false,
    ) {
        rule.setContent { ShellContent(settings, router, keyboardMode) }
        advance(500)
    }

    private fun advance(millis: Long) {
        rule.mainClock.advanceTimeBy(millis)
        rule.waitForIdle()
    }

    private fun assertTitle(id: Int) {
        rule.onNodeWithTag(SCREEN_TITLE_TAG).assertTextEquals(str(id))
    }

    /**
     * Opens [route] from the timer through the panel and waits for its title, so a screen that
     * never shows fails here, by name (the load flake tracked on MVP-64).
     */
    private fun openScreen(route: String) {
        rule.openThroughPanel(route)
        advance(100)
        if (route == Routes.SETTINGS) {
            // Settings loads its values before it shows page 1; wait for it.
            rule.waitUntil(5_000) { placed(page1Heading()) }
        }
    }

    /** Swipes right to left from a little inside the right edge, as users do with gesture navigation. */
    private fun swipeShellLeft() {
        rule.swipePanelOpen()
        advance(500)
    }

    private fun pressBack() {
        rule.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        advance(500)
    }

    private fun assertPanelShown() {
        rule.onNodeWithTag(SCREENS_PANEL_TAG).assertIsDisplayed()
    }

    private fun assertPanelGone() {
        rule.onNodeWithTag(SCREENS_PANEL_TAG).assertDoesNotExist()
    }

    private val rows = listOf(
        Routes.TIMER to R.string.nav_title_timer,
        Routes.STATS to R.string.nav_title_stats,
        Routes.LABELS to R.string.nav_title_labels,
        Routes.SETTINGS to R.string.nav_title_settings,
    )

    private fun rowTitle(route: String): SemanticsNodeInteraction {
        val title = str(rows.first { it.first == route }.second)
        return rule.onNode(hasText(title) and hasAnyAncestor(hasTestTag(screensPanelRowTag(route))), useUnmergedTree = true)
    }

    private fun isUnderlined(route: String): Boolean {
        val results = mutableListOf<TextLayoutResult>()
        val node = rowTitle(route).fetchSemanticsNode()
        node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(results)
        val decoration = results.first().layoutInput.style.textDecoration
        return decoration?.contains(TextDecoration.Underline) == true
    }

    private fun assertPanelFor(current: String, checkUnderline: Boolean) {
        assertPanelShown()
        rule.onNodeWithText(str(R.string.nav_panel_title).uppercase()).assertExists()
        rule.onNodeWithTag(SCREEN_TITLE_TAG).assertDoesNotExist()
        rows.forEach { (route, _) ->
            val row = rule.onNodeWithTag(screensPanelRowTag(route))
            row.assertExists()
            rowTitle(route).assertExists()
            if (route == current) row.assertIsSelected() else row.assertIsNotSelected()
            if (checkUnderline) assertEquals(route == current, isUnderlined(route))
        }
    }

    private fun assertEquals(expected: Boolean, actual: Boolean) {
        if (expected) assertTrue(actual) else assertFalse(actual)
    }

    private fun placed(matcher: SemanticsMatcher): Boolean =
        rule.onAllNodes(matcher).fetchSemanticsNodes().any { it.layoutInfo.isPlaced }

    private val hasPageDown = SemanticsMatcher.keyIsDefined(SemanticsActions.PageDown)

    // Settings' first heading reads "Timer" like the timer's screen title; leaving the title out
    // keeps a Settings check from passing on the timer.
    private fun page1Heading() = hasText(str(R.string.settings_timer_heading)) and !hasTestTag(SCREEN_TITLE_TAG)

    private fun page2Heading() = hasText(str(R.string.settings_alerts_heading))

    /** Steps the Settings pager forward with its page-down action until [matcher] is placed. */
    private fun settingsPageTo(matcher: SemanticsMatcher) {
        repeat(10) {
            if (placed(matcher)) return
            rule.onNode(hasPageDown).performSemanticsAction(SemanticsActions.PageDown)
            rule.waitForIdle()
        }
        assertTrue("no Settings page holds the node", placed(matcher))
    }

    private fun openSettingsOnPage2() {
        show()
        openScreen(Routes.SETTINGS)
        assertTrue(placed(page1Heading()))
        assertFalse(placed(page2Heading()))
        settingsPageTo(page2Heading())
        assertFalse(placed(page1Heading()))
    }

    private fun assertOnPage2() {
        assertTitle(R.string.nav_title_settings)
        assertTrue(placed(page2Heading()))
        assertFalse(placed(page1Heading()))
    }

    private fun openPanelOn(route: String, checkUnderline: Boolean = false) {
        show()
        openScreen(route)
        swipeShellLeft()
        assertPanelFor(route, checkUnderline)
    }

    @Test
    fun rightToLeftSwipeOpensThePanelOnTimer() = openPanelOn(Routes.TIMER, checkUnderline = true)

    @Test
    fun rightToLeftSwipeOpensThePanelOnStats() = openPanelOn(Routes.STATS, checkUnderline = true)

    @Test
    fun rightToLeftSwipeOpensThePanelOnLabels() = openPanelOn(Routes.LABELS)

    @Test
    fun rightToLeftSwipeOpensThePanelOnSettings() = openPanelOn(Routes.SETTINGS)

    private fun tapRow(route: String) {
        rule.onNodeWithTag(screensPanelRowTag(route)).performClick()
        advance(500)
    }

    @Test
    fun panelRowOpensStats() {
        show()
        swipeShellLeft()
        tapRow(Routes.STATS)
        assertTitle(R.string.nav_title_stats)
        assertPanelGone()
    }

    @Test
    fun panelRowOpensLabels() {
        show()
        swipeShellLeft()
        tapRow(Routes.LABELS)
        assertTitle(R.string.nav_title_labels)
        assertPanelGone()
    }

    @Test
    fun panelRowOpensSettings() {
        show()
        swipeShellLeft()
        tapRow(Routes.SETTINGS)
        assertTitle(R.string.nav_title_settings)
        assertPanelGone()
    }

    @Test
    fun panelRowOpensTimer() {
        show()
        openScreen(Routes.STATS)
        swipeShellLeft()
        tapRow(Routes.TIMER)
        assertTitle(R.string.nav_title_timer)
        assertPanelGone()
    }

    @Test
    fun tappingTheCurrentScreenRowClosesThePanel() {
        show()
        swipeShellLeft()
        assertPanelShown()
        tapRow(Routes.TIMER)
        assertPanelGone()
        assertTitle(R.string.nav_title_timer)
    }

    @Test
    fun panelNavigationKeepsTheBackStack() {
        show()
        swipeShellLeft()
        tapRow(Routes.STATS)
        assertTitle(R.string.nav_title_stats)
        pressBack()
        assertTitle(R.string.nav_title_timer)
        assertPanelGone()
    }

    @Test
    fun backClosesThePanelAndStaysOnTheScreen() {
        show()
        openScreen(Routes.STATS)
        swipeShellLeft()
        assertPanelShown()
        pressBack()
        assertPanelGone()
        assertTitle(R.string.nav_title_stats)
    }

    @Test
    fun backClosesThePanelOnTheTimer() {
        show()
        swipeShellLeft()
        assertPanelShown()
        pressBack()
        assertPanelGone()
        assertTitle(R.string.nav_title_timer)
    }

    @Test
    fun leftToRightSwipeClosesThePanelOnTheSamePage() {
        openSettingsOnPage2()
        swipeShellLeft()
        assertPanelShown()
        rule.onNodeWithTag(SCREENS_PANEL_TAG).performTouchInput { swipeRight() }
        advance(500)
        assertPanelGone()
        assertOnPage2()
    }

    @Test
    fun backClosesThePanelOnTheSamePage() {
        openSettingsOnPage2()
        swipeShellLeft()
        assertPanelShown()
        pressBack()
        assertPanelGone()
        assertOnPage2()
    }

    @Test
    fun verticalSwipesStillChangePages() {
        show()
        openScreen(Routes.SETTINGS)
        assertTrue(placed(page1Heading()))
        rule.onNode(hasPageDown).performTouchInput { swipeUp() }
        advance(500)
        assertFalse(placed(page1Heading()))
        assertPanelGone()
        assertTitle(R.string.nav_title_settings)
    }

    @Test
    fun horizontalSwipesNeverChangePages() {
        show()
        openScreen(Routes.SETTINGS)
        // A left-to-right swipe with the panel closed does nothing.
        rule.onNodeWithTag(APP_SHELL_TAG).performTouchInput { swipeRight() }
        advance(500)
        assertPanelGone()
        assertTrue(placed(page1Heading()))

        // A mostly horizontal swipe with 80 dp of downward drift, started on the pager itself (left
        // of its rail), opens the panel. On page 2 that drift would page back if it leaked to the
        // pager (its threshold is 48 dp), so the page proves the gesture stayed horizontal.
        settingsPageTo(page2Heading())
        rule.onNode(hasPageDown).performTouchInput {
            val steps = 24
            val dx = -200.dp.toPx()
            val dy = 80.dp.toPx()
            down(Offset(width - 60.dp.toPx(), center.y - dy / 2))
            repeat(steps) { moveBy(Offset(dx / steps, dy / steps)) }
            up()
        }
        advance(500)
        assertPanelShown()
        pressBack()
        assertPanelGone()
        assertOnPage2()
    }

    @Test
    fun fastFlickWithDriftOpensThePanelAndKeepsThePage() {
        openSettingsOnPage2()
        // The first move already passes the touch slop on both axes while staying clearly
        // horizontal, so the pager would claim it in this same event if the shell waited for the
        // children. The 80 dp of drift would then turn back to page 1.
        rule.onNode(hasPageDown).performTouchInput {
            down(Offset(width - 60.dp.toPx(), center.y - 40.dp.toPx()))
            moveBy(Offset(-40.dp.toPx(), 17.dp.toPx()))
            val steps = 16
            repeat(steps) { moveBy(Offset(-160.dp.toPx() / steps, 63.dp.toPx() / steps)) }
            up()
        }
        advance(500)
        assertPanelShown()
        pressBack()
        assertPanelGone()
        assertOnPage2()
    }

    @Test
    fun swipeStartingOnAControlDoesNotClickIt() {
        show()
        val start = hasText(str(R.string.timer_start))
        rule.waitUntil(5_000) { rule.onAllNodes(start).fetchSemanticsNodes().isNotEmpty() }
        shadowOf(app).clearStartedServices()
        // Start, the timer's main control, sits centered at the bottom: swipe from its middle.
        rule.onNode(start).performTouchInput { swipe(center, Offset(center.x - 140.dp.toPx(), center.y)) }
        advance(500)
        assertPanelShown()
        rule.onNodeWithTag(screensPanelRowTag(Routes.TIMER)).assertIsSelected()
        pressBack()
        assertPanelGone()
        assertTitle(R.string.nav_title_timer)
        assertNull(shadowOf(app).nextStartedService)
        rule.onAllNodes(isDialog()).assertCountEquals(0)
    }

    @Test
    fun swipeStartingInsideTheScreenOpensThePanel() {
        // With gesture navigation a swipe from the right edge itself is the system Back, so the
        // panel swipe must work when it starts inside the screen: a little in from the edge, or
        // in the middle of the timer's empty space.
        show()
        rule.swipePanelOpen()
        advance(500)
        assertPanelShown()
        pressBack()
        assertPanelGone()
        rule.onNodeWithTag(APP_SHELL_TAG).performTouchInput {
            swipe(center, Offset(center.x - 120.dp.toPx(), center.y))
        }
        advance(500)
        assertPanelShown()
    }

    /** Runs the "Go to" accessibility action of the node tagged [tag], as TalkBack's actions menu does. */
    private fun performGoToAction(tag: String) {
        val label = str(R.string.nav_panel_title)
        val action = rule.onNodeWithTag(tag).fetchSemanticsNode().config
            .getOrNull(SemanticsActions.CustomActions)
            ?.singleOrNull { it.label == label }
        assertNotNull("no $label action on $tag", action)
        rule.runOnIdle { assertTrue(action!!.action()) }
        advance(500)
    }

    @Test
    fun talkBackOpensThePanelWithTheTimerAccessibilityAction() {
        // TalkBack can't swipe the panel open: the timer's title and clock offer a "Go to" action.
        show()
        rule.waitUntil(5_000) { rule.onAllNodesWithTag(TIMER_DIGITS_TAG).fetchSemanticsNodes().isNotEmpty() }
        performGoToAction(TIMER_DIGITS_TAG)
        assertPanelFor(Routes.TIMER, checkUnderline = false)
        pressBack()
        assertPanelGone()
        performGoToAction(SCREEN_TITLE_TAG)
        assertPanelFor(Routes.TIMER, checkUnderline = false)
        tapRow(Routes.STATS)
        assertTitle(R.string.nav_title_stats)
        assertPanelGone()
    }

    @Test
    fun cancelledSwipeDoesNothing() {
        show()
        rule.onNodeWithTag(APP_SHELL_TAG).performTouchInput {
            down(Offset(width - 60.dp.toPx(), center.y))
            repeat(10) { moveBy(Offset(-20.dp.toPx(), 0f)) }
            cancel()
        }
        advance(500)
        assertPanelGone()
        assertTitle(R.string.nav_title_timer)
    }

    @Test
    fun shortRightToLeftSwipeDoesNotOpenThePanel() {
        show()
        rule.onNodeWithTag(APP_SHELL_TAG).performTouchInput {
            val start = Offset(width - 20f, center.y)
            swipe(start, Offset(start.x - 60.dp.toPx(), start.y))
        }
        advance(500)
        assertPanelGone()
        assertTitle(R.string.nav_title_timer)
    }

    @Test
    fun swipeDoesNotOpenThePanelOnOnboarding() {
        show(Settings(onboardingDone = false))
        swipeShellLeft()
        assertPanelGone()
        assertTitle(R.string.nav_title_onboarding)
    }

    @Test
    fun swipeInsideADialogDoesNotOpenThePanel() {
        val labelId = runBlocking { container.labelDao.insert(LabelEntity(uuid = "sp-label", name = "Focus", createdAt = 1L)) }
        try {
            show()
            openScreen(Routes.LABELS)
            // The rename dialog opens only once the label row is shown, so it never races a load.
            val row = hasContentDescription(rule.activity.getString(R.string.labels_actions_cd, "Focus"))
            rule.waitUntil(10_000) { rule.onAllNodes(row).fetchSemanticsNodes().isNotEmpty() }
            rule.onNode(row).performClick()
            advance(500)
            // The row opens the label's actions; Rename there opens the rename dialog.
            val rename = hasContentDescription(rule.activity.getString(R.string.labels_rename_cd, "Focus")) and
                hasAnyAncestor(isDialog())
            rule.onNode(rename).performClick()
            advance(500)
            val dialogTitle = hasText(str(R.string.labels_rename_title)) and hasAnyAncestor(isDialog())
            rule.onNode(dialogTitle).assertIsDisplayed()
            // A full-width swipe across the dialog, which holds the rename text field.
            rule.onNode(isDialog()).performTouchInput { swipeLeft() }
            advance(500)
            assertPanelGone()
            rule.onNode(dialogTitle).assertIsDisplayed()
        } finally {
            runBlocking { container.labelDao.archive(labelId) }
        }
    }

    @Test
    fun doubleTapInsideThePanelRunsTheAction() {
        show(Settings(onboardingDone = true, doubleTapAction = DoubleTapAction.OpenStats))
        swipeShellLeft()
        assertPanelShown()
        rule.onNodeWithTag(SCREENS_PANEL_TAG).performTouchInput {
            doubleClick(Offset(center.x, height - 20f))
        }
        advance(500)
        assertPanelGone()
        assertTitle(R.string.nav_title_stats)
    }

    @Test
    fun panelKeepsTouchesOffTheScreenUnderneath() {
        var clicks = 0
        rule.setContent {
            EinkTheme {
                Box(Modifier.fillMaxSize()) {
                    Box(Modifier.fillMaxSize().clickable { clicks++ })
                    ScreensPanel(current = Routes.TIMER, onGoTo = {})
                }
            }
        }
        // The header and the panel's padding have no control of their own: taps there must still
        // stop at the panel instead of reaching the screen it covers.
        rule.onNodeWithText(str(R.string.nav_panel_title).uppercase()).performClick()
        rule.onNodeWithTag(SCREENS_PANEL_TAG).performTouchInput { click(Offset(4f, height - 4f)) }
        rule.waitForIdle()
        assertTrue("the screen underneath got $clicks clicks", clicks == 0)
    }

    private fun pressVolumeDown(router: EinkPageKeyRouter): Boolean {
        var consumed = false
        rule.runOnUiThread {
            val code = KeyEvent.KEYCODE_VOLUME_DOWN
            consumed = router.onKeyDown(code, KeyEvent(KeyEvent.ACTION_DOWN, code))
            router.onKeyUp(code)
        }
        rule.waitForIdle()
        return consumed
    }

    @Test
    fun volumeKeysSkipTheCoveredScreenAndPageItAfterClosing() {
        val router = EinkPageKeyRouter()
        show(router = router)
        openScreen(Routes.SETTINGS)
        assertTrue(placed(page1Heading()))
        swipeShellLeft()
        assertPanelShown()

        // The covered Settings pager is unregistered, and the panel's own layout has one page.
        assertFalse(pressVolumeDown(router))
        pressBack()
        assertPanelGone()
        assertTrue(placed(page1Heading()))

        assertTrue(pressVolumeDown(router))
        advance(500)
        assertFalse(placed(page1Heading()))
    }

    @Test
    fun volumeKeysSkipTheCoveredScreenAfterRecreation() {
        val router = EinkPageKeyRouter()
        val tester = StateRestorationTester(rule)
        tester.setContent { ShellContent(Settings(onboardingDone = true), router, keyboardMode = false) }
        advance(500)
        openScreen(Routes.SETTINGS)
        assertTrue(placed(page1Heading()))
        swipeShellLeft()
        assertPanelShown()

        // After the restore the panel and Settings compose in the same frame, and the panel's
        // pager registers first; the covered Settings must still stay out of the router.
        tester.emulateSavedInstanceStateRestore()
        advance(500)
        assertPanelShown()
        assertFalse(pressVolumeDown(router))
        pressBack()
        assertPanelGone()
        assertTrue(placed(page1Heading()))

        assertTrue(pressVolumeDown(router))
        advance(500)
        assertFalse(placed(page1Heading()))
    }

    private fun pressKeyAndSettle(key: Key) {
        rule.onRoot().performKeyInput { pressKey(key) }
        advance(500)
    }

    @Test
    fun menuKeyOpensAndClosesThePanelForKeyboardUsers() {
        // A keyboard or D-pad user can't swipe, and the timer has no screen rows to focus.
        show(keyboardMode = true)
        rule.waitUntil(5_000) { rule.onAllNodesWithTag(TIMER_DIGITS_TAG).fetchSemanticsNodes().isNotEmpty() }
        // The first key moves focus onto the timer's controls.
        pressKeyAndSettle(Key.Tab)
        pressKeyAndSettle(Key.Menu)
        assertPanelFor(Routes.TIMER, checkUnderline = false)
        // Opening the panel cleared focus; Menu still closes it.
        pressKeyAndSettle(Key.Menu)
        assertPanelGone()
        assertTitle(R.string.nav_title_timer)
        pressKeyAndSettle(Key.Menu)
        assertPanelShown()
        // The D-pad then reaches a row, and Enter opens its screen.
        val statsRow = hasTestTag(screensPanelRowTag(Routes.STATS))
        repeat(6) {
            if (rule.onAllNodes(statsRow and isFocused()).fetchSemanticsNodes().isNotEmpty()) return@repeat
            pressKeyAndSettle(Key.DirectionDown)
        }
        rule.onNode(statsRow).assert(isFocused())
        pressKeyAndSettle(Key.Enter)
        assertPanelGone()
        assertTitle(R.string.nav_title_stats)
    }

    @Test
    fun menuKeyDoesNothingOnOnboarding() {
        show(Settings(onboardingDone = false), keyboardMode = true)
        pressKeyAndSettle(Key.Tab)
        pressKeyAndSettle(Key.Menu)
        assertPanelGone()
        assertTitle(R.string.nav_title_onboarding)
    }

    @Test
    fun dpadFocusStaysInsideTheOpenPanel() {
        show(keyboardMode = true)
        openScreen(Routes.LABELS)
        swipeShellLeft()
        assertPanelShown()
        val inPanel = hasAnyAncestor(hasTestTag(SCREENS_PANEL_TAG)) or hasTestTag(SCREENS_PANEL_TAG)
        // Opening the panel cleared focus, so the first press enters from nothing.
        val presses = listOf(Key.DirectionDown) + List(5) { Key.DirectionDown } + List(3) { Key.DirectionUp } + List(3) { Key.DirectionDown }
        presses.forEach { key ->
            rule.onRoot().performKeyInput { pressKey(key) }
            rule.waitForIdle()
            rule.onNode(isFocused(), useUnmergedTree = true).assert(inPanel)
        }
    }

    @Test
    fun keyboardFocusStaysInsideTheOpenPanel() {
        show(keyboardMode = true)
        openScreen(Routes.LABELS)
        swipeShellLeft()
        assertPanelShown()
        val inPanel = hasAnyAncestor(hasTestTag(SCREENS_PANEL_TAG)) or hasTestTag(SCREENS_PANEL_TAG)
        repeat(6) {
            rule.onRoot().performKeyInput { pressKey(Key.Tab) }
            rule.waitForIdle()
            rule.onNode(isFocused(), useUnmergedTree = true).assert(inPanel)
        }
    }

    @Test
    fun focusThickensTheMonogramRingOfAPanelRow() {
        show(keyboardMode = true)
        swipeShellLeft()
        assertPanelShown()
        val row = rule.onNodeWithTag(screensPanelRowTag(Routes.STATS))
        // The monogram starts at the row's left edge: its ring spans 0-2 dp at rest and 0-4 dp
        // focused, so 3 dp in is the background at rest and the ring color when focused.
        org.junit.Assert.assertEquals(EinkColors.Light.background.toArgb(), pixelFromLeft(rule, row, 3.dp))
        row.focus(rule)
        org.junit.Assert.assertEquals(EinkColors.Light.content.toArgb(), pixelFromLeft(rule, row, 3.dp))
    }

    @Test
    fun unfocusedPanelRowsDrawNoOutline() {
        show()
        swipeShellLeft()
        assertPanelShown()
        listOf(Routes.STATS, Routes.LABELS).forEach {
            assertPlainButtonLook(rule, rule.onNodeWithTag(screensPanelRowTag(it)), EinkColors.Light)
        }
    }
}
