package com.elvisgastelum.einkpomodoro.ui.settings

import android.app.Application
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.Lifecycle
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.core.app.ApplicationProvider
import com.elvisgastelum.einkpomodoro.R
import com.elvisgastelum.einkpomodoro.data.settings.DisplayCadence
import com.elvisgastelum.einkpomodoro.data.settings.DoubleTapAction
import com.elvisgastelum.einkpomodoro.data.settings.Settings
import com.elvisgastelum.einkpomodoro.data.settings.SettingsRepository
import com.elvisgastelum.einkpomodoro.data.settings.ThemeMode
import com.elvisgastelum.einkpomodoro.permissions.AppPermission
import com.elvisgastelum.einkpomodoro.permissions.PermissionState
import com.elvisgastelum.einkpomodoro.permissions.PermissionStatus
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.WithFontScale
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkTheme
import com.elvisgastelum.einkpomodoro.ui.navigation.Routes
import com.elvisgastelum.einkpomodoro.ui.navigation.SCREEN_TITLE_TAG
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private class FakeSettingsStore(initial: Settings = Settings.DEFAULT) : SettingsStore {
    val state = MutableStateFlow(initial)
    val calls = mutableListOf<Pair<String, Any>>()
    var failWith: Throwable? = null

    override val settings: Flow<Settings> = state

    private fun record(name: String, value: Any, update: (Settings) -> Settings) {
        failWith?.let { throw it }
        calls += name to value
        state.value = update(state.value)
    }

    override suspend fun setWorkMinutes(value: Int) = record("work", value) { it.copy(workMinutes = value) }
    override suspend fun setShortBreakMinutes(value: Int) =
        record("short", value) { it.copy(shortBreakMinutes = value) }
    override suspend fun setLongBreakMinutes(value: Int) =
        record("long", value) { it.copy(longBreakMinutes = value) }
    override suspend fun setLongBreakInterval(value: Int) =
        record("interval", value) { it.copy(longBreakInterval = value) }
    override suspend fun setDisplayCadence(value: DisplayCadence) =
        record("cadence", value) { it.copy(displayCadence = value) }
    override suspend fun setTheme(value: ThemeMode) = record("theme", value) { it.copy(theme = value) }
    override suspend fun setDoubleTapAction(value: DoubleTapAction) =
        record("doubleTap", value) { it.copy(doubleTapAction = value) }
    override suspend fun setKeepScreenOn(value: Boolean) =
        record("keepScreenOn", value) { it.copy(keepScreenOn = value) }
    override suspend fun setSoundEnabled(value: Boolean) =
        record("sound", value) { it.copy(soundEnabled = value) }
    override suspend fun setVibrationEnabled(value: Boolean) =
        record("vibration", value) { it.copy(vibrationEnabled = value) }
    override suspend fun setFullScreenAlertEnabled(value: Boolean) =
        record("fullScreen", value) { it.copy(fullScreenAlertEnabled = value) }
    override suspend fun setAutoStartEnabled(value: Boolean) =
        record("autoStart", value) { it.copy(autoStartEnabled = value) }
}

private class FakePermissionStatus(
    val applicable: Set<AppPermission> = AppPermission.entries.toSet(),
    initial: PermissionState = PermissionState.DENIED,
) : PermissionStatus {
    val mutableStates = MutableStateFlow(AppPermission.entries.associateWith { initial })
    var refreshCount = 0

    override val states: StateFlow<Map<AppPermission, PermissionState>> = mutableStates
    override fun state(permission: AppPermission) = mutableStates.value.getValue(permission)
    override fun refresh() {
        refreshCount++
    }
    override fun settingsIntent(permission: AppPermission) = Intent("test.OPEN_${permission.name}")
    override fun isApplicable(permission: AppPermission) = permission in applicable
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SettingsScreenTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val tmp = TemporaryFolder()

    private val routes = mutableListOf<String>()

    private fun show(
        store: SettingsStore = FakeSettingsStore(),
        permissions: PermissionStatus = FakePermissionStatus(),
        hasVibrator: Boolean = true,
        fontScale: Float? = null,
    ) {
        rule.setContent {
            EinkTheme {
                if (fontScale != null) {
                    WithFontScale(fontScale) {
                        SettingsContent(store, permissions, hasVibrator, navigate = { routes += it })
                    }
                } else {
                    SettingsContent(store, permissions, hasVibrator, navigate = { routes += it })
                }
            }
        }
        rule.waitForIdle()
    }

    private fun str(id: Int, vararg args: Any) = rule.activity.getString(id, *args)

    private fun toggle(labelRes: Int) = rule.onNode(hasText(str(labelRes)) and isToggleable())

    private fun row(nameRes: Int) = rule.onNode(hasText(str(nameRes)) and hasClickAction())

    private fun bump(labelRes: Int, increase: Boolean = true) {
        val id = if (increase) R.string.designsystem_stepper_increase else R.string.designsystem_stepper_decrease
        rule.onNodeWithContentDescription(str(id, str(labelRes))).performScrollTo().performClick()
        rule.waitForIdle()
    }

    @Test
    fun titleAndBackButton() {
        show()
        rule.onNodeWithTag(SCREEN_TITLE_TAG).assert(hasText(str(R.string.nav_title_settings)))
        rule.onNodeWithText(str(R.string.nav_back_to_timer)).performClick()
        assertEquals(listOf(Routes.TIMER), routes)
    }

    @Test
    fun noteIsShown() {
        show()
        rule.onNodeWithText(str(R.string.settings_note)).assertIsDisplayed()
    }

    @Test
    fun defaultsAreShown() {
        show()
        rule.onNodeWithText(str(R.string.settings_minutes_value, 25)).performScrollTo().assertIsDisplayed()
        rule.onNodeWithText(str(R.string.settings_minutes_value, 5)).performScrollTo().assertIsDisplayed()
        rule.onNodeWithText(str(R.string.settings_minutes_value, 15)).performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("4").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun incrementingWorkWritesNextValue() {
        val store = FakeSettingsStore()
        show(store)
        bump(R.string.settings_work_label)
        assertEquals(listOf<Pair<String, Any>>("work" to 26), store.calls)
        rule.onNodeWithText(str(R.string.settings_minutes_value, 26)).assertIsDisplayed()
    }

    @Test
    fun decrementIsDisabledAtOne() {
        show(FakeSettingsStore(Settings(workMinutes = 1)))
        rule.onNodeWithContentDescription(
            str(R.string.designsystem_stepper_decrease, str(R.string.settings_work_label)),
        ).performScrollTo().assertIsNotEnabled()
        rule.onNodeWithContentDescription(
            str(R.string.designsystem_stepper_increase, str(R.string.settings_work_label)),
        ).assertIsEnabled()
    }

    @Test
    fun increaseIsDisabledAtMaximums() {
        show(
            FakeSettingsStore(
                Settings(workMinutes = 180, shortBreakMinutes = 60, longBreakMinutes = 60, longBreakInterval = 12),
            ),
        )
        listOf(R.string.settings_work_label, R.string.settings_short_break_label, R.string.settings_long_break_label)
            .forEach { label ->
                rule.onNodeWithContentDescription(
                    str(R.string.designsystem_stepper_increase, str(label)),
                ).performScrollTo().assertIsNotEnabled()
            }
        rule.onNodeWithContentDescription(
            str(R.string.designsystem_stepper_increase, str(R.string.settings_interval_label)),
        ).performScrollTo().assertIsNotEnabled()
    }

    @Test
    fun titleAndSectionHeadingsAreHeadings() {
        show()
        val isHeading = SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)
        rule.onNodeWithTag(SCREEN_TITLE_TAG).assert(isHeading)
        listOf(
            R.string.settings_timer_heading,
            R.string.settings_display_heading,
            R.string.settings_alerts_heading,
            R.string.settings_permissions_heading,
        ).forEach {
            rule.onNodeWithText(str(it)).performScrollTo().assert(isHeading)
        }
    }

    @Test
    fun storedValueAboveMaximumIsNotClamped() {
        val store = FakeSettingsStore(Settings(workMinutes = 200))
        show(store)
        rule.onNodeWithText(str(R.string.settings_minutes_value, 200)).performScrollTo().assertIsDisplayed()
        bump(R.string.settings_work_label, increase = false)
        assertEquals(listOf<Pair<String, Any>>("work" to 199), store.calls)
    }

    @Test
    fun otherSteppersWriteTheirSetters() {
        val store = FakeSettingsStore()
        show(store)
        bump(R.string.settings_short_break_label)
        bump(R.string.settings_long_break_label)
        bump(R.string.settings_interval_label)
        assertEquals(
            listOf<Pair<String, Any>>("short" to 6, "long" to 16, "interval" to 5),
            store.calls,
        )
    }

    @Test
    fun cadencePerSecondWritesSetter() {
        val store = FakeSettingsStore()
        show(store)
        rule.onNodeWithText(str(R.string.settings_cadence_per_minute)).performScrollTo().assertIsDisplayed()
        rule.onNodeWithText(str(R.string.settings_cadence_per_second)).performScrollTo().performClick()
        rule.waitForIdle()
        assertEquals(listOf<Pair<String, Any>>("cadence" to DisplayCadence.PerSecond), store.calls)
    }

    @Test
    fun themeOptionsAreShownAndDarkWritesSetter() {
        val store = FakeSettingsStore()
        show(store)
        rule.onNodeWithText(str(R.string.settings_theme_light)).performScrollTo().assertIsDisplayed()
        rule.onNodeWithText(str(R.string.settings_theme_follow_system)).performScrollTo().assertIsDisplayed()
        rule.onNodeWithText(str(R.string.settings_theme_dark)).performScrollTo().performClick()
        rule.waitForIdle()
        assertEquals(listOf<Pair<String, Any>>("theme" to ThemeMode.Dark), store.calls)
    }

    @Test
    fun togglesWriteTheirSetters() {
        val store = FakeSettingsStore()
        show(store)
        listOf(
            R.string.settings_keep_screen_on,
            R.string.settings_sound,
            R.string.settings_vibration,
            R.string.settings_full_screen_alert,
            R.string.settings_auto_start,
        ).forEach {
            toggle(it).performScrollTo().performClick()
            rule.waitForIdle()
        }
        // Defaults: keep screen on off, sound on, vibration on, full screen on, auto start off.
        assertEquals(
            listOf<Pair<String, Any>>(
                "keepScreenOn" to true,
                "sound" to false,
                "vibration" to false,
                "fullScreen" to false,
                "autoStart" to true,
            ),
            store.calls,
        )
    }

    @Test
    fun vibrationToggleIsHiddenWithoutVibrator() {
        show(hasVibrator = false)
        toggle(R.string.settings_sound).performScrollTo().assertIsDisplayed()
        toggle(R.string.settings_vibration).assertDoesNotExist()
    }

    @Test
    fun vibrationToggleIsShownWithVibrator() {
        show(hasVibrator = true)
        toggle(R.string.settings_vibration).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun permissionRowsShowState() {
        val permissions = FakePermissionStatus()
        permissions.mutableStates.value = mapOf(
            AppPermission.NOTIFICATIONS to PermissionState.GRANTED,
            AppPermission.FULL_SCREEN_INTENT to PermissionState.DENIED,
            AppPermission.BATTERY_OPTIMIZATION to PermissionState.DENIED,
        )
        show(permissions = permissions)
        row(R.string.settings_permission_notifications).performScrollTo()
            .assert(hasText(str(R.string.settings_permission_allowed)))
        row(R.string.settings_permission_full_screen).performScrollTo()
            .assert(hasText(str(R.string.settings_permission_denied)))
        row(R.string.settings_permission_battery).performScrollTo()
            .assert(hasText(str(R.string.settings_permission_denied)))
    }

    @Test
    fun inapplicablePermissionRowIsAbsent() {
        show(permissions = FakePermissionStatus(applicable = setOf(AppPermission.NOTIFICATIONS)))
        row(R.string.settings_permission_notifications).performScrollTo().assertIsDisplayed()
        row(R.string.settings_permission_full_screen).assertDoesNotExist()
        row(R.string.settings_permission_battery).assertDoesNotExist()
    }

    @Test
    fun clickingPermissionRowStartsItsIntent() {
        show()
        row(R.string.settings_permission_battery).performScrollTo().performClick()
        val started = shadowOf(ApplicationProvider.getApplicationContext<Application>()).nextStartedActivity
        assertNotNull(started)
        assertEquals("test.OPEN_BATTERY_OPTIMIZATION", started.action)
    }

    @Test
    fun unresolvableIntentShowsBannerWithoutCrash() {
        shadowOf(ApplicationProvider.getApplicationContext<Application>()).checkActivities(true)
        show()
        row(R.string.settings_permission_notifications).performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithText(str(R.string.settings_error_open)).assertIsDisplayed()
    }

    @Test
    fun resumeRefreshesPermissionsAndShowsNewState() {
        val permissions = FakePermissionStatus()
        show(permissions = permissions)
        val before = permissions.refreshCount
        rule.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
        rule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        rule.waitForIdle()
        assertTrue(permissions.refreshCount > before)
        permissions.mutableStates.value = AppPermission.entries.associateWith { PermissionState.GRANTED }
        rule.waitForIdle()
        row(R.string.settings_permission_notifications).performScrollTo()
            .assert(hasText(str(R.string.settings_permission_allowed)))
    }

    @Test
    fun ioFailureShowsBannerWithoutCrash() {
        val store = FakeSettingsStore().apply { failWith = IOException("disk") }
        show(store)
        bump(R.string.settings_work_label)
        rule.onNodeWithText(str(R.string.settings_error_write)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.settings_dismiss)).performClick()
        rule.onNodeWithText(str(R.string.settings_error_write)).assertDoesNotExist()
    }

    @Test
    fun illegalArgumentShowsBannerWithoutCrash() {
        val store = FakeSettingsStore().apply { failWith = IllegalArgumentException("bad") }
        show(store)
        toggle(R.string.settings_sound).performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithText(str(R.string.settings_error_write)).assertIsDisplayed()
    }

    @Test
    fun writeFailureFromBottomControlIsVisibleWithoutScrollingBack() {
        val store = FakeSettingsStore().apply { failWith = IOException("disk") }
        show(store, fontScale = 2f)
        toggle(R.string.settings_auto_start).performScrollTo().performClick()
        rule.waitUntil(5_000) {
            rule.onAllNodesWithTextCount(str(R.string.settings_error_write)) > 0
        }
        rule.onNodeWithText(str(R.string.settings_error_write)).assertIsDisplayed()
    }

    @Test
    fun noBannerWhenWritesSucceed() {
        show()
        rule.onNodeWithText(str(R.string.settings_error_write)).assertDoesNotExist()
        rule.onNodeWithText(str(R.string.settings_error_open)).assertDoesNotExist()
    }

    @Test
    fun everyControlIsReachableAtLargeFontScale() {
        show(fontScale = 2f)
        toggle(R.string.settings_auto_start).performScrollTo().assertIsDisplayed()
        row(R.string.settings_permission_battery).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun realRepositoryPersistsIncrementedWorkMinutes() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val dataStore = PreferenceDataStoreFactory.create(
                scope = scope,
                produceFile = { File(tmp.root, "settings.preferences_pb") },
            )
            val repository = SettingsRepository(dataStore)
            show(RepositorySettingsStore(repository))
            rule.waitUntil(5_000) {
                rule.onAllNodesWithTextCount(str(R.string.settings_minutes_value, 25)) > 0
            }
            bump(R.string.settings_work_label)
            rule.waitUntil(5_000) { runBlocking { repository.settings.first().workMinutes } == 26 }
        } finally {
            scope.cancel()
        }
    }

    private fun androidx.compose.ui.test.junit4.ComposeTestRule.onAllNodesWithTextCount(text: String) =
        onAllNodes(hasText(text)).fetchSemanticsNodes().size
}
