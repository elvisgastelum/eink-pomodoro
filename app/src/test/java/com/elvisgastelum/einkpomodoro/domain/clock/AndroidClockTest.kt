package com.elvisgastelum.einkpomodoro.domain.clock

import android.content.Context
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AndroidClockTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun bootCountReadsSettingsGlobal() {
        Settings.Global.putInt(context.contentResolver, Settings.Global.BOOT_COUNT, 42)
        assertEquals(42, AndroidClock(context.contentResolver).bootCount())
    }

    @Test
    fun bootCountIsUnknownWhenUnset() {
        assertEquals(
            Clock.UNKNOWN_BOOT_COUNT,
            AndroidClock(context.contentResolver).bootCount(),
        )
    }

    @Test
    fun timesAreNonNegative() {
        val clock = AndroidClock(context.contentResolver)
        assertTrue(clock.wallNow() >= 0L)
        assertTrue(clock.elapsedNow() >= 0L)
    }
}
