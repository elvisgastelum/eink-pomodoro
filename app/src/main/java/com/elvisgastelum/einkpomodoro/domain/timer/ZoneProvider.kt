package com.elvisgastelum.einkpomodoro.domain.timer

import java.time.ZoneId

/** Supplies the device's current time zone; used only to find local midnight. */
fun interface ZoneProvider {

    /** The time zone in effect right now. */
    fun zone(): ZoneId

    companion object {
        /** The JVM default zone, read on every call so zone changes are picked up. */
        val SYSTEM: ZoneProvider = ZoneProvider { ZoneId.systemDefault() }
    }
}
