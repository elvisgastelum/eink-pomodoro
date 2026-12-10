package com.elvisgastelum.einkpomodoro.ui.designsystem.refresh

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RefreshControllerTest {

    @Test
    fun requestWithDisplayOnStartsBlackPhase() {
        val controller = RefreshController { true }.apply { attach() }
        assertTrue(controller.request())
        assertEquals(RefreshPhase.Black, controller.phase)
    }

    @Test
    fun requestWhileBlackIsRejected() {
        val controller = RefreshController { true }.apply { attach() }
        controller.request()
        assertFalse(controller.request())
        assertEquals(RefreshPhase.Black, controller.phase)
    }

    @Test
    fun requestWhileWhiteIsRejected() {
        val controller = RefreshController { true }.apply { attach() }
        controller.request()
        controller.advance()
        assertFalse(controller.request())
        assertEquals(RefreshPhase.White, controller.phase)
    }

    @Test
    fun requestWithDisplayOffIsRejected() {
        val controller = RefreshController { false }.apply { attach() }
        assertFalse(controller.request())
        assertEquals(RefreshPhase.Idle, controller.phase)
    }

    @Test
    fun advanceWalksBlackWhiteIdle() {
        val controller = RefreshController { true }.apply { attach() }
        controller.request()
        controller.advance()
        assertEquals(RefreshPhase.White, controller.phase)
        controller.advance()
        assertEquals(RefreshPhase.Idle, controller.phase)
        controller.advance()
        assertEquals(RefreshPhase.Idle, controller.phase)
    }

    @Test
    fun newRequestAfterIdleStartsNewFlash() {
        val controller = RefreshController { true }.apply { attach() }
        controller.request()
        controller.advance()
        controller.advance()
        assertTrue(controller.request())
        assertEquals(RefreshPhase.Black, controller.phase)
    }

    @Test
    fun resetMidFlashReturnsToIdle() {
        val controller = RefreshController { true }.apply { attach() }
        controller.request()
        controller.reset()
        assertEquals(RefreshPhase.Idle, controller.phase)
    }

    @Test
    fun requestWithoutHostIsRejected() {
        val controller = RefreshController { true }
        assertFalse(controller.request())
        assertEquals(RefreshPhase.Idle, controller.phase)
    }

    @Test
    fun requestAfterHostDetachedIsRejected() {
        val controller = RefreshController { true }
        controller.attach()
        controller.detach()
        assertFalse(controller.request())
        assertEquals(RefreshPhase.Idle, controller.phase)
    }
}
