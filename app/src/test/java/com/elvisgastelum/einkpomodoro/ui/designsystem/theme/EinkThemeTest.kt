package com.elvisgastelum.einkpomodoro.ui.designsystem.theme

import androidx.compose.foundation.LocalIndication
import androidx.compose.ui.test.junit4.v2.createComposeRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class EinkThemeTest {

    @get:Rule
    val rule = createComposeRule()

    private fun colorsFor(mode: EinkThemeMode?): EinkColors {
        lateinit var colors: EinkColors
        rule.setContent {
            if (mode == null) {
                EinkTheme { colors = EinkTheme.colors }
            } else {
                EinkTheme(mode = mode) { colors = EinkTheme.colors }
            }
        }
        rule.waitForIdle()
        return colors
    }

    @Test
    fun defaultModeIsLight() {
        assertEquals(EinkColors.Light, colorsFor(null))
    }

    @Test
    fun darkModeIsDark() {
        assertEquals(EinkColors.Dark, colorsFor(EinkThemeMode.Dark))
    }

    @Test
    fun lightModeIsLight() {
        assertEquals(EinkColors.Light, colorsFor(EinkThemeMode.Light))
    }

    @Test
    @Config(sdk = [35], qualifiers = "night")
    fun followSystemIsDarkAtNight() {
        assertEquals(EinkColors.Dark, colorsFor(EinkThemeMode.FollowSystem))
    }

    @Test
    @Config(sdk = [35], qualifiers = "notnight")
    fun followSystemIsLightByDay() {
        assertEquals(EinkColors.Light, colorsFor(EinkThemeMode.FollowSystem))
    }

    @Test
    fun indicationIsNoIndication() {
        var indication: Any? = null
        rule.setContent { EinkTheme { indication = LocalIndication.current } }
        rule.waitForIdle()
        assertSame(NoIndication, indication)
    }
}
