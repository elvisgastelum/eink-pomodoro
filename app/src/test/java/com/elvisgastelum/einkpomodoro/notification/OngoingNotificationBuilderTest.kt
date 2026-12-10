package com.elvisgastelum.einkpomodoro.notification

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.text.format.DateFormat
import androidx.test.core.app.ApplicationProvider
import com.elvisgastelum.einkpomodoro.EinkPomodoroApp
import com.elvisgastelum.einkpomodoro.domain.clock.Deadline
import com.elvisgastelum.einkpomodoro.domain.clock.FakeClock
import com.elvisgastelum.einkpomodoro.domain.timer.ActiveSession
import com.elvisgastelum.einkpomodoro.domain.timer.Phase
import com.elvisgastelum.einkpomodoro.domain.timer.RunState
import com.elvisgastelum.einkpomodoro.domain.timer.TimerSettings
import java.time.Instant
import java.util.Date
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class OngoingNotificationBuilderTest {

    private val context: Context = ApplicationProvider.getApplicationContext<EinkPomodoroApp>()
    private val builder = OngoingNotificationBuilder(context)

    private fun pending(n: Int): PendingIntent =
        PendingIntent.getBroadcast(context, n, Intent("test.$n"), PendingIntent.FLAG_IMMUTABLE)

    private val actions = OngoingNotificationActions(pause = pending(1), resume = pending(2), skip = pending(3))

    private fun running(phase: Phase = Phase.WORK, endsAt: Long = 1_700_000_000_000L) =
        OngoingNotificationState.Running(phase, endsAt)

    private fun paused(phase: Phase = Phase.WORK, remainingMs: Long = 90_000L) =
        OngoingNotificationState.Paused(phase, remainingMs)

    private fun Notification.title(): String = extras.getCharSequence(Notification.EXTRA_TITLE).toString()

    private fun Notification.text(): String = extras.getCharSequence(Notification.EXTRA_TEXT).toString()

    @Test
    fun runningTextShowsLocalizedEndTime() {
        val endsAt = 1_700_000_000_000L
        val notification = builder.build(running(endsAt = endsAt), actions)

        val expected = "until " + DateFormat.getTimeFormat(context).format(Date(endsAt))
        assertEquals(expected, notification.text())
    }

    @Test
    fun runningTextUses24HourFormatWhenConfigured() {
        val previousZone = TimeZone.getDefault()
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
            Settings.System.putString(context.contentResolver, Settings.System.TIME_12_24, "24")
            val endsAt = Instant.parse("2026-01-01T14:05:00Z").toEpochMilli()

            val notification = builder.build(running(endsAt = endsAt), actions)

            assertEquals("until 14:05", notification.text())
        } finally {
            TimeZone.setDefault(previousZone)
        }
    }

    @Test
    fun pausedTextRoundsRemainingMinutesUp() {
        assertEquals("Paused, 2 min left", builder.build(paused(remainingMs = 90_000L), actions).text())
        assertEquals("Paused, 2 min left", builder.build(paused(remainingMs = 120_000L), actions).text())
        assertEquals("Paused, 0 min left", builder.build(paused(remainingMs = 0L), actions).text())
    }

    @Test
    fun titleIsThePhaseName() {
        assertEquals("Focus", builder.build(running(Phase.WORK), actions).title())
        assertEquals("Short break", builder.build(running(Phase.SHORT_BREAK), actions).title())
        assertEquals("Long break", builder.build(running(Phase.LONG_BREAK), actions).title())
        assertEquals("Focus", builder.build(paused(Phase.WORK), actions).title())
        assertEquals("Short break", builder.build(paused(Phase.SHORT_BREAK), actions).title())
        assertEquals("Long break", builder.build(paused(Phase.LONG_BREAK), actions).title())
    }

    @Test
    fun noChronometerAndNoWhenAreShown() {
        for (state in listOf(running(), paused())) {
            val extras = builder.build(state, actions).extras
            assertTrue(extras.containsKey(Notification.EXTRA_SHOW_CHRONOMETER))
            assertFalse(extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER, true))
            assertTrue(extras.containsKey(Notification.EXTRA_SHOW_WHEN))
            assertFalse(extras.getBoolean(Notification.EXTRA_SHOW_WHEN, true))
        }
    }

    @Test
    fun notificationIsOngoingAndAlertsOnlyOnce() {
        for (state in listOf(running(), paused())) {
            val notification = builder.build(state, actions)
            assertTrue(notification.flags and Notification.FLAG_ONGOING_EVENT != 0)
            assertTrue(notification.flags and Notification.FLAG_ONLY_ALERT_ONCE != 0)
        }
    }

    @Test
    fun notificationUsesOngoingChannelAndQuietPresentation() {
        val notification = builder.build(running(), actions)

        assertEquals(NotificationChannels.ONGOING_ID, notification.channelId)
        assertEquals(Notification.CATEGORY_PROGRESS, notification.category)
        assertEquals(Notification.VISIBILITY_PUBLIC, notification.visibility)
        assertNull(notification.sound)
    }

    @Test
    fun runningActionsArePauseAndSkip() {
        val notification = builder.build(running(), actions)

        val built = notification.actions
        assertEquals(listOf("Pause", "Skip"), built.map { it.title.toString() })
        assertSame(actions.pause, built[0].actionIntent)
        assertSame(actions.skip, built[1].actionIntent)
    }

    @Test
    fun pausedActionsAreResumeAndSkip() {
        val notification = builder.build(paused(), actions)

        val built = notification.actions
        assertEquals(listOf("Resume", "Skip"), built.map { it.title.toString() })
        assertSame(actions.resume, built[0].actionIntent)
        assertSame(actions.skip, built[1].actionIntent)
    }

    @Test
    fun contentIntentIsPassedThrough() {
        val content = pending(9)

        assertSame(content, builder.build(running(), actions, content).contentIntent)
        assertSame(content, builder.build(paused(), actions, content).contentIntent)
    }

    @Test
    fun contentIntentIsAbsentByDefault() {
        assertNull(builder.build(running(), actions).contentIntent)
    }

    @Test
    fun buildingTwiceWithSameInputGivesSameText() {
        val state = running(endsAt = 1_700_000_123_000L)

        val first = builder.build(state, actions)
        val second = builder.build(state, actions)

        assertEquals(first.title(), second.title())
        assertEquals(first.text(), second.text())
    }

    @Test
    fun stateFromRunningSessionUsesWallNowPlusRemaining() {
        val clock = FakeClock(wall = 1_700_000_000_000L, elapsed = 10_000L)
        val deadline = Deadline.after(clock, 25 * 60_000L)
        clock.advanceBy(60_000L)
        val session = session(Phase.SHORT_BREAK, RunState.Running(deadline))

        val state = OngoingNotificationState.from(session, clock)

        assertTrue(state is OngoingNotificationState.Running)
        assertEquals(Phase.SHORT_BREAK, state.phase)
        assertEquals(
            clock.wallNow() + 24 * 60_000L,
            (state as OngoingNotificationState.Running).endsAtWallMs,
        )
    }

    @Test
    fun stateFromPausedSessionCopiesRemaining() {
        val clock = FakeClock()
        val session = session(Phase.LONG_BREAK, RunState.Paused(remainingMs = 777_000L))

        val state = OngoingNotificationState.from(session, clock)

        assertTrue(state is OngoingNotificationState.Paused)
        assertEquals(Phase.LONG_BREAK, state.phase)
        assertEquals(777_000L, (state as OngoingNotificationState.Paused).remainingMs)
    }

    @Test
    @Config(sdk = [35], qualifiers = "es")
    fun spanishStringsAreUsed() {
        val spanishBuilder = OngoingNotificationBuilder(context)

        val pausedNotification = spanishBuilder.build(paused(Phase.WORK, 90_000L), actions)
        val runningNotification = spanishBuilder.build(running(Phase.WORK), actions)

        assertEquals("En pausa, quedan 2 min", pausedNotification.text())
        assertEquals("Enfoque", runningNotification.title())
        assertNotNull(runningNotification.actions)
    }

    private fun session(phase: Phase, run: RunState) = ActiveSession(
        uuid = "u",
        phase = phase,
        labelId = null,
        settings = TimerSettings(),
        plannedMs = 25 * 60_000L,
        startWall = 1_700_000_000_000L,
        cycleIndex = 1,
        run = run,
    )
}
