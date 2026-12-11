package com.elvisgastelum.einkpomodoro.ui.designsystem.components

import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.Dp
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkBorder
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkTheme

/**
 * Draws the component border in the theme border color: 4 dp ([EinkBorder.thick]) while
 * [interactionSource] is focused, 2 dp ([EinkBorder.thin]) otherwise.
 *
 * When [enabled] is false the border is a dotted [EinkBorder.thin] outline in the theme disabled
 * color (square dots spaced [EinkBorder.dotGap] apart), following [shape], regardless of focus.
 *
 * Focus is drawn here and not through indication, because the e-ink theme provides a no-op
 * indication. Components that share this modifier (toggle, outlined list row, choice group, text
 * field and monogram) look identical on focus everywhere. Plain actions without an outline (a plain
 * [EinkButton], a plain [EinkListRow] and the stepper's − and +) draw the same thick ring while
 * focused.
 */
fun Modifier.einkBorder(
    interactionSource: InteractionSource,
    shape: Shape = RectangleShape,
    enabled: Boolean = true,
): Modifier = composed {
    val focused by interactionSource.collectIsFocusedAsState()
    if (enabled) {
        border(if (focused) EinkBorder.thick else EinkBorder.thin, EinkTheme.colors.border, shape)
    } else {
        einkDottedBorder(EinkBorder.thin, EinkTheme.colors.disabled, shape)
    }
}

/** Dotted outline inside the bounds, drawn on top of the content like [border] does. */
private fun Modifier.einkDottedBorder(width: Dp, color: Color, shape: Shape): Modifier =
    drawWithCache {
        val stroke = width.toPx()
        if (size.minDimension <= stroke) {
            return@drawWithCache onDrawWithContent { drawContent() }
        }
        val style = Stroke(
            width = stroke,
            cap = StrokeCap.Butt,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(stroke, EinkBorder.dotGap.toPx())),
        )
        val outline = shape.createOutline(
            Size(size.width - stroke, size.height - stroke),
            layoutDirection,
            this,
        )
        onDrawWithContent {
            drawContent()
            translate(stroke / 2f, stroke / 2f) {
                drawOutline(outline, color, style = style)
            }
        }
    }
