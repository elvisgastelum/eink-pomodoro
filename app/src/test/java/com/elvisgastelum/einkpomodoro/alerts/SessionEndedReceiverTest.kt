package com.elvisgastelum.einkpomodoro.alerts

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.elvisgastelum.einkpomodoro.EinkPomodoroApp
import com.elvisgastelum.einkpomodoro.notification.NotificationChannels
import com.elvisgastelum.einkpomodoro.service.TimerBroadcasts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SessionEndedReceiverTest {

    private val context: Context = ApplicationProvider.getApplicationContext<EinkPomodoroApp>()
    private val shadow = Shadows.shadowOf(context.getSystemService(NotificationManager::class.java))

    private fun intent(completed: Boolean) = Intent(TimerBroadcasts.ACTION_SESSION_ENDED)
        .putExtra(TimerBroadcasts.EXTRA_PHASE, "WORK")
        .putExtra(TimerBroadcasts.EXTRA_STATUS, if (completed) "COMPLETED" else "SKIPPED")
        .putExtra(TimerBroadcasts.EXTRA_COMPLETED, completed)
        .putExtra(TimerBroadcasts.EXTRA_SESSION_UUID, "u")
        .putExtra(TimerBroadcasts.EXTRA_NEXT_STARTED, false)

    /** Polls until [condition] holds or [timeoutMs] passes; the receiver works on Dispatchers.Default. */
    private fun waitFor(timeoutMs: Long = 5_000L, condition: () -> Boolean): Boolean {
        val deadline = System.nanoTime() + timeoutMs * 1_000_000L
        while (System.nanoTime() < deadline) {
            if (condition()) return true
            Thread.sleep(20)
        }
        return condition()
    }

    @Test
    fun completedSessionPostsOneSessionEndNotification() {
        SessionEndedReceiver().onReceive(context, intent(completed = true))

        assertTrue(waitFor { shadow.allNotifications.isNotEmpty() })
        val posted = shadow.allNotifications.single()
        assertEquals(NotificationChannels.SESSION_END_ID, posted.channelId)
    }

    @Test
    fun skippedSessionPostsNothing() {
        SessionEndedReceiver().onReceive(context, intent(completed = false))

        // Nothing to wait for; give the async work a bounded chance to (wrongly) post.
        assertTrue(!waitFor(timeoutMs = 500L) { shadow.allNotifications.isNotEmpty() })
    }
}
