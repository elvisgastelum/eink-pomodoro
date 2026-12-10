package com.elvisgastelum.einkpomodoro.ui.designsystem.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/** The only palette: pure black and white, 21:1 contrast in both modes. */
@Immutable
data class EinkColors(
    val background: Color,
    val content: Color,
    val border: Color,
    val isDark: Boolean,
) {
    companion object {
        val Light = EinkColors(
            background = Color.White,
            content = Color.Black,
            border = Color.Black,
            isDark = false,
        )
        val Dark = EinkColors(
            background = Color.Black,
            content = Color.White,
            border = Color.White,
            isDark = true,
        )
    }
}
