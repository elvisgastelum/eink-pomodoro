package com.elvisgastelum.einkpomodoro.ui.navigation

import android.view.KeyEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ScreensPanelKeyRouterTest {

    private val router = ScreensPanelKeyRouter()
    private var toggles = 0
    private val toggle: () -> Unit = { toggles++ }

    private val ctrl = KeyEvent.META_CTRL_ON or KeyEvent.META_CTRL_LEFT_ON
    private val shift = KeyEvent.META_SHIFT_ON or KeyEvent.META_SHIFT_LEFT_ON
    private val alt = KeyEvent.META_ALT_ON or KeyEvent.META_ALT_LEFT_ON
    private val meta = KeyEvent.META_META_ON or KeyEvent.META_META_LEFT_ON

    private fun down(code: Int, metaState: Int = 0, repeat: Int = 0) =
        KeyEvent(0L, 0L, KeyEvent.ACTION_DOWN, code, repeat, metaState)

    private fun up(code: Int) = KeyEvent(KeyEvent.ACTION_UP, code)

    @Test
    fun ctrlGTogglesThePanelWhenReleased() {
        router.register(toggle)
        assertTrue(router.onKeyDown(KeyEvent.KEYCODE_G, down(KeyEvent.KEYCODE_G, ctrl)))
        assertEquals(0, toggles)
        assertTrue(router.onKeyUp(KeyEvent.KEYCODE_G, up(KeyEvent.KEYCODE_G)))
        assertEquals(1, toggles)
        // Caps Lock is a lock, not a held modifier.
        assertTrue(router.onKeyDown(KeyEvent.KEYCODE_G, down(KeyEvent.KEYCODE_G, ctrl or KeyEvent.META_CAPS_LOCK_ON)))
        assertTrue(router.onKeyUp(KeyEvent.KEYCODE_G, up(KeyEvent.KEYCODE_G)))
        assertEquals(2, toggles)
    }

    @Test
    fun menuKeyTogglesThePanelWhenReleased() {
        router.register(toggle)
        assertTrue(router.onKeyDown(KeyEvent.KEYCODE_MENU, down(KeyEvent.KEYCODE_MENU)))
        assertEquals(0, toggles)
        assertTrue(router.onKeyUp(KeyEvent.KEYCODE_MENU, up(KeyEvent.KEYCODE_MENU)))
        assertEquals(1, toggles)
    }

    @Test
    fun gWithoutCtrlAloneAndOtherKeysPassThrough() {
        router.register(toggle)
        listOf(0, shift, alt, meta, ctrl or shift, ctrl or alt, ctrl or meta).forEach { metaState ->
            assertFalse("G with meta $metaState", router.onKeyDown(KeyEvent.KEYCODE_G, down(KeyEvent.KEYCODE_G, metaState)))
            assertFalse(router.onKeyUp(KeyEvent.KEYCODE_G, up(KeyEvent.KEYCODE_G)))
        }
        listOf(KeyEvent.KEYCODE_TAB, KeyEvent.KEYCODE_ESCAPE, KeyEvent.KEYCODE_VOLUME_DOWN).forEach { code ->
            assertFalse(router.onKeyDown(code, down(code, ctrl)))
            assertFalse(router.onKeyUp(code, up(code)))
        }
        assertEquals(0, toggles)
    }

    @Test
    fun aHeldKeyTogglesOnceAndItsRepeatsAreConsumed() {
        router.register(toggle)
        assertTrue(router.onKeyDown(KeyEvent.KEYCODE_G, down(KeyEvent.KEYCODE_G, ctrl)))
        assertTrue(router.onKeyDown(KeyEvent.KEYCODE_G, down(KeyEvent.KEYCODE_G, ctrl, repeat = 1)))
        assertTrue(router.onKeyDown(KeyEvent.KEYCODE_G, down(KeyEvent.KEYCODE_G, ctrl, repeat = 2)))
        assertTrue(router.onKeyUp(KeyEvent.KEYCODE_G, up(KeyEvent.KEYCODE_G)))
        assertEquals(1, toggles)
        // Repeats of a press that was not consumed are not consumed either.
        assertFalse(router.onKeyDown(KeyEvent.KEYCODE_G, down(KeyEvent.KEYCODE_G, repeat = 1)))
    }

    @Test
    fun aCancelledReleaseIsConsumedWithoutToggling() {
        router.register(toggle)
        assertTrue(router.onKeyDown(KeyEvent.KEYCODE_G, down(KeyEvent.KEYCODE_G, ctrl)))
        val cancelled = KeyEvent.changeFlags(up(KeyEvent.KEYCODE_G), KeyEvent.FLAG_CANCELED)
        assertTrue(router.onKeyUp(KeyEvent.KEYCODE_G, cancelled))
        assertEquals(0, toggles)
        // The claim is gone, so a later stray release passes through.
        assertFalse(router.onKeyUp(KeyEvent.KEYCODE_G, up(KeyEvent.KEYCODE_G)))
    }

    @Test
    fun aReleaseWithoutItsPressIsNotConsumed() {
        router.register(toggle)
        assertFalse(router.onKeyUp(KeyEvent.KEYCODE_G, up(KeyEvent.KEYCODE_G)))
        assertFalse(router.onKeyUp(KeyEvent.KEYCODE_MENU, up(KeyEvent.KEYCODE_MENU)))
        assertEquals(0, toggles)
    }

    @Test
    fun keysPassThroughWithoutARegisteredShellAndReachTheNewestOne() {
        assertFalse(router.onKeyDown(KeyEvent.KEYCODE_G, down(KeyEvent.KEYCODE_G, ctrl)))
        assertFalse(router.onKeyUp(KeyEvent.KEYCODE_G, up(KeyEvent.KEYCODE_G)))

        var older = 0
        val olderToggle: () -> Unit = { older++ }
        router.register(olderToggle)
        router.register(toggle)
        router.onKeyDown(KeyEvent.KEYCODE_G, down(KeyEvent.KEYCODE_G, ctrl))
        router.onKeyUp(KeyEvent.KEYCODE_G, up(KeyEvent.KEYCODE_G))
        assertEquals(1, toggles)
        assertEquals(0, older)

        router.unregister(toggle)
        router.unregister(olderToggle)
        assertFalse(router.onKeyDown(KeyEvent.KEYCODE_MENU, down(KeyEvent.KEYCODE_MENU)))
        assertFalse(router.onKeyUp(KeyEvent.KEYCODE_MENU, up(KeyEvent.KEYCODE_MENU)))
        assertEquals(1, toggles)
    }
}
