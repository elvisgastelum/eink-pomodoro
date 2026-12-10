package com.elvisgastelum.einkpomodoro.alerts

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.elvisgastelum.einkpomodoro.EinkPomodoroApp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Plays the session-end alerts when the session-ended broadcast arrives. */
class SessionEndedReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val event = SessionEndedEvent.fromIntent(intent) ?: return
        val app = context.applicationContext as? EinkPomodoroApp ?: return
        val alerter = sessionEndAlerter(app.container)
        val pending: PendingResult? = goAsync()
        scope.launch {
            try {
                alerter.alert(event)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Alerting the session end failed", e)
            } finally {
                pending?.finish()
            }
        }
    }

    private companion object {
        const val TAG = "SessionEndedReceiver"

        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    }
}
