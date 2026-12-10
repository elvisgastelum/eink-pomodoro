package com.elvisgastelum.einkpomodoro.ui.designsystem.components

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
class EinkPageKeyRouterTest {

    private val router = EinkPageKeyRouter()

    private fun down(code: Int, repeat: Int = 0) =
        KeyEvent(0L, 0L, KeyEvent.ACTION_DOWN, code, repeat)

    private fun threePageState() = EinkPagedState().also { it.applyPagination(intArrayOf(0, 2, 4), List(5) { it }) }

    @Test
    fun withNoRegisteredStateKeysPassThrough() {
        val code = KeyEvent.KEYCODE_VOLUME_DOWN
        assertFalse(router.onKeyDown(code, down(code)))
        assertFalse(router.onKeyUp(code))
    }

    @Test
    fun singlePageStatePassesKeysThrough() {
        val state = EinkPagedState().also { it.applyPagination(intArrayOf(0), List(1) { it }) }
        router.register(state)
        val code = KeyEvent.KEYCODE_VOLUME_DOWN
        assertFalse(router.onKeyDown(code, down(code)))
        assertFalse(router.onKeyUp(code))
    }

    @Test
    fun volumeDownShowsTheNextPageAndVolumeUpThePreviousOne() {
        val state = threePageState()
        router.register(state)
        val downCode = KeyEvent.KEYCODE_VOLUME_DOWN
        val upCode = KeyEvent.KEYCODE_VOLUME_UP
        assertTrue(router.onKeyDown(downCode, down(downCode)))
        assertEquals(1, state.currentPage)
        assertTrue(router.onKeyUp(downCode))
        assertTrue(router.onKeyDown(upCode, down(upCode)))
        assertEquals(0, state.currentPage)
        assertTrue(router.onKeyUp(upCode))
    }

    @Test
    fun volumeDownOnTheLastPageIsConsumedWithoutMoving() {
        val state = threePageState()
        state.goToPage(2)
        router.register(state)
        val code = KeyEvent.KEYCODE_VOLUME_DOWN
        assertTrue(router.onKeyDown(code, down(code)))
        assertEquals(2, state.currentPage)
    }

    @Test
    fun repeatedDownIsConsumedWithoutMovingAfterAConsumedFirstDown() {
        val state = threePageState()
        router.register(state)
        val code = KeyEvent.KEYCODE_VOLUME_DOWN
        assertTrue(router.onKeyDown(code, down(code)))
        assertTrue(router.onKeyDown(code, down(code, repeat = 1)))
        assertEquals(1, state.currentPage)
    }

    @Test
    fun unrelatedKeysPassThrough() {
        router.register(threePageState())
        val code = KeyEvent.KEYCODE_A
        assertFalse(router.onKeyDown(code, down(code)))
        assertFalse(router.onKeyUp(code))
    }

    @Test
    fun mostRecentlyRegisteredStateReceivesTheKeys() {
        val first = threePageState()
        val second = threePageState()
        router.register(first)
        router.register(second)
        val code = KeyEvent.KEYCODE_VOLUME_DOWN
        assertTrue(router.onKeyDown(code, down(code)))
        assertEquals(0, first.currentPage)
        assertEquals(1, second.currentPage)
        router.onKeyUp(code)

        router.unregister(second)
        assertTrue(router.onKeyDown(code, down(code)))
        assertEquals(1, first.currentPage)
        router.onKeyUp(code)

        router.unregister(first)
        assertFalse(router.onKeyDown(code, down(code)))
    }

    @Test
    fun aFreshPressForgetsAMissedKeyUp() {
        val state = threePageState()
        router.register(state)
        val code = KeyEvent.KEYCODE_VOLUME_DOWN
        assertTrue(router.onKeyDown(code, down(code)))
        // The key up never arrived and the screen changed to one without paging.
        router.unregister(state)
        assertFalse(router.onKeyDown(code, down(code)))
        assertFalse(router.onKeyDown(code, down(code, repeat = 1)))
    }

    @Test
    fun keyUpWithoutAConsumedDownPassesThrough() {
        router.register(threePageState())
        assertFalse(router.onKeyUp(KeyEvent.KEYCODE_VOLUME_DOWN))
    }
}
