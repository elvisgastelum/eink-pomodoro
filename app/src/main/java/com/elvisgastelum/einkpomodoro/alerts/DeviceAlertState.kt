package com.elvisgastelum.einkpomodoro.alerts

import android.app.NotificationManager
import android.content.Context
import android.os.Build

/** Device state the alert policy depends on, behind an interface so tests can fake it. */
interface DeviceAlertState {
    val interruptionFilter: Int

    fun canUseFullScreenIntent(): Boolean
}

/** [DeviceAlertState] read from the system [NotificationManager]. */
class SystemDeviceAlertState(context: Context) : DeviceAlertState {

    private val manager = context.getSystemService(NotificationManager::class.java)

    override val interruptionFilter: Int get() = manager.currentInterruptionFilter

    override fun canUseFullScreenIntent(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            manager.canUseFullScreenIntent()
        } else {
            true
        }
}
