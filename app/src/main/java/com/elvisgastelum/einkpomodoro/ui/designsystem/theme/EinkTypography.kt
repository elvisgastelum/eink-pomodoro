package com.elvisgastelum.einkpomodoro.ui.designsystem.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * Type scale, including the inkOS styles. Font sizes and line heights are multiples of 4 sp.
 */
@Immutable
data class EinkTypography(
    val caption: TextStyle,
    val body: TextStyle,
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
        caption, body, title, headline, display, clock, meta, sectionHeader, listItem, monogram,
    )

    companion object {
        val Default = EinkTypography(
            caption = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Normal),
            body = TextStyle(fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.Normal),
            title = TextStyle(fontSize = 20.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold),
            headline = TextStyle(fontSize = 28.sp, lineHeight = 36.sp, fontWeight = FontWeight.Bold),
            display = TextStyle(fontSize = 64.sp, lineHeight = 72.sp, fontWeight = FontWeight.Bold),
            clock = TextStyle(fontSize = 72.sp, lineHeight = 80.sp, fontWeight = FontWeight.Black),
            meta = TextStyle(fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.Normal),
            sectionHeader = TextStyle(
                fontSize = 12.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 2.sp,
            ),
            listItem = TextStyle(
                fontSize = 24.sp,
                lineHeight = 32.sp,
                fontWeight = FontWeight.Normal,
            ),
            monogram = TextStyle(
                fontSize = 16.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.Bold,
            ),
        )
    }
}
