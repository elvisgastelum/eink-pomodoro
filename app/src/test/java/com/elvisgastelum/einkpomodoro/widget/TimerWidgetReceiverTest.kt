package com.elvisgastelum.einkpomodoro.widget

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Looper
import android.util.Log
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.test.core.app.ApplicationProvider
import com.elvisgastelum.einkpomodoro.EinkPomodoroApp
import com.elvisgastelum.einkpomodoro.service.TimerBroadcasts
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.Dispatchers
import org.junit.After
import org.junit.Assert.assertEquals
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
    private val originalDispatcher = WidgetUpdates.dispatcher
    private val updates = AtomicInteger(0)

    @Before
    fun setUp() {
        WidgetUpdates.dispatcher = Dispatchers.Unconfined
        WidgetUpdates.updater = { updates.incrementAndGet() }
    }

    @After
    fun tearDown() {
        WidgetUpdates.updater = original
        WidgetUpdates.dispatcher = originalDispatcher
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

        assertEquals(1, updates.get())
    }

    @Test
    fun unrelatedActionDoesNotUpdateTheWidget() {
        TimerWidgetReceiver().onReceive(context, Intent(Intent.ACTION_TIME_CHANGED))
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals(0, updates.get())
    }

    @Test
    fun aThrowingUpdaterDoesNotCrashAndStillFinishes() {
        val boom = IllegalStateException("boom")
        WidgetUpdates.updater = { throw boom }
        var finished = false
        val resultReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                finished = true
            }
        }
        val uncaught = AtomicReference<Throwable?>(null)
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { _, e -> uncaught.set(e) }
        try {
            // The final result receiver only runs once the widget receiver finishes its broadcast.
            context.sendOrderedBroadcast(
                Intent(TimerBroadcasts.ACTION_TIMER_STATE_CHANGED).setPackage(context.packageName),
                null,
                resultReceiver,
                null,
                Activity.RESULT_OK,
                null,
                null,
            )
            shadowOf(Looper.getMainLooper()).idle()
        } finally {
            Thread.setDefaultUncaughtExceptionHandler(previous)
        }

        assertTrue(
            ShadowLog.getLogsForTag("TimerWidgetReceiver").any {
                it.type == Log.ERROR && it.throwable === boom
            },
        )
        assertTrue(finished)
        assertEquals(null, uncaught.get())
    }
}
