package com.elvisgastelum.einkpomodoro.ui.designsystem.theme

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EinkTokensTest {

    @Test
    fun spacingSizeAndRadiusAreMultiplesOfFour() {
        val all = EinkSpacing.all + EinkSize.all + EinkRadius.all
        all.forEach { assertEquals("$it", 0f, it.value % 4f, 0f) }
    }

    @Test
    fun typographySizesAndLineHeightsAreMultiplesOfFour() {
        EinkTypography.Default.all.forEach {
            assertEquals("fontSize ${it.fontSize}", 0f, it.fontSize.value % 4f, 0f)
            assertEquals("lineHeight ${it.lineHeight}", 0f, it.lineHeight.value % 4f, 0f)
        }
    }

    @Test
    fun bordersAreAtLeastTwoDp() {
        assertTrue(EinkBorder.all.isNotEmpty())
        EinkBorder.all.forEach { assertTrue("$it", it >= 2.dp) }
    }

    @Test
    fun minTouchTargetIs48Dp() {
        assertEquals(48.dp, EinkSize.minTouchTarget)
    }

    @Test
    fun motionDurationsAreZero() {
        assertTrue(EinkMotion.allDurationsMillis.isNotEmpty())
        EinkMotion.allDurationsMillis.forEach { assertEquals(0, it) }
    }
}
