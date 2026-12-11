package com.elvisgastelum.einkpomodoro.ui.designsystem.theme

import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.rememberOverscrollEffect
import androidx.compose.ui.platform.LocalCursorBlinkEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class EinkMotionLocalsTest {

    @get:Rule
    val rule = createComposeRule()

    @Test
    fun einkThemeDisablesOverscroll() {
        var factory: Any? = Any()
        var effect: Any? = Any()
        rule.setContent {
            EinkTheme {
                factory = LocalOverscrollFactory.current
                effect = rememberOverscrollEffect()
            }
        }
        rule.waitForIdle()
        assertNull(factory)
        assertNull(effect)
    }

    @Test
    fun defaultThemeKeepsOverscroll() {
        var factory: Any? = null
        rule.setContent { factory = LocalOverscrollFactory.current }
        rule.waitForIdle()
        assertNotNull(factory)
    }

    @Test
    fun einkThemeDisablesCursorBlink() {
        var enabled = true
        rule.setContent { EinkTheme { enabled = LocalCursorBlinkEnabled.current } }
        rule.waitForIdle()
        assertFalse(enabled)
    }

    @Test
    fun defaultThemeKeepsCursorBlink() {
        var enabled = false
        rule.setContent { enabled = LocalCursorBlinkEnabled.current }
        rule.waitForIdle()
        assertTrue(enabled)
    }
}
