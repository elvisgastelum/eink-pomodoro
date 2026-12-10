package com.elvisgastelum.einkpomodoro.alerts

import android.app.NotificationManager
import org.junit.Assert.assertEquals
import org.junit.Test

class AlertPolicyTest {

    private fun event(completed: Boolean = true) = SessionEndedEvent(
        phase = "WORK",
        status = if (completed) "COMPLETED" else "SKIPPED",
        completed = completed,
        sessionUuid = "u",
        nextStarted = false,
    )

    private fun plan(
        event: SessionEndedEvent = event(),
        sound: Boolean = true,
        vibration: Boolean = true,
        fullScreenEnabled: Boolean = true,
        filter: Int = NotificationManager.INTERRUPTION_FILTER_ALL,
        hasVibrator: Boolean = true,
        canUseFullScreen: Boolean = true,
    ) = AlertPolicy.plan(event, sound, vibration, fullScreenEnabled, filter, hasVibrator, canUseFullScreen)

    @Test
    fun chimesWhenSoundOnAndFilterAll() {
        assertEquals(true, plan().chime)
    }

    @Test
    fun chimesWhenFilterUnknown() {
        assertEquals(true, plan(filter = NotificationManager.INTERRUPTION_FILTER_UNKNOWN).chime)
    }

    @Test
    fun noChimeWhenFilterBlocks() {
        for (filter in listOf(
            NotificationManager.INTERRUPTION_FILTER_PRIORITY,
            NotificationManager.INTERRUPTION_FILTER_NONE,
            NotificationManager.INTERRUPTION_FILTER_ALARMS,
        )) {
            assertEquals("filter $filter", false, plan(filter = filter).chime)
        }
    }

    @Test
    fun noChimeWhenSoundOff() {
        assertEquals(false, plan(sound = false).chime)
    }

    @Test
    fun vibratesOnlyWhenToggleVibratorAndFilterAllow() {
        assertEquals(true, plan().vibrate)
        assertEquals(false, plan(vibration = false).vibrate)
        assertEquals(false, plan(hasVibrator = false).vibrate)
        assertEquals(false, plan(filter = NotificationManager.INTERRUPTION_FILTER_NONE).vibrate)
    }

    @Test
    fun fullScreenWhenEnabledAndAllowed() {
        val result = plan()
        assertEquals(true, result.notify)
        assertEquals(true, result.fullScreen)
    }

    @Test
    fun headsUpWhenFullScreenNotAllowedOrDisabled() {
        val notAllowed = plan(canUseFullScreen = false)
        assertEquals(true, notAllowed.notify)
        assertEquals(false, notAllowed.fullScreen)
        val disabled = plan(fullScreenEnabled = false)
        assertEquals(true, disabled.notify)
        assertEquals(false, disabled.fullScreen)
    }

    @Test
    fun notifiesEvenWhenFilterBlocksSound() {
        assertEquals(true, plan(filter = NotificationManager.INTERRUPTION_FILTER_NONE).notify)
    }

    @Test
    fun uncompletedSessionsDoNothing() {
        assertEquals(AlertPlan.NONE, plan(event = event(completed = false)))
    }
}
