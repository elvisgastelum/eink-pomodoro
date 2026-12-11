package com.elvisgastelum.einkpomodoro.ui.settings

import android.app.Application
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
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
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.assertPlainButtonLook
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.ringIsNode
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.assertWidthFollowsText
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkColors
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
import org.junit.Assert.assertNotEquals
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

    private fun toggle(labelRes: Int) = hasText(str(labelRes)) and isToggleable()

    private fun row(nameRes: Int) = hasText(str(nameRes)) and hasClickAction()

    private fun stepper(labelRes: Int, increase: Boolean = true): SemanticsMatcher {
        val id = if (increase) R.string.designsystem_stepper_increase else R.string.designsystem_stepper_decrease
        return hasContentDescription(str(id, str(labelRes)))
    }

    private fun choice(labelRes: Int) = hasText(str(labelRes)) and isSelectable()

    private fun dot(page: Int) =
        rule.onNodeWithContentDescription(str(R.string.designsystem_paged_go_to_page, page))

    private fun bump(labelRes: Int, increase: Boolean = true) {
        rule.pageTo(stepper(labelRes, increase)).performClick()
        rule.waitForIdle()
    }

    private val doubleTapChoices = listOf(
        DoubleTapAction.RefreshScreen to R.string.settings_double_tap_refresh_screen,
        DoubleTapAction.StartPauseTimer to R.string.settings_double_tap_start_pause_timer,
        DoubleTapAction.SkipToNextSession to R.string.settings_double_tap_skip_to_next_session,
        DoubleTapAction.OpenStats to R.string.settings_double_tap_open_stats,
        DoubleTapAction.OpenLabels to R.string.settings_double_tap_open_labels,
        DoubleTapAction.OpenSettings to R.string.settings_double_tap_open_settings,
        DoubleTapAction.Off to R.string.settings_double_tap_off,
    )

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
        rule.pageTo(hasText(str(R.string.settings_minutes_value, 25))).assertIsDisplayed()
        rule.pageTo(hasText(str(R.string.settings_minutes_value, 5))).assertIsDisplayed()
        rule.pageTo(hasText(str(R.string.settings_minutes_value, 15))).assertIsDisplayed()
        rule.pageTo(hasText("4")).assertIsDisplayed()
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
        rule.pageTo(
            hasContentDescription(str(R.string.designsystem_stepper_decrease, str(R.string.settings_work_label))),
        ).assertIsNotEnabled()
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
                rule.pageTo(
                    hasContentDescription(str(R.string.designsystem_stepper_increase, str(label))),
                ).assertIsNotEnabled()
            }
        rule.pageTo(
            hasContentDescription(str(R.string.designsystem_stepper_increase, str(R.string.settings_interval_label))),
        ).assertIsNotEnabled()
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
            rule.pageTo(hasText(str(it))).assert(isHeading)
        }
    }

    @Test
    fun storedValueAboveMaximumIsNotClamped() {
        val store = FakeSettingsStore(Settings(workMinutes = 200))
        show(store)
        rule.pageTo(hasText(str(R.string.settings_minutes_value, 200))).assertIsDisplayed()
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
        rule.pageTo(hasText(str(R.string.settings_cadence_per_minute))).assertIsDisplayed()
        rule.pageTo(hasText(str(R.string.settings_cadence_per_second))).performClick()
        rule.waitForIdle()
        assertEquals(listOf<Pair<String, Any>>("cadence" to DisplayCadence.PerSecond), store.calls)
    }

    @Test
    fun themeOptionsAreShownAndDarkWritesSetter() {
        val store = FakeSettingsStore()
        show(store)
        rule.pageTo(hasText(str(R.string.settings_theme_light))).assertIsDisplayed()
        rule.pageTo(hasText(str(R.string.settings_theme_follow_system))).assertIsDisplayed()
        rule.pageTo(hasText(str(R.string.settings_theme_dark))).performClick()
        rule.waitForIdle()
        assertEquals(listOf<Pair<String, Any>>("theme" to ThemeMode.Dark), store.calls)
    }

    @Test
    fun actionRowsAndStepperButtonsArePlainWhileTogglesKeepTheirOutline() {
        show()
        assertPlainButtonLook(
            rule,
            rule.pageTo(row(R.string.settings_permission_notifications)),
            EinkColors.Light,
        )
        assertPlainButtonLook(
            rule,
            rule.pageTo(stepper(R.string.settings_work_label)),
            EinkColors.Light,
        )
        assertTrue(
            ringIsNode(
                rule,
                rule.pageTo(toggle(R.string.settings_auto_start)),
                1.dp,
                EinkColors.Light.border,
            ),
        )
        assertTrue(
            ringIsNode(
                rule,
                rule.pageTo(choice(R.string.settings_theme_dark)),
                1.dp,
                EinkColors.Light.border,
            ),
        )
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
            rule.pageTo(toggle(it)).performClick()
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
        rule.pageTo(toggle(R.string.settings_sound)).assertIsDisplayed()
        rule.onNode(toggle(R.string.settings_vibration)).assertDoesNotExist()
    }

    @Test
    fun vibrationToggleIsShownWithVibrator() {
        show(hasVibrator = true)
        rule.pageTo(toggle(R.string.settings_vibration)).assertIsDisplayed()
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
        rule.pageTo(row(R.string.settings_permission_notifications))
            .assert(hasText(str(R.string.settings_permission_allowed)))
        rule.pageTo(row(R.string.settings_permission_full_screen))
            .assert(hasText(str(R.string.settings_permission_denied)))
        rule.pageTo(row(R.string.settings_permission_battery))
            .assert(hasText(str(R.string.settings_permission_denied)))
    }

    @Test
    fun inapplicablePermissionRowIsAbsent() {
        show(permissions = FakePermissionStatus(applicable = setOf(AppPermission.NOTIFICATIONS)))
        rule.pageTo(row(R.string.settings_permission_notifications)).assertIsDisplayed()
        rule.onNode(row(R.string.settings_permission_full_screen)).assertDoesNotExist()
        rule.onNode(row(R.string.settings_permission_battery)).assertDoesNotExist()
    }

    @Test
    fun clickingPermissionRowStartsItsIntent() {
        show()
        rule.pageTo(row(R.string.settings_permission_battery)).performClick()
        val started = shadowOf(ApplicationProvider.getApplicationContext<Application>()).nextStartedActivity
        assertNotNull(started)
        assertEquals("test.OPEN_BATTERY_OPTIMIZATION", started.action)
    }

    @Test
    fun unresolvableIntentShowsBannerWithoutCrash() {
        shadowOf(ApplicationProvider.getApplicationContext<Application>()).checkActivities(true)
        show()
        rule.pageTo(row(R.string.settings_permission_notifications)).performClick()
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
        rule.pageTo(row(R.string.settings_permission_notifications))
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
        rule.pageTo(toggle(R.string.settings_sound)).performClick()
        rule.waitForIdle()
        rule.onNodeWithText(str(R.string.settings_error_write)).assertIsDisplayed()
    }

    @Test
    @Config(sdk = [35], qualifiers = "w360dp-h800dp")
    fun writeFailureFromBottomControlIsVisibleWithoutPagingBack() {
        val store = FakeSettingsStore().apply { failWith = IOException("disk") }
        show(store, fontScale = 2f)
        rule.pageTo(toggle(R.string.settings_auto_start)).performClick()
        rule.onNodeWithTag(SCREEN_TITLE_TAG).assertIsNotDisplayed()
        rule.waitUntil(5_000) {
            rule.onAllNodesWithTextCount(str(R.string.settings_error_write)) > 0
        }
        rule.onNodeWithText(str(R.string.settings_error_write)).assertIsDisplayed()
    }

    @Test
    fun railDotTapShowsAnotherPage() {
        show()
        rule.onNodeWithTag(SCREEN_TITLE_TAG).assertIsDisplayed()
        dot(1).assertIsSelected()
        dot(2).performClick()
        rule.waitForIdle()
        dot(2).assertIsSelected()
        rule.onNodeWithTag(SCREEN_TITLE_TAG).assertIsNotDisplayed()
        dot(1).performClick()
        rule.waitForIdle()
        rule.onNodeWithTag(SCREEN_TITLE_TAG).assertIsDisplayed()
    }

    @Test
    fun doubleTapPickerListsTheSevenChoicesWithTheDefaultSelected() {
        show()
        rule.pageTo(hasText(str(R.string.settings_double_tap_heading)) and isHeading()).assertIsDisplayed()
        assertEquals(DoubleTapAction.entries, doubleTapChoices.map { it.first })
        doubleTapChoices.forEach { (action, labelRes) ->
            val node = rule.pageTo(choice(labelRes))
            node.assertIsDisplayed()
            if (action == DoubleTapAction.RefreshScreen) node.assertIsSelected() else node.assertIsNotSelected()
        }
    }

    @Test
    fun doubleTapPickerShowsTheStoredChoice() {
        show(FakeSettingsStore(Settings.DEFAULT.copy(doubleTapAction = DoubleTapAction.OpenLabels)))
        rule.pageTo(choice(R.string.settings_double_tap_open_labels)).assertIsSelected()
        rule.pageTo(choice(R.string.settings_double_tap_refresh_screen)).assertIsNotSelected()
    }

    @Test
    fun pickingADoubleTapChoicePersistsIt() {
        val store = FakeSettingsStore()
        show(store)
        rule.pageTo(choice(R.string.settings_double_tap_open_stats)).performClick()
        rule.waitForIdle()
        assertEquals(listOf<Pair<String, Any>>("doubleTap" to DoubleTapAction.OpenStats), store.calls)
        rule.pageTo(choice(R.string.settings_double_tap_open_stats)).assertIsSelected()
        rule.pageTo(choice(R.string.settings_double_tap_refresh_screen)).assertIsNotSelected()
    }

    @Test
    fun doubleTapChoicesFormOneSelectableGroupApartFromTheOtherChoiceLists() {
        show()
        val group = rule.pageTo(choice(R.string.settings_double_tap_refresh_screen)).fetchSemanticsNode().parent!!
        assertTrue(SemanticsProperties.SelectableGroup in group.config)
        doubleTapChoices.forEach { (action, labelRes) ->
            val option = rule.pageTo(choice(labelRes)).fetchSemanticsNode()
            assertEquals("${str(labelRes)} sits in the shared group", group.id, option.parent?.id)
            assertEquals(Role.RadioButton, option.config.getOrNull(SemanticsProperties.Role))
            assertEquals(action == DoubleTapAction.RefreshScreen, option.config.getOrNull(SemanticsProperties.Selected))
        }
        // Only double-tap choices are selectable directly on the pages.
        val labels = doubleTapChoices.map { str(it.second) }
        val members = group.children.filter { SemanticsProperties.Selected in it.config }
            .map { it.config[SemanticsProperties.Text].joinToString() }
        assertTrue("members: $members", members.isNotEmpty() && labels.containsAll(members))
        // The cadence and theme choices stay in groups of their own.
        listOf(R.string.settings_cadence_per_minute, R.string.settings_theme_light).forEach { res ->
            val parent = rule.pageTo(choice(res)).fetchSemanticsNode().parent!!
            assertTrue(SemanticsProperties.SelectableGroup in parent.config)
            assertNotEquals(group.id, parent.id)
        }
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
        rule.pageTo(toggle(R.string.settings_auto_start)).assertIsDisplayed()
        rule.pageTo(row(R.string.settings_permission_battery)).assertIsDisplayed()
        doubleTapChoices.forEach { (_, labelRes) ->
            rule.pageTo(choice(labelRes)).assertIsDisplayed()
        }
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

    @Test
    fun backToTimerLooksPlainAndFollowsItsText() {
        show()
        val back = rule.onNodeWithText(str(R.string.nav_back_to_timer))
        assertPlainButtonLook(rule, back, EinkColors.Light)
        assertWidthFollowsText(rule, back)
    }
}
