package com.elvisgastelum.einkpomodoro.domain.clock

import android.content.ContentResolver
import android.os.SystemClock
import android.provider.Settings

/**
 * Production [Clock] backed by the Android platform: `System.currentTimeMillis` for wall
 * time, `SystemClock.elapsedRealtime` for time since boot, and `Settings.Global.BOOT_COUNT`
 * for the boot count (which changes on every reboot).
 */
class AndroidClock(private val contentResolver: ContentResolver) : Clock {

    override fun wallNow(): Long = System.currentTimeMillis()

    override fun elapsedNow(): Long = SystemClock.elapsedRealtime()

    override fun bootCount(): Int =
        Settings.Global.getInt(contentResolver, Settings.Global.BOOT_COUNT, Clock.UNKNOWN_BOOT_COUNT)
}
