package com.elvisgastelum.einkpomodoro.alerts

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import com.elvisgastelum.einkpomodoro.R
import com.elvisgastelum.einkpomodoro.notification.NotificationChannels
import com.elvisgastelum.einkpomodoro.service.TimerBroadcasts

/** Posts and cancels the session-end notification. */
class SessionEndNotifier(context: Context) {

    private val context: Context = context.applicationContext ?: context

    /**
     * Posts the notification, with a full-screen intent when [fullScreen]. Posts nothing when
     * notifications are disabled; never asks for the permission.
     */
    fun post(event: SessionEndedEvent, fullScreen: Boolean) {
        NotificationChannels.ensureCreated(context)
        val manager = context.getSystemService(NotificationManager::class.java)
        if (!manager.areNotificationsEnabled()) return
        val intent = Intent(context, AlertActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .putExtra(TimerBroadcasts.EXTRA_PHASE, event.phase)
        val pending = PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val builder = Notification.Builder(context, NotificationChannels.SESSION_END_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(context.getString(R.string.alert_notification_title))
            .setContentText(context.getString(R.string.alert_notification_text))
            .setCategory(Notification.CATEGORY_ALARM)
            .setAutoCancel(true)
            .setContentIntent(pending)
        if (fullScreen) builder.setFullScreenIntent(pending, true)
        try {
            manager.notify(NOTIFICATION_ID, builder.build())
        } catch (e: SecurityException) {
            Log.w(TAG, "Notification permission missing", e)
        }
    }

    /** Removes the notification. */
    fun cancel() {
        context.getSystemService(NotificationManager::class.java).cancel(NOTIFICATION_ID)
    }

    companion object {
        /** Fixed id so a new session end replaces the previous notification. */
        const val NOTIFICATION_ID = 2001

        private const val TAG = "SessionEndNotifier"
    }
}
