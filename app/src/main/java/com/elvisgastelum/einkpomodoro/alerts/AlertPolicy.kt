package com.elvisgastelum.einkpomodoro.alerts

import android.app.NotificationManager

/** What to do when a session ends. */
data class AlertPlan(
    val chime: Boolean,
    val vibrate: Boolean,
    val notify: Boolean,
    val fullScreen: Boolean,
) {
    companion object {
        /** Do nothing. */
        val NONE = AlertPlan(chime = false, vibrate = false, notify = false, fullScreen = false)
    }
}

/** Pure decision of which alerts a session end triggers. */
object AlertPolicy {

    /** Plans the alerts for [event]; only a completed session alerts. */
    fun plan(
        event: SessionEndedEvent,
        soundEnabled: Boolean,
        vibrationEnabled: Boolean,
        fullScreenAlertEnabled: Boolean,
        interruptionFilter: Int,
        hasVibrator: Boolean,
        canUseFullScreenIntent: Boolean,
    ): AlertPlan {
        if (!event.completed) return AlertPlan.NONE
        val allows = interruptionFilter == NotificationManager.INTERRUPTION_FILTER_ALL ||
            interruptionFilter == NotificationManager.INTERRUPTION_FILTER_UNKNOWN
        return AlertPlan(
            chime = soundEnabled && allows,
            vibrate = vibrationEnabled && hasVibrator && allows,
            notify = true,
            fullScreen = fullScreenAlertEnabled && canUseFullScreenIntent,
        )
    }
}
