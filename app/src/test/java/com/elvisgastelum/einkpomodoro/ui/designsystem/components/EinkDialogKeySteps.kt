package com.elvisgastelum.einkpomodoro.ui.designsystem.components

import android.view.KeyEvent
import android.view.View
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.window.DialogWindowProvider

/**
 * Presses and releases [keyCode] in the open dialog the way the platform delivers a hardware key:
 * through the dialog window's callback. Returns whether the press was consumed; false means the
 * window falls back to its default handling, which for the volume keys changes the volume.
 * Fails when the release is not consumed the same way as the press, since a stray release would
 * reach that default handling on its own.
 */
internal fun ComposeContentTestRule.pressKeyInDialog(keyCode: Int): Boolean {
    var parent: Any? = (onNode(isDialog()).fetchSemanticsNode().root as ViewRootForTest).view
    while (parent != null && parent !is DialogWindowProvider) parent = (parent as? View)?.parent
    val callback = checkNotNull((parent as? DialogWindowProvider)?.window?.callback) { "No open dialog window" }
    var consumed = false
    var released = false
    runOnUiThread {
        consumed = callback.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
        released = callback.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
    }
    waitForIdle()
    check(released == consumed) { "Key $keyCode: press consumed=$consumed but release consumed=$released" }
    return consumed
}
