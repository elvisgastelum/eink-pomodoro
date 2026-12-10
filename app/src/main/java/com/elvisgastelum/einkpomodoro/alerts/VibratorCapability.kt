package com.elvisgastelum.einkpomodoro.alerts

import android.content.Context
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.VibratorManager

/** The device vibrator, behind an interface so tests can fake it. */
interface VibratorCapability {
    val hasVibrator: Boolean

    fun vibrate()
}

/** [VibratorCapability] backed by the system default vibrator. */
class SystemVibratorCapability(context: Context) : VibratorCapability {

    private val vibrator = context.getSystemService(VibratorManager::class.java).defaultVibrator

    override val hasVibrator: Boolean get() = vibrator.hasVibrator()

    override fun vibrate() {
        if (!hasVibrator) return
        vibrator.vibrate(WAVEFORM, ATTRIBUTES)
    }

    private companion object {
        val WAVEFORM: VibrationEffect = VibrationEffect.createWaveform(longArrayOf(0, 200, 100, 200), -1)
        val ATTRIBUTES: VibrationAttributes = VibrationAttributes.createForUsage(VibrationAttributes.USAGE_NOTIFICATION)
    }
}
