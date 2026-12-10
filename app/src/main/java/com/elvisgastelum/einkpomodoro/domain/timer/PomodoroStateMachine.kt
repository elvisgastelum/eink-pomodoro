package com.elvisgastelum.einkpomodoro.domain.timer

import com.elvisgastelum.einkpomodoro.domain.clock.Clock
import com.elvisgastelum.einkpomodoro.domain.clock.Deadline
import java.time.Instant

/**
 * Pure Pomodoro reducer: applies one [TimerCommand] to a [TimerState] and returns the
 * new state plus the finished session record, if any. It holds no state of its own.
 *
 * Boot handling differs by command. A live [TimerCommand.Complete] becomes MISSED only when the
 * boot is known to have changed (both boot counts known and different); an unknown boot count is
 * treated as a live completion. [TimerCommand.Restore] is stricter: past the end, any boot that is
 * not known to be the same (including an unknown count) is MISSED, since a power-off cannot be ruled out.
 *
 * @param clock source of wall, elapsed and boot-count time.
 * @param zoneProvider time zone used to find local midnight.
 * @param newUuid generates the id of each new session.
 */
class PomodoroStateMachine(
    private val clock: Clock,
    private val zoneProvider: ZoneProvider,
    private val newUuid: () -> String = { java.util.UUID.randomUUID().toString() },
) {

    /** Applies [command] to [state]. A rejected command returns [state] unchanged with no record. */
    fun reduce(state: TimerState, command: TimerCommand): TimerOutcome = when (command) {
        is TimerCommand.Start -> start(state, command)
        TimerCommand.Pause -> pause(state)
        TimerCommand.Resume -> resume(state)
        TimerCommand.Skip -> skip(state)
        TimerCommand.RequestReset -> setResetRequested(state, true)
        TimerCommand.CancelReset -> cancelReset(state)
        TimerCommand.ConfirmReset -> confirmReset(state)
        is TimerCommand.Complete -> complete(state, command)
        TimerCommand.Restore -> restore(state)
        TimerCommand.RebaseWallClock -> rebaseWallClock(state)
    }

    private fun today(): Long =
        Instant.ofEpochMilli(clock.wallNow()).atZone(zoneProvider.zone()).toLocalDate().toEpochDay()

    private fun normalize(counter: CycleCounter): CycleCounter {
        val today = today()
        return if (counter.epochDay == today) counter else CycleCounter(today, 0)
    }

    private fun remaining(session: ActiveSession): Long = when (val run = session.run) {
        is RunState.Running -> run.deadline.remaining(clock)
        is RunState.Paused -> run.remainingMs
    }

    private fun focused(session: ActiveSession): Long =
        if (session.phase == Phase.WORK) session.plannedMs - remaining(session) else 0L

    private fun sameBoot(deadline: Deadline): Boolean {
        val current = clock.bootCount()
        return current != Clock.UNKNOWN_BOOT_COUNT &&
            deadline.bootCount != Clock.UNKNOWN_BOOT_COUNT &&
            current == deadline.bootCount
    }

    /** True only when both boot counts are known and differ; an unknown count never proves a reboot. */
    private fun bootKnownToHaveChanged(deadline: Deadline): Boolean {
        val current = clock.bootCount()
        return current != Clock.UNKNOWN_BOOT_COUNT &&
            deadline.bootCount != Clock.UNKNOWN_BOOT_COUNT &&
            current != deadline.bootCount
    }

    private fun begin(state: TimerState, phase: Phase, settings: TimerSettings, labelId: Long?): TimerState {
        val counter = normalize(state.counter)
        val plannedMs = settings.durationOf(phase)
        val session = ActiveSession(
            uuid = newUuid(),
            phase = phase,
            labelId = if (phase == Phase.WORK) labelId else null,
            settings = settings,
            plannedMs = plannedMs,
            startWall = clock.wallNow(),
            cycleIndex = counter.completedWork,
            run = RunState.Running(Deadline.after(clock, plannedMs)),
        )
        return state.copy(counter = counter, session = session)
    }

    private fun record(
        session: ActiveSession,
        status: SessionStatus,
        endWall: Long,
        focusedMs: Long,
    ) = SessionRecord(
        uuid = session.uuid,
        phase = session.phase,
        status = status,
        startWall = session.startWall,
        endWall = endWall,
        plannedMs = session.plannedMs,
        focusedMs = focusedMs,
        cycleIndex = session.cycleIndex,
        labelId = session.labelId,
    )

    private fun reject(state: TimerState, rejection: Rejection) = TimerOutcome(state, null, rejection)

    private fun start(state: TimerState, command: TimerCommand.Start): TimerOutcome {
        if (state.session != null) return reject(state, Rejection.NOT_IDLE)
        val phase = state.nextPhase
        val label = when (val choice = command.label) {
            is LabelChoice.Chosen -> choice.labelId
            LabelChoice.None -> null
            LabelChoice.Default -> command.defaultLabelId
        }
        val chosen = (command.label as? LabelChoice.Chosen)?.labelId
        val lastLabel = if (phase == Phase.WORK && chosen != null) chosen else state.lastLabelId
        val begun = begin(state, phase, command.settings, label).copy(lastLabelId = lastLabel)
        return TimerOutcome(begun)
    }

    private fun pause(state: TimerState): TimerOutcome {
        val session = state.session ?: return reject(state, Rejection.NO_SESSION)
        if (session.run !is RunState.Running) return reject(state, Rejection.NOT_RUNNING)
        val paused = session.copy(run = RunState.Paused(remaining(session)), resetRequested = false)
        return TimerOutcome(state.copy(session = paused))
    }

    private fun resume(state: TimerState): TimerOutcome {
        val session = state.session ?: return reject(state, Rejection.NO_SESSION)
        val run = session.run as? RunState.Paused ?: return reject(state, Rejection.NOT_PAUSED)
        val running = session.copy(
            run = RunState.Running(Deadline.after(clock, run.remainingMs)),
            resetRequested = false,
        )
        return TimerOutcome(state.copy(session = running))
    }

    private fun skip(state: TimerState): TimerOutcome {
        val session = state.session ?: return reject(state, Rejection.NO_SESSION)
        val rec = record(session, SessionStatus.SKIPPED, clock.wallNow(), focused(session))
        val next = if (session.phase == Phase.WORK) Phase.SHORT_BREAK else Phase.WORK
        return TimerOutcome(state.copy(session = null, nextPhase = next), rec)
    }

    private fun setResetRequested(state: TimerState, requested: Boolean): TimerOutcome {
        val session = state.session ?: return reject(state, Rejection.NO_SESSION)
        return TimerOutcome(state.copy(session = session.copy(resetRequested = requested)))
    }

    private fun cancelReset(state: TimerState): TimerOutcome {
        val session = state.session ?: return reject(state, Rejection.NO_SESSION)
        if (!session.resetRequested) return reject(state, Rejection.NO_RESET_REQUESTED)
        return setResetRequested(state, false)
    }

    private fun confirmReset(state: TimerState): TimerOutcome {
        val session = state.session ?: return reject(state, Rejection.NO_SESSION)
        if (!session.resetRequested) return reject(state, Rejection.NO_RESET_REQUESTED)
        val rec = record(session, SessionStatus.RESET, clock.wallNow(), focused(session))
        return TimerOutcome(state.copy(session = null, nextPhase = session.phase), rec)
    }

    private fun complete(state: TimerState, command: TimerCommand.Complete): TimerOutcome {
        val session = state.session ?: return reject(state, Rejection.NO_SESSION)
        val run = session.run as? RunState.Running ?: return reject(state, Rejection.NOT_RUNNING)
        if (run.deadline.remaining(clock) > 0) return reject(state, Rejection.NOT_EXPIRED)
        if (bootKnownToHaveChanged(run.deadline)) return missed(state, session, run.deadline)
        val autoStart = command.serviceAlive && command.settings.autoStart
        return finishCompleted(state, session, command.settings, autoStart, command.defaultLabelId)
    }

    private fun missed(state: TimerState, session: ActiveSession, deadline: Deadline): TimerOutcome {
        val rec = record(session, SessionStatus.MISSED, deadline.wallEndMs, 0L)
        return TimerOutcome(state.copy(session = null, nextPhase = Phase.WORK), rec)
    }

    private fun finishCompleted(
        state: TimerState,
        session: ActiveSession,
        settings: TimerSettings,
        autoStart: Boolean,
        defaultLabelId: Long? = null,
    ): TimerOutcome {
        val rec = record(session, SessionStatus.COMPLETED, clock.wallNow(), focused(session))
        var counter = state.counter
        val next: Phase
        if (session.phase == Phase.WORK) {
            counter = normalize(counter)
            counter = counter.copy(completedWork = counter.completedWork + 1)
            next = if (counter.completedWork % session.settings.longBreakEvery == 0) {
                Phase.LONG_BREAK
            } else {
                Phase.SHORT_BREAK
            }
        } else {
            next = Phase.WORK
        }
        val idle = state.copy(counter = counter, nextPhase = next, session = null)
        val result = if (autoStart) begin(idle, next, settings, defaultLabelId) else idle
        return TimerOutcome(result, rec)
    }

    private fun rebaseWallClock(state: TimerState): TimerOutcome {
        val session = state.session ?: return TimerOutcome(state)
        val run = session.run as? RunState.Running ?: return TimerOutcome(state)
        val rebased = session.copy(run = RunState.Running(run.deadline.rebasedWall(clock)))
        return TimerOutcome(state.copy(session = rebased))
    }

    private fun restore(state: TimerState): TimerOutcome {
        val session = state.session ?: return TimerOutcome(state)
        val run = session.run as? RunState.Running ?: return TimerOutcome(state)
        val remaining = run.deadline.remaining(clock)
        if (remaining > 0) {
            if (sameBoot(run.deadline)) return TimerOutcome(state)
            val anchored = session.copy(run = RunState.Running(Deadline.after(clock, remaining)))
            return TimerOutcome(state.copy(session = anchored))
        }
        return if (sameBoot(run.deadline)) {
            finishCompleted(state, session, session.settings, autoStart = false)
        } else {
            missed(state, session, run.deadline)
        }
    }
}
