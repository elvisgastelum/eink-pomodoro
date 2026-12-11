package com.elvisgastelum.einkpomodoro.ui.designsystem.components

import android.view.KeyEvent
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * Routes the hardware volume keys from the Activity to the paged layout on screen: volume down
 * shows the next page and volume up the previous one. A key is consumed only while the most
 * recently registered layout has two or more pages, so the system volume keeps working everywhere
 * else.
 *
 * The Activity owns one router, forwards its key events and provides it to the composition:
 *
 * ```
 * internal val pageKeyRouter = EinkPageKeyRouter()
 *
 * setContent {
 *     CompositionLocalProvider(LocalEinkPageKeyRouter provides pageKeyRouter) { AppShell() }
 * }
 *
 * override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean =
 *     pageKeyRouter.onKeyDown(keyCode, event) || super.onKeyDown(keyCode, event)
 *
 * override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean =
 *     pageKeyRouter.onKeyUp(keyCode) || super.onKeyUp(keyCode, event)
 * ```
 *
 * A dialog opens its own window, whose keys never reach the Activity, so [EinkDialog] and
 * [EinkActionDialog] give their content a router of its own and forward their window's keys to it.
 *
 * Key events and composition both run on the main thread, so the router does no locking.
 */
class EinkPageKeyRouter {

    private val states = mutableListOf<EinkPagedState>()
    private val consumedKeys = mutableSetOf<Int>()

    /**
     * Handles a key press. Returns false for any key other than volume up or down, and when no
     * layout with two or more pages is registered. Otherwise the first press moves the page and
     * the key is consumed, also on the first or last page. Repeats of a held key move nothing
     * and are consumed only when the first press was.
     */
    fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (keyCode != KeyEvent.KEYCODE_VOLUME_DOWN && keyCode != KeyEvent.KEYCODE_VOLUME_UP) {
            return false
        }
        if (event.repeatCount > 0) return keyCode in consumedKeys
        // A fresh press forgets a key up that never arrived, so stale state cannot swallow repeats.
        consumedKeys -= keyCode
        val state = states.lastOrNull()
        if (state == null || state.pageCount < 2) return false
        if (keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) state.nextPage() else state.previousPage()
        consumedKeys += keyCode
        return true
    }

    /** Returns true (consumes) only if the matching press was consumed, and forgets it. */
    fun onKeyUp(keyCode: Int): Boolean = consumedKeys.remove(keyCode)

    internal fun register(state: EinkPagedState) {
        states.remove(state)
        states.add(state)
    }

    internal fun unregister(state: EinkPagedState) {
        states.remove(state)
    }
}

/** Provided by the Activity; null (the default) means no routing, as in previews and tests. */
val LocalEinkPageKeyRouter = staticCompositionLocalOf<EinkPageKeyRouter?> { null }
