package com.elvisgastelum.einkpomodoro.service

import android.content.Context
import androidx.annotation.VisibleForTesting
import com.elvisgastelum.einkpomodoro.EinkPomodoroApp
import com.elvisgastelum.einkpomodoro.di.AppContainer

/*
 * Collaborators of this package are built here from the AppContainer base pieces, because di/ is
 * final and never edited by later stories.
 */

/** Exact-alarm scheduling for the session end. */
fun timerAlarmScheduler(container: AppContainer) = TimerAlarmScheduler(container.applicationContext)

/** Sender of the timer broadcasts. */
fun timerBroadcaster(container: AppContainer) = TimerBroadcaster(container.applicationContext, container.clock)

/**
 * The process-wide [TimerEngine] for [container]. It is created once and reused, because its lock
 * and its link to the live [TimerService] must be shared by the service and the alarm receiver.
 */
fun timerEngine(container: AppContainer): TimerEngine = TimerEngines.forContainer(container)

/** Resolves the process-wide engine for the service and the receiver. */
internal object TimerEngines {

    /** Replaces the engine in tests (for example one built over a fake clock); null uses the app's. */
    @VisibleForTesting
    @Volatile
    var override: TimerEngine? = null

    @Volatile
    private var cached: Pair<AppContainer, TimerEngine>? = null

    /** The engine for the app that owns [context]. */
    fun get(context: Context): TimerEngine =
        override ?: forContainer((context.applicationContext as EinkPomodoroApp).container)

    @Synchronized
    fun forContainer(container: AppContainer): TimerEngine {
        cached?.let { (owner, engine) -> if (owner === container) return engine }
        val engine = TimerEngine(
            repository = container.timerRepository,
            clock = container.clock,
            alarms = timerAlarmScheduler(container),
            broadcasts = timerBroadcaster(container),
        )
        cached = container to engine
        return engine
    }
}
