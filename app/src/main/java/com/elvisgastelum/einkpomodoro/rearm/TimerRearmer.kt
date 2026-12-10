package com.elvisgastelum.einkpomodoro.rearm

import android.content.Context
import android.util.Log
import androidx.annotation.VisibleForTesting
import com.elvisgastelum.einkpomodoro.EinkPomodoroApp
import com.elvisgastelum.einkpomodoro.data.timer.TimerRepository
import com.elvisgastelum.einkpomodoro.di.AppContainer
import com.elvisgastelum.einkpomodoro.service.TimerAction
import com.elvisgastelum.einkpomodoro.service.TimerEngine
import com.elvisgastelum.einkpomodoro.service.TimerServiceIntents
import com.elvisgastelum.einkpomodoro.service.TimerTransition
import com.elvisgastelum.einkpomodoro.service.timerEngine

/*
 * Collaborators of this package are built here from the AppContainer base pieces, because di/ is
 * final and never edited by later stories.
 */

/** The [TimerRearmer] for [container], over the process-wide [TimerEngine]. */
fun timerRearmer(container: AppContainer): TimerRearmer =
    TimerRearmer(timerEngine(container), container.timerRepository)

/** Resolves the [TimerRearmer] for [RearmReceiver]. */
internal object TimerRearmers {

    /** Replaces the rearmer in tests (for example one over a fake clock); null uses the app's. */
    @VisibleForTesting
    @Volatile
    var override: TimerRearmer? = null

    /** The rearmer for the app that owns [context]. */
    fun get(context: Context): TimerRearmer =
        override ?: timerRearmer((context.applicationContext as EinkPomodoroApp).container)
}

/**
 * Brings the stored timer back in line with the device after a reboot, an app update or a wall
 * clock or time zone change, then re-arms the session-end alarm and restarts [com.elvisgastelum.einkpomodoro.service.TimerService].
 *
 * @param engine the process-wide engine; ending a session and arming the alarm run under its lock.
 * @param repository the repository [engine] runs on; used only to rebase the wall end.
 */
class TimerRearmer(
    private val engine: TimerEngine,
    private val repository: TimerRepository,
) {

    /**
     * Re-arms the stored timer:
     *
     * 1. On the same boot, a running session's wall end is rebased on the remaining elapsed time, so
     *    a wall clock change keeps the remaining time. After a reboot, or once expired, nothing moves.
     * 2. [com.elvisgastelum.einkpomodoro.service.TimerAction.Restore] runs on [engine]: after a
     *    reboot a running session is re-anchored on the remaining wall time; an expired session is
     *    recorded once (MISSED after a reboot, COMPLETED on the same boot) with no auto-start; a
     *    paused session stays paused. The engine then arms or cancels the alarm and broadcasts.
     * 3. While a session remains, the service is started with
     *    [com.elvisgastelum.einkpomodoro.service.TimerServiceIntents.sync] to post its notification.
     *
     * @param context any context; used only to start the service.
     * @return the engine's restore transition.
     */
    suspend fun rearm(context: Context): TimerTransition {
        // Outside the engine lock, which is safe: a rebase never ends a session, the repository
        // serializes it with every command, and the Restore below arms the alarm from the stored
        // state under the lock, after any action already queued.
        repository.rebaseWallClock()
        val transition = engine.execute(TimerAction.Restore)
        if (transition.after.session != null) startService(context)
        return transition
    }

    private fun startService(context: Context) {
        try {
            context.startForegroundService(TimerServiceIntents.sync(context))
        } catch (e: IllegalStateException) {
            // Background start refused (ForegroundServiceStartNotAllowedException); the alarm is
            // already armed, so the session still ends on time.
            Log.w(TAG, "Could not restart the timer service", e)
        }
    }

    private companion object {
        const val TAG = "TimerRearmer"
    }
}
