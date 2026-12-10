package com.elvisgastelum.einkpomodoro

import android.view.KeyEvent
import androidx.test.core.app.ActivityScenario
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.EinkPagedState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MainActivityVolumeKeysTest {

    private fun down(code: Int) = KeyEvent(KeyEvent.ACTION_DOWN, code)

    private fun up(code: Int) = KeyEvent(KeyEvent.ACTION_UP, code)

    @Test
    fun volumeKeysPassThroughWithoutAPagedLayout() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                assertFalse(activity.onKeyDown(KeyEvent.KEYCODE_VOLUME_DOWN, down(KeyEvent.KEYCODE_VOLUME_DOWN)))
                assertFalse(activity.onKeyDown(KeyEvent.KEYCODE_VOLUME_UP, down(KeyEvent.KEYCODE_VOLUME_UP)))
                assertFalse(activity.onKeyUp(KeyEvent.KEYCODE_VOLUME_DOWN, up(KeyEvent.KEYCODE_VOLUME_DOWN)))
                assertFalse(activity.onKeyUp(KeyEvent.KEYCODE_VOLUME_UP, up(KeyEvent.KEYCODE_VOLUME_UP)))
            }
        }
    }

    @Test
    fun volumeDownShowsTheNextPageAndVolumeUpThePrevious() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                val state = EinkPagedState()
                state.applyPagination(intArrayOf(0, 2, 4), List(5) { it })
                activity.pageKeyRouter.register(state)

                assertTrue(activity.onKeyDown(KeyEvent.KEYCODE_VOLUME_DOWN, down(KeyEvent.KEYCODE_VOLUME_DOWN)))
                assertEquals(1, state.currentPage)
                assertTrue(activity.onKeyUp(KeyEvent.KEYCODE_VOLUME_DOWN, up(KeyEvent.KEYCODE_VOLUME_DOWN)))

                assertTrue(activity.onKeyDown(KeyEvent.KEYCODE_VOLUME_UP, down(KeyEvent.KEYCODE_VOLUME_UP)))
                assertEquals(0, state.currentPage)
                assertTrue(activity.onKeyUp(KeyEvent.KEYCODE_VOLUME_UP, up(KeyEvent.KEYCODE_VOLUME_UP)))
            }
        }
    }

    @Test
    fun volumeKeysPassThroughForASinglePageLayout() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                val state = EinkPagedState()
                state.applyPagination(intArrayOf(0), List(1) { it })
                activity.pageKeyRouter.register(state)

                assertFalse(activity.onKeyDown(KeyEvent.KEYCODE_VOLUME_DOWN, down(KeyEvent.KEYCODE_VOLUME_DOWN)))
                assertEquals(0, state.currentPage)
            }
        }
    }

    @Test
    fun otherKeysAreNotRouted() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                val state = EinkPagedState()
                state.applyPagination(intArrayOf(0, 2, 4), List(5) { it })
                activity.pageKeyRouter.register(state)

                assertFalse(activity.onKeyDown(KeyEvent.KEYCODE_A, down(KeyEvent.KEYCODE_A)))
                assertEquals(0, state.currentPage)
            }
        }
    }
}
