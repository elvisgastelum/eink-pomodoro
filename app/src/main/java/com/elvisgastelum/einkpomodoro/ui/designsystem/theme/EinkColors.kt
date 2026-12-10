package com.elvisgastelum.einkpomodoro.ui.designsystem.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/**
 * The palette: pure black and white with 21:1 contrast in both modes, plus one gray ([disabled])
 * reserved for disabled controls.
 */
@Immutable
data class EinkColors(
    val background: Color,
    val content: Color,
    val border: Color,
    /**
     * Text, marks and the dotted outline of a disabled control. A neutral gray with at least 4.5:1
     * contrast on [background], so disabled text stays readable on e-ink.
     */
    val disabled: Color,
    val isDark: Boolean,
) {
    /** The text and fill color of a control: [content] when enabled and [disabled] otherwise. */
    fun contentFor(enabled: Boolean): Color = if (enabled) content else disabled

    /** The outline color of a control: [border] when enabled and [disabled] otherwise. */
    fun borderFor(enabled: Boolean): Color = if (enabled) border else disabled

    companion object {
        val Light = EinkColors(
            background = Color.White,
            content = Color.Black,
            border = Color.Black,
            disabled = Color(0xFF767676),
            isDark = false,
        )
        val Dark = EinkColors(
            background = Color.Black,
            content = Color.White,
            border = Color.White,
            disabled = Color(0xFF767676),
            isDark = true,
        )
    }
}
