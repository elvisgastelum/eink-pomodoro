package com.elvisgastelum.einkpomodoro.ui.designsystem.theme

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontListFontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.ResourceFont
import androidx.compose.ui.unit.sp
import com.elvisgastelum.einkpomodoro.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The Inter type scale agreed for MVP-67: size / line height in sp and weight per style. */
class EinkTypographyTest {

    private data class Spec(val fontSize: Int, val lineHeight: Int, val weight: FontWeight)

    private val type = EinkTypography.Default

    private val table: List<Triple<String, TextStyle, Spec>> = listOf(
        Triple("clock", type.clock, Spec(96, 104, FontWeight.Black)),
        Triple("display (timer digits)", type.display, Spec(80, 88, FontWeight.Black)),
        Triple("headline", type.headline, Spec(32, 40, FontWeight.ExtraBold)),
        Triple("listItem", type.listItem, Spec(28, 36, FontWeight.Bold)),
        Triple("title", type.title, Spec(24, 32, FontWeight.Bold)),
        Triple("body", type.body, Spec(20, 28, FontWeight.SemiBold)),
        Triple("button", type.button, Spec(20, 28, FontWeight.Bold)),
        Triple("meta", type.meta, Spec(20, 24, FontWeight.SemiBold)),
        Triple("caption", type.caption, Spec(16, 20, FontWeight.SemiBold)),
        Triple("sectionHeader", type.sectionHeader, Spec(16, 20, FontWeight.Bold)),
        Triple("monogram", type.monogram, Spec(16, 20, FontWeight.ExtraBold)),
    )

    @Test
    fun theTableCoversEveryStyle() {
        assertEquals(type.all.size, table.size)
        table.forEach { (name, style, _) -> assertTrue(name, type.all.contains(style)) }
    }

    @Test
    fun everyStyleMatchesTheTypeScale() {
        table.forEach { (name, style, spec) ->
            assertEquals("$name fontSize", spec.fontSize.sp, style.fontSize)
            assertEquals("$name lineHeight", spec.lineHeight.sp, style.lineHeight)
            assertEquals("$name fontWeight", spec.weight, style.fontWeight)
        }
    }

    @Test
    fun everyStyleUsesInter() {
        table.forEach { (name, style, _) -> assertEquals(name, InterFontFamily, style.fontFamily) }
    }

    @Test
    fun interIsBundledInTheAppForEveryWeightTheScaleUses() {
        val fonts = (InterFontFamily as FontListFontFamily).fonts
        assertTrue(fonts.all { it is ResourceFont })
        assertTrue(fonts.all { it.style == FontStyle.Normal })
        assertEquals(
            mapOf(
                FontWeight.SemiBold to R.font.inter_semibold,
                FontWeight.Bold to R.font.inter_bold,
                FontWeight.ExtraBold to R.font.inter_extrabold,
                FontWeight.Black to R.font.inter_black,
            ),
            fonts.associate { it.weight to (it as ResourceFont).resId },
        )
        // No style asks for a weight without its own file, so none is synthesized or substituted.
        val bundled = fonts.map { it.weight }.toSet()
        table.forEach { (name, style, _) -> assertTrue(name, style.fontWeight in bundled) }
    }

    @Test
    fun sectionHeaderKeepsItsLetterSpacing() {
        assertEquals(2.sp, type.sectionHeader.letterSpacing)
    }
}
