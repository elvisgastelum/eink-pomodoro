package com.elvisgastelum.einkpomodoro.notification

import android.app.PendingIntent

/**
 * Intents fired by the notification buttons. The caller (the timer service) supplies them so this
 * package does not depend on it.
 *
 * @property pause pauses a running session.
 * @property resume resumes a paused session.
 * @property skip skips to the next phase.
 */
data class OngoingNotificationActions(
    val pause: PendingIntent,
    val resume: PendingIntent,
    val skip: PendingIntent,
)
