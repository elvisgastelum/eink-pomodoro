package com.elvisgastelum.einkpomodoro.service

import android.content.Context
import android.content.Intent
import com.elvisgastelum.einkpomodoro.domain.clock.Clock
import com.elvisgastelum.einkpomodoro.domain.timer.SessionRecord
import com.elvisgastelum.einkpomodoro.domain.timer.SessionStatus
import com.elvisgastelum.einkpomodoro.domain.timer.TimerState
import com.elvisgastelum.einkpomodoro.notification.OngoingNotificationState

/**
 * The broadcast contract of the timer. Both broadcasts are explicit to this app's package
 * ([Intent.setPackage]), so manifest receivers in the app (alerts, widget) receive them and no
 * other app does. Enum values travel as their [Enum.name].
 *
 * [ACTION_TIMER_STATE_CHANGED] is sent after every accepted [TimerEvent]; [ACTION_SESSION_ENDED]
 * is sent before it whenever that event ended a session (skip, reset or end).
 */
object TimerBroadcasts {

    /** The timer state changed. Extras: [EXTRA_EVENT], [EXTRA_RUN_STATE], [EXTRA_PHASE], and [EXTRA_END_WALL_MS] or [EXTRA_REMAINING_MS]. */
    const val ACTION_TIMER_STATE_CHANGED = "com.elvisgastelum.einkpomodoro.action.TIMER_STATE_CHANGED"

    /** A session ended. Extras: [EXTRA_PHASE], [EXTRA_STATUS], [EXTRA_COMPLETED], [EXTRA_SESSION_UUID], [EXTRA_NEXT_STARTED]. */
    const val ACTION_SESSION_ENDED = "com.elvisgastelum.einkpomodoro.action.SESSION_ENDED"

    /** String: the [TimerEvent] name that caused the broadcast. */
    const val EXTRA_EVENT = "com.elvisgastelum.einkpomodoro.extra.EVENT"

    /** String: [RUN_STATE_IDLE], [RUN_STATE_RUNNING] or [RUN_STATE_PAUSED]. */
    const val EXTRA_RUN_STATE = "com.elvisgastelum.einkpomodoro.extra.RUN_STATE"

    /**
     * String: a [com.elvisgastelum.einkpomodoro.domain.timer.Phase] name. In a state change it is
     * the session's phase, or the next phase when idle; in a session end it is the phase that ended.
     */
    const val EXTRA_PHASE = "com.elvisgastelum.einkpomodoro.extra.PHASE"

    /** Long, only while running: wall-clock ms when the session ends. */
    const val EXTRA_END_WALL_MS = "com.elvisgastelum.einkpomodoro.extra.END_WALL_MS"

    /** Long, only while paused: ms left in the session. */
    const val EXTRA_REMAINING_MS = "com.elvisgastelum.einkpomodoro.extra.REMAINING_MS"

    /** String: the [SessionStatus] name the session ended with (COMPLETED, SKIPPED, RESET or MISSED). */
    const val EXTRA_STATUS = "com.elvisgastelum.einkpomodoro.extra.STATUS"

    /** Boolean: true only when the session ran to its end ([SessionStatus.COMPLETED]). */
    const val EXTRA_COMPLETED = "com.elvisgastelum.einkpomodoro.extra.COMPLETED"

    /** String: the uuid of the session that ended, also its Room row key. */
    const val EXTRA_SESSION_UUID = "com.elvisgastelum.einkpomodoro.extra.SESSION_UUID"

    /** Boolean: true when the next phase was auto-started by the same event. */
    const val EXTRA_NEXT_STARTED = "com.elvisgastelum.einkpomodoro.extra.NEXT_STARTED"

    /** [EXTRA_RUN_STATE] value: no session. */
    const val RUN_STATE_IDLE = "IDLE"

    /** [EXTRA_RUN_STATE] value: the session is counting down. */
    const val RUN_STATE_RUNNING = "RUNNING"

    /** [EXTRA_RUN_STATE] value: the session is frozen. */
    const val RUN_STATE_PAUSED = "PAUSED"
}

/**
 * Sends the [TimerBroadcasts] intents.
 *
 * @param context any context; its application context is kept.
 * @param clock converts a running deadline into its wall-clock end, as the notification does.
 */
class TimerBroadcaster(context: Context, private val clock: Clock) {

    private val context: Context = context.applicationContext ?: context

    /** Sends [TimerBroadcasts.ACTION_TIMER_STATE_CHANGED] for [event] with the resulting [state]. */
    fun stateChanged(event: TimerEvent, state: TimerState) {
        val intent = Intent(TimerBroadcasts.ACTION_TIMER_STATE_CHANGED)
            .setPackage(context.packageName)
            .putExtra(TimerBroadcasts.EXTRA_EVENT, event.name)
        val session = state.session
        if (session == null) {
            intent.putExtra(TimerBroadcasts.EXTRA_RUN_STATE, TimerBroadcasts.RUN_STATE_IDLE)
                .putExtra(TimerBroadcasts.EXTRA_PHASE, state.nextPhase.name)
        } else {
            intent.putExtra(TimerBroadcasts.EXTRA_PHASE, session.phase.name)
            when (val shown = OngoingNotificationState.from(session, clock)) {
                is OngoingNotificationState.Running ->
                    intent.putExtra(TimerBroadcasts.EXTRA_RUN_STATE, TimerBroadcasts.RUN_STATE_RUNNING)
                        .putExtra(TimerBroadcasts.EXTRA_END_WALL_MS, shown.endsAtWallMs)
                is OngoingNotificationState.Paused ->
                    intent.putExtra(TimerBroadcasts.EXTRA_RUN_STATE, TimerBroadcasts.RUN_STATE_PAUSED)
                        .putExtra(TimerBroadcasts.EXTRA_REMAINING_MS, shown.remainingMs)
            }
        }
        context.sendBroadcast(intent)
    }

    /** Sends [TimerBroadcasts.ACTION_SESSION_ENDED] for [record]; [nextStarted] tells whether the next phase auto-started. */
    fun sessionEnded(record: SessionRecord, nextStarted: Boolean) {
        val intent = Intent(TimerBroadcasts.ACTION_SESSION_ENDED)
            .setPackage(context.packageName)
            .putExtra(TimerBroadcasts.EXTRA_PHASE, record.phase.name)
            .putExtra(TimerBroadcasts.EXTRA_STATUS, record.status.name)
            .putExtra(TimerBroadcasts.EXTRA_COMPLETED, record.status == SessionStatus.COMPLETED)
            .putExtra(TimerBroadcasts.EXTRA_SESSION_UUID, record.uuid)
            .putExtra(TimerBroadcasts.EXTRA_NEXT_STARTED, nextStarted)
        context.sendBroadcast(intent)
    }
}
