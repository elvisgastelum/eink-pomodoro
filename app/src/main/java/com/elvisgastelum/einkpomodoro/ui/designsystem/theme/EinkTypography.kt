package com.elvisgastelum.einkpomodoro.ui.designsystem.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** Type scale. Font sizes and line heights are multiples of 4 sp. */
@Immutable
data class EinkTypography(
    val caption: TextStyle,
    val body: TextStyle,
    val title: TextStyle,
    val headline: TextStyle,
    /** Timer digits. */
    val display: TextStyle,
) {
    val all: List<TextStyle> get() = listOf(caption, body, title, headline, display)

    companion object {
        val Default = EinkTypography(
            caption = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Normal),
            body = TextStyle(fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.Normal),
            title = TextStyle(fontSize = 20.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold),
            headline = TextStyle(fontSize = 28.sp, lineHeight = 36.sp, fontWeight = FontWeight.Bold),
            display = TextStyle(fontSize = 64.sp, lineHeight = 72.sp, fontWeight = FontWeight.Bold),
        )
    }
}
