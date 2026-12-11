package com.elvisgastelum.einkpomodoro.ui.navigation

import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.elvisgastelum.einkpomodoro.EinkPomodoroApp
import com.elvisgastelum.einkpomodoro.R
import com.elvisgastelum.einkpomodoro.data.settings.Settings
import com.elvisgastelum.einkpomodoro.data.settings.ThemeMode
import com.elvisgastelum.einkpomodoro.di.AppContainer
import com.elvisgastelum.einkpomodoro.domain.clock.Deadline
import com.elvisgastelum.einkpomodoro.domain.timer.ActiveSession
import com.elvisgastelum.einkpomodoro.domain.timer.Phase
import com.elvisgastelum.einkpomodoro.domain.timer.RunState
import com.elvisgastelum.einkpomodoro.domain.timer.TimerSettings
import com.elvisgastelum.einkpomodoro.domain.timer.TimerState
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.renderBitmap
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkColors
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkThemeMode
import com.elvisgastelum.einkpomodoro.ui.timer.pageTo
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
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
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AppShellTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val container: AppContainer =
        ApplicationProvider.getApplicationContext<EinkPomodoroApp>().container

    private fun str(id: Int) = rule.activity.getString(id)

    private fun show(settings: Settings, keepScreenOn: Boolean = false) {
        rule.setContent { AppShellContent(container, settings, keepScreenOn) }
    }

    private fun assertTitle(id: Int) {
        rule.onNodeWithTag("screen_title").assertTextEquals(str(id))
    }

    private fun clickText(id: Int) {
        rule.pageTo(str(id)).performClick()
        rule.waitForIdle()
    }

    private fun running() = TimerState(session = session(RunState.Running(Deadline(0, 1_000L, 1_000L, 1_000L))))

    private fun session(run: RunState) = ActiveSession(
        uuid = "u",
        phase = Phase.WORK,
        labelId = null,
        settings = TimerSettings(),
        plannedMs = 25 * 60_000L,
        startWall = 0L,
        cycleIndex = 0,
        run = run,
    )

    @Test
    fun firstRunShowsOnboarding() {
        show(Settings(onboardingDone = false))
        assertTitle(R.string.nav_title_onboarding)
    }

    @Test
    fun afterOnboardingShowsTimer() {
        show(Settings(onboardingDone = true))
        assertTitle(R.string.nav_title_timer)
    }

    @Test
    fun timerToSettingsAndBack() {
        show(Settings(onboardingDone = true))
        rule.openThroughPanel(Routes.SETTINGS)
        assertTitle(R.string.nav_title_settings)
        clickText(R.string.nav_back_to_timer)
        assertTitle(R.string.nav_title_timer)
    }

    @Test
    fun timerReachesLabelsAndStats() {
        show(Settings(onboardingDone = true))
        rule.openThroughPanel(Routes.LABELS)
        assertTitle(R.string.nav_title_labels)
        clickText(R.string.nav_back_to_timer)
        rule.awaitScreenTitle(Routes.TIMER)
        rule.openThroughPanel(Routes.STATS)
        assertTitle(R.string.nav_title_stats)
    }

    @Test
    fun systemBackReturnsToTimer() {
        show(Settings(onboardingDone = true))
        rule.openThroughPanel(Routes.STATS)
        assertTitle(R.string.nav_title_stats)
        rule.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        rule.waitForIdle()
        assertTitle(R.string.nav_title_timer)
    }

    private fun cornerPixel(): Int {
        val (bitmap, bounds) = renderBitmap(rule, APP_SHELL_TAG)
                return bitmap.getPixel(bounds.right.toInt() - 2, bounds.bottom.toInt() - 2)
    }

    @Test
    fun lightThemeIsTheDefault() {
        show(Settings(onboardingDone = true))
        assertEquals(EinkColors.Light.background.toArgb(), cornerPixel())
    }

    @Test
    fun darkThemeRendersDark() {
        show(Settings(onboardingDone = true, theme = ThemeMode.Dark))
        assertEquals(EinkColors.Dark.background.toArgb(), cornerPixel())
    }

    @Test
    @Config(qualifiers = "+night")
    fun followSystemIsDarkAtNight() {
        show(Settings(onboardingDone = true, theme = ThemeMode.FollowSystem))
        assertEquals(EinkColors.Dark.background.toArgb(), cornerPixel())
    }

    @Test
    @Config(qualifiers = "+notnight")
    fun followSystemIsLightByDay() {
        show(Settings(onboardingDone = true, theme = ThemeMode.FollowSystem))
        assertEquals(EinkColors.Light.background.toArgb(), cornerPixel())
    }

    @Test
    fun keepScreenOnSetsTheWindowFlag() {
        show(Settings(onboardingDone = true, keepScreenOn = true), keepScreenOn = true)
        rule.waitForIdle()
        assertTrue((rule.activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) != 0)
    }

    @Test
    fun keepScreenOffLeavesTheWindowFlagClear() {
        show(Settings(onboardingDone = true), keepScreenOn = false)
        rule.waitForIdle()
        assertTrue((rule.activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) == 0)
    }

    @Test
    fun keepScreenOnFlagClearsWhenTheTimerStopsRunning() {
        val keepOn = mutableStateOf(true)
        rule.setContent { AppShellContent(container, Settings(onboardingDone = true), keepOn.value) }
        rule.waitForIdle()
        assertTrue((rule.activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) != 0)
        keepOn.value = false
        rule.waitForIdle()
        assertTrue((rule.activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) == 0)
    }

    @Test
    fun backStackSurvivesActivityRecreation() {
        val tester = StateRestorationTester(rule)
        tester.setContent { AppShellContent(container, Settings(onboardingDone = true), keepScreenOn = false) }
        rule.openThroughPanel(Routes.SETTINGS)
        assertTitle(R.string.nav_title_settings)
        tester.emulateSavedInstanceStateRestore()
        rule.waitForIdle()
        assertTitle(R.string.nav_title_settings)
        rule.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        rule.waitForIdle()
        assertTitle(R.string.nav_title_timer)
    }

    private fun timerShown() = rule.onAllNodesWithText(str(R.string.nav_title_timer)).fetchSemanticsNodes().isNotEmpty()

    /** The onboarding step counter on screen, such as "Step 2 of 3", or null when no step shows. */
    private fun onboardingStep(): String? {
        val format = str(R.string.onboarding_step_counter)
        val counter = Regex(format.split("%1\$d", "%2\$d").joinToString("\\d+") { Regex.escape(it) })
        return rule.onAllNodes(hasText(format.substringBefore("%1\$d"), substring = true))
            .fetchSemanticsNodes(atLeastOneRootRequired = false)
            .mapNotNull { node -> node.config.getOrNull(SemanticsProperties.Text)?.joinToString() }
            .firstOrNull { counter.matches(it) }
    }

    @Test
    fun getStartedPersistsOnboardingDoneAndOpensTimer() {
        try {
            show(Settings(onboardingDone = false))
            // Walk the permission steps: Skip while a step is open, Next or Get started once granted.
            // The last step stores onboardingDone and only then opens the timer, so after each click
            // wait until another step or the timer shows: looking for a button earlier could find
            // the leaving step's button and click it as it goes away.
            repeat(5) {
                if (timerShown()) return@repeat
                val step = onboardingStep()
                val advance = listOf(R.string.onboarding_skip, R.string.onboarding_next, R.string.nav_onboarding_get_started)
                    .firstOrNull { rule.onAllNodesWithText(str(it)).fetchSemanticsNodes().isNotEmpty() }
                if (advance != null) {
                    clickText(advance)
                    rule.waitUntil(5_000) { timerShown() || onboardingStep() != step }
                }
            }
            rule.waitUntil(5_000) { timerShown() }
            assertTitle(R.string.nav_title_timer)
            assertTrue(runBlocking { container.settingsRepository.settings.first().onboardingDone })
        } finally {
            runBlocking { container.settingsRepository.setOnboardingDone(false) }
        }
    }

    @Test
    fun shouldKeepScreenOnRequiresSettingAndRunningTimer() {
        val on = Settings(keepScreenOn = true)
        val off = Settings(keepScreenOn = false)
        val paused = TimerState(session = session(RunState.Paused(1_000L)))
        assertFalse(shouldKeepScreenOn(off, running()))
        assertTrue(shouldKeepScreenOn(on, running()))
        assertFalse(shouldKeepScreenOn(on, paused))
        assertFalse(shouldKeepScreenOn(on, TimerState()))
        assertFalse(shouldKeepScreenOn(on, null))
    }

    @Test
    fun themeModeMapsToEinkThemeMode() {
        assertEquals(EinkThemeMode.Light, ThemeMode.Light.toEinkThemeMode())
        assertEquals(EinkThemeMode.Dark, ThemeMode.Dark.toEinkThemeMode())
        assertEquals(EinkThemeMode.FollowSystem, ThemeMode.FollowSystem.toEinkThemeMode())
    }
}
