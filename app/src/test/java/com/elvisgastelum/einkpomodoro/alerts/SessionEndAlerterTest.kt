package com.elvisgastelum.einkpomodoro.alerts

import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.elvisgastelum.einkpomodoro.EinkPomodoroApp
import com.elvisgastelum.einkpomodoro.data.settings.Settings
import com.elvisgastelum.einkpomodoro.notification.NotificationChannels
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SessionEndAlerterTest {

    private val context: Context = ApplicationProvider.getApplicationContext<EinkPomodoroApp>()
    private val manager = context.getSystemService(NotificationManager::class.java)
    private val shadow = Shadows.shadowOf(manager)

    private class FakeDevice(
        override var interruptionFilter: Int = NotificationManager.INTERRUPTION_FILTER_ALL,
        var canFullScreen: Boolean = true,
    ) : DeviceAlertState {
        override fun canUseFullScreenIntent(): Boolean = canFullScreen
    }

    private class FakeVibrator(override val hasVibrator: Boolean = true) : VibratorCapability {
        var count = 0
        override fun vibrate() {
            count++
        }
    }

    private class FakeChime : ChimePlayer {
        var count = 0
        override suspend fun play() {
            count++
        }
    }

    private val device = FakeDevice()
    private val vibrator = FakeVibrator()
    private val chime = FakeChime()

    private fun alerter(settings: Settings = Settings()) = SessionEndAlerter(
        settings = { settings },
        device = device,
        vibrator = vibrator,
        chime = chime,
        notifier = SessionEndNotifier(context),
    )

    private fun event(completed: Boolean = true) = SessionEndedEvent(
        phase = "WORK",
        status = if (completed) "COMPLETED" else "SKIPPED",
        completed = completed,
        sessionUuid = "u",
        nextStarted = false,
    )

    @Test
    fun chimesOnceWhenFilterAll() = runBlocking {
        alerter().alert(event())

        assertEquals(1, chime.count)
    }

    @Test
    fun noChimeWhenFilterNone() = runBlocking {
        device.interruptionFilter = NotificationManager.INTERRUPTION_FILTER_NONE

        alerter().alert(event())

        assertEquals(0, chime.count)
    }

    @Test
    fun noChimeWhenSoundOff() = runBlocking {
        alerter(Settings(soundEnabled = false)).alert(event())

        assertEquals(0, chime.count)
    }

    @Test
    fun noVibrationWhenToggleOff() = runBlocking {
        alerter(Settings(vibrationEnabled = false)).alert(event())

        assertEquals(0, vibrator.count)
    }

    @Test
    fun vibratesOnlyWhenAllowed() = runBlocking {
        alerter().alert(event())
        assertEquals(1, vibrator.count)

        device.interruptionFilter = NotificationManager.INTERRUPTION_FILTER_NONE
        alerter().alert(event())
        assertEquals(1, vibrator.count)
    }

    @Test
    fun postsFullScreenNotificationWhenAllowed() = runBlocking {
        alerter().alert(event())

        val posted = shadow.allNotifications.single()
        assertEquals(NotificationChannels.SESSION_END_ID, posted.channelId)
        assertNotNull(posted.fullScreenIntent)
    }

    @Test
    fun postsHeadsUpWhenFullScreenNotAllowed() = runBlocking {
        device.canFullScreen = false

        alerter().alert(event())

        val posted = shadow.allNotifications.single()
        assertEquals(NotificationChannels.SESSION_END_ID, posted.channelId)
        assertNull(posted.fullScreenIntent)
    }

    @Test
    fun uncompletedSessionDoesNothing() = runBlocking {
        val plan = alerter().alert(event(completed = false))

        assertEquals(AlertPlan.NONE, plan)
        assertTrue(shadow.allNotifications.isEmpty())
        assertEquals(0, chime.count)
        assertEquals(0, vibrator.count)
    }

    @Test
    fun disabledNotificationsPostNothingAndDoNotCrash() = runBlocking {
        shadow.setNotificationsEnabled(false)

        alerter().alert(event())

        assertTrue(shadow.allNotifications.isEmpty())
    }
}
