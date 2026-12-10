package com.elvisgastelum.einkpomodoro.notification

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import com.elvisgastelum.einkpomodoro.R

/**
 * The app's notification channels. Channel ids are stable: renaming one orphans the user's
 * per-channel settings.
 */
object NotificationChannels {

    /** Low-importance channel for the persistent timer notification. */
    const val ONGOING_ID = "timer_ongoing"

    /** High-importance channel for the heads-up posted when a session ends. */
    const val SESSION_END_ID = "session_end"

    /** Creates both channels. Idempotent: creating an existing channel leaves it unchanged. */
    fun ensureCreated(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        val ongoing = NotificationChannel(
            ONGOING_ID,
            context.getString(R.string.notification_channel_ongoing_name),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = context.getString(R.string.notification_channel_ongoing_description)
            setSound(null, null)
            enableVibration(false)
            setShowBadge(false)
        }
        // The app plays the sound and vibrates itself per Settings, so the channel stays silent.
        val sessionEnd = NotificationChannel(
            SESSION_END_ID,
            context.getString(R.string.notification_channel_session_end_name),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = context.getString(R.string.notification_channel_session_end_description)
            setSound(null, null)
            enableVibration(false)
        }
        manager.createNotificationChannels(listOf(ongoing, sessionEnd))
    }
}
