package com.elvisgastelum.einkpomodoro.ui.designsystem.theme

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalCursorBlinkEnabled

/** Theme selection. */
enum class EinkThemeMode { Light, Dark, FollowSystem }

internal val LocalEinkColors = staticCompositionLocalOf { EinkColors.Light }
internal val LocalEinkTypography = staticCompositionLocalOf { EinkTypography.Default }

/**
 * Provides e-ink colors, typography and a no-op indication to [content]. Light by default.
 *
 * Built-in Foundation motion is also turned off: no overscroll stretch or glow, and a steady
 * text cursor that does not blink.
 */
@Composable
fun EinkTheme(
    mode: EinkThemeMode = EinkThemeMode.Light,
    content: @Composable () -> Unit,
) {
    val dark = when (mode) {
        EinkThemeMode.Light -> false
        EinkThemeMode.Dark -> true
        EinkThemeMode.FollowSystem -> isSystemInDarkTheme()
    }
    CompositionLocalProvider(
        LocalEinkColors provides if (dark) EinkColors.Dark else EinkColors.Light,
        LocalEinkTypography provides EinkTypography.Default,
        LocalIndication provides NoIndication,
        LocalOverscrollFactory provides null,
        LocalCursorBlinkEnabled provides false,
        content = content,
    )
}

/** Accessors for the current theme values. */
object EinkTheme {
    val colors: EinkColors
        @Composable @ReadOnlyComposable get() = LocalEinkColors.current

    val typography: EinkTypography
        @Composable @ReadOnlyComposable get() = LocalEinkTypography.current
}
