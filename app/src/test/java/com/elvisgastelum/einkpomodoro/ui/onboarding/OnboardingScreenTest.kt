package com.elvisgastelum.einkpomodoro.ui.onboarding

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import android.content.pm.PackageManager
import android.os.PowerManager
import android.provider.Settings as SystemSettings
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ApplicationProvider
import com.elvisgastelum.einkpomodoro.EinkPomodoroApp
import com.elvisgastelum.einkpomodoro.R
import com.elvisgastelum.einkpomodoro.di.AppContainer
import com.elvisgastelum.einkpomodoro.permissions.FullScreenIntentShadow
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.EINK_PAGE_RAIL_TAG
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.assertMainButtonLook
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.assertPlainButtonLook
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkColors
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkTheme
import com.elvisgastelum.einkpomodoro.ui.navigation.Routes
import com.elvisgastelum.einkpomodoro.ui.navigation.startRouteFor
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], shadows = [FullScreenIntentShadow::class])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class OnboardingScreenTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val app: Application = ApplicationProvider.getApplicationContext()
    private val container: AppContainer = (app as EinkPomodoroApp).container
    private val navigated = mutableListOf<String>()

    @Before
    fun denyEverything() {
        shadowOf(app).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        shadowOf(app.getSystemService(NotificationManager::class.java)).setNotificationsEnabled(true)
        FullScreenIntentShadow.allowed = false
        shadowOf(app.getSystemService(PowerManager::class.java))
            .setIgnoringBatteryOptimizations(app.packageName, false)
    }

    private fun str(id: Int) = rule.activity.getString(id)

    private fun show() {
        rule.setContent { EinkTheme { OnboardingScreen(container) { navigated += it } } }
    }

    private fun click(id: Int) {
        rule.onNodeWithText(str(id)).performClick()
        rule.waitForIdle()
    }

    private fun setContentAtTwiceTheFontScale() {
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale = 2f)) {
                EinkTheme { OnboardingScreen(container) { navigated += it } }
            }
        }
    }

    private fun goToPage(n: Int) {
        rule.onNodeWithContentDescription(rule.activity.getString(R.string.designsystem_paged_go_to_page, n)).performClick()
        rule.waitForIdle()
    }

    private fun assertStep(titleId: Int, number: Int, count: Int) {
        rule.onNodeWithText(str(titleId), ignoreCase = true).assertIsDisplayed()
        rule.onNodeWithText(rule.activity.getString(R.string.onboarding_step_counter, number, count))
            .assertIsDisplayed()
    }

    private fun withOnboardingReset(block: () -> Unit) {
        try {
            block()
        } finally {
            runBlocking { container.settingsRepository.setOnboardingDone(false) }
        }
    }

    private val isButton = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button)

    @Test
    fun everyStepShowsTheTitleAsHeadingAndTheStepCounter() {
        show()
        val steps = listOf(
            R.string.onboarding_notifications_title,
            R.string.onboarding_full_screen_title,
            R.string.onboarding_battery_title,
        )
        steps.forEachIndexed { index, titleId ->
            rule.onNodeWithTag("screen_title").assertTextEquals(str(R.string.nav_title_onboarding))
            rule.onNodeWithTag("screen_title")
                .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
            assertStep(titleId, index + 1, 3)
            rule.onNodeWithText(str(titleId), ignoreCase = true)
                .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
            if (index < steps.lastIndex) click(R.string.onboarding_skip)
        }
    }

    @Test
    fun stepButtonsAreClickableButtons() {
        show()
        rule.onNodeWithText(str(R.string.onboarding_allow_notifications))
            .assert(isButton).assertHasClickAction()
        rule.onNodeWithText(str(R.string.onboarding_skip)).assert(isButton).assertHasClickAction()
    }

    @Test
    fun skippingAllThreeStepsFinishesOnboardingOnce() = withOnboardingReset {
        show()
        click(R.string.onboarding_skip)
        assertStep(R.string.onboarding_full_screen_title, 2, 3)
        click(R.string.onboarding_skip)
        assertStep(R.string.onboarding_battery_title, 3, 3)
        assertTrue(navigated.isEmpty())
        click(R.string.onboarding_skip)
        rule.waitUntil(5_000) { navigated.isNotEmpty() }
        assertEquals(listOf(Routes.TIMER), navigated)
        val settings = runBlocking { container.settingsRepository.settings.first() }
        assertTrue(settings.onboardingDone)
    }

    @Test
    fun onboardingIsNotShownAgainOnceDone() = withOnboardingReset {
        show()
        repeat(3) { click(R.string.onboarding_skip) }
        rule.waitUntil(5_000) { navigated.isNotEmpty() }
        val settings = runBlocking { container.settingsRepository.settings.first() }
        assertEquals(Routes.TIMER, startRouteFor(settings))
    }

    @Test
    @Config(sdk = [33], shadows = [FullScreenIntentShadow::class])
    fun apiBelow34HasNoFullScreenStep() = withOnboardingReset {
        show()
        assertStep(R.string.onboarding_notifications_title, 1, 2)
        click(R.string.onboarding_skip)
        assertStep(R.string.onboarding_battery_title, 2, 2)
        assertTrue(rule.onAllNodesWithText(str(R.string.onboarding_full_screen_title)).fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun notificationsPrimaryRequestsThePostNotificationsPermission() {
        show()
        click(R.string.onboarding_allow_notifications)
        val request = shadowOf(rule.activity).lastRequestedPermission
        assertEquals(listOf(Manifest.permission.POST_NOTIFICATIONS), request.requestedPermissions.toList())
    }

    @Test
    fun notificationsPrimaryOpensSettingsWhenPermissionGrantedButSwitchOff() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        shadowOf(app.getSystemService(NotificationManager::class.java)).setNotificationsEnabled(false)
        show()
        rule.onNodeWithText(str(R.string.onboarding_status_not_allowed)).assertIsDisplayed()
        click(R.string.onboarding_allow_notifications)
        val shadow = shadowOf(rule.activity)
        assertEquals(SystemSettings.ACTION_APP_NOTIFICATION_SETTINGS, shadow.nextStartedActivity.action)
        assertEquals(null, shadow.lastRequestedPermission)
    }

    @Test
    fun notificationsPrimaryOpensSettingsAfterAPermanentDenial() {
        show()
        click(R.string.onboarding_allow_notifications)
        val shadow = shadowOf(rule.activity)
        val request = shadow.lastRequestedPermission
        assertEquals(listOf(Manifest.permission.POST_NOTIFICATIONS), request.requestedPermissions.toList())
        rule.runOnUiThread {
            rule.activity.onRequestPermissionsResult(
                request.requestCode,
                request.requestedPermissions,
                intArrayOf(PackageManager.PERMISSION_DENIED),
            )
        }
        rule.waitForIdle()
        generateSequence { shadow.nextStartedActivity }.count()
        click(R.string.onboarding_allow_notifications)
        assertEquals(SystemSettings.ACTION_APP_NOTIFICATION_SETTINGS, shadow.nextStartedActivity.action)
    }

    @Test
    fun fullScreenPrimaryOpensTheFullScreenIntentSettings() {
        show()
        click(R.string.onboarding_skip)
        click(R.string.onboarding_open_settings)
        val started = shadowOf(rule.activity).nextStartedActivity
        assertEquals(SystemSettings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, started.action)
    }

    @Test
    fun batteryPrimaryOpensTheBatteryOptimizationList() {
        show()
        repeat(2) { click(R.string.onboarding_skip) }
        click(R.string.onboarding_open_settings)
        val started = shadowOf(rule.activity).nextStartedActivity
        assertEquals(SystemSettings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS, started.action)
    }

    @Test
    fun grantedStepShowsNextAndNoSkip() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        show()
        rule.onNodeWithText(str(R.string.onboarding_next)).assert(isButton).assertIsDisplayed()
        assertTrue(rule.onAllNodesWithText(str(R.string.onboarding_skip)).fetchSemanticsNodes().isEmpty())
        rule.onNodeWithText(str(R.string.onboarding_status_allowed)).assertIsDisplayed()
        click(R.string.onboarding_next)
        assertStep(R.string.onboarding_full_screen_title, 2, 3)
    }

    @Test
    fun deniedStepShowsTheNotAllowedStatus() {
        show()
        rule.onNodeWithText(str(R.string.onboarding_status_not_allowed)).assertIsDisplayed()
    }

    @Test
    fun lastGrantedStepOffersGetStarted() = withOnboardingReset {
        shadowOf(app.getSystemService(PowerManager::class.java))
            .setIgnoringBatteryOptimizations(app.packageName, true)
        show()
        repeat(2) { click(R.string.onboarding_skip) }
        click(R.string.nav_onboarding_get_started)
        rule.waitUntil(5_000) { navigated.isNotEmpty() }
        assertEquals(listOf(Routes.TIMER), navigated)
    }

    @Test
    fun returningFromSettingsRefreshesTheStep() {
        show()
        rule.onNodeWithText(str(R.string.onboarding_allow_notifications)).assertIsDisplayed()
        rule.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        rule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        rule.waitForIdle()
        rule.onNodeWithText(str(R.string.onboarding_next)).assertIsDisplayed()
    }

    @Test
    fun skipAndPrimaryStayOnScreenOnEveryPageAtTwiceTheFontScale() {
        setContentAtTwiceTheFontScale()
        rule.onNodeWithTag(EINK_PAGE_RAIL_TAG).assertExists()
        var visited = 0
        for (page in 1..10) {
            val dot = rule.onAllNodesWithContentDescription(rule.activity.getString(R.string.designsystem_paged_go_to_page, page)).fetchSemanticsNodes()
            if (dot.isEmpty()) break
            goToPage(page)
            rule.onNodeWithText(str(R.string.onboarding_skip)).assertIsDisplayed()
            rule.onNodeWithText(str(R.string.onboarding_allow_notifications)).assertIsDisplayed()
            visited++
        }
        assertTrue(visited >= 2)
    }

    @Test
    fun aStepWithSeveralPagesPagesWithTheRailAndSkipStillAdvances() {
        setContentAtTwiceTheFontScale()
        rule.onNodeWithText(str(R.string.onboarding_notifications_title), ignoreCase = true).assertIsDisplayed()
        goToPage(2)
        rule.onNodeWithText(str(R.string.onboarding_notifications_title), ignoreCase = true).assertIsNotDisplayed()
        click(R.string.onboarding_skip)
        assertStep(R.string.onboarding_full_screen_title, 2, 3)
    }

    @Test
    @Config(sdk = [35], qualifiers = "es", shadows = [FullScreenIntentShadow::class])
    fun rendersSpanishStrings() {
        show()
        rule.onNodeWithText("Permitir notificaciones").assertIsDisplayed()
        rule.onNodeWithText("Omitir").assertIsDisplayed()
        rule.onNodeWithText("Paso 1 de 3").assertIsDisplayed()
    }

    @Test
    fun grantedStepNextLooksMain() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        show()
        assertMainButtonLook(rule, rule.onNodeWithText(str(R.string.onboarding_next)), EinkColors.Light)
    }

    @Test
    fun notGrantedStepPrimaryLooksMainAndSkipLooksPlain() {
        show()
        assertMainButtonLook(
            rule,
            rule.onNodeWithText(str(R.string.onboarding_allow_notifications)),
            EinkColors.Light,
        )
        assertPlainButtonLook(rule, rule.onNodeWithText(str(R.string.onboarding_skip)), EinkColors.Light)
    }
}
