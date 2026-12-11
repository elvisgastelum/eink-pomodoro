package com.elvisgastelum.einkpomodoro.ui.designsystem.theme

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Spacing scale. Every value is a multiple of 4 dp. */
object EinkSpacing {
    val none: Dp = 0.dp
    val xs: Dp = 4.dp
    val sm: Dp = 8.dp
    val md: Dp = 12.dp
    val lg: Dp = 16.dp
    val xl: Dp = 24.dp
    val xxl: Dp = 32.dp

    val all: List<Dp> = listOf(none, xs, sm, md, lg, xl, xxl)
}

/** Component sizes. Every value is a multiple of 4 dp. */
object EinkSize {
    /** Minimum touch target for any interactive element. */
    val minTouchTarget: Dp = 48.dp
    val icon: Dp = 24.dp
    /**
     * Diameter of the `EinkMonogram` circle: wide enough for any two letters in the monogram style
     * at the default font scale, such as `WW`, so every circle in a list has the same size. It
     * equals [minTouchTarget], so a clickable monogram's touch area is the circle itself.
     */
    val monogram: Dp = 48.dp

    val all: List<Dp> = listOf(minTouchTarget, icon, monogram)
}

/** Corner radii. Every value is a multiple of 4 dp. */
object EinkRadius {
    val none: Dp = 0.dp
    val small: Dp = 4.dp
    val medium: Dp = 8.dp

    val all: List<Dp> = listOf(none, small, medium)
}

/** Border widths. Never thinner than 2 dp so strokes survive e-ink rendering. */
object EinkBorder {
    /** Default border. */
    val thin: Dp = 2.dp

    /** Reserved for the focus border drawn by components. */
    val thick: Dp = 4.dp

    /**
     * Gap between the square dots of the dotted outline drawn around disabled controls. Each dot is
     * as long as the stroke is wide.
     */
    val dotGap: Dp = 4.dp

    val all: List<Dp> = listOf(thin, thick)
}

/** Motion durations in milliseconds. E-ink has no motion, so all are zero. */
object EinkMotion {
    const val instant: Int = 0
    const val short: Int = 0
    const val medium: Int = 0
    const val long: Int = 0

    val allDurationsMillis: List<Int> = listOf(instant, short, medium, long)
}
