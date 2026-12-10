package com.elvisgastelum.einkpomodoro.service

import androidx.annotation.VisibleForTesting
import com.elvisgastelum.einkpomodoro.data.timer.TimerRepository
import com.elvisgastelum.einkpomodoro.domain.clock.Clock
import com.elvisgastelum.einkpomodoro.domain.timer.LabelChoice
import com.elvisgastelum.einkpomodoro.domain.timer.RunState
import com.elvisgastelum.einkpomodoro.domain.timer.SessionRecord
import com.elvisgastelum.einkpomodoro.domain.timer.TimerOutcome
import com.elvisgastelum.einkpomodoro.domain.timer.TimerState
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** What happened to the timer; travels as [TimerBroadcasts.EXTRA_EVENT]. */
enum class TimerEvent {
    /** A session started. */
    START,

    /** The running session paused. */
    PAUSE,

    /** The paused session resumed. */
    RESUME,

    /** The session was skipped. */
    SKIP,

    /** The session was reset. */
    RESET,

    /** The session reached its end (completed or missed). */
    END,

    /** No command: the stored state was re-applied after an outside change (boot, process restart, clock change). */
    SYNC,
}

/** A request carried out by [TimerEngine.execute]. */
sealed interface TimerAction {

    /** The event this action reports when accepted. */
    val event: TimerEvent

    /** Start the next phase; [label] says how work picks its label ([LabelChoice.Default] uses the last-used one). */
    data class Start(val label: LabelChoice = LabelChoice.Default) : TimerAction {
        override val event: TimerEvent get() = TimerEvent.START
    }

    /** Pause the running session. */
    data object Pause : TimerAction {
        override val event: TimerEvent get() = TimerEvent.PAUSE
    }

    /** Resume the paused session. */
    data object Resume : TimerAction {
        override val event: TimerEvent get() = TimerEvent.RESUME
    }

    /** Skip the session. */
    data object Skip : TimerAction {
        override val event: TimerEvent get() = TimerEvent.SKIP
    }

    /** Reset the session: requests the reset when needed, then confirms it. */
    data object Reset : TimerAction {
        override val event: TimerEvent get() = TimerEvent.RESET
    }

    /** The alarm fired: complete the session, auto-starting the next one only while the service is alive. */
    data object Complete : TimerAction {
        override val event: TimerEvent get() = TimerEvent.END
    }

    /** Re-apply the stored state: alarm, notification and a [TimerEvent.SYNC] broadcast. */
    data object Sync : TimerAction {
        override val event: TimerEvent get() = TimerEvent.SYNC
    }

    /**
     * Reconcile the stored state after the process restarted ([TimerRepository.restore]), then
     * re-apply it like [Sync]. A session past its end is recorded (MISSED unless the boot is known to
     * be the same, then COMPLETED with no auto-start) and reported as [TimerEvent.END]; otherwise
     * the stored state, running or paused, is kept and reported as [TimerEvent.SYNC].
     */
    data object Restore : TimerAction {
        override val event: TimerEvent get() = TimerEvent.SYNC
    }
}

/**
 * The result of one [TimerAction].
 *
 * @property event the action's event.
 * @property accepted false when the timer refused the command; nothing was then broadcast. Only a
 *   refused [TimerAction.Complete] touches the alarm: it re-syncs it, re-arming at the unchanged wall
 *   end while running and cancelling it when idle or paused.
 * @property before the stored state before the action.
 * @property after the stored state after the action.
 * @property record the session the action ended, if any.
 */
data class TimerTransition(
    val event: TimerEvent,
    val accepted: Boolean,
    val before: TimerState,
    val after: TimerState,
    val record: SessionRecord? = null,
)

/** The live [TimerService], which shows each transition in the foreground. */
internal fun interface TimerForegroundHost {

    /** Shows [transition]; [startId] is the service start that caused it, or [TimerEngine.NO_START_ID]. */
    suspend fun render(transition: TimerTransition, startId: Int)
}

/**
 * Runs timer actions and their side effects as one serialized step: the [TimerRepository]
 * command, the exact alarm, the broadcasts and, while [TimerService] is alive, its notification.
 *
 * One instance exists per process (see [timerEngine]); its lock orders the service's commands and
 * the alarm receiver's completions, so side effects always follow the stored state in order.
 *
 * @property clock the clock the timer runs on.
 */
class TimerEngine(
    private val repository: TimerRepository,
    val clock: Clock,
    private val alarms: TimerAlarmScheduler,
    private val broadcasts: TimerBroadcaster,
) {

    private val mutex = Mutex()

    private val host = AtomicReference<TimerForegroundHost?>(null)

    /** True while [TimerService] is alive to run an auto-started next session. */
    val isServiceAlive: Boolean get() = host.get() != null

    /**
     * Applies [action]. When accepted, it re-arms or cancels the alarm from the new state, sends
     * [TimerBroadcasts.ACTION_SESSION_ENDED] if a session ended, then
     * [TimerBroadcasts.ACTION_TIMER_STATE_CHANGED]. A rejected command changes nothing and
     * broadcasts nothing. A [TimerAction.Complete] that arrives before the deadline (the wall clock
     * moved forward) re-anchors the wall end and re-arms the alarm; when that moved the end, it is
     * reported as an accepted [TimerEvent.SYNC], so the notification and widgets show the new end.
     * The live service then renders the result.
     *
     * @param startId the [TimerService] start that sent [action], passed to the service's render.
     */
    suspend fun execute(action: TimerAction, startId: Int = NO_START_ID): TimerTransition = mutex.withLock {
        val before = repository.state.first()
        val transition = when (action) {
            is TimerAction.Start -> transition(action, before, repository.start(action.label))
            TimerAction.Pause -> transition(action, before, repository.pause())
            TimerAction.Resume -> transition(action, before, repository.resume())
            TimerAction.Skip -> transition(action, before, repository.skip())
            TimerAction.Reset -> transition(action, before, reset(before))
            TimerAction.Complete -> complete(before)
            TimerAction.Sync -> TimerTransition(action.event, accepted = true, before = before, after = before)
            TimerAction.Restore -> restore(before)
        }
        if (transition.accepted) {
            alarms.sync(transition.after)
            transition.record?.let { broadcasts.sessionEnded(it, nextStarted = transition.after.session != null) }
            broadcasts.stateChanged(transition.event, transition.after)
        }
        host.get()?.render(transition, startId)
        transition
    }

    private fun transition(action: TimerAction, before: TimerState, outcome: TimerOutcome) =
        TimerTransition(action.event, outcome.accepted, before, outcome.state, outcome.record)

    private suspend fun reset(before: TimerState): TimerOutcome {
        if (before.session?.resetRequested == false) {
            val requested = repository.requestReset()
            if (!requested.accepted) return requested
        }
        return repository.confirmReset()
    }

    private suspend fun complete(before: TimerState): TimerTransition {
        val outcome = repository.complete(serviceAlive = isServiceAlive)
        if (outcome.accepted) return TimerTransition(TimerEvent.END, true, before, outcome.state, outcome.record)
        // An early or stale alarm, e.g. after the wall clock moved forward: re-anchor the wall end on
        // the elapsed base and re-arm, so the alarm cannot fire again at once. Idle or paused: cancels.
        val rebased = repository.rebaseWallClock().state
        if (wallEndOf(rebased) != wallEndOf(before)) {
            // The end moved: execute re-arms, broadcasts and re-posts it like a sync.
            return TimerTransition(TimerEvent.SYNC, true, before, rebased)
        }
        alarms.sync(rebased)
        return TimerTransition(TimerEvent.END, false, before, rebased)
    }

    private suspend fun restore(before: TimerState): TimerTransition {
        val outcome = repository.restore()
        val event = if (outcome.record != null) TimerEvent.END else TimerAction.Restore.event
        return TimerTransition(event, outcome.accepted, before, outcome.state, outcome.record)
    }

    private fun wallEndOf(state: TimerState): Long? =
        (state.session?.run as? RunState.Running)?.deadline?.wallEndMs

    /** Lets the live [host] render transitions and marks the service alive. */
    internal fun attach(host: TimerForegroundHost) {
        this.host.set(host)
    }

    /** Removes [host] if it is the attached one. */
    internal fun detach(host: TimerForegroundHost) {
        this.host.compareAndSet(host, null)
    }

    /** Suspends until every action already queued on the engine, render included, has finished. */
    @VisibleForTesting
    internal suspend fun awaitIdle() {
        mutex.withLock { }
    }

    companion object {
        /** The action did not come from a service start. */
        const val NO_START_ID = -1
    }
}
