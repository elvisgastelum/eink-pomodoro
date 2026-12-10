package com.elvisgastelum.einkpomodoro.rearm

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
 * Re-arms the timer ([TimerRearmer.rearm]) after boot ([Intent.ACTION_BOOT_COMPLETED]), an app
 * update ([Intent.ACTION_MY_PACKAGE_REPLACED]), a wall clock change ([Intent.ACTION_TIME_CHANGED],
 * `TIME_SET`) or a time zone change ([Intent.ACTION_TIMEZONE_CHANGED]). Other actions are ignored.
 */
class RearmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in ACTIONS) return
        val app = context.applicationContext ?: context
        val rearmer = TimerRearmers.get(app)
        val pending: PendingResult? = goAsync()
        scope.launch {
            try {
                rearmer.rearm(app)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Re-arming the timer after ${intent.action} failed", e)
            } finally {
                pending?.finish()
            }
        }
    }

    companion object {
        /** The broadcasts this receiver handles. */
        val ACTIONS: Set<String> = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
        )

        private const val TAG = "RearmReceiver"

        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    }
}
