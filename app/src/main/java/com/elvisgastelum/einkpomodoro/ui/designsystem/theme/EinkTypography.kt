package com.elvisgastelum.einkpomodoro.ui.designsystem.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.elvisgastelum.einkpomodoro.R

/**
 * Inter 4.1 (rsms/inter) under the SIL Open Font License 1.1, whose text ships in the APK as
 * `assets/licenses/Inter-OFL.txt`. The fonts are bundled in `res/font`, so nothing is downloaded
 * at run time. Only the weights the type scale uses are bundled; every [EinkTypography] style
 * must use one of them so no weight is synthesized.
 */
val InterFontFamily: FontFamily = FontFamily(
    Font(R.font.inter_semibold, FontWeight.SemiBold),
    Font(R.font.inter_bold, FontWeight.Bold),
    Font(R.font.inter_extrabold, FontWeight.ExtraBold),
    Font(R.font.inter_black, FontWeight.Black),
)

/**
 * Type scale, including the inkOS styles. Every style uses [InterFontFamily]; text is SemiBold or
 * heavier so it stays crisp on e-ink. Font sizes and line heights are multiples of 4 sp.
 */
@Immutable
data class EinkTypography(
    val caption: TextStyle,
    val body: TextStyle,
    /** Button labels: the body size in Bold. */
    val button: TextStyle,
    val title: TextStyle,
    val headline: TextStyle,
    /** Timer digits on the current timer screen. */
    val display: TextStyle,
    /**
     * inkOS big bold clock for the home-style layouts (the time, or the running timer on the inkOS
     * timer home); the largest style on a screen.
     */
    val clock: TextStyle,
    /** inkOS meta line under the clock, such as `Sun, 12 Apr · 100% · 3`. */
    val meta: TextStyle,
    /**
     * inkOS uppercase, letter-spaced section header, such as `FILES`. TextStyle cannot change case,
     * so pass the text already uppercased, for example `text.uppercase()`.
     */
    val sectionHeader: TextStyle,
    /** inkOS large-text list row, one item per row. */
    val listItem: TextStyle,
    /** The two letters inside an `EinkMonogram` circle. */
    val monogram: TextStyle,
) {
    val all: List<TextStyle> get() = listOf(
        caption, body, button, title, headline, display, clock, meta, sectionHeader, listItem,
        monogram,
    )

    companion object {
        private fun inter(size: Int, lineHeight: Int, weight: FontWeight) = TextStyle(
            fontFamily = InterFontFamily,
            fontSize = size.sp,
            lineHeight = lineHeight.sp,
            fontWeight = weight,
        )

        val Default = EinkTypography(
            caption = inter(size = 16, lineHeight = 20, weight = FontWeight.SemiBold),
            body = inter(size = 20, lineHeight = 28, weight = FontWeight.SemiBold),
            button = inter(size = 20, lineHeight = 28, weight = FontWeight.Bold),
            title = inter(size = 24, lineHeight = 32, weight = FontWeight.Bold),
            headline = inter(size = 32, lineHeight = 40, weight = FontWeight.ExtraBold),
            display = inter(size = 80, lineHeight = 88, weight = FontWeight.Black),
            clock = inter(size = 96, lineHeight = 104, weight = FontWeight.Black),
            meta = inter(size = 20, lineHeight = 24, weight = FontWeight.SemiBold),
            sectionHeader = inter(size = 16, lineHeight = 20, weight = FontWeight.Bold)
                .copy(letterSpacing = 2.sp),
            listItem = inter(size = 28, lineHeight = 36, weight = FontWeight.Bold),
            monogram = inter(size = 16, lineHeight = 20, weight = FontWeight.ExtraBold),
        )
    }
}
