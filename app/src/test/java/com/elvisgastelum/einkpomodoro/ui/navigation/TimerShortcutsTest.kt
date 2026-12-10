package com.elvisgastelum.einkpomodoro.ui.navigation

import com.elvisgastelum.einkpomodoro.domain.clock.Deadline
import com.elvisgastelum.einkpomodoro.domain.clock.FakeClock
import com.elvisgastelum.einkpomodoro.domain.timer.ActiveSession
import com.elvisgastelum.einkpomodoro.domain.timer.Phase
import com.elvisgastelum.einkpomodoro.domain.timer.RunState
import com.elvisgastelum.einkpomodoro.domain.timer.TimerSettings
import com.elvisgastelum.einkpomodoro.domain.timer.TimerState
import com.elvisgastelum.einkpomodoro.ui.timer.TimerCommand
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TimerShortcutsTest {

    private val clock = FakeClock()

    private fun session(run: RunState) = ActiveSession(
        uuid = "u1",
        phase = Phase.WORK,
        labelId = null,
        settings = TimerSettings(),
        plannedMs = 25 * 60_000L,
        startWall = 0L,
        cycleIndex = 0,
        run = run,
    )

    private val idle = TimerState()
    private val running get() = TimerState(session = session(RunState.Running(Deadline.after(clock, 60_000L))))
    private val paused = TimerState(session = session(RunState.Paused(60_000L)))

    @Test
    fun startPauseMirrorsTheMainButton() {
        assertEquals(TimerCommand.Start, TimerShortcut.StartPause.commandFor(idle))
        assertEquals(TimerCommand.Pause, TimerShortcut.StartPause.commandFor(running))
        assertEquals(TimerCommand.Resume, TimerShortcut.StartPause.commandFor(paused))
    }

    @Test
    fun skipNeedsASession() {
        assertNull(TimerShortcut.Skip.commandFor(idle))
        assertEquals(TimerCommand.Skip, TimerShortcut.Skip.commandFor(running))
        assertEquals(TimerCommand.Skip, TimerShortcut.Skip.commandFor(paused))
    }

    @Test
    fun requestThenTakeReturnsItAndClears() {
        val shortcuts = TimerShortcuts()
        shortcuts.request(TimerShortcut.Skip)
        assertEquals(TimerShortcut.Skip, shortcuts.pending)
        assertEquals(TimerShortcut.Skip, shortcuts.take())
        assertNull(shortcuts.pending)
    }

    @Test
    fun aNewerRequestReplacesTheOlderOne() {
        val shortcuts = TimerShortcuts()
        shortcuts.request(TimerShortcut.Skip)
        shortcuts.request(TimerShortcut.StartPause)
        assertEquals(TimerShortcut.StartPause, shortcuts.take())
        assertNull(shortcuts.take())
    }

    @Test
    fun requestCountGrowsOnEveryRequestAndTakeLeavesItAlone() {
        val shortcuts = TimerShortcuts()
        assertEquals(0, shortcuts.requestCount)
        shortcuts.request(TimerShortcut.StartPause)
        assertEquals(1, shortcuts.requestCount)
        shortcuts.request(TimerShortcut.StartPause)
        assertEquals(2, shortcuts.requestCount)
        shortcuts.take()
        assertEquals(2, shortcuts.requestCount)
    }

    @Test
    fun takeOnEmptyReturnsNull() {
        assertNull(TimerShortcuts().take())
    }
}
