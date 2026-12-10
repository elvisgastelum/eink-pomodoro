package com.elvisgastelum.einkpomodoro.ui.navigation

import androidx.activity.ComponentActivity
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import com.elvisgastelum.einkpomodoro.EinkPomodoroApp
import com.elvisgastelum.einkpomodoro.R
import com.elvisgastelum.einkpomodoro.data.db.LabelEntity
import com.elvisgastelum.einkpomodoro.data.settings.DoubleTapAction
import com.elvisgastelum.einkpomodoro.data.settings.Settings
import com.elvisgastelum.einkpomodoro.di.AppContainer
import com.elvisgastelum.einkpomodoro.service.TimerServiceIntents
import com.elvisgastelum.einkpomodoro.ui.designsystem.refresh.RefreshController
import com.elvisgastelum.einkpomodoro.ui.designsystem.refresh.RefreshPhase
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AppShellDoubleTapTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val app = ApplicationProvider.getApplicationContext<EinkPomodoroApp>()
    private val container: AppContainer = app.container
    private val controller = RefreshController { true }
    private var blackCount = 0

    private fun str(id: Int) = rule.activity.getString(id)

    private fun show(action: DoubleTapAction, onboardingDone: Boolean = true) {
        rule.setContent {
            LaunchedEffect(controller) {
                snapshotFlow { controller.phase }.collect { if (it == RefreshPhase.Black) blackCount++ }
            }
            AppShellContent(
                container,
                Settings(onboardingDone = onboardingDone, doubleTapAction = action),
                keepScreenOn = false,
                refreshController = controller,
            )
        }
        advance(500)
    }

    /** Lets pending recompositions and any flash finish; the flash is virtual-time driven. */
    private fun advance(millis: Long) {
        rule.mainClock.advanceTimeBy(millis)
        rule.waitForIdle()
    }

    private fun assertTitle(id: Int) {
        rule.onNodeWithTag(SCREEN_TITLE_TAG).assertTextEquals(str(id))
    }

    private fun clickText(id: Int) {
        rule.onNodeWithText(str(id)).performClick()
        advance(100)
    }

    /** Double taps the current screen's plain title text, which counts as empty space. */
    private fun doubleTapEmptySpace() {
        rule.onNodeWithTag(SCREEN_TITLE_TAG).performTouchInput { doubleClick() }
        advance(500)
    }

    private fun waitForStart() {
        rule.waitUntil(10_000) { rule.onAllNodesWithText("Start").fetchSemanticsNodes().isNotEmpty() }
    }

    private fun startedAction(): String? = shadowOf(app).nextStartedService?.action

    private fun dialogShown() =
        rule.onAllNodes(hasText("No label") and hasAnyAncestor(isDialog())).fetchSemanticsNodes().isNotEmpty()

    private var labelId: Long? = null

    private fun insertLabel() {
        labelId = runBlocking { container.labelDao.insert(LabelEntity(uuid = "dt-label", name = "Focus", createdAt = 1L)) }
    }

    /** Archives the inserted label so it no longer counts as an active one. */
    private fun deleteLabels() {
        labelId?.let { runBlocking { container.labelDao.archive(it) } }
    }

    @Test
    fun refreshScreenFlashesOnTheTimer() {
        show(DoubleTapAction.RefreshScreen)
        doubleTapEmptySpace()
        assertEquals(1, blackCount)
        assertTitle(R.string.nav_title_timer)
    }

    @Test
    fun refreshScreenFlashesOnStatsToo() {
        show(DoubleTapAction.RefreshScreen)
        clickText(R.string.nav_open_stats)
        assertTitle(R.string.nav_title_stats)
        doubleTapEmptySpace()
        assertEquals(1, blackCount)
        assertTitle(R.string.nav_title_stats)
    }

    @Test
    fun openStatsFromTheTimer() {
        show(DoubleTapAction.OpenStats)
        doubleTapEmptySpace()
        assertTitle(R.string.nav_title_stats)
        assertEquals(0, blackCount)
    }

    @Test
    fun openLabelsFromTheTimer() {
        show(DoubleTapAction.OpenLabels)
        doubleTapEmptySpace()
        assertTitle(R.string.nav_title_labels)
        assertEquals(0, blackCount)
    }

    @Test
    fun openSettingsFromTheTimer() {
        show(DoubleTapAction.OpenSettings)
        doubleTapEmptySpace()
        assertTitle(R.string.nav_title_settings)
        assertEquals(0, blackCount)
    }

    @Test
    fun offDoesNothing() {
        show(DoubleTapAction.Off)
        doubleTapEmptySpace()
        assertTitle(R.string.nav_title_timer)
        assertEquals(0, blackCount)
        assertNull(shadowOf(app).nextStartedService)
    }

    @Test
    fun startPauseFromStatsOpensTheTimerAndStartsIt() {
        show(DoubleTapAction.StartPauseTimer)
        clickText(R.string.nav_open_stats)
        assertTitle(R.string.nav_title_stats)
        shadowOf(app).clearStartedServices()
        doubleTapEmptySpace()
        rule.waitUntil(10_000) { shadowOf(app).peekNextStartedService() != null }
        assertTitle(R.string.nav_title_timer)
        assertEquals(TimerServiceIntents.ACTION_START, startedAction())
        assertEquals(0, blackCount)
    }

    @Test
    fun startPauseWithLabelsShowsThePickAndStartsNothing() {
        insertLabel()
        try {
            show(DoubleTapAction.StartPauseTimer)
            waitForStart()
            shadowOf(app).clearStartedServices()
            doubleTapEmptySpace()
            rule.waitUntil(10_000) { dialogShown() }
            assertTitle(R.string.nav_title_timer)
            assertNull(shadowOf(app).nextStartedService)
            assertEquals(0, blackCount)
        } finally {
            deleteLabels()
        }
    }

    @Test
    fun doubleTapInsideTheDialogDoesNothing() {
        insertLabel()
        try {
            show(DoubleTapAction.OpenStats)
            waitForStart()
            rule.onNodeWithText("Start").performScrollTo().performClick()
            advance(500)
            rule.waitUntil(10_000) { dialogShown() }
            shadowOf(app).clearStartedServices()
            rule.onNode(hasText("Label for this session") and hasAnyAncestor(isDialog())).performTouchInput { doubleClick() }
            advance(500)
            assertEquals(true, dialogShown())
            assertNull(shadowOf(app).nextStartedService)
            assertEquals(0, blackCount)
            assertTitle(R.string.nav_title_timer)
        } finally {
            deleteLabels()
        }
    }

    @Test
    fun skipOnAnIdleTimerDoesNothing() {
        show(DoubleTapAction.SkipToNextSession)
        waitForStart()
        shadowOf(app).clearStartedServices()
        doubleTapEmptySpace()
        assertTitle(R.string.nav_title_timer)
        assertNull(shadowOf(app).nextStartedService)
        assertEquals(0, blackCount)
    }

    @Test
    fun doubleTapOnAControlRunsOnlyTheControl() {
        show(DoubleTapAction.OpenStats)
        waitForStart()
        shadowOf(app).clearStartedServices()
        rule.onNodeWithText("Start").performScrollTo().performTouchInput { doubleClick() }
        advance(500)
        assertTitle(R.string.nav_title_timer)
        assertNotNull(shadowOf(app).nextStartedService)
        assertEquals(0, blackCount)
    }

    @Test
    fun onboardingAllowsOnlyRefresh() {
        show(DoubleTapAction.OpenSettings, onboardingDone = false)
        doubleTapEmptySpace()
        assertTitle(R.string.nav_title_onboarding)
        assertEquals(0, blackCount)
    }

    @Test
    fun onboardingRefreshFlashes() {
        show(DoubleTapAction.RefreshScreen, onboardingDone = false)
        doubleTapEmptySpace()
        assertTitle(R.string.nav_title_onboarding)
        assertEquals(1, blackCount)
    }
}
