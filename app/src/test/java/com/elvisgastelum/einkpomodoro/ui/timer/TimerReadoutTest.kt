package com.elvisgastelum.einkpomodoro.ui.timer

import com.elvisgastelum.einkpomodoro.data.settings.DisplayCadence
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TimerReadoutTest {

    private fun minute(ms: Long) = timerReadout(ms, DisplayCadence.PerMinute)

    private fun second(ms: Long) = timerReadout(ms, DisplayCadence.PerSecond)

    @Test
    fun perMinuteRoundsUpToWholeMinutes() {
        assertEquals(25, minute(1_500_000).minutes)
        assertEquals(25, minute(1_440_001).minutes)
        assertEquals(24, minute(1_440_000).minutes)
        assertEquals(1, minute(59_999).minutes)
        assertEquals(1, minute(1).minutes)
        assertEquals(0, minute(0).minutes)
    }

    @Test
    fun perMinuteDigitsArePaddedAndSecondsZero() {
        assertEquals("25", minute(1_500_000).digits)
        assertEquals("01", minute(1).digits)
        assertEquals("00", minute(0).digits)
        assertEquals("120", minute(7_200_000).digits)
        assertEquals(0, minute(1_500_000).seconds)
    }

    @Test
    fun perSecondDigits() {
        assertEquals("25:00", second(1_500_000).digits)
        assertEquals("00:01", second(1).digits)
        assertEquals("00:00", second(0).digits)
        assertEquals("25:00", second(1_499_001).digits)
        assertEquals("24:59", second(1_499_000).digits)
    }

    @Test
    fun perSecondSplitsMinutesAndSeconds() {
        val readout = second(1_499_000)
        assertEquals(24, readout.minutes)
        assertEquals(59, readout.seconds)
    }

    @Test
    fun negativeIsTreatedAsZero() {
        assertEquals(TimerReadout("00", 0, 0, false), minute(-5))
        assertEquals(TimerReadout("00:00", 0, 0, false), second(-5))
    }

    @Test
    fun lastMinuteBoundaries() {
        for (cadence in DisplayCadence.entries) {
            assertTrue(timerReadout(60_000, cadence).lastMinute)
            assertTrue(timerReadout(1, cadence).lastMinute)
            assertFalse(timerReadout(60_001, cadence).lastMinute)
            assertFalse(timerReadout(0, cadence).lastMinute)
        }
    }

    @Test
    fun nextRedrawPerMinute() {
        assertEquals(60_000L, nextRedrawDelayMs(1_500_000, DisplayCadence.PerMinute))
        assertEquals(30_000L, nextRedrawDelayMs(1_470_000, DisplayCadence.PerMinute))
        assertEquals(1L, nextRedrawDelayMs(1, DisplayCadence.PerMinute))
    }

    @Test
    fun nextRedrawPerSecond() {
        assertEquals(500L, nextRedrawDelayMs(1_500, DisplayCadence.PerSecond))
        assertEquals(1_000L, nextRedrawDelayMs(2_000, DisplayCadence.PerSecond))
    }

    @Test
    fun nextRedrawIsNullWhenFinished() {
        assertNull(nextRedrawDelayMs(0, DisplayCadence.PerMinute))
        assertNull(nextRedrawDelayMs(-1, DisplayCadence.PerSecond))
    }
}
