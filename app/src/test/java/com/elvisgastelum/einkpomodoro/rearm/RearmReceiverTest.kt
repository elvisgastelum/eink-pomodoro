package com.elvisgastelum.einkpomodoro.rearm

import android.content.Intent
import com.elvisgastelum.einkpomodoro.data.db.SessionStatus
import com.elvisgastelum.einkpomodoro.domain.timer.RunState
import com.elvisgastelum.einkpomodoro.service.TimerAction
import com.elvisgastelum.einkpomodoro.service.TimerBroadcasts
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RearmReceiverTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private lateinit var h: RearmTestFixture

    @Before
    fun setUp() {
        h = RearmTestFixture(tmp.root)
    }

    @After
    fun tearDown() {
        h.close()
    }

    /** Starts a session, advances 5 minutes and clears the alarms and broadcasts the setup produced. */
    private fun startAndAdvance(): Long {
        h.execute(TimerAction.Start())
        h.clock.advanceBy(FIVE_MIN)
        h.clearAlarms()
        h.clearBroadcasts()
        return h.storedSession().plannedMs
    }

    @Test
    fun handledActionsAreTheDocumentedBroadcasts() {
        assertEquals(
            setOf(
                "android.intent.action.BOOT_COMPLETED",
                "android.intent.action.MY_PACKAGE_REPLACED",
                "android.intent.action.TIME_SET",
                "android.intent.action.TIMEZONE_CHANGED",
            ),
            RearmReceiver.ACTIONS,
        )
        assertEquals("android.intent.action.TIME_SET", Intent.ACTION_TIME_CHANGED)
    }

    @Test
    fun bootWithRunningSessionKeepsWallEndAndRearmsAlarm() {
        startAndAdvance()
        val before = h.storedSession()
        val originalWallEnd = h.wallEndOf(before)
        h.clock.reboot(offMs = 60_000L, elapsedAfterBoot = 30_000L)

        h.receive(Intent.ACTION_BOOT_COMPLETED)
        h.awaitRestored()
        h.awaitUntil(message = "the service start") { h.alarms().isNotEmpty() }

        val after = h.storedSession()
        assertEquals(before.uuid, after.uuid)
        val deadline = (after.run as RunState.Running).deadline
        assertEquals(h.clock.boots, deadline.bootCount)
        assertEquals(originalWallEnd, deadline.wallEndMs)
        h.assertAlarmArmedAt(originalWallEnd)
        h.awaitSingleSyncStart()
        assertTrue(h.rows().isEmpty())
        assertTrue(h.sessionEnded().isEmpty())
    }

    @Test
    fun bootWithExpiredSessionRecordsOneMissedRowAndGoesIdle() {
        h.setAutoStart(true)
        val planned = startAndAdvance()
        val uuid = h.storedSession().uuid
        h.clock.reboot(offMs = planned + 60_000L, elapsedAfterBoot = 30_000L)

        h.receive(Intent.ACTION_BOOT_COMPLETED)
        h.awaitUntil(message = "the session-ended broadcast") { h.sessionEnded().isNotEmpty() }
        h.awaitRestored()
        h.settle()

        val rows = h.rows()
        assertEquals("rows: $rows", 1, rows.size)
        assertEquals(SessionStatus.MISSED, rows.single().status)
        assertEquals(uuid, rows.single().uuid)
        assertNull(h.storedState().session)
        h.assertNoAlarm()
        assertTrue(h.startedServices().isEmpty())
        val ended = h.sessionEnded()
        assertEquals(1, ended.size)
        assertEquals("MISSED", ended.single().getStringExtra(TimerBroadcasts.EXTRA_STATUS))
    }

    @Test
    fun bootWithPausedSessionKeepsItPausedAndRepostsNotification() {
        h.execute(TimerAction.Start())
        h.clock.advanceBy(FIVE_MIN)
        val paused = h.execute(TimerAction.Pause).after.session!!
        val remaining = (paused.run as RunState.Paused).remainingMs
        h.clearAlarms()
        h.clearBroadcasts()
        h.clock.reboot(offMs = 60_000L, elapsedAfterBoot = 30_000L)

        h.receive(Intent.ACTION_BOOT_COMPLETED)
        h.awaitRestored()

        val after = h.storedSession()
        assertEquals(paused.uuid, after.uuid)
        assertEquals(remaining, (after.run as RunState.Paused).remainingMs)
        h.assertNoAlarm()
        assertTrue(h.rows().isEmpty())
        h.awaitSingleSyncStart()
    }

    private fun timeSetKeepsRemaining(jumpMs: Long) {
        val planned = startAndAdvance()
        val uuid = h.storedSession().uuid
        h.clock.jumpWallBy(jumpMs)

        h.receive(Intent.ACTION_TIME_CHANGED)
        h.awaitRestored()

        val after = h.storedSession()
        assertEquals(uuid, after.uuid)
        val deadline = (after.run as RunState.Running).deadline
        val expectedRemaining = planned - FIVE_MIN
        assertEquals(expectedRemaining, deadline.remaining(h.clock))
        assertEquals(h.clock.wall + expectedRemaining, deadline.wallEndMs)
        h.assertAlarmArmedAt(deadline.wallEndMs)
        h.awaitSingleSyncStart()
        assertTrue(h.rows().isEmpty())
    }

    @Test
    fun timeSetForwardKeepsRemainingAndCorrectsWallEnd() = timeSetKeepsRemaining(TWO_HOURS)

    @Test
    fun timeSetBackwardKeepsRemainingAndCorrectsWallEnd() = timeSetKeepsRemaining(-TWO_HOURS)

    private fun expiredOnSameBootRecordsCompleted(action: String) {
        h.setAutoStart(true)
        val planned = startAndAdvance()
        val uuid = h.storedSession().uuid
        h.clock.advanceBy(planned + 60_000L)

        h.receive(action)
        h.awaitUntil(message = "the session-ended broadcast") { h.sessionEnded().isNotEmpty() }
        h.awaitRestored()
        h.settle()

        val rows = h.rows()
        assertEquals("rows for $action: $rows", 1, rows.size)
        assertEquals(SessionStatus.COMPLETED, rows.single().status)
        assertEquals(uuid, rows.single().uuid)
        assertNull(h.storedState().session)
        h.assertNoAlarm()
        assertTrue(h.startedServices().isEmpty())
    }

    @Test
    fun expiredOnSameBootAfterPackageReplacedRecordsCompleted() =
        expiredOnSameBootRecordsCompleted(Intent.ACTION_MY_PACKAGE_REPLACED)

    @Test
    fun expiredOnSameBootAfterTimeSetRecordsCompleted() =
        expiredOnSameBootRecordsCompleted(Intent.ACTION_TIME_CHANGED)

    @Test
    fun expiredOnSameBootAfterTimezoneChangeRecordsCompleted() =
        expiredOnSameBootRecordsCompleted(Intent.ACTION_TIMEZONE_CHANGED)

    @Test
    fun timezoneChangeRearmsAlarmAtUnchangedWallEnd() {
        startAndAdvance()
        val wallEnd = h.wallEndOf(h.storedSession())

        h.receive(Intent.ACTION_TIMEZONE_CHANGED)
        h.awaitRestored()

        assertEquals(wallEnd, h.wallEndOf(h.storedSession()))
        h.assertAlarmArmedAt(wallEnd)
        h.awaitSingleSyncStart()
    }

    @Test
    fun bootWithNothingStoredDoesNothing() {
        h.receive(Intent.ACTION_BOOT_COMPLETED)
        h.awaitRestored()
        h.settle()

        h.assertNoAlarm()
        assertTrue(h.rows().isEmpty())
        assertTrue(h.startedServices().isEmpty())
    }

    @Test
    fun unhandledActionsAreIgnored() {
        h.execute(TimerAction.Start())
        h.clock.advanceBy(FIVE_MIN)
        val before = h.storedState()
        val wallEnd = h.wallEndOf(before.session!!)
        h.clearBroadcasts()
        h.startedServices()

        h.receive(Intent.ACTION_SCREEN_ON)
        h.receive("com.example.NOT_AN_ACTION")
        h.settle()

        assertTrue(h.broadcasts().isEmpty())
        assertTrue(h.startedServices().isEmpty())
        h.assertAlarmArmedAt(wallEnd)
        assertEquals(before, h.storedState())
    }

    private companion object {
        const val FIVE_MIN = 5 * 60_000L
        const val TWO_HOURS = 2 * 60 * 60_000L
    }
}
