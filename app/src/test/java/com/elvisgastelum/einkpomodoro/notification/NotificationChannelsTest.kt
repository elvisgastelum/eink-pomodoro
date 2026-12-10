package com.elvisgastelum.einkpomodoro.notification

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.elvisgastelum.einkpomodoro.EinkPomodoroApp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NotificationChannelsTest {

    private val app = ApplicationProvider.getApplicationContext<EinkPomodoroApp>()
    private val manager = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    private fun channel(id: String): NotificationChannel {
        val found = manager.getNotificationChannel(id)
        assertNotNull("channel $id missing", found)
        return found!!
    }

    @Test
    fun channelIdsAreStable() {
        assertEquals("timer_ongoing", NotificationChannels.ONGOING_ID)
        assertEquals("session_end", NotificationChannels.SESSION_END_ID)
    }

    @Test
    fun ensureCreatedCreatesOngoingChannel() {
        NotificationChannels.ensureCreated(app)

        val ongoing = channel(NotificationChannels.ONGOING_ID)
        assertEquals(NotificationManager.IMPORTANCE_LOW, ongoing.importance)
        assertNull(ongoing.sound)
        assertFalse(ongoing.shouldVibrate())
        assertFalse(ongoing.canShowBadge())
        assertEquals("Timer", ongoing.name.toString())
    }

    @Test
    fun ensureCreatedCreatesSessionEndChannel() {
        NotificationChannels.ensureCreated(app)

        val end = channel(NotificationChannels.SESSION_END_ID)
        assertEquals(NotificationManager.IMPORTANCE_HIGH, end.importance)
        assertNull(end.sound)
        assertFalse(end.shouldVibrate())
        assertEquals("Session end", end.name.toString())
    }

    @Test
    fun ensureCreatedIsIdempotent() {
        NotificationChannels.ensureCreated(app)
        NotificationChannels.ensureCreated(app)

        val ids = manager.notificationChannels.map { it.id }.toSet()
        assertEquals(setOf(NotificationChannels.ONGOING_ID, NotificationChannels.SESSION_END_ID), ids)
        assertEquals(2, manager.notificationChannels.size)
        assertEquals(NotificationManager.IMPORTANCE_LOW, channel(NotificationChannels.ONGOING_ID).importance)
        assertEquals(NotificationManager.IMPORTANCE_HIGH, channel(NotificationChannels.SESSION_END_ID).importance)
        assertFalse(channel(NotificationChannels.ONGOING_ID).canShowBadge())
    }

    @Test
    fun ensureNotificationChannelsCreatesThemFromContainer() {
        ensureNotificationChannels(app.container)

        val ids = manager.notificationChannels.map { it.id }.toSet()
        assertEquals(setOf(NotificationChannels.ONGOING_ID, NotificationChannels.SESSION_END_ID), ids)
    }
}
