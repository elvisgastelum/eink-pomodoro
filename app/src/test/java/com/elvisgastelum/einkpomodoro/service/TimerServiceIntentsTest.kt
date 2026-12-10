package com.elvisgastelum.einkpomodoro.service

import android.app.Application
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TimerServiceIntentsTest {

    private val app: Application = ApplicationProvider.getApplicationContext()

    @Test
    fun startPendingIntentsAreDistinctPerLabelAndKeepTheirOwnLabelExtra() {
        val none = TimerServiceIntents.pendingIntent(app, TimerServiceIntents.start(app))
        val seven = TimerServiceIntents.pendingIntent(app, TimerServiceIntents.start(app, 7))
        val eight = TimerServiceIntents.pendingIntent(app, TimerServiceIntents.start(app, 8))

        assertNotEquals(none, seven)
        assertNotEquals(none, eight)
        assertNotEquals(seven, eight)
        val noneIntent = shadowOf(none).savedIntent
        assertFalse(noneIntent.hasExtra(TimerServiceIntents.EXTRA_LABEL_ID))
        assertEquals(7L, shadowOf(seven).savedIntent.getLongExtra(TimerServiceIntents.EXTRA_LABEL_ID, -1L))
        assertEquals(8L, shadowOf(eight).savedIntent.getLongExtra(TimerServiceIntents.EXTRA_LABEL_ID, -1L))
    }

    @Test
    fun actionOfMapsEachIntentActionToItsTimerAction() {
        assertEquals(TimerAction.Start(null), TimerServiceIntents.actionOf(TimerServiceIntents.start(app)))
        assertEquals(TimerAction.Start(7L), TimerServiceIntents.actionOf(TimerServiceIntents.start(app, 7)))
        assertEquals(TimerAction.Pause, TimerServiceIntents.actionOf(TimerServiceIntents.pause(app)))
        assertEquals(TimerAction.Resume, TimerServiceIntents.actionOf(TimerServiceIntents.resume(app)))
        assertEquals(TimerAction.Skip, TimerServiceIntents.actionOf(TimerServiceIntents.skip(app)))
        assertEquals(TimerAction.Reset, TimerServiceIntents.actionOf(TimerServiceIntents.reset(app)))
        assertEquals(TimerAction.Sync, TimerServiceIntents.actionOf(TimerServiceIntents.sync(app)))
    }

    @Test
    fun actionOfReturnsNullForNullAndUnknownActions() {
        assertNull(TimerServiceIntents.actionOf(null))
        assertNull(TimerServiceIntents.actionOf(Intent("com.example.UNKNOWN")))
        assertNull(TimerServiceIntents.actionOf(Intent()))
    }
}
