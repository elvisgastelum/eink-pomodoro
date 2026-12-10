package com.elvisgastelum.einkpomodoro.widget

import android.content.Context
import android.content.Intent
import android.os.Looper
import android.util.Log
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.test.core.app.ApplicationProvider
import com.elvisgastelum.einkpomodoro.EinkPomodoroApp
import com.elvisgastelum.einkpomodoro.service.TimerBroadcasts
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLog

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TimerWidgetReceiverTest {

    private val context: Context = ApplicationProvider.getApplicationContext<EinkPomodoroApp>()
    private val original = WidgetUpdates.updater
    private val updates = AtomicInteger(0)
    private val updated = CountDownLatch(1)

    @Before
    fun setUp() {
        WidgetUpdates.updater = {
            updates.incrementAndGet()
            updated.countDown()
        }
    }

    @After
    fun tearDown() {
        WidgetUpdates.updater = original
    }

    @Test
    fun isAGlanceReceiverForTheTimerWidget() {
        val receiver = TimerWidgetReceiver()
        assertTrue(GlanceAppWidgetReceiver::class.java.isAssignableFrom(TimerWidgetReceiver::class.java))
        assertTrue(receiver.glanceAppWidget is TimerWidget)
    }

    @Test
    fun timerStateChangeUpdatesTheWidget() {
        context.sendBroadcast(
            Intent(TimerBroadcasts.ACTION_TIMER_STATE_CHANGED).setPackage(context.packageName),
        )
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(updated.await(5, TimeUnit.SECONDS))
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals(1, updates.get())
    }

    @Test
    fun unrelatedActionDoesNotUpdateTheWidget() {
        TimerWidgetReceiver().onReceive(context, Intent(Intent.ACTION_TIME_CHANGED))

        assertFalse(updated.await(300, TimeUnit.MILLISECONDS))
        assertEquals(0, updates.get())
    }

    @Test
    fun aThrowingUpdaterDoesNotCrashAndStillFinishes() {
        val finished = CountDownLatch(1)
        val boom = IllegalStateException("boom")
        WidgetUpdates.updater = {
            try {
                throw boom
            } finally {
                finished.countDown()
            }
        }
        val uncaught = AtomicReference<Throwable?>(null)
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { _, e -> uncaught.set(e) }
        try {
            context.sendBroadcast(
                Intent(TimerBroadcasts.ACTION_TIMER_STATE_CHANGED).setPackage(context.packageName),
            )
            shadowOf(Looper.getMainLooper()).idle()
            assertTrue(finished.await(2, TimeUnit.SECONDS))

            val deadline = System.currentTimeMillis() + 5_000
            var logged = false
            while (!logged && System.currentTimeMillis() < deadline) {
                shadowOf(Looper.getMainLooper()).idle()
                logged = ShadowLog.getLogsForTag("TimerWidgetReceiver").any {
                    it.type == Log.ERROR && it.throwable === boom
                }
                if (!logged) Thread.sleep(20)
            }
            assertTrue(logged)
        } finally {
            Thread.setDefaultUncaughtExceptionHandler(previous)
        }
        assertEquals(null, uncaught.get())
    }
}
