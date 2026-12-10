package com.elvisgastelum.einkpomodoro.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Receives the session-end alarm and completes the session through [TimerEngine]. The next phase
 * auto-starts (when enabled) only while [TimerService] is alive; the engine then updates its
 * notification, or stops it when the timer went idle.
 */
class TimerAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_ALARM) return
        val engine = TimerEngines.get(context)
        val pending: PendingResult? = goAsync()
        scope.launch {
            try {
                engine.execute(TimerAction.Complete)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Completing the session failed", e)
            } finally {
                pending?.finish()
            }
        }
    }

    companion object {
        /** Action of the session-end alarm intent. */
        const val ACTION_ALARM = "com.elvisgastelum.einkpomodoro.action.TIMER_ALARM"

        private const val TAG = "TimerAlarmReceiver"

        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    }
}
