package com.elvisgastelum.einkpomodoro.ui.navigation

import androidx.activity.ComponentActivity
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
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
import com.elvisgastelum.einkpomodoro.ui.timer.TIMER_DIGITS_TAG
import com.elvisgastelum.einkpomodoro.ui.timer.pageTo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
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

    /** Double taps the current screen's plain title text, which counts as empty space. */
    private fun doubleTapEmptySpace() {
        rule.onNodeWithTag(SCREEN_TITLE_TAG).performTouchInput { doubleClick() }
        advance(500)
    }

    private fun waitForStart() {
        rule.waitUntil(10_000) { rule.onAllNodesWithText("Start").fetchSemanticsNodes().isNotEmpty() }
    }

    private fun startedAction(): String? = shadowOf(app).nextStartedService?.action

    private fun storedWorkMinutes(): Int = runBlocking { container.settingsRepository.settings.first().workMinutes }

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
        rule.openThroughPanel(Routes.STATS)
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
        rule.openThroughPanel(Routes.STATS)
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
            rule.pageTo("Start").performClick()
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
        rule.pageTo("Start").performTouchInput { doubleClick() }
        advance(500)
        assertTitle(R.string.nav_title_timer)
        // A Start tapped before the labels load from the database runs once they have.
        rule.waitUntil(10_000) { shadowOf(app).peekNextStartedService() != null }
        assertNotNull(shadowOf(app).nextStartedService)
        assertEquals(0, blackCount)
    }

    @Test
    fun doubleTapOnADisabledControlRunsNothing() {
        show(DoubleTapAction.OpenStats)
        waitForStart()
        shadowOf(app).clearStartedServices()
        // Before a session Skip and Reset are disabled, yet they are still controls, not empty space.
        listOf(R.string.timer_skip, R.string.timer_reset).forEach {
            rule.onNodeWithText(str(it)).performTouchInput { doubleClick() }
            advance(500)
        }
        assertTitle(R.string.nav_title_timer)
        assertNull(shadowOf(app).nextStartedService)
        assertEquals(0, blackCount)
    }

    @Test
    fun doubleTapOnTheEmptySpaceBetweenTheClockAndTheControlsRunsTheAction() {
        show(DoubleTapAction.RefreshScreen)
        waitForStart()
        // Where the screen rows used to be: under the clock and the meta line, over the session line.
        val clockBottom = rule.onNodeWithTag(TIMER_DIGITS_TAG).fetchSemanticsNode().boundsInRoot.bottom
        val controlsTop = rule.onNodeWithText(str(R.string.timer_start)).fetchSemanticsNode().boundsInRoot.top
        rule.onNodeWithTag(APP_SHELL_TAG).performTouchInput {
            doubleClick(Offset(center.x, clockBottom + (controlsTop - clockBottom) * 0.6f))
        }
        advance(500)
        assertEquals(1, blackCount)
        assertTitle(R.string.nav_title_timer)
    }

    @Test
    fun refreshScreenFlashesOnSettings() {
        show(DoubleTapAction.RefreshScreen)
        rule.openThroughPanel(Routes.SETTINGS)
        assertTitle(R.string.nav_title_settings)
        doubleTapEmptySpace()
        assertEquals(1, blackCount)
        assertTitle(R.string.nav_title_settings)
    }

    @Test
    fun openLabelsFromSettings() {
        show(DoubleTapAction.OpenLabels)
        rule.openThroughPanel(Routes.SETTINGS)
        assertTitle(R.string.nav_title_settings)
        doubleTapEmptySpace()
        assertTitle(R.string.nav_title_labels)
        assertEquals(0, blackCount)
    }

    @Test
    fun doubleTapOnASettingsControlRunsOnlyTheControl() {
        show(DoubleTapAction.OpenStats)
        rule.openThroughPanel(Routes.SETTINGS)
        val increaseWork = hasContentDescription(
            rule.activity.getString(R.string.designsystem_stepper_increase, str(R.string.settings_work_label)),
        )
        rule.waitUntil(10_000) { rule.onAllNodes(increaseWork).fetchSemanticsNodes().isNotEmpty() }
        val before = storedWorkMinutes()
        try {
            rule.pageTo(increaseWork).performTouchInput { doubleClick() }
            advance(500)
            assertTitle(R.string.nav_title_settings)
            rule.waitUntil(10_000) { storedWorkMinutes() != before }
            assertEquals(0, blackCount)
        } finally {
            // The settings DataStore is one per process, so put the work length back for later tests.
            // DataStore runs a write's transform in the writer's context, so the double click's
            // second write may still wait on the test dispatcher: a blocking write here would queue
            // behind it forever. Write from IO and keep the test running until it lands.
            val reset = CoroutineScope(Dispatchers.IO).async { container.settingsRepository.setWorkMinutes(before) }
            try {
                rule.waitUntil(10_000) { reset.isCompleted }
            } finally {
                // Never let a reset that timed out write into a later test.
                if (!reset.isCompleted) reset.cancel()
            }
            runBlocking { reset.await() }
        }
    }

    @Test
    fun refreshScreenFlashesOnLabels() {
        show(DoubleTapAction.RefreshScreen)
        rule.openThroughPanel(Routes.LABELS)
        assertTitle(R.string.nav_title_labels)
        doubleTapEmptySpace()
        assertEquals(1, blackCount)
        assertTitle(R.string.nav_title_labels)
    }

    @Test
    fun openSettingsFromLabels() {
        show(DoubleTapAction.OpenSettings)
        rule.openThroughPanel(Routes.LABELS)
        assertTitle(R.string.nav_title_labels)
        doubleTapEmptySpace()
        assertTitle(R.string.nav_title_settings)
        assertEquals(0, blackCount)
    }

    @Test
    fun doubleTapOnALabelsControlRunsOnlyTheControl() {
        show(DoubleTapAction.OpenStats)
        rule.openThroughPanel(Routes.LABELS)
        rule.pageTo(str(R.string.labels_add)).performTouchInput { doubleClick() }
        advance(500)
        assertTitle(R.string.nav_title_labels)
        // The field carries the error in its semantics; the visible error text clears its own.
        val emptyNameError = SemanticsMatcher.expectValue(SemanticsProperties.Error, str(R.string.labels_error_empty))
        rule.waitUntil(10_000) { rule.onAllNodes(emptyNameError).fetchSemanticsNodes().isNotEmpty() }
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
