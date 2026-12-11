package com.elvisgastelum.einkpomodoro.ui.designsystem.layout

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.runtime.Composable

/**
 * The insets no screen content or touch target may sit under: the status and navigation bars and
 * any display cutout. A window the platform already fits inside them reports none of these, so
 * padding by them never pads twice.
 */
val SafeAreaInsets: WindowInsets
    @Composable get() = WindowInsets.systemBars.union(WindowInsets.displayCutout)
