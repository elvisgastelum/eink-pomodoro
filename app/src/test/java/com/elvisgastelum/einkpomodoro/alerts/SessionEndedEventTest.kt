package com.elvisgastelum.einkpomodoro.alerts

import android.content.Intent
import com.elvisgastelum.einkpomodoro.service.TimerBroadcasts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SessionEndedEventTest {

    @Test
    fun parsesExtras() {
        val intent = Intent(TimerBroadcasts.ACTION_SESSION_ENDED)
            .putExtra(TimerBroadcasts.EXTRA_PHASE, "WORK")
            .putExtra(TimerBroadcasts.EXTRA_STATUS, "COMPLETED")
            .putExtra(TimerBroadcasts.EXTRA_COMPLETED, true)
            .putExtra(TimerBroadcasts.EXTRA_SESSION_UUID, "abc")
            .putExtra(TimerBroadcasts.EXTRA_NEXT_STARTED, true)

        val event = SessionEndedEvent.fromIntent(intent)

        assertNotNull(event)
        assertEquals(SessionEndedEvent("WORK", "COMPLETED", true, "abc", true), event)
    }

    @Test
    fun missingExtrasDefault() {
        val event = SessionEndedEvent.fromIntent(Intent(TimerBroadcasts.ACTION_SESSION_ENDED))

        assertEquals(SessionEndedEvent(null, null, false, null, false), event)
    }

    @Test
    fun wrongActionIsNull() {
        assertNull(SessionEndedEvent.fromIntent(Intent("other.action")))
    }
}
