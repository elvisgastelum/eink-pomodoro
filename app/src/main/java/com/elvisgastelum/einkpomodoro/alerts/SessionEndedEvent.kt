package com.elvisgastelum.einkpomodoro.alerts

import android.content.Intent
import com.elvisgastelum.einkpomodoro.service.TimerBroadcasts

/** A session-ended broadcast, parsed from its [Intent]. */
data class SessionEndedEvent(
    val phase: String?,
    val status: String?,
    val completed: Boolean,
    val sessionUuid: String?,
    val nextStarted: Boolean,
) {
    companion object {
        /** Parses [intent], or returns null when it is not a session-ended broadcast. */
        fun fromIntent(intent: Intent): SessionEndedEvent? {
            if (intent.action != TimerBroadcasts.ACTION_SESSION_ENDED) return null
            return SessionEndedEvent(
                phase = intent.getStringExtra(TimerBroadcasts.EXTRA_PHASE),
                status = intent.getStringExtra(TimerBroadcasts.EXTRA_STATUS),
                completed = intent.getBooleanExtra(TimerBroadcasts.EXTRA_COMPLETED, false),
                sessionUuid = intent.getStringExtra(TimerBroadcasts.EXTRA_SESSION_UUID),
                nextStarted = intent.getBooleanExtra(TimerBroadcasts.EXTRA_NEXT_STARTED, false),
            )
        }
    }
}
