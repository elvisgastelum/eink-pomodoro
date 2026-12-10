package com.elvisgastelum.einkpomodoro.widget

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import com.elvisgastelum.einkpomodoro.service.TimerBroadcasts
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Receiver of the timer widget. Glance handles the app-widget lifecycle broadcasts; this class
 * also refreshes the widget on [TimerBroadcasts.ACTION_TIMER_STATE_CHANGED], the only update
 * trigger besides those lifecycle broadcasts (the widget declares no periodic updates).
 */
class TimerWidgetReceiver : GlanceAppWidgetReceiver() {

    override val glanceAppWidget: GlanceAppWidget = TimerWidget()

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == TimerBroadcasts.ACTION_TIMER_STATE_CHANGED) {
            val pending: BroadcastReceiver.PendingResult? = goAsync()
            scope.launch {
                try {
                    WidgetUpdates.updater(context)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.e(TAG, "Widget update failed", e)
                } finally {
                    pending?.finish()
                }
            }
        } else {
            super.onReceive(context, intent)
        }
    }

    private companion object {
        const val TAG = "TimerWidgetReceiver"
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    }
}
