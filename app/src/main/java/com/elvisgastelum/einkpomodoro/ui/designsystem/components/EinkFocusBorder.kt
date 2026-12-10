package com.elvisgastelum.einkpomodoro.ui.designsystem.components

import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkBorder
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkTheme

/**
 * Draws the component border in the theme border color: 4 dp ([EinkBorder.thick]) while
 * [interactionSource] is focused, 2 dp ([EinkBorder.thin]) otherwise.
 *
 * Focus is drawn here and not through indication, because the e-ink theme provides a no-op
 * indication. Interactive components (button, toggle, list row, stepper) share this modifier so
 * focus looks identical everywhere.
 */
fun Modifier.einkBorder(
    interactionSource: InteractionSource,
    shape: Shape = RectangleShape,
): Modifier = composed {
    val focused by interactionSource.collectIsFocusedAsState()
    border(if (focused) EinkBorder.thick else EinkBorder.thin, EinkTheme.colors.border, shape)
}
