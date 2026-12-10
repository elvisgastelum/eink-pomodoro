package com.elvisgastelum.einkpomodoro.service

import com.elvisgastelum.einkpomodoro.domain.timer.LabelChoice
import com.elvisgastelum.einkpomodoro.domain.timer.Phase
import com.elvisgastelum.einkpomodoro.domain.timer.RunState
import com.elvisgastelum.einkpomodoro.domain.timer.SessionStatus
import java.util.concurrent.CopyOnWriteArrayList
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
class TimerEngineTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private lateinit var h: TimerServiceTestHarness

    @Before
    fun setUp() {
        h = TimerServiceTestHarness(tmp.root)
    }

    @After
    fun tearDown() {
        h.close()
    }

    @Test
    fun startWithNoLabelChoiceYieldsAnUnlabeledWorkSession() {
        val transition = h.execute(TimerAction.Start(LabelChoice.None))

        assertTrue(transition.accepted)
        val session = transition.after.session!!
        assertEquals(Phase.WORK, session.phase)
        assertNull(session.labelId)
    }

    @Test
    fun startArmsAlarmAtWallEndAndBroadcastsStateChange() {
        val transition = h.execute(TimerAction.Start())

        assertTrue(transition.accepted)
        assertEquals(TimerEvent.START, transition.event)
        val session = transition.after.session!!
        assertTrue(session.run is RunState.Running)
        h.assertAlarmArmedAt(h.wallEndOf(session))

        val sent = h.broadcasts()
        assertEquals(1, sent.size)
        val intent = sent.single()
        assertEquals(TimerBroadcasts.ACTION_TIMER_STATE_CHANGED, intent.action)
        h.assertOwnPackage(intent)
        assertEquals("START", intent.getStringExtra(TimerBroadcasts.EXTRA_EVENT))
        assertEquals("RUNNING", intent.getStringExtra(TimerBroadcasts.EXTRA_RUN_STATE))
        assertEquals("WORK", intent.getStringExtra(TimerBroadcasts.EXTRA_PHASE))
        assertEquals(
            h.clock.wall + session.plannedMs,
            intent.getLongExtra(TimerBroadcasts.EXTRA_END_WALL_MS, -1L),
        )
    }

    @Test
    fun pauseCancelsAlarmAndBroadcastsRemaining() {
        h.execute(TimerAction.Start())
        h.clock.advanceBy(60_000L)
        h.clearBroadcasts()

        val transition = h.execute(TimerAction.Pause)

        assertTrue(transition.accepted)
        assertEquals(TimerEvent.PAUSE, transition.event)
        val paused = transition.after.session!!.run as RunState.Paused
        val plannedMs = transition.after.session!!.plannedMs
        assertEquals(plannedMs - 60_000L, paused.remainingMs)
        h.assertNoAlarm()

        val sent = h.broadcasts()
        assertEquals(1, sent.size)
        val intent = sent.single()
        assertEquals(TimerBroadcasts.ACTION_TIMER_STATE_CHANGED, intent.action)
        h.assertOwnPackage(intent)
        assertEquals("PAUSE", intent.getStringExtra(TimerBroadcasts.EXTRA_EVENT))
        assertEquals("PAUSED", intent.getStringExtra(TimerBroadcasts.EXTRA_RUN_STATE))
        assertEquals("WORK", intent.getStringExtra(TimerBroadcasts.EXTRA_PHASE))
        assertEquals(paused.remainingMs, intent.getLongExtra(TimerBroadcasts.EXTRA_REMAINING_MS, -1L))
    }

    @Test
    fun resumeArmsAlarmAtNewWallEnd() {
        h.execute(TimerAction.Start())
        h.clock.advanceBy(60_000L)
        val paused = h.execute(TimerAction.Pause).after.session!!
        val remaining = (paused.run as RunState.Paused).remainingMs
        h.clock.advanceBy(30_000L)
        h.clearBroadcasts()

        val transition = h.execute(TimerAction.Resume)

        assertTrue(transition.accepted)
        assertEquals(TimerEvent.RESUME, transition.event)
        val running = transition.after.session!!
        assertTrue(running.run is RunState.Running)
        assertEquals(h.clock.wall + remaining, h.wallEndOf(running))
        h.assertAlarmArmedAt(h.clock.wall + remaining)

        val intent = h.broadcasts().single()
        assertEquals(TimerBroadcasts.ACTION_TIMER_STATE_CHANGED, intent.action)
        assertEquals("RESUME", intent.getStringExtra(TimerBroadcasts.EXTRA_EVENT))
        assertEquals("RUNNING", intent.getStringExtra(TimerBroadcasts.EXTRA_RUN_STATE))
        assertEquals(h.clock.wall + remaining, intent.getLongExtra(TimerBroadcasts.EXTRA_END_WALL_MS, -1L))
    }

    @Test
    fun skipCancelsAlarmAndSendsSessionEndedBeforeStateChange() {
        val started = h.execute(TimerAction.Start()).after.session!!
        h.clearBroadcasts()

        val transition = h.execute(TimerAction.Skip)

        assertTrue(transition.accepted)
        assertEquals(TimerEvent.SKIP, transition.event)
        assertNull(transition.after.session)
        assertEquals(SessionStatus.SKIPPED, transition.record!!.status)
        h.assertNoAlarm()

        val sent = h.broadcasts()
        assertEquals(
            listOf(TimerBroadcasts.ACTION_SESSION_ENDED, TimerBroadcasts.ACTION_TIMER_STATE_CHANGED),
            sent.map { it.action },
        )
        val ended = sent[0]
        h.assertOwnPackage(ended)
        assertEquals("WORK", ended.getStringExtra(TimerBroadcasts.EXTRA_PHASE))
        assertEquals("SKIPPED", ended.getStringExtra(TimerBroadcasts.EXTRA_STATUS))
        assertFalse(ended.getBooleanExtra(TimerBroadcasts.EXTRA_COMPLETED, true))
        assertEquals(started.uuid, ended.getStringExtra(TimerBroadcasts.EXTRA_SESSION_UUID))
        assertTrue(ended.hasExtra(TimerBroadcasts.EXTRA_NEXT_STARTED))
        assertFalse(ended.getBooleanExtra(TimerBroadcasts.EXTRA_NEXT_STARTED, true))

        val changed = sent[1]
        h.assertOwnPackage(changed)
        assertEquals("SKIP", changed.getStringExtra(TimerBroadcasts.EXTRA_EVENT))
        assertEquals("IDLE", changed.getStringExtra(TimerBroadcasts.EXTRA_RUN_STATE))
        assertEquals("SHORT_BREAK", changed.getStringExtra(TimerBroadcasts.EXTRA_PHASE))
    }

    @Test
    fun resetOnRunningSessionIsAcceptedWithoutPriorRequest() {
        val started = h.execute(TimerAction.Start()).after.session!!
        h.clearBroadcasts()

        val transition = h.execute(TimerAction.Reset)

        assertTrue(transition.accepted)
        assertEquals(TimerEvent.RESET, transition.event)
        assertNull(transition.after.session)
        assertEquals(SessionStatus.RESET, transition.record!!.status)
        h.assertNoAlarm()

        val sent = h.broadcasts()
        assertEquals(
            listOf(TimerBroadcasts.ACTION_SESSION_ENDED, TimerBroadcasts.ACTION_TIMER_STATE_CHANGED),
            sent.map { it.action },
        )
        val ended = sent[0]
        assertEquals("RESET", ended.getStringExtra(TimerBroadcasts.EXTRA_STATUS))
        assertFalse(ended.getBooleanExtra(TimerBroadcasts.EXTRA_COMPLETED, true))
        assertEquals(started.uuid, ended.getStringExtra(TimerBroadcasts.EXTRA_SESSION_UUID))
        assertEquals("RESET", sent[1].getStringExtra(TimerBroadcasts.EXTRA_EVENT))
        assertEquals("IDLE", sent[1].getStringExtra(TimerBroadcasts.EXTRA_RUN_STATE))
    }

    @Test
    fun rejectedCommandChangesNothingAndBroadcastsNothing() {
        val transition = h.execute(TimerAction.Pause)

        assertFalse(transition.accepted)
        assertEquals(transition.before, transition.after)
        assertNull(transition.record)
        assertTrue(h.broadcasts().isEmpty())
        h.assertNoAlarm()
        assertNull(h.storedState().session)
    }

    @Test
    fun completeAfterExpiryWithoutServiceDoesNotAutoStart() {
        h.setAutoStart(true)
        val started = h.execute(TimerAction.Start()).after.session!!
        h.clock.advanceBy(started.plannedMs)
        h.clearBroadcasts()

        val transition = h.execute(TimerAction.Complete)

        assertFalse(h.engine.isServiceAlive)
        assertTrue(transition.accepted)
        assertEquals(TimerEvent.END, transition.event)
        assertNull(transition.after.session)
        assertEquals(Phase.SHORT_BREAK, transition.after.nextPhase)
        assertEquals(SessionStatus.COMPLETED, transition.record!!.status)
        h.assertNoAlarm()

        val sent = h.broadcasts()
        assertEquals(
            listOf(TimerBroadcasts.ACTION_SESSION_ENDED, TimerBroadcasts.ACTION_TIMER_STATE_CHANGED),
            sent.map { it.action },
        )
        val ended = sent[0]
        assertEquals("WORK", ended.getStringExtra(TimerBroadcasts.EXTRA_PHASE))
        assertEquals("COMPLETED", ended.getStringExtra(TimerBroadcasts.EXTRA_STATUS))
        assertTrue(ended.getBooleanExtra(TimerBroadcasts.EXTRA_COMPLETED, false))
        assertEquals(started.uuid, ended.getStringExtra(TimerBroadcasts.EXTRA_SESSION_UUID))
        assertTrue(ended.hasExtra(TimerBroadcasts.EXTRA_NEXT_STARTED))
        assertFalse(ended.getBooleanExtra(TimerBroadcasts.EXTRA_NEXT_STARTED, true))
        assertEquals("END", sent[1].getStringExtra(TimerBroadcasts.EXTRA_EVENT))
        assertEquals("IDLE", sent[1].getStringExtra(TimerBroadcasts.EXTRA_RUN_STATE))
    }

    @Test
    fun completeWithServiceAttachedAndAutoStartStartsNextPhase() {
        h.setAutoStart(true)
        val started = h.execute(TimerAction.Start()).after.session!!
        h.clock.advanceBy(started.plannedMs)
        h.clearBroadcasts()
        val recorded = CopyOnWriteArrayList<TimerTransition>()
        val host = TimerForegroundHost { transition, _ -> recorded += transition }
        h.engine.attach(host)
        try {
            assertTrue(h.engine.isServiceAlive)

            val transition = h.execute(TimerAction.Complete)

            assertTrue(transition.accepted)
            assertEquals(TimerEvent.END, transition.event)
            val next = transition.after.session!!
            assertEquals(Phase.SHORT_BREAK, next.phase)
            assertTrue(next.run is RunState.Running)
            h.assertAlarmArmedAt(h.wallEndOf(next))
            assertEquals(next, h.storedSession())

            val sent = h.broadcasts()
            assertEquals(
                listOf(TimerBroadcasts.ACTION_SESSION_ENDED, TimerBroadcasts.ACTION_TIMER_STATE_CHANGED),
                sent.map { it.action },
            )
            val ended = sent[0]
            assertEquals("COMPLETED", ended.getStringExtra(TimerBroadcasts.EXTRA_STATUS))
            assertTrue(ended.getBooleanExtra(TimerBroadcasts.EXTRA_COMPLETED, false))
            assertTrue(ended.getBooleanExtra(TimerBroadcasts.EXTRA_NEXT_STARTED, false))
            assertEquals("RUNNING", sent[1].getStringExtra(TimerBroadcasts.EXTRA_RUN_STATE))
            assertEquals("SHORT_BREAK", sent[1].getStringExtra(TimerBroadcasts.EXTRA_PHASE))

            assertEquals(1, recorded.size)
            assertEquals(TimerEvent.END, recorded.single().event)
            assertEquals(next, recorded.single().after.session)
        } finally {
            h.engine.detach(host)
        }
        assertFalse(h.engine.isServiceAlive)
    }

    @Test
    fun completeWithServiceAttachedAndAutoStartDisabledGoesIdle() {
        h.setAutoStart(false)
        val started = h.execute(TimerAction.Start()).after.session!!
        h.clock.advanceBy(started.plannedMs)
        h.clearBroadcasts()
        val recorded = CopyOnWriteArrayList<TimerTransition>()
        val host = TimerForegroundHost { transition, _ -> recorded += transition }
        h.engine.attach(host)
        try {
            val transition = h.execute(TimerAction.Complete)

            assertTrue(transition.accepted)
            assertNull(transition.after.session)
            assertEquals(Phase.SHORT_BREAK, transition.after.nextPhase)
            h.assertNoAlarm()
            val ended = h.sessionEnded().single()
            assertTrue(ended.getBooleanExtra(TimerBroadcasts.EXTRA_COMPLETED, false))
            assertTrue(ended.hasExtra(TimerBroadcasts.EXTRA_NEXT_STARTED))
            assertFalse(ended.getBooleanExtra(TimerBroadcasts.EXTRA_NEXT_STARTED, true))
            assertEquals("IDLE", h.stateChanged().single().getStringExtra(TimerBroadcasts.EXTRA_RUN_STATE))
            assertEquals(1, recorded.size)
            assertNull(recorded.single().after.session)
        } finally {
            h.engine.detach(host)
        }
    }

    @Test
    fun earlyAlarmAfterWallJumpIsAcceptedAsSyncAndRearmedAtRebasedWallEnd() {
        val started = h.execute(TimerAction.Start()).after.session!!
        val originalWallEnd = h.wallEndOf(started)
        h.clock.jumpWallBy(10 * 60_000L)
        h.clearBroadcasts()
        val remainingBefore = (started.run as RunState.Running).deadline.remaining(h.clock)

        val transition = h.execute(TimerAction.Complete)

        assertTrue(transition.accepted)
        assertEquals(TimerEvent.SYNC, transition.event)
        val stored = h.storedSession()
        assertEquals(started.uuid, stored.uuid)
        val running = stored.run as RunState.Running
        val rebasedEnd = h.clock.wall + remainingBefore
        assertEquals(remainingBefore, running.deadline.remaining(h.clock))
        assertEquals(rebasedEnd, running.deadline.wallEndMs)
        assertTrue(running.deadline.wallEndMs != originalWallEnd)
        h.assertAlarmArmedAt(rebasedEnd)
        assertTrue(h.sessionEnded().isEmpty())
        val intent = h.broadcasts().single()
        assertEquals(TimerBroadcasts.ACTION_TIMER_STATE_CHANGED, intent.action)
        h.assertOwnPackage(intent)
        assertEquals("SYNC", intent.getStringExtra(TimerBroadcasts.EXTRA_EVENT))
        assertEquals("RUNNING", intent.getStringExtra(TimerBroadcasts.EXTRA_RUN_STATE))
        assertEquals(rebasedEnd, intent.getLongExtra(TimerBroadcasts.EXTRA_END_WALL_MS, -1L))
    }

    @Test
    fun staleAlarmWithoutClockChangeIsRejectedAndKeepsTheAlarmArmed() {
        val started = h.execute(TimerAction.Start()).after.session!!
        h.clock.advanceBy(60_000L)
        h.clearBroadcasts()

        val transition = h.execute(TimerAction.Complete)

        assertFalse(transition.accepted)
        assertEquals(TimerEvent.END, transition.event)
        assertTrue(h.broadcasts().isEmpty())
        val stored = h.storedSession()
        assertEquals(started.uuid, stored.uuid)
        assertEquals(h.wallEndOf(started), h.wallEndOf(stored))
        h.assertAlarmArmedAt(h.wallEndOf(started))
    }

    @Test
    fun syncOnRunningStateRearmsAlarmAndBroadcastsSync() {
        val started = h.execute(TimerAction.Start()).after.session!!
        h.alarmScheduler.cancel()
        h.assertNoAlarm()
        h.clearBroadcasts()

        val transition = h.execute(TimerAction.Sync)

        assertEquals(TimerEvent.SYNC, transition.event)
        h.assertAlarmArmedAt(h.wallEndOf(started))
        val intent = h.broadcasts().single()
        assertEquals(TimerBroadcasts.ACTION_TIMER_STATE_CHANGED, intent.action)
        h.assertOwnPackage(intent)
        assertEquals("SYNC", intent.getStringExtra(TimerBroadcasts.EXTRA_EVENT))
        assertEquals("RUNNING", intent.getStringExtra(TimerBroadcasts.EXTRA_RUN_STATE))
        assertEquals(h.wallEndOf(started), intent.getLongExtra(TimerBroadcasts.EXTRA_END_WALL_MS, -1L))
    }
}
