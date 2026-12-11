package com.elvisgastelum.einkpomodoro.ui.navigation

import android.view.KeyEvent
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * Routes the keys that open and close the screens panel from the Activity to the app shell: Ctrl+G
 * ("Go to"), which every hardware keyboard has, and the Menu key, which many Bluetooth and compact
 * keyboards lack. The Activity receives every key that nothing on screen consumed, so both work on a
 * fresh screen with nothing focused; a key handler inside the composition can't, since Compose sends
 * keys only to the focused node and its ancestors.
 *
 * A key is consumed only while a shell is registered, which happens on the screens that have the
 * panel. It acts when released, like the shell's own Menu handler ([screensPanelMenuKey]), and its
 * repeats while held do nothing and are consumed only when the press was. A release the system
 * cancels, such as when another window takes focus while the key is held, changes nothing. Ctrl+G
 * counts only with Ctrl alone held; it types no character, so typing in a text field never fires
 * it. A dialog has its own window, whose keys never reach the Activity, so the panel never opens
 * over one.
 *
 * The Activity owns one router, forwards its key events and provides it to the composition, as it
 * does for the volume keys' router:
 *
 * ```
 * internal val screensPanelKeyRouter = ScreensPanelKeyRouter()
 *
 * setContent {
 *     CompositionLocalProvider(LocalScreensPanelKeyRouter provides screensPanelKeyRouter) { AppShell() }
 * }
 *
 * override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean =
 *     screensPanelKeyRouter.onKeyDown(keyCode, event) || super.onKeyDown(keyCode, event)
 *
 * override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean =
 *     screensPanelKeyRouter.onKeyUp(keyCode, event) || super.onKeyUp(keyCode, event)
 * ```
 *
 * Key events and composition both run on the main thread, so the router does no locking.
 */
class ScreensPanelKeyRouter {

    private val toggles = mutableListOf<() -> Unit>()
    private val claimedKeys = mutableSetOf<Int>()

    /**
     * Handles a key press. Returns true (consumes) for Ctrl+G or Menu while a shell is registered;
     * the panel changes on release. Repeats of a held key are consumed only when its press was.
     */
    fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (event.repeatCount > 0) return keyCode in claimedKeys
        // A fresh press forgets a release that never arrived, so stale state cannot swallow keys.
        claimedKeys -= keyCode
        if (toggles.isEmpty() || !isScreensPanelKey(keyCode, event)) return false
        claimedKeys += keyCode
        return true
    }

    /**
     * Handles a key release: when its press was consumed, opens or closes the panel of the most
     * recently registered shell, unless [event] is cancelled, and returns true; otherwise returns
     * false.
     */
    fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        if (!claimedKeys.remove(keyCode)) return false
        if (!event.isCanceled) toggles.lastOrNull()?.invoke()
        return true
    }

    internal fun register(toggle: () -> Unit) {
        toggles.remove(toggle)
        toggles.add(toggle)
    }

    internal fun unregister(toggle: () -> Unit) {
        toggles.remove(toggle)
    }
}

/** True for Ctrl+G with no other modifier held, and for the Menu key. */
private fun isScreensPanelKey(keyCode: Int, event: KeyEvent): Boolean = when (keyCode) {
    KeyEvent.KEYCODE_G -> event.hasModifiers(KeyEvent.META_CTRL_ON)
    KeyEvent.KEYCODE_MENU -> true
    else -> false
}

/** Provided by the Activity; null (the default) means no routing, as in previews and most tests. */
val LocalScreensPanelKeyRouter = staticCompositionLocalOf<ScreensPanelKeyRouter?> { null }
