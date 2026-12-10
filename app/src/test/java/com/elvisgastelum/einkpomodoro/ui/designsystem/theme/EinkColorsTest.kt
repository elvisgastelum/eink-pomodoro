package com.elvisgastelum.einkpomodoro.ui.designsystem.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EinkColorsTest {

    private fun contrast(a: Color, b: Color): Double {
        val l1 = a.luminance().toDouble()
        val l2 = b.luminance().toDouble()
        return (maxOf(l1, l2) + 0.05) / (minOf(l1, l2) + 0.05)
    }

    @Test
    fun lightIsBlackOnWhite() {
        assertEquals(Color.Black, EinkColors.Light.content)
        assertEquals(Color.White, EinkColors.Light.background)
    }

    @Test
    fun darkIsWhiteOnBlack() {
        assertEquals(Color.White, EinkColors.Dark.content)
        assertEquals(Color.Black, EinkColors.Dark.background)
    }

    @Test
    fun contrastIs21To1ForBoth() {
        listOf(EinkColors.Light, EinkColors.Dark).forEach {
            assertEquals(21.0, contrast(it.content, it.background), 0.01)
        }
    }

    @Test
    fun disabledIsAReadableNeutralGrayInBothModes() {
        listOf(EinkColors.Light, EinkColors.Dark).forEach {
            assertTrue(it.disabled != it.content)
            assertTrue(it.disabled != it.background)
            assertEquals(it.disabled.red, it.disabled.green, 0f)
            assertEquals(it.disabled.green, it.disabled.blue, 0f)
            assertTrue(contrast(it.disabled, it.background) >= 4.5)
        }
    }

    @Test
    fun contentForAndBorderForFollowEnabled() {
        listOf(EinkColors.Light, EinkColors.Dark).forEach {
            assertEquals(it.content, it.contentFor(true))
            assertEquals(it.disabled, it.contentFor(false))
            assertEquals(it.border, it.borderFor(true))
            assertEquals(it.disabled, it.borderFor(false))
        }
    }
}
