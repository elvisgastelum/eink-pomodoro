package com.elvisgastelum.einkpomodoro.widget

import com.elvisgastelum.einkpomodoro.domain.clock.Deadline
import com.elvisgastelum.einkpomodoro.domain.clock.FakeClock
import com.elvisgastelum.einkpomodoro.domain.timer.ActiveSession
import com.elvisgastelum.einkpomodoro.domain.timer.Phase
import com.elvisgastelum.einkpomodoro.domain.timer.RunState
import com.elvisgastelum.einkpomodoro.domain.timer.TimerSettings
import com.elvisgastelum.einkpomodoro.domain.timer.TimerState
import org.junit.Assert.assertEquals
import org.junit.Test

class WidgetUiStateTest {

    private val clock = FakeClock()

    private fun session(run: RunState, phase: Phase = Phase.WORK) = ActiveSession(
        uuid = "u",
        phase = phase,
        labelId = null,
        settings = TimerSettings(),
        plannedMs = 25 * 60_000L,
        startWall = clock.wall,
        cycleIndex = 0,
        run = run,
    )

    @Test
    fun noSessionIsIdleWithTheNextPhase() {
        val state = TimerState(nextPhase = Phase.SHORT_BREAK)
        assertEquals(WidgetUiState.Idle(Phase.SHORT_BREAK), WidgetUiState.from(state, clock))
    }

    @Test
    fun runningSessionCarriesItsWallEnd() {
        val run = RunState.Running(Deadline.after(clock, 10 * 60_000L))
        val state = TimerState(session = session(run))
        assertEquals(
            WidgetUiState.Running(Phase.WORK, clock.wall + 10 * 60_000L),
            WidgetUiState.from(state, clock),
        )
    }

    @Test
    fun pausedSessionCarriesItsRemainingTime() {
        val state = TimerState(session = session(RunState.Paused(720_000L), Phase.LONG_BREAK))
        assertEquals(WidgetUiState.Paused(Phase.LONG_BREAK, 720_000L), WidgetUiState.from(state, clock))
    }
}
