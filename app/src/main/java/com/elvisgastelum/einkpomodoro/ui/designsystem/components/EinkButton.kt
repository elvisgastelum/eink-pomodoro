package com.elvisgastelum.einkpomodoro.ui.designsystem.components

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkBorder
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkColors
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkSize
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkSpacing
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkTheme
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.LocalEinkColors

/** How an [EinkButton] looks. Neither style draws an outline at rest. */
enum class EinkButtonStyle {
    /**
     * The main action of a screen or dialog: bold text in the background color on a solid fill in
     * the content color (white on black in the light theme). Give it to one button per screen or
     * dialog at most.
     */
    Main,

    /** Any other action: bold text in the content color with no box around it. */
    Plain,
}

/**
 * Text button as wide as its label plus padding, never stretched to the full width, with a 48 dp
 * minimum touch target. The label wraps and is never clipped, so it stays readable at large font
 * scales. [style] picks a [EinkButtonStyle.Main] fill or a [EinkButtonStyle.Plain] text button.
 *
 * Keyboard focus is always visible (see [einkButtonSurface]). When disabled, a main button's fill
 * and a plain button's text turn [EinkColors.disabled] gray and clicks are ignored.
 */
@Composable
fun EinkButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    style: EinkButtonStyle = EinkButtonStyle.Plain,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val colors = EinkTheme.colors
    Box(
        modifier = modifier
            .defaultMinSize(minWidth = EinkSize.minTouchTarget, minHeight = EinkSize.minTouchTarget)
            .einkButtonSurface(style, interactionSource, enabled)
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = EinkSpacing.lg, vertical = EinkSpacing.sm),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = text,
            style = EinkTheme.typography.button.copy(
                color = when (style) {
                    EinkButtonStyle.Main -> colors.background
                    EinkButtonStyle.Plain -> colors.contentFor(enabled)
                },
                textAlign = TextAlign.Center,
            ),
        )
    }
}

/**
 * The surface of a button in [style], without an outline at rest:
 * - [EinkButtonStyle.Main] fills with the content color, or the disabled gray when not [enabled].
 *   While [interactionSource] is focused, a [EinkBorder.thin] ring in the background color is
 *   drawn [EinkBorder.thin] inside the edge, so focus shows on the fill.
 * - [EinkButtonStyle.Plain] fills with the background color, which reads as no box. While focused
 *   it draws the [EinkBorder.thick] ring in the border color, the same focus look as [einkBorder].
 *
 * Focus is drawn here and not through indication, because the e-ink theme provides a no-op
 * indication. A disabled button cannot take focus, so it never shows a ring.
 */
internal fun Modifier.einkButtonSurface(
    style: EinkButtonStyle,
    interactionSource: InteractionSource,
    enabled: Boolean,
): Modifier = composed {
    val colors = EinkTheme.colors
    val focused by interactionSource.collectIsFocusedAsState()
    val showRing = focused && enabled
    when (style) {
        EinkButtonStyle.Main -> {
            val filled = background(if (enabled) colors.content else colors.disabled)
            if (showRing) filled.insetRing(EinkBorder.thin, EinkBorder.thin, colors.background) else filled
        }
        EinkButtonStyle.Plain -> {
            val surface = background(colors.background)
            if (showRing) surface.border(EinkBorder.thick, colors.border) else surface
        }
    }
}

/**
 * Provides the palette for content drawn on a [EinkButtonStyle.Main] fill: background and content
 * swap, so text and marks such as a monogram read in the background color on the fill.
 */
@Composable
internal fun OnMainFill(content: @Composable () -> Unit) {
    val colors = EinkTheme.colors
    CompositionLocalProvider(
        LocalEinkColors provides colors.copy(
            background = colors.content,
            content = colors.background,
            border = colors.background,
        ),
        content = content,
    )
}

/** A rectangular ring [width] wide in [color], drawn [inset] inside the bounds over the content. */
private fun Modifier.insetRing(width: Dp, inset: Dp, color: Color): Modifier = drawWithContent {
    drawContent()
    val stroke = width.toPx()
    val offset = inset.toPx() + stroke / 2f
    val ringSize = Size(size.width - 2 * offset, size.height - 2 * offset)
    if (ringSize.minDimension > 0f) {
        drawRect(color, topLeft = Offset(offset, offset), size = ringSize, style = Stroke(stroke))
    }
}
