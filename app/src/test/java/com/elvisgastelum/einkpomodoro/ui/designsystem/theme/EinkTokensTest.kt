package com.elvisgastelum.einkpomodoro.ui.designsystem.theme

import androidx.compose.ui.text.font.FontWeight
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

    @Test
    fun inkOsStylesAreInTheTypeScale() {
        val all = EinkTypography.Default.all
        listOf(
            EinkTypography.Default.clock,
            EinkTypography.Default.meta,
            EinkTypography.Default.sectionHeader,
            EinkTypography.Default.listItem,
            EinkTypography.Default.monogram,
        ).forEach { assertTrue("$it", all.contains(it)) }
    }

    @Test
    fun clockIsTheLargestBoldStyle() {
        val clock = EinkTypography.Default.clock
        EinkTypography.Default.all
            .filter { it != clock }
            .forEach { assertTrue("${it.fontSize}", clock.fontSize.value > it.fontSize.value) }
        assertTrue(clock.fontWeight!! >= FontWeight.Bold)
    }

    @Test
    fun sectionHeaderIsLetterSpaced() {
        assertTrue(EinkTypography.Default.sectionHeader.letterSpacing.value > 0f)
    }

    @Test
    fun listItemIsLargerThanBody() {
        assertTrue(
            EinkTypography.Default.listItem.fontSize.value >
                EinkTypography.Default.body.fontSize.value,
        )
    }

    @Test
    fun monogramSizeIsAMultipleOfFourAndFitsTheTouchTarget() {
        assertEquals(40.dp, EinkSize.monogram)
        assertEquals(0f, EinkSize.monogram.value % 4f, 0f)
        assertTrue(EinkSize.monogram <= EinkSize.minTouchTarget)
    }

    @Test
    fun dottedBorderGapIsAMultipleOfFour() {
        assertEquals(0f, EinkBorder.dotGap.value % 4f, 0f)
        assertTrue(EinkBorder.dotGap.value > 0f)
    }
}
