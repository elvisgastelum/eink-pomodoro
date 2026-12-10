package com.elvisgastelum.einkpomodoro.service

import android.app.Notification
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import com.elvisgastelum.einkpomodoro.domain.timer.ActiveSession
import com.elvisgastelum.einkpomodoro.domain.timer.RunState
import com.elvisgastelum.einkpomodoro.notification.NotificationChannels
import com.elvisgastelum.einkpomodoro.notification.OngoingNotificationActions
import com.elvisgastelum.einkpomodoro.notification.OngoingNotificationBuilder
import com.elvisgastelum.einkpomodoro.notification.OngoingNotificationState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Foreground service (type specialUse) that keeps the process alive while a session runs.
 *
 * It runs only while a session is running: pause stops it and leaves the paused notification,
 * resume starts it again. Drive it with [TimerServiceIntents]. It is sticky: when the system kills
 * the process while a session runs, it restarts the service with no intent and the stored session
 * is restored ([TimerAction.Restore]). Every start calls
 * `startForeground` before the service stops, even for a rejected command. The ongoing
 * notification is posted only on timer events, never on a tick. It never reacts to audio focus or
 * calls, so neither stops the timer.
 *
 * Commands run through the process-wide [TimerEngine], which also calls [render] for alarm
 * completions while the service is alive.
 */
class TimerService : Service(), TimerForegroundHost {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private lateinit var engine: TimerEngine

    private lateinit var builder: OngoingNotificationBuilder

    // Main thread only.
    private var inForeground = false
    private var shownKey: String? = null
    private var lastStartId = 0

    override fun onCreate() {
        super.onCreate()
        engine = TimerEngines.get(this)
        builder = OngoingNotificationBuilder(this)
        NotificationChannels.ensureCreated(this)
        engine.attach(this)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // A null intent is the system restarting the sticky service after it killed the process.
        val action = if (intent == null) TimerAction.Restore else TimerServiceIntents.actionOf(intent) ?: TimerAction.Sync
        scope.launch { perform(action, startId) }
        return START_STICKY
    }

    override fun onDestroy() {
        engine.detach(this)
        scope.cancel()
        super.onDestroy()
    }

    private suspend fun perform(action: TimerAction, startId: Int) {
        try {
            engine.execute(action, startId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Timer action $action failed", e)
            lastStartId = maxOf(lastStartId, startId)
            if (!inForeground) {
                // The foreground-service start must still be honored before stopping.
                runCatching { enterForeground(fallbackNotification()) }
                leave(STOP_FOREGROUND_REMOVE)
            }
        }
    }

    override suspend fun render(transition: TimerTransition, startId: Int) {
        withContext(Dispatchers.Main.immediate) { renderOnMain(transition, startId) }
    }

    private fun renderOnMain(transition: TimerTransition, startId: Int) {
        if (startId != TimerEngine.NO_START_ID) lastStartId = startId
        val session = transition.after.session
        when (session?.run) {
            is RunState.Running -> show(session, transition.accepted)
            is RunState.Paused -> {
                show(session, transition.accepted)
                leave(STOP_FOREGROUND_DETACH)
            }
            null -> {
                if (!inForeground) enterForeground(notificationFor(transition.before.session))
                leave(STOP_FOREGROUND_REMOVE)
            }
        }
    }

    /** Posts [session]'s notification, unless a rejected command would only re-post what is shown. */
    private fun show(session: ActiveSession, accepted: Boolean) {
        val key = "${session.uuid}:${session.run::class.simpleName}"
        if (inForeground && !accepted && key == shownKey) return
        enterForeground(notificationFor(session))
        shownKey = key
    }

    private fun enterForeground(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        inForeground = true
    }

    /** Leaves the foreground with [behavior] and stops, unless a newer start is still queued. */
    private fun leave(behavior: Int) {
        stopForeground(behavior)
        inForeground = false
        shownKey = null
        if (stopSelfResult(lastStartId)) engine.detach(this)
    }

    /** The notification of [session], or a plain one when there is none (only shown on the way out). */
    private fun notificationFor(session: ActiveSession?): Notification {
        session ?: return fallbackNotification()
        val actions = OngoingNotificationActions(
            pause = TimerServiceIntents.pendingIntent(this, TimerServiceIntents.pause(this)),
            resume = TimerServiceIntents.pendingIntent(this, TimerServiceIntents.resume(this)),
            skip = TimerServiceIntents.pendingIntent(this, TimerServiceIntents.skip(this)),
        )
        return builder.build(
            OngoingNotificationState.from(session, engine.clock),
            actions,
            TimerServiceIntents.openAppPendingIntent(this),
        )
    }

    private fun fallbackNotification(): Notification =
        Notification.Builder(this, NotificationChannels.ONGOING_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(applicationInfo.loadLabel(packageManager))
            .setOngoing(true)
            .build()

    companion object {
        /** Id of the ongoing timer notification. */
        const val NOTIFICATION_ID = 1001

        private const val TAG = "TimerService"
    }
}
