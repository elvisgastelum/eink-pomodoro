package com.elvisgastelum.einkpomodoro.domain.timer

import com.elvisgastelum.einkpomodoro.domain.clock.FakeClock
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PomodoroStateMachineTest {

    private val zone = ZoneId.of("America/Mexico_City")
    private val min = 60_000L
    private val clock = FakeClock()
    private var uuidCounter = 0
    private val machine = PomodoroStateMachine(
        clock = clock,
        zoneProvider = { zone },
        newUuid = { "uuid-${++uuidCounter}" },
    )
    private val defaults = TimerSettings()

    private fun start(
        state: TimerState,
        settings: TimerSettings = defaults,
        label: LabelChoice = LabelChoice.Default,
        defaultLabelId: Long? = null,
    ): TimerState {
        val out = machine.reduce(state, TimerCommand.Start(settings, label, defaultLabelId))
        assertTrue(out.accepted)
        return out.state
    }

    private fun complete(
        state: TimerState,
        settings: TimerSettings = defaults,
        serviceAlive: Boolean = true,
        defaultLabelId: Long? = null,
    ): TimerOutcome {
        val session = state.session!!
        val remaining = when (val run = session.run) {
            is RunState.Running -> run.deadline.remaining(clock)
            is RunState.Paused -> run.remainingMs
        }
        clock.advanceBy(remaining)
        return machine.reduce(state, TimerCommand.Complete(settings, serviceAlive, defaultLabelId))
    }

    /** Runs a full work session to completion and returns the idle (or auto-started) state. */
    private fun finishWork(state: TimerState, settings: TimerSettings = defaults): TimerState {
        val started = if (state.session == null) start(state, settings) else state
        return complete(started, settings, serviceAlive = false).state
    }

    private fun finishBreak(state: TimerState, settings: TimerSettings = defaults): TimerState =
        complete(start(state, settings), settings, serviceAlive = false).state

    // ---- Rule 1 ----

    @Test
    fun rule1_pomodoroCountsOnlyCompletedWork() {
        val work = start(TimerState(), label = LabelChoice.Chosen(3L))
        val done = complete(work)
        val workRecord = done.record!!
        assertEquals(SessionStatus.COMPLETED, workRecord.status)
        assertEquals(Phase.WORK, workRecord.phase)
        assertTrue(workRecord.countsAsPomodoro)

        val breakDone = complete(start(done.state.copy(session = null))).record!!
        assertEquals(Phase.SHORT_BREAK, breakDone.phase)
        assertEquals(SessionStatus.COMPLETED, breakDone.status)
        assertFalse(breakDone.countsAsPomodoro)

        val skipped = machine.reduce(start(TimerState()), TimerCommand.Skip).record!!
        assertEquals(SessionStatus.SKIPPED, skipped.status)
        assertFalse(skipped.countsAsPomodoro)

        val reset = start(TimerState())
        val r1 = machine.reduce(reset, TimerCommand.RequestReset).state
        val resetRec = machine.reduce(r1, TimerCommand.ConfirmReset).record!!
        assertEquals(SessionStatus.RESET, resetRec.status)
        assertFalse(resetRec.countsAsPomodoro)
    }

    @Test
    fun rule1_skipWorkRecordsExactPartialFocusExcludingPauses() {
        val startWall = clock.wall
        var state = start(TimerState(), label = LabelChoice.Chosen(7L))
        clock.advanceBy(7 * min + 30_000L)
        state = machine.reduce(state, TimerCommand.Pause).state
        clock.advanceBy(10 * min)
        state = machine.reduce(state, TimerCommand.Resume).state
        clock.advanceBy(min + 15_000L)
        val out = machine.reduce(state, TimerCommand.Skip)
        val rec = out.record!!
        assertEquals("uuid-1", rec.uuid)
        assertEquals(SessionStatus.SKIPPED, rec.status)
        assertEquals(Phase.WORK, rec.phase)
        assertEquals(450_000L + 75_000L, rec.focusedMs)
        assertEquals(25 * min, rec.plannedMs)
        assertEquals(7L, rec.labelId)
        assertEquals(0, rec.cycleIndex)
        assertEquals(startWall, rec.startWall)
        assertEquals(clock.wall, rec.endWall)
        assertNull(out.state.session)
        assertEquals(Phase.SHORT_BREAK, out.state.nextPhase)
        assertEquals(0, out.state.counter.completedWork)
    }

    @Test
    fun rule1_resetWorkRecordsExactPartialFocus() {
        var state = start(TimerState(), label = LabelChoice.Chosen(2L))
        clock.advanceBy(7 * min + 30_000L)
        state = machine.reduce(state, TimerCommand.Pause).state
        clock.advanceBy(10 * min)
        state = machine.reduce(state, TimerCommand.Resume).state
        clock.advanceBy(min + 15_000L)
        state = machine.reduce(state, TimerCommand.RequestReset).state
        val out = machine.reduce(state, TimerCommand.ConfirmReset)
        val rec = out.record!!
        assertEquals(SessionStatus.RESET, rec.status)
        assertEquals(Phase.WORK, rec.phase)
        assertEquals(450_000L + 75_000L, rec.focusedMs)
        assertEquals(25 * min, rec.plannedMs)
        assertEquals(2L, rec.labelId)
        assertEquals(clock.wall, rec.endWall)
        assertNull(out.state.session)
        assertEquals(Phase.WORK, out.state.nextPhase)
        assertEquals(0, out.state.counter.completedWork)
    }

    @Test
    fun rule1_breakRecordsHaveZeroFocusAndNoLabel() {
        val afterWork = finishWork(TimerState(), defaults)
        var state = start(afterWork, label = LabelChoice.Chosen(99L))
        clock.advanceBy(2 * min)
        val out = machine.reduce(state, TimerCommand.Skip)
        val rec = out.record!!
        assertEquals(Phase.SHORT_BREAK, rec.phase)
        assertEquals(0L, rec.focusedMs)
        assertNull(rec.labelId)
        assertEquals(5 * min, rec.plannedMs)
        assertEquals(1, rec.cycleIndex)
        assertEquals(Phase.WORK, out.state.nextPhase)
        assertEquals(1, out.state.counter.completedWork)
    }

    // ---- Rule 2 ----

    @Test
    fun rule2_longBreakEveryNCompletedWork() {
        for (n in listOf(4, 2)) {
            val settings = TimerSettings(longBreakEvery = n)
            var state = TimerState()
            for (i in 1..n) {
                state = finishWork(state, settings)
                assertEquals(i, state.counter.completedWork)
                if (i < n) {
                    assertEquals(Phase.SHORT_BREAK, state.nextPhase)
                    state = finishBreak(state, settings)
                    assertEquals(Phase.WORK, state.nextPhase)
                    assertEquals(i, state.counter.completedWork)
                } else {
                    assertEquals(Phase.LONG_BREAK, state.nextPhase)
                }
            }
            val longBreak = complete(start(state, settings), settings, serviceAlive = false).record!!
            assertEquals(Phase.LONG_BREAK, longBreak.phase)
            assertEquals(15 * min, longBreak.plannedMs)
            assertEquals(n, longBreak.cycleIndex)
        }
    }

    @Test
    fun rule2_skippedAndResetWorkDoNotAdvanceCounter() {
        var state = finishWork(TimerState())
        state = finishBreak(state)
        assertEquals(1, state.counter.completedWork)

        state = start(state)
        clock.advanceBy(min)
        state = machine.reduce(state, TimerCommand.Skip).state
        assertEquals(1, state.counter.completedWork)
        assertEquals(Phase.SHORT_BREAK, state.nextPhase)

        state = finishBreak(state)
        state = start(state)
        state = machine.reduce(state, TimerCommand.RequestReset).state
        state = machine.reduce(state, TimerCommand.ConfirmReset).state
        assertEquals(1, state.counter.completedWork)
        assertEquals(Phase.WORK, state.nextPhase)
    }

    @Test
    fun rule2_counterResetsAtLocalMidnight() {
        clock.wall = LocalDateTime.of(2024, 3, 10, 23, 0).atZone(zone).toInstant().toEpochMilli()
        var state = finishWork(TimerState())
        val epochDayBefore = state.counter.epochDay
        assertEquals(1, state.counter.completedWork)
        state = finishBreak(state)
        // Now 23:30 local; the next work session ends after midnight.
        state = start(state)
        assertEquals(1, state.session!!.cycleIndex)
        clock.advanceBy(10 * min)
        // Skip before midnight keeps the counter; now start again and cross midnight.
        state = machine.reduce(state, TimerCommand.Skip).state
        state = finishBreak(state)
        clock.wall = LocalDateTime.of(2024, 3, 10, 23, 50).atZone(zone).toInstant().toEpochMilli()
        state = start(state)
        val out = complete(state)
        assertEquals(SessionStatus.COMPLETED, out.record!!.status)
        assertEquals(epochDayBefore + 1, out.state.counter.epochDay)
        assertEquals(1, out.state.counter.completedWork)
        // A session started on the new day sees cycleIndex 1 (not 2).
        assertEquals(1, start(finishBreak(out.state)).session!!.cycleIndex)
    }

    @Test
    fun rule2_counterResetsAtMidnightWhenNextWorkStartsNextDay() {
        clock.wall = LocalDateTime.of(2024, 3, 10, 22, 0).atZone(zone).toInstant().toEpochMilli()
        val settings = TimerSettings(longBreakEvery = 4)
        var state = TimerState()
        repeat(3) {
            state = finishWork(state, settings)
            state = finishBreak(state, settings)
        }
        assertEquals(3, state.counter.completedWork)
        // Idle past local midnight.
        clock.wall = LocalDateTime.of(2024, 3, 11, 0, 30).atZone(zone).toInstant().toEpochMilli()
        state = start(state, settings)
        assertEquals(0, state.session!!.cycleIndex)
        val out = complete(state, settings, serviceAlive = false)
        assertEquals(1, out.state.counter.completedWork)
        assertEquals(Phase.SHORT_BREAK, out.state.nextPhase)
    }

    // ---- Rule 3 ----

    @Test
    fun rule3_restoreAfterPowerOffPastEndProducesSingleMissed() {
        val settings = TimerSettings(autoStart = true)
        val state = start(TimerState(), settings, label = LabelChoice.Chosen(4L))
        val startWall = state.session!!.startWall
        val endWall = (state.session!!.run as RunState.Running).deadline.wallEndMs
        clock.advanceBy(5 * min)
        clock.reboot(offMs = 60 * min)
        val out = machine.reduce(state, TimerCommand.Restore)
        val rec = out.record!!
        assertEquals(SessionStatus.MISSED, rec.status)
        assertEquals(Phase.WORK, rec.phase)
        assertEquals(0L, rec.focusedMs)
        assertEquals(25 * min, rec.plannedMs)
        assertEquals(4L, rec.labelId)
        assertEquals(0, rec.cycleIndex)
        assertEquals(startWall, rec.startWall)
        assertEquals(endWall, rec.endWall)
        assertNull(out.state.session)
        assertEquals(Phase.WORK, out.state.nextPhase)
        assertEquals(0, out.state.counter.completedWork)

        val again = machine.reduce(out.state, TimerCommand.Restore)
        assertTrue(again.accepted)
        assertNull(again.record)
        assertEquals(out.state, again.state)
    }

    @Test
    fun rule3_restoreAfterPowerOffBeforeEndKeepsRunning() {
        val state = start(TimerState())
        clock.advanceBy(5 * min)
        clock.reboot(offMs = 10 * min)
        val out = machine.reduce(state, TimerCommand.Restore)
        assertTrue(out.accepted)
        assertNull(out.record)
        val run = out.state.session!!.run as RunState.Running
        assertEquals(10 * min, run.deadline.remaining(clock))
        // Re-anchored: completing later counts as a normal completion.
        clock.advanceBy(10 * min)
        val done = machine.reduce(out.state, TimerCommand.Complete(defaults, serviceAlive = false))
        assertEquals(SessionStatus.COMPLETED, done.record!!.status)
        assertEquals(25 * min, done.record!!.focusedMs)
    }

    @Test
    fun rule3_restoreSameBootExpiredCompletesWithoutAutoStart() {
        val settings = TimerSettings(autoStart = true)
        val state = start(TimerState(), settings)
        clock.advanceBy(26 * min)
        val out = machine.reduce(state, TimerCommand.Restore)
        assertEquals(SessionStatus.COMPLETED, out.record!!.status)
        assertEquals(25 * min, out.record!!.focusedMs)
        assertNull(out.state.session)
        assertEquals(Phase.SHORT_BREAK, out.state.nextPhase)
        assertEquals(1, out.state.counter.completedWork)
    }

    @Test
    fun rule3_completeAcrossRebootIsMissed() {
        val state = start(TimerState())
        clock.reboot(offMs = 30 * min)
        val out = machine.reduce(state, TimerCommand.Complete(TimerSettings(autoStart = true), serviceAlive = true))
        assertEquals(SessionStatus.MISSED, out.record!!.status)
        assertEquals(0L, out.record!!.focusedMs)
        assertNull(out.state.session)
        assertEquals(Phase.WORK, out.state.nextPhase)
    }

    @Test
    fun rule3_completeWithUnknownBootCountIsCompleted() {
        clock.boots = -1
        val settings = TimerSettings(autoStart = true)
        val state = start(TimerState(), settings)
        val out = complete(state, settings, serviceAlive = true)
        assertEquals(SessionStatus.COMPLETED, out.record!!.status)
        assertEquals(1, out.state.counter.completedWork)
        assertEquals(Phase.SHORT_BREAK, out.state.session!!.phase)
    }

    @Test
    fun rule3_restoreWithUnknownBootCountPastEndIsMissed() {
        clock.boots = -1
        val state = start(TimerState())
        clock.advanceBy(26 * min)
        val out = machine.reduce(state, TimerCommand.Restore)
        assertEquals(SessionStatus.MISSED, out.record!!.status)
        assertNull(out.state.session)
        assertEquals(0, out.state.counter.completedWork)
    }

    // ---- Rule 4 ----

    @Test
    fun rule4_autoStartsOnlyWhenServiceAliveAndAutoStartOn() {
        for (alive in listOf(true, false)) {
            for (auto in listOf(true, false)) {
                val settings = TimerSettings(autoStart = auto)
                val state = start(TimerState(), TimerSettings())
                val out = complete(state, settings, serviceAlive = alive)
                assertEquals(SessionStatus.COMPLETED, out.record!!.status)
                if (alive && auto) {
                    val next = out.state.session!!
                    assertEquals(Phase.SHORT_BREAK, next.phase)
                    assertEquals(5 * min, next.plannedMs)
                    assertEquals(1, next.cycleIndex)
                    assertTrue(next.run is RunState.Running)
                } else {
                    assertNull(out.state.session)
                }
                assertEquals(Phase.SHORT_BREAK, out.state.nextPhase)
                assertEquals(1, out.state.counter.completedWork)
            }
        }
    }

    // ---- Rule 5 ----

    @Test
    fun rule5_settingsSnapshotAtStartAppliesFromNextSession() {
        val old = TimerSettings(workMs = 25 * min, longBreakEvery = 2)
        val changed = TimerSettings(workMs = 30 * min, longBreakEvery = 3, longBreakMs = 20 * min)
        var state = finishWork(TimerState(), old)
        state = finishBreak(state, old)

        state = start(state, old)
        assertEquals(25 * min, state.session!!.plannedMs)
        val out = complete(state, changed, serviceAlive = false)
        assertEquals(25 * min, out.record!!.plannedMs)
        assertEquals(Phase.LONG_BREAK, out.state.nextPhase)

        val longBreak = start(out.state, changed)
        assertEquals(20 * min, longBreak.session!!.plannedMs)
        var next = complete(longBreak, changed, serviceAlive = false).state
        next = start(next, changed)
        assertEquals(30 * min, next.session!!.plannedMs)
        val third = complete(next, changed, serviceAlive = false)
        assertEquals(30 * min, third.record!!.plannedMs)
        // Counter is 3 and the new snapshot says N=3, so the break is long.
        assertEquals(3, third.state.counter.completedWork)
        assertEquals(Phase.LONG_BREAK, third.state.nextPhase)
    }

    @Test
    fun rule5_autoStartedSessionTakesFreshSettings() {
        val fresh = TimerSettings(autoStart = true, shortBreakMs = 7 * min)
        val state = start(TimerState(), TimerSettings())
        val next = complete(state, fresh, serviceAlive = true).state.session!!
        assertEquals(7 * min, next.plannedMs)
        assertEquals(fresh, next.settings)
    }

    // ---- Rule 6 ----

    @Test
    fun rule6_pausedStatePersistsIndefinitely() {
        var state = start(TimerState())
        clock.advanceBy(10 * min)
        state = machine.reduce(state, TimerCommand.Pause).state
        val remaining = (state.session!!.run as RunState.Paused).remainingMs
        assertEquals(15 * min, remaining)

        clock.advanceBy(30L * 24 * 60 * min)
        clock.reboot(offMs = 5 * min)
        val restored = machine.reduce(state, TimerCommand.Restore)
        assertTrue(restored.accepted)
        assertNull(restored.record)
        assertEquals(state, restored.state)

        val complete = machine.reduce(state, TimerCommand.Complete(defaults, serviceAlive = true))
        assertEquals(Rejection.NOT_RUNNING, complete.rejection)
        assertNull(complete.record)
        assertEquals(state, complete.state)

        val resumed = machine.reduce(state, TimerCommand.Resume).state
        val run = resumed.session!!.run as RunState.Running
        assertEquals(remaining, run.deadline.remaining(clock))
    }

    @Test
    fun rule6_chosenLabelIsRecordedAndRemembered() {
        val state = start(TimerState(), label = LabelChoice.Chosen(5L), defaultLabelId = 9L)
        assertEquals(5L, state.session!!.labelId)
        assertEquals(5L, state.lastLabelId)
    }

    @Test
    fun rule6_defaultChoiceUsesDefaultLabelId() {
        val state = start(TimerState(), defaultLabelId = 5L)
        assertEquals(5L, state.session!!.labelId)
    }

    @Test
    fun rule6_defaultChoiceWithoutDefaultHasNoLabelEvenWhenStateRemembersOne() {
        val state = start(TimerState(lastLabelId = 5L), defaultLabelId = null)
        assertNull(state.session!!.labelId)
    }

    @Test
    fun rule6_noneChoiceRecordsNoLabelEvenWithDefaultAndRememberedLabel() {
        val state = start(TimerState(lastLabelId = 5L), label = LabelChoice.None, defaultLabelId = 6L)
        assertNull(state.session!!.labelId)
    }

    @Test
    fun rule6_noneAndDefaultChoicesDoNotChangeLastLabelId() {
        assertEquals(5L, start(TimerState(lastLabelId = 5L), label = LabelChoice.None, defaultLabelId = 6L).lastLabelId)
        assertEquals(5L, start(TimerState(lastLabelId = 5L), defaultLabelId = 6L).lastLabelId)
    }

    @Test
    fun rule6_autoStartedWorkTakesCompleteDefaultLabelId() {
        val auto = TimerSettings(autoStart = true, longBreakEvery = 1)
        var s = start(TimerState(), auto, label = LabelChoice.Chosen(8L))
        s = complete(s, auto, serviceAlive = true, defaultLabelId = 8L).state // auto-starts long break
        assertEquals(Phase.LONG_BREAK, s.session!!.phase)
        assertNull(s.session!!.labelId)
        s = complete(s, auto, serviceAlive = true, defaultLabelId = 8L).state // auto-starts work
        assertEquals(Phase.WORK, s.session!!.phase)
        assertEquals(8L, s.session!!.labelId)
    }

    @Test
    fun rule6_autoStartedWorkWithoutDefaultHasNoLabel() {
        val auto = TimerSettings(autoStart = true, longBreakEvery = 1)
        var s = start(TimerState(lastLabelId = 8L), auto, label = LabelChoice.Chosen(8L))
        s = complete(s, auto, serviceAlive = true).state
        s = complete(s, auto, serviceAlive = true).state
        assertEquals(Phase.WORK, s.session!!.phase)
        assertNull(s.session!!.labelId)
    }

    // ---- Rule 7 ----

    @Test
    fun rule7_confirmResetWithoutRequestIsRejected() {
        val state = start(TimerState())
        val out = machine.reduce(state, TimerCommand.ConfirmReset)
        assertEquals(Rejection.NO_RESET_REQUESTED, out.rejection)
        assertFalse(out.accepted)
        assertNull(out.record)
        assertEquals(state, out.state)
    }

    @Test
    fun rule7_requestThenConfirmRecordsReset() {
        var state = start(TimerState(), label = LabelChoice.Chosen(1L))
        clock.advanceBy(3 * min)
        state = machine.reduce(state, TimerCommand.RequestReset).state
        assertTrue(state.session!!.resetRequested)
        val out = machine.reduce(state, TimerCommand.ConfirmReset)
        val rec = out.record!!
        assertEquals(SessionStatus.RESET, rec.status)
        assertEquals(3 * min, rec.focusedMs)
        assertEquals(clock.wall, rec.endWall)
        assertNull(out.state.session)
    }

    @Test
    fun rule7_cancelResetKeepsSession() {
        var state = start(TimerState())
        state = machine.reduce(state, TimerCommand.RequestReset).state
        val out = machine.reduce(state, TimerCommand.CancelReset)
        assertTrue(out.accepted)
        assertNull(out.record)
        assertFalse(out.state.session!!.resetRequested)
        assertNotNull(out.state.session)
        val again = machine.reduce(out.state, TimerCommand.CancelReset)
        assertEquals(Rejection.NO_RESET_REQUESTED, again.rejection)
    }

    @Test
    fun rule7_pauseOrResumeClearsResetRequest() {
        val running = start(TimerState())
        val requested = machine.reduce(running, TimerCommand.RequestReset).state
        val paused = machine.reduce(requested, TimerCommand.Pause).state
        val afterPause = machine.reduce(paused, TimerCommand.ConfirmReset)
        assertEquals(Rejection.NO_RESET_REQUESTED, afterPause.rejection)
        assertNull(afterPause.record)

        val pausedRequested = machine.reduce(paused, TimerCommand.RequestReset).state
        val resumed = machine.reduce(pausedRequested, TimerCommand.Resume).state
        val afterResume = machine.reduce(resumed, TimerCommand.ConfirmReset)
        assertEquals(Rejection.NO_RESET_REQUESTED, afterResume.rejection)
        assertNull(afterResume.record)
    }

    // ---- Rejections ----

    @Test
    fun rejectionStartWhileRunningIsNotIdle() {
        val state = start(TimerState())
        val out = machine.reduce(state, TimerCommand.Start(defaults))
        assertEquals(Rejection.NOT_IDLE, out.rejection)
        assertEquals(state, out.state)
        assertNull(out.record)
    }

    @Test
    fun rejectionCompleteBeforeEndIsNotExpired() {
        val state = start(TimerState())
        clock.advanceBy(min)
        val out = machine.reduce(state, TimerCommand.Complete(defaults, serviceAlive = true))
        assertEquals(Rejection.NOT_EXPIRED, out.rejection)
        assertEquals(state, out.state)
        assertNull(out.record)
    }

    @Test
    fun rejectionCommandsWithoutSession() {
        val idle = TimerState()
        assertEquals(Rejection.NO_SESSION, machine.reduce(idle, TimerCommand.Pause).rejection)
        assertEquals(Rejection.NO_SESSION, machine.reduce(idle, TimerCommand.Resume).rejection)
        assertEquals(Rejection.NO_SESSION, machine.reduce(idle, TimerCommand.Skip).rejection)
        assertEquals(Rejection.NO_SESSION, machine.reduce(idle, TimerCommand.RequestReset).rejection)
        assertEquals(Rejection.NO_SESSION, machine.reduce(idle, TimerCommand.CancelReset).rejection)
        assertEquals(Rejection.NO_SESSION, machine.reduce(idle, TimerCommand.ConfirmReset).rejection)
        assertEquals(
            Rejection.NO_SESSION,
            machine.reduce(idle, TimerCommand.Complete(defaults, true)).rejection,
        )
    }

    @Test
    fun rejectionPauseAndResumeWrongState() {
        val running = start(TimerState())
        assertEquals(Rejection.NOT_PAUSED, machine.reduce(running, TimerCommand.Resume).rejection)
        val paused = machine.reduce(running, TimerCommand.Pause).state
        assertEquals(Rejection.NOT_RUNNING, machine.reduce(paused, TimerCommand.Pause).rejection)
    }

    // ---- RebaseWallClock ----

    private fun runningDeadline(state: TimerState) = (state.session!!.run as RunState.Running).deadline

    private fun assertRebased(jumpMs: Long) {
        val running = start(TimerState())
        clock.advanceBy(5 * min)
        clock.jumpWallBy(jumpMs)
        val before = runningDeadline(running)
        val remainingBefore = before.remaining(clock)
        val out = machine.reduce(running, TimerCommand.RebaseWallClock)
        assertTrue(out.accepted)
        assertNull(out.record)
        val after = runningDeadline(out.state)
        assertEquals(clock.wall + remainingBefore, after.wallEndMs)
        assertEquals(remainingBefore, after.remaining(clock))
        assertEquals(before.copy(wallEndMs = after.wallEndMs), after)
        val expected = running.copy(session = running.session!!.copy(run = RunState.Running(after)))
        assertEquals(expected, out.state)
    }

    @Test
    fun rebaseWallClock_clockMovedForwardCorrectsWallEnd() = assertRebased(3_600_000L)

    @Test
    fun rebaseWallClock_clockMovedBackwardCorrectsWallEnd() = assertRebased(-3_600_000L)

    @Test
    fun rebaseWallClock_pausedIsUnchanged() {
        val paused = machine.reduce(start(TimerState()), TimerCommand.Pause).state
        clock.jumpWallBy(3_600_000L)
        val out = machine.reduce(paused, TimerCommand.RebaseWallClock)
        assertTrue(out.accepted)
        assertNull(out.record)
        assertEquals(paused, out.state)
    }

    @Test
    fun rebaseWallClock_idleIsUnchanged() {
        val idle = TimerState()
        val out = machine.reduce(idle, TimerCommand.RebaseWallClock)
        assertTrue(out.accepted)
        assertNull(out.record)
        assertEquals(idle, out.state)
    }

    @Test
    fun rebaseWallClock_keepsResetRequestedOnRunning() {
        val requested = machine.reduce(start(TimerState()), TimerCommand.RequestReset).state
        clock.jumpWallBy(-60_000L)
        val out = machine.reduce(requested, TimerCommand.RebaseWallClock)
        assertTrue(out.state.session!!.resetRequested)
    }
}
