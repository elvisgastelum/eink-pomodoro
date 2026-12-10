package com.elvisgastelum.einkpomodoro.data.settings

import org.junit.Assert.assertEquals
import org.junit.Test

class DoubleTapActionTest {

    @Test
    fun keysAreTheStablePersistedValuesInOrder() {
        assertEquals(
            listOf(
                "refresh_screen",
                "start_pause_timer",
                "skip_to_next_session",
                "open_stats",
                "open_labels",
                "open_settings",
                "off",
            ),
            DoubleTapAction.entries.map { it.key },
        )
    }

    @Test
    fun keysAreUnique() {
        val keys = DoubleTapAction.entries.map { it.key }
        assertEquals(keys.size, keys.toSet().size)
    }

    @Test
    fun fromKeyRoundTripsEveryEntry() {
        for (entry in DoubleTapAction.entries) {
            assertEquals("entry: $entry", entry, DoubleTapAction.fromKey(entry.key))
        }
    }

    @Test
    fun fromKeyFallsBackToDefaultForMissingOrUnknownKeys() {
        assertEquals(DoubleTapAction.RefreshScreen, DoubleTapAction.fromKey(null))
        assertEquals(DoubleTapAction.RefreshScreen, DoubleTapAction.fromKey(""))
        assertEquals(DoubleTapAction.RefreshScreen, DoubleTapAction.fromKey("bogus"))
        // The enum name is not a key.
        assertEquals(DoubleTapAction.RefreshScreen, DoubleTapAction.fromKey("OpenStats"))
    }

    @Test
    fun defaultIsRefreshScreen() {
        assertEquals(DoubleTapAction.RefreshScreen, DoubleTapAction.DEFAULT)
    }
}
