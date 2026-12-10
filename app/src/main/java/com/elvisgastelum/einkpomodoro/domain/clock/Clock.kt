package com.elvisgastelum.einkpomodoro.domain.clock

/**
 * Source of the three time bases the timer needs to survive reboots and clock changes.
 * All durations and instants are in milliseconds.
 */
interface Clock {

    /**
     * Wall-clock time in ms since the Unix epoch (`System.currentTimeMillis`).
     * The user or the network can change it, so it may jump forward or back.
     * It survives a reboot.
     */
    fun wallNow(): Long

    /**
     * Time in ms since boot, including deep sleep (`SystemClock.elapsedRealtime`).
     * Monotonic within one boot and unaffected by wall-clock changes, but it
     * restarts near 0 on every reboot.
     */
    fun elapsedNow(): Long

    /**
     * Number of boots of this device (`Settings.Global.BOOT_COUNT`); it changes on
     * every reboot. Returns [UNKNOWN_BOOT_COUNT] when unavailable.
     */
    fun bootCount(): Int

    companion object {
        /** Value of [bootCount] when the boot count cannot be read. */
        const val UNKNOWN_BOOT_COUNT: Int = -1
    }
}
