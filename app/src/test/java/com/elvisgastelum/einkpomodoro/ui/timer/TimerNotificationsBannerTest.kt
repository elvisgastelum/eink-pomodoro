package com.elvisgastelum.einkpomodoro.ui.timer

import android.content.Intent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.elvisgastelum.einkpomodoro.EinkPomodoroApp
import com.elvisgastelum.einkpomodoro.data.settings.Settings
import com.elvisgastelum.einkpomodoro.domain.clock.Deadline
import com.elvisgastelum.einkpomodoro.domain.clock.FakeClock
import com.elvisgastelum.einkpomodoro.domain.timer.ActiveSession
import com.elvisgastelum.einkpomodoro.domain.timer.LabelChoice
import com.elvisgastelum.einkpomodoro.domain.timer.Phase
import com.elvisgastelum.einkpomodoro.domain.timer.RunState
import com.elvisgastelum.einkpomodoro.domain.timer.TimerSettings
import com.elvisgastelum.einkpomodoro.domain.timer.TimerState
import com.elvisgastelum.einkpomodoro.permissions.AppPermission
import com.elvisgastelum.einkpomodoro.permissions.PermissionState
import com.elvisgastelum.einkpomodoro.permissions.PermissionStatus
import com.elvisgastelum.einkpomodoro.ui.designsystem.refresh.RefreshController
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private class FakeNotificationStatus(initial: PermissionState) : PermissionStatus {
    val mutableStates = MutableStateFlow(AppPermission.entries.associateWith { initial })
    var refreshCount = 0

    override val states: StateFlow<Map<AppPermission, PermissionState>> = mutableStates
    override fun state(permission: AppPermission) = mutableStates.value.getValue(permission)
    override fun refresh() {
        refreshCount++
    }
    override fun settingsIntent(permission: AppPermission) = Intent("test.OPEN_${permission.name}")
    override fun isApplicable(permission: AppPermission) = true
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TimerNotificationsBannerTest {

    @get:Rule
    val rule = createComposeRule()

    private val app = ApplicationProvider.getApplicationContext<EinkPomodoroApp>()
    private val clock = FakeClock()
    private val timer = MutableStateFlow(TimerState())
    private val commands = mutableListOf<TimerCommand>()
    private val started = mutableListOf<LabelChoice>()

    private fun show(status: PermissionStatus?) {
        rule.setContent {
            EinkTheme {
                TimerScreen(
                    timerState = timer,
                    settings = flowOf(Settings()),
                    clock = clock,
                    onCommand = { commands += it },
                    navigate = { },
                    refreshController = RefreshController { false },
                    onStart = { started += it },
                    permissionStatus = status,
                )
            }
        }
        rule.waitForIdle()
    }

    private fun running() = TimerState(
        session = ActiveSession(
            uuid = "u1",
            phase = Phase.WORK,
            labelId = null,
            settings = TimerSettings(),
            plannedMs = 25 * 60_000L,
            startWall = 0L,
            cycleIndex = 0,
            run = RunState.Running(Deadline.after(clock, 25 * 60_000L)),
        ),
    )

    @Test
    fun deniedShowsTheBanner() {
        show(FakeNotificationStatus(PermissionState.DENIED))
        rule.pageTo(hasTestTag("timer_notifications_banner"))
        rule.onNodeWithTag("timer_notifications_banner").assertIsDisplayed()
        rule.onNodeWithText("Notifications are off, so you won't be alerted when a session ends.")
            .assertIsDisplayed()
    }

    @Test
    fun grantedOrUnknownShowsNoBanner() {
        show(FakeNotificationStatus(PermissionState.GRANTED))
        rule.onNodeWithTag("timer_notifications_banner").assertDoesNotExist()
    }

    @Test
    fun noStatusShowsNoBanner() {
        show(null)
        rule.onNodeWithTag("timer_notifications_banner").assertDoesNotExist()
    }

    @Test
    fun timerStillStartsPausesAndEndsWithTheBanner() {
        show(FakeNotificationStatus(PermissionState.DENIED))
        rule.pageTo(hasTestTag("timer_notifications_banner"))
        rule.onNodeWithTag("timer_notifications_banner").assertIsDisplayed()

        rule.waitUntil(10_000) { rule.onAllNodes(hasText("Start")).fetchSemanticsNodes().isNotEmpty() }
        rule.pageTo("Start").performClick()
        rule.waitForIdle()
        assertEquals(listOf<LabelChoice>(LabelChoice.Default), started)

        timer.value = running()
        rule.waitForIdle()
        rule.onNodeWithText("Pause").performClick()
        assertEquals(listOf(TimerCommand.Pause), commands)

        timer.value = TimerState()
        rule.waitForIdle()
        rule.onNodeWithText("Start").assertIsDisplayed()
        rule.pageTo(hasTestTag("timer_notifications_banner"))
        rule.onNodeWithTag("timer_notifications_banner").assertIsDisplayed()
    }

    @Test
    fun actionOpensTheNotificationSettings() {
        show(FakeNotificationStatus(PermissionState.DENIED))
        rule.pageTo("Open settings").performClick()
        val intent = shadowOf(app).nextStartedActivity
        assertEquals("test.OPEN_NOTIFICATIONS", intent?.action)
    }

    @Test
    fun refreshesPermissionsOnResume() {
        val status = FakeNotificationStatus(PermissionState.DENIED)
        show(status)
        assertTrue(status.refreshCount >= 1)
    }
}
