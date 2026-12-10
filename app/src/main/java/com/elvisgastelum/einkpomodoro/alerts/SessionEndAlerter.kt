package com.elvisgastelum.einkpomodoro.alerts

import com.elvisgastelum.einkpomodoro.data.settings.Settings

/** Applies the [AlertPolicy] plan for a session end: notification, vibration, then chime. */
class SessionEndAlerter(
    private val settings: suspend () -> Settings,
    private val device: DeviceAlertState,
    private val vibrator: VibratorCapability,
    private val chime: ChimePlayer,
    private val notifier: SessionEndNotifier,
) {

    /** Returns the plan that was acted on. */
    suspend fun alert(event: SessionEndedEvent): AlertPlan {
        val current = settings()
        val plan = AlertPolicy.plan(
            event = event,
            soundEnabled = current.soundEnabled,
            vibrationEnabled = current.vibrationEnabled,
            fullScreenAlertEnabled = current.fullScreenAlertEnabled,
            interruptionFilter = device.interruptionFilter,
            hasVibrator = vibrator.hasVibrator,
            canUseFullScreenIntent = device.canUseFullScreenIntent(),
        )
        if (plan.notify) notifier.post(event, plan.fullScreen)
        if (plan.vibrate) vibrator.vibrate()
        if (plan.chime) chime.play()
        return plan
    }
}
